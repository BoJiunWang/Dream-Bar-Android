package io.github.bojiunwang.dreambar

import android.content.Context
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.test.core.app.ApplicationProvider
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.widget.DreamWidgetDataProvider
import io.github.bojiunwang.dreambar.widget.DreamWidgetDisplayConfig
import io.github.bojiunwang.dreambar.widget.DreamWidgetIntentContract
import io.github.bojiunwang.dreambar.widget.DreamWidgetLaunchAction
import io.github.bojiunwang.dreambar.widget.DreamWidgetStateKeys
import io.github.bojiunwang.dreambar.widget.RefreshDreamWidgetAction
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * 檔案層級：Test / 夢想儀表板桌面小工具單元與整合回歸測試
 * 套用模式：AAA（Arrange-Act-Assert）回歸測試
 * 原生 API：Jetpack DataStore Preferences、Glance ActionCallback 反射契約、Intent Deep Link
 *
 * 為什麼這樣設計（Why）：
 * 1. 驗證小工具自訂顯示設定（至少保留 1 項防呆、JSON 序列化、每卡獨立 Preferences 覆寫與預設模板繼承）。
 * 2. 驗證快照建構邏輯（空態、全數清償、併入房貸切換、跨月與月底天數收斂的近期銀行帳單排序）。
 * 3. 驗證 Deep Link Intent 契約與 `RefreshDreamWidgetAction` 零參數建構子（防止 Release 混淆崩潰）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DreamDashboardWidgetTest {

    @Test
    fun displayConfig_allContentDisabled_recoversMonthlyDueSafeguard() {
        val emptyConfig = DreamWidgetDisplayConfig(
            showMonthlyDue = false,
            showRemainingDebt = false,
            showProgressBar = false,
            showEstimatedPayoff = false,
            showNextMonthFreed = false,
            showBankSummary = false,
            includeMortgages = true,
            showQuickActions = false
        )

        val safe = emptyConfig.ensureAtLeastOneSectionEnabled()

        assertTrue("至少須保留本月應繳避免空白小工具", safe.showMonthlyDue)
        assertEquals(1, safe.enabledContentSectionCount)
        assertTrue(safe.includeMortgages)
        assertFalse(safe.showQuickActions)
    }

    @Test
    fun displayConfig_jsonAndPerWidgetPreferencesRoundTrip() {
        val custom = DreamWidgetDisplayConfig(
            showMonthlyDue = true,
            showRemainingDebt = false,
            showProgressBar = true,
            showEstimatedPayoff = false,
            showNextMonthFreed = true,
            showBankSummary = true,
            includeMortgages = true,
            showQuickActions = false
        )

        val decodedJson = DreamWidgetDisplayConfig.fromJsonString(custom.toJsonString())
        assertEquals(custom, decodedJson)

        val emptyPrefs = mutablePreferencesOf()
        val inherited = DreamWidgetStateKeys.readDisplayConfig(emptyPrefs, fallbackDefault = custom)
        assertEquals("未獨立初始化的小工具應繼承工具箱預設模板", custom, inherited)

        val perWidgetOverride = custom.copy(showRemainingDebt = true, showQuickActions = true)
        DreamWidgetStateKeys.writeDisplayConfig(emptyPrefs, perWidgetOverride)
        val restored = DreamWidgetStateKeys.readDisplayConfig(
            prefs = emptyPrefs,
            fallbackDefault = DreamWidgetDisplayConfig.DEFAULT
        )
        assertEquals("已客製的小工具應保留自己的獨立配置", perWidgetOverride, restored)
    }

    @Test
    fun dataProvider_buildsAccurateSnapshotAndSortsUpcomingBanksAcrossMonthBoundary() {
        val items = listOf(
            InstallmentItem(
                id = "i1",
                bankName = "玉山銀行",
                itemName = "筆電",
                category = "3C 逸品",
                totalAmount = 24_000L,
                totalPeriods = 12,
                remainingPeriods = 6,
                amountPerPeriod = 2_000L,
                billingDay = 25,
                purchaseDate = "2025-08-25"
            ),
            InstallmentItem(
                id = "i2",
                bankName = "中國信託",
                itemName = "耳機",
                category = "3C 逸品",
                totalAmount = 6_000L,
                totalPeriods = 6,
                remainingPeriods = 1,
                amountPerPeriod = 1_000L,
                billingDay = 5,
                purchaseDate = "2025-09-05"
            ),
            InstallmentItem(
                id = "i3",
                bankName = "台新銀行",
                itemName = "沙發",
                category = "居家生活",
                totalAmount = 12_000L,
                totalPeriods = 12,
                remainingPeriods = 0,
                amountPerPeriod = 1_000L,
                billingDay = 10,
                purchaseDate = "2025-02-10"
            )
        )
        val banks = listOf(
            BankSetting(id = "b1", bankName = "玉山銀行", statementClosingDay = 10, paymentDueDay = 25),
            BankSetting(id = "b2", bankName = "中國信託", statementClosingDay = 20, paymentDueDay = 5),
            BankSetting(id = "b3", bankName = "台新銀行", statementClosingDay = 1, paymentDueDay = 15)
        )

        // 參考日期為 2026-02-26：中國信託 3/5（7 天後）比玉山 3/25（27 天後）更近；台新已清償不應出現在應繳清單
        val snapshot = DreamWidgetDataProvider.buildSnapshot(
            installments = items,
            bankSettings = banks,
            referenceDate = LocalDate.of(2026, 2, 26),
            updatedTimeText = "09:30"
        )

        assertTrue(snapshot.hasAnyRecord)
        assertFalse(snapshot.isAllPaidOff)
        assertEquals(3_000L, snapshot.monthlyDueTotal)
        assertEquals(13_000L, snapshot.remainingDebtTotal)
        assertEquals(1_000L, snapshot.nextMonthFreedAmount)
        assertEquals(2, snapshot.activeCount)
        assertEquals(1, snapshot.paidOffCount)
        assertEquals(2, snapshot.upcomingBanks.size)
        assertEquals("中國信託", snapshot.upcomingBanks[0].bankName)
        assertEquals("玉山銀行", snapshot.upcomingBanks[1].bankName)
    }

    @Test
    fun dataProvider_handlesEmptyAndIncludeMortgagesToggle() {
        val emptySnapshot = DreamWidgetDataProvider.buildSnapshot(
            installments = emptyList(),
            bankSettings = emptyList(),
            referenceDate = LocalDate.of(2026, 12, 9)
        )
        assertFalse(emptySnapshot.hasAnyRecord)
        assertFalse(emptySnapshot.isAllPaidOff)

        val mortgage = MortgageLoan(
            id = "m1",
            loanName = "夢想小屋",
            bankName = "永豐銀行",
            principalAmount = 10_000_000L,
            initialAnnualRate = 2.185,
            totalMonths = 360,
            startDate = "2025-01-15"
        )
        val excluded = DreamWidgetDataProvider.buildSnapshot(
            installments = emptyList(),
            bankSettings = emptyList(),
            mortgages = listOf(mortgage),
            includeMortgages = false,
            referenceDate = LocalDate.of(2026, 12, 9)
        )
        val included = DreamWidgetDataProvider.buildSnapshot(
            installments = emptyList(),
            bankSettings = emptyList(),
            mortgages = listOf(mortgage),
            includeMortgages = true,
            referenceDate = LocalDate.of(2026, 12, 9)
        )

        assertFalse(excluded.hasAnyRecord)
        assertTrue(included.hasAnyRecord)
        assertTrue(included.monthlyDueTotal > 0L)
        assertTrue(included.remainingDebtTotal > 0L)
    }

    @Test
    fun intentContractAndRefreshCallback_satisfySystemContracts() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val dashboardIntent = DreamWidgetIntentContract.createDashboardIntent(context)
        val quickAddIntent = DreamWidgetIntentContract.createQuickAddIntent(context)

        assertEquals(
            DreamWidgetLaunchAction.OPEN_DASHBOARD,
            DreamWidgetIntentContract.parseAction(dashboardIntent)
        )
        assertEquals(
            DreamWidgetLaunchAction.QUICK_ADD_INSTALLMENT,
            DreamWidgetIntentContract.parseAction(quickAddIntent)
        )

        // Glance RunCallbackAction 透過無參反射建構 RefreshDreamWidgetAction
        val callbackInstance = RefreshDreamWidgetAction::class.java.getDeclaredConstructor().newInstance()
        assertNotNull(callbackInstance)
    }

    @Test
    fun preferencesRepository_persistsDefaultWidgetTemplate() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = PreferencesRepository(context)
        val customTemplate = DreamWidgetDisplayConfig(
            showMonthlyDue = true,
            showRemainingDebt = true,
            showProgressBar = false,
            showEstimatedPayoff = true,
            showNextMonthFreed = true,
            showBankSummary = false,
            includeMortgages = true,
            showQuickActions = true
        )

        repo.saveDefaultWidgetConfig(customTemplate)
        val loaded = repo.loadDefaultWidgetConfig()
        assertEquals(customTemplate, loaded)
    }
}
