package io.github.bojiunwang.dreambar

import android.content.Context
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.widget.DreamWidgetBankItem
import io.github.bojiunwang.dreambar.widget.DreamWidgetDataProvider
import io.github.bojiunwang.dreambar.widget.DreamWidgetDisplayConfig
import io.github.bojiunwang.dreambar.widget.DreamWidgetIntentContract
import io.github.bojiunwang.dreambar.widget.DreamWidgetLaunchAction
import io.github.bojiunwang.dreambar.widget.DreamWidgetSizeBucket
import io.github.bojiunwang.dreambar.widget.DreamWidgetSnapshot
import io.github.bojiunwang.dreambar.widget.DreamWidgetSpaceCalculator
import io.github.bojiunwang.dreambar.widget.DreamWidgetSpriteRenderer
import io.github.bojiunwang.dreambar.widget.DreamWidgetSpriteState
import io.github.bojiunwang.dreambar.widget.DreamWidgetStateKeys
import io.github.bojiunwang.dreambar.widget.PokeWidgetSpriteAction
import io.github.bojiunwang.dreambar.widget.RefreshDreamWidgetAction
import io.github.bojiunwang.dreambar.widget.SpriteStartleRecoveryScheduler
import io.github.bojiunwang.dreambar.widget.WidgetSpriteAction
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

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
            showQuickActions = false,
            followAppTheme = true
        )

        val decodedJson = DreamWidgetDisplayConfig.fromJsonString(custom.toJsonString())
        assertEquals(custom, decodedJson)

        val emptyPrefs = mutablePreferencesOf()
        val inherited = DreamWidgetStateKeys.readDisplayConfig(emptyPrefs, fallbackDefault = custom)
        assertEquals("未獨立初始化的小工具應繼承工具箱預設模板", custom, inherited)

        val perWidgetOverride = custom.copy(
            showRemainingDebt = true,
            showQuickActions = true,
            followAppTheme = false
        )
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

    @Test
    fun spriteSpaceCalculator_detectsExtraSpaceAcrossAllWidgetSizesAndRespectsToggle() {
        val sparseBanksSnapshot = DreamWidgetSnapshot(
            monthlyDueTotal = 5_000L,
            remainingDebtTotal = 20_000L,
            overallProgress = 0.5f,
            estimatedPayoffMonth = "2027-06",
            nextMonthFreedAmount = 1_000L,
            activeCount = 2,
            paidOffCount = 1,
            upcomingBanks = listOf(
                DreamWidgetBankItem("玉山銀行", 15, 5_000L, 20_000L, 2)
            ),
            hasAnyRecord = true,
            isAllPaidOff = false,
            updatedTimeText = "10:00"
        )
        val fullBanksSnapshot = sparseBanksSnapshot.copy(
            upcomingBanks = listOf(
                DreamWidgetBankItem("玉山銀行", 15, 5_000L, 20_000L, 2),
                DreamWidgetBankItem("中國信託", 20, 3_000L, 12_000L, 1),
                DreamWidgetBankItem("台新銀行", 25, 2_000L, 8_000L, 1)
            )
        )

        val onlyKpiConfig = DreamWidgetDisplayConfig(
            showMonthlyDue = true,
            showRemainingDebt = false,
            showProgressBar = false,
            showEstimatedPayoff = false,
            showNextMonthFreed = false,
            showBankSummary = false
        )
        // 2×2／4×2／4×4 在僅開啟單一區塊時皆有剩餘空間：小精靈開啟就顯示，關閉就不顯示並改由區塊填滿
        DreamWidgetSizeBucket.entries.forEach { bucket ->
            assertTrue(
                "尺寸 $bucket 在精簡設定下應判定有剩餘空間",
                DreamWidgetSpaceCalculator.hasExtraSpace(bucket, onlyKpiConfig, fullBanksSnapshot)
            )
            assertTrue(
                DreamWidgetSpaceCalculator.shouldShowSpritePlayground(
                    bucket, onlyKpiConfig, fullBanksSnapshot, dreamSpriteEnabled = true
                )
            )
            assertFalse(
                DreamWidgetSpaceCalculator.shouldShowSpritePlayground(
                    bucket, onlyKpiConfig, fullBanksSnapshot, dreamSpriteEnabled = false
                )
            )
        }

        // 4×4 即使預設全開，但銀行帳單僅 1 筆時仍有空間可讓小精靈進駐
        assertTrue(
            DreamWidgetSpaceCalculator.shouldShowSpritePlayground(
                DreamWidgetSizeBucket.EXPANDED_4X4,
                DreamWidgetDisplayConfig.DEFAULT,
                sparseBanksSnapshot,
                dreamSpriteEnabled = true
            )
        )

        // 4×4 在關閉小精靈且填滿空間模式下，應放寬銀行顯示筆數上限善用版面
        val filledLimit = DreamWidgetSpaceCalculator.expandedBankLimit(
            showAnyKpi = true,
            showMilestone = false,
            fillWithoutSprite = true
        )
        assertTrue("未開啟小精靈且關閉多數區塊時，4×4 應允許顯示更多銀行明細填滿空間", filledLimit >= 5)
    }

    @Test
    fun spriteStateAndRenderer_advanceOnPokeRoundTripAndRenderAllSizes() {
        val initial = DreamWidgetSpriteState.DEFAULT
        val poked = initial.nextAfterPoke()
        assertNotEquals("點擊小精靈應移動到不同跑道位置", initial.laneIndex, poked.laneIndex)
        assertNotEquals("點擊小精靈應切換成下一個小動作", initial.action, poked.action)
        assertEquals(initial.pokeCount + 1, poked.pokeCount)

        // Glance Preferences round-trip
        val prefs = mutablePreferencesOf()
        DreamWidgetStateKeys.writeSpriteState(prefs, poked)
        val restored = DreamWidgetStateKeys.readSpriteState(prefs)
        assertEquals(poked, restored)

        // PokeWidgetSpriteAction 零參數反射契約
        val pokeAction = PokeWidgetSpriteAction::class.java.getDeclaredConstructor().newInstance()
        assertNotNull(pokeAction)

        // Canvas 渲染器：所有尺寸 × 所有 6 種動作皆應產出有效非空 Bitmap
        val context = ApplicationProvider.getApplicationContext<Context>()
        DreamWidgetSizeBucket.entries.forEach { bucket ->
            WidgetSpriteAction.entries.forEachIndexed { idx, action ->
                val state = DreamWidgetSpriteState(
                    action = action,
                    laneIndex = idx % DreamWidgetSpriteState.LANE_COUNT,
                    facingRight = idx % 2 == 0,
                    pokeCount = idx
                )
                val bmp = DreamWidgetSpriteRenderer.renderPlaygroundBitmap(context, state, bucket)
                assertTrue("Bitmap 寬度應大於 0", bmp.width > 0)
                assertTrue("Bitmap 高度應大於 0", bmp.height > 0)
                bmp.recycle()
            }
        }
    }

    @Test
    fun spriteState_zoneTapStartlesOnDirectHitAndMovesOnEmptyZone() {
        val center = DreamWidgetSpriteState(
            action = WidgetSpriteAction.PEEK_WAVE,
            laneIndex = 2,
            facingRight = true,
            pokeCount = 0
        )

        // 直接戳中小精靈所在區域（中央）：立即觸發被點到的驚嚇感 STARTLED
        val pokedCenter = center.nextAfterZoneTap(DreamWidgetSpriteState.ZONE_CENTER)
        assertEquals("直接點中小精靈所在區域應立即呈現驚嚇感 STARTLED", WidgetSpriteAction.STARTLED, pokedCenter.action)
        assertEquals("嚇一跳應原地彈起不亂瞬移", 2, pokedCenter.laneIndex)
        assertNotEquals("嚇一跳時應轉身回饋互動感", center.facingRight, pokedCenter.facingRight)

        // 已經在驚嚇狀態再戳一次同區：恢復成其他俏皮動作
        val pokedCenterAgain = pokedCenter.nextAfterZoneTap(DreamWidgetSpriteState.ZONE_CENTER)
        assertNotEquals("連續點擊應從驚嚇切換成俏皮互動動作", WidgetSpriteAction.STARTLED, pokedCenterAgain.action)

        // 點左側空白區域：小精靈轉身跑向左側
        val tappedLeft = pokedCenterAgain.nextAfterZoneTap(DreamWidgetSpriteState.ZONE_LEFT)
        assertTrue("點左側區域小精靈應跑向左側跑道 (0..1)", tappedLeft.laneIndex in 0..1)
        assertFalse("往左跑時應面向左側", tappedLeft.facingRight)
        assertNotEquals(WidgetSpriteAction.STARTLED, tappedLeft.action)

        // 趁它在左側再點左側：直接戳到，立刻又嚇一跳！
        val startledOnLeft = tappedLeft.nextAfterZoneTap(DreamWidgetSpriteState.ZONE_LEFT)
        assertEquals("戳中小精靈剛跑到的左側位置也應觸發 STARTLED", WidgetSpriteAction.STARTLED, startledOnLeft.action)

        // 點右側空白區域：跑向右側
        val tappedRight = startledOnLeft.nextAfterZoneTap(DreamWidgetSpriteState.ZONE_RIGHT)
        assertTrue("點右側區域小精靈應跑向右側跑道 (3..4)", tappedRight.laneIndex in 3..4)
        assertTrue("往右跑時應面向右側", tappedRight.facingRight)

        // 驗證點擊驚嚇 + 1.8 秒後恢復散步狀態轉移
        val startledTap = center.nextAfterStartleTap(DreamWidgetSpriteState.ZONE_LEFT)
        assertEquals(WidgetSpriteAction.STARTLED, startledTap.action)
        assertEquals(1, startledTap.laneIndex)
        val recovered = startledTap.recoverFromStartle()
        assertNotEquals("平復後應切回自主巡邏狀態而非持續驚嚇", WidgetSpriteAction.STARTLED, recovered.action)
    }

    @Test
    fun spriteWalkingRemoteViews_inflatesCleanlyWithAutoStartFlipperAcrossAllSizes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val parent = android.widget.FrameLayout(context)
        DreamWidgetSizeBucket.entries.forEach { bucket ->
            val remoteViews = DreamWidgetSpriteRenderer.buildWalkingRemoteViews(
                context = context,
                state = DreamWidgetSpriteState.DEFAULT,
                sizeBucket = bucket,
                bubbleText = "悠閒散步中"
            )
            // 透過真正 RemoteViews.apply 驗證 XML 全部節點皆符合 Android @RemoteView 白名單
            val inflated = remoteViews.apply(context, parent)
            val bubbleView = inflated.findViewById<android.widget.TextView>(R.id.widget_sprite_bubble_text)
            val tapHintView = inflated.findViewById<android.widget.TextView>(R.id.widget_sprite_tap_hint)
            val flipper = inflated.findViewById<android.widget.ViewFlipper>(R.id.widget_sprite_flipper)
            val startledLayer = inflated.findViewById<android.view.View>(R.id.widget_sprite_startled_layer)

            assertNotNull("尺寸 $bucket 應包含對話氣泡 TextView", bubbleView)
            assertEquals("悠閒散步中", bubbleView.text.toString())
            assertEquals(
                if (bucket == DreamWidgetSizeBucket.COMPACT_2X2) android.view.View.GONE else android.view.View.VISIBLE,
                tapHintView.visibility
            )
            assertNotNull("尺寸 $bucket 應包含原生 ViewFlipper", flipper)
            assertTrue("ViewFlipper 應啟用 autoStart 讓小精靈平時持續走動", flipper.isAutoStart)
            assertEquals("應包含 8 幀往返跑道畫面", 8, flipper.childCount)
            assertEquals("平時應顯示散步 ViewFlipper", android.view.View.VISIBLE, flipper.visibility)
            assertNotNull("尺寸 $bucket 應包含預綁定驚嚇層", startledLayer)
            assertEquals("平時驚嚇層應為 INVISIBLE 以利零閃爍局部切換", android.view.View.INVISIBLE, startledLayer.visibility)
        }
    }

    @Test
    fun spritePartialUpdate_reappliesStartleAndRecoveryInPlaceWithoutReinflating() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val parent = android.widget.FrameLayout(context)
        val initialRemoteViews = DreamWidgetSpriteRenderer.buildWalkingRemoteViews(
            context = context,
            state = DreamWidgetSpriteState.DEFAULT,
            sizeBucket = DreamWidgetSizeBucket.EXPANDED_4X4,
            bubbleText = "施展圓夢星光魔法 ✦"
        )
        val inflated = initialRemoteViews.apply(context, parent)

        // 點擊右側熱區：直接透過 partial RemoteViews.reapply 就地切換，不重建任何外部 View
        val startlePartial = DreamWidgetSpriteRenderer.buildStartlePartialRemoteViews(
            context = context,
            targetZone = DreamWidgetSpriteState.ZONE_RIGHT,
            startledBubbleText = "呀！嚇我一跳！💦"
        )
        startlePartial.reapply(context, inflated)

        val bubbleView = inflated.findViewById<android.widget.TextView>(R.id.widget_sprite_bubble_text)
        val flipper = inflated.findViewById<android.view.View>(R.id.widget_sprite_flipper)
        val startledLayer = inflated.findViewById<android.view.View>(R.id.widget_sprite_startled_layer)
        val startledLeft = inflated.findViewById<android.view.View>(R.id.widget_sprite_startled_left)
        val startledCenter = inflated.findViewById<android.view.View>(R.id.widget_sprite_startled_center)
        val startledRight = inflated.findViewById<android.view.View>(R.id.widget_sprite_startled_right)

        assertEquals("呀！嚇我一跳！💦", bubbleView.text.toString())
        assertEquals(android.view.View.INVISIBLE, flipper.visibility)
        assertEquals(android.view.View.VISIBLE, startledLayer.visibility)
        assertEquals(android.view.View.INVISIBLE, startledLeft.visibility)
        assertEquals(android.view.View.INVISIBLE, startledCenter.visibility)
        assertEquals(android.view.View.VISIBLE, startledRight.visibility)

        // 1.5 秒後就地恢復散步
        val recoverPartial = DreamWidgetSpriteRenderer.buildRecoverPartialRemoteViews(
            context = context,
            calmBubbleText = "沿著跑道繼續前進"
        )
        recoverPartial.reapply(context, inflated)

        assertEquals("沿著跑道繼續前進", bubbleView.text.toString())
        assertEquals(android.view.View.INVISIBLE, startledLayer.visibility)
        assertEquals(android.view.View.VISIBLE, flipper.visibility)
    }

    @Test
    fun spriteHighResolutionAndSizeResolver_supportCrisp4x4AndAdaptiveOptions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val expandedPx = DreamWidgetSpriteRenderer.spriteResolutionPx(DreamWidgetSizeBucket.EXPANDED_4X4)
        assertTrue("4×4 大尺寸小精靈解析度應至少 160px 確保清晰不模糊", expandedPx >= 160)

        val strollBmp = DreamWidgetSpriteRenderer.renderSingleSpriteBitmap(
            context = context,
            action = WidgetSpriteAction.STROLL,
            facingRight = true,
            sizePx = expandedPx
        )
        val startledBmp = DreamWidgetSpriteRenderer.renderSingleSpriteBitmap(
            context = context,
            action = WidgetSpriteAction.STARTLED,
            facingRight = true,
            sizePx = expandedPx
        )
        assertEquals("散步與驚嚇小精靈應具備完全相同的正方形尺寸", strollBmp.width, startledBmp.width)
        assertEquals("散步與驚嚇小精靈應具備完全相同的高度", strollBmp.height, startledBmp.height)
        assertEquals(expandedPx, startledBmp.width)
        strollBmp.recycle()
        startledBmp.recycle()

        // 驗證 SizeMode.Single 透過 AppWidgetOptions 解析 4×4 與 2×2 尺寸
        val options4x4 = android.os.Bundle().apply {
            putParcelableArrayList(
                android.appwidget.AppWidgetManager.OPTION_APPWIDGET_SIZES,
                arrayListOf(android.util.SizeF(320f, 320f))
            )
        }
        val resolved4x4 = io.github.bojiunwang.dreambar.widget.DreamWidgetSizeResolver.resolveSizeDp(context, options4x4)
        assertNotNull(resolved4x4)
        assertEquals(320f, resolved4x4!!.width.value, 0.1f)
        assertEquals(320f, resolved4x4.height.value, 0.1f)

        val options2x2 = android.os.Bundle().apply {
            putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 140)
            putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 140)
        }
        val resolved2x2 = io.github.bojiunwang.dreambar.widget.DreamWidgetSizeResolver.resolveSizeDp(context, options2x2)
        assertNotNull(resolved2x2)
        assertEquals(140f, resolved2x2!!.width.value, 0.1f)
        assertEquals(140f, resolved2x2.height.value, 0.1f)
    }

    @Test
    fun spriteRecoveryScheduler_cancelsPriorJobsOnRapidTapsAndRunsOnlyLatest() {
        val widgetKey = "test_widget_rapid_taps"
        val executedCount = AtomicInteger(0)
        val latestLatch = CountDownLatch(1)

        // 模擬連續快速點擊 4 次：前 3 次恢復排程必須立即取消，只保留最後 1 次恢復執行
        SpriteStartleRecoveryScheduler.schedule(widgetKey, delayMs = 200L) {
            executedCount.incrementAndGet()
        }
        SpriteStartleRecoveryScheduler.schedule(widgetKey, delayMs = 200L) {
            executedCount.incrementAndGet()
        }
        SpriteStartleRecoveryScheduler.schedule(widgetKey, delayMs = 200L) {
            executedCount.incrementAndGet()
        }
        SpriteStartleRecoveryScheduler.schedule(widgetKey, delayMs = 60L) {
            executedCount.incrementAndGet()
            latestLatch.countDown()
        }

        assertTrue("最後一次點擊的恢復排程應如期完成", latestLatch.await(2, TimeUnit.SECONDS))
        Thread.sleep(250L)
        assertEquals("連續點擊不得堆積排隊重播，僅應執行最後一次平復任務", 1, executedCount.get())
    }

    @Test
    fun widgetStringsAndNoRippleDrawable_alignWithDreamBarStyle() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val zhContext = io.github.bojiunwang.dreambar.core.LocaleHelper.wrapContext(
            baseContext,
            io.github.bojiunwang.dreambar.domain.model.AppLanguage.ZH_TW
        )
        val enContext = io.github.bojiunwang.dreambar.core.LocaleHelper.wrapContext(
            baseContext,
            io.github.bojiunwang.dreambar.domain.model.AppLanguage.EN
        )
        val zhProgress = zhContext.getString(R.string.widget_progress_label_fmt, 64)
        val enProgress = enContext.getString(R.string.widget_progress_label_fmt, 64)

        assertTrue("中文小工具進度文案應使用「總圓夢進度」", zhProgress.contains("總圓夢進度"))
        assertFalse("中文小工具進度文案不應殘留「總清償進度」", zhProgress.contains("總清償進度"))
        assertTrue("英文小工具進度文案應使用 Overall Progress", enProgress.contains("Overall Progress"))
        assertFalse("英文小工具進度文案不應殘留 Payoff", enProgress.contains("Payoff"))
        assertNotNull(
            "應提供透明無波紋 Drawable 消除小工具點擊矩形色塊",
            androidx.core.content.ContextCompat.getDrawable(baseContext, R.drawable.bg_widget_no_ripple)
        )
    }

    @Test
    fun zeroFlickerProgressBar_inflatesAndReappliesDrawableLevelWithoutProgressBar() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val parent = android.widget.FrameLayout(context)

        // 驗證百分比轉 Drawable level（0..10000）與邊界夾限
        assertEquals(0, io.github.bojiunwang.dreambar.widget.DreamWidgetProgressBarFactory.toDrawableLevel(-0.2f))
        assertEquals(6_100, io.github.bojiunwang.dreambar.widget.DreamWidgetProgressBarFactory.toDrawableLevel(0.61f))
        assertEquals(10_000, io.github.bojiunwang.dreambar.widget.DreamWidgetProgressBarFactory.toDrawableLevel(1.5f))

        // primaryContainer 卡片進度條（4×2／4×4）：以 ImageView + ClipDrawable 取代原生 ProgressBar 消除點擊小精靈閃爍
        val primaryRv = io.github.bojiunwang.dreambar.widget.DreamWidgetProgressBarFactory.buildRemoteViews(
            context = context,
            progress = 0.61f,
            onPrimaryContainer = true
        )
        val primaryView = primaryRv.apply(context, parent)
        val primaryImage = primaryView.findViewById<android.widget.ImageView>(R.id.widget_progress_image_primary)
        assertNotNull("應以 ImageView 承載零閃爍進度條", primaryImage)
        assertFalse("不應再使用會因 reapply 閃爍的原生 ProgressBar", primaryView is android.widget.ProgressBar)
        assertEquals(6_100, primaryImage.drawable.level)

        // 模擬點擊小精靈後系統桌面 reapply：相同進度重套應維持精確 level 且不重建 View
        primaryRv.reapply(context, primaryView)
        assertEquals(6_100, primaryImage.drawable.level)

        // 2×2 精巧版進度條
        val surfaceRv = io.github.bojiunwang.dreambar.widget.DreamWidgetProgressBarFactory.buildRemoteViews(
            context = context,
            progress = 0.35f,
            onPrimaryContainer = false
        )
        val surfaceView = surfaceRv.apply(context, parent)
        val surfaceImage = surfaceView.findViewById<android.widget.ImageView>(R.id.widget_progress_image_surface)
        assertNotNull(surfaceImage)
        assertEquals(3_500, surfaceImage.drawable.level)
    }

    @Test
    fun expandedMilestoneLayoutSpec_preventsBottomTextClippingOnCompactHeights() {
        // 模擬 220dp 高度（4×2／4×3 展開版、無銀行明細、無小精靈）：
        // 必須讓 KPI 維持自然高度、將剩餘高度交給 3 行進度卡，且不套用過大 Hero 間距，避免底行文字被裁切
        val compactExpanded = io.github.bojiunwang.dreambar.widget.DreamWidgetMilestoneLayoutSpec.resolve(
            widgetHeightDp = 220f,
            showAnyKpi = true,
            showMilestone = true,
            showBankSummary = false,
            shownBanksCount = 0,
            fillWithoutSprite = true
        )
        assertFalse("緊湊展開高度下 KPI 不應搶佔 50% 權重擠壓進度卡", compactExpanded.expandKpiToFill)
        assertTrue("進度卡應吸收剩餘高度確保三行內容完整顯示", compactExpanded.expandMilestoneToFill)
        assertFalse("有 KPI 同場時不應套用放大 Hero 樣式", compactExpanded.useHeroMilestoneStyle)
        assertTrue(compactExpanded.milestoneInnerGapDp <= 6)

        // 高尺寸 4×4（>= 270dp）有充裕空間，可平衡展開 KPI 與進度卡，仍保留緊湊安全字級避免截斷
        val tallExpanded = io.github.bojiunwang.dreambar.widget.DreamWidgetMilestoneLayoutSpec.resolve(
            widgetHeightDp = 320f,
            showAnyKpi = true,
            showMilestone = true,
            showBankSummary = false,
            shownBanksCount = 0,
            fillWithoutSprite = true
        )
        assertTrue(tallExpanded.expandKpiToFill)
        assertTrue(tallExpanded.expandMilestoneToFill)
        assertFalse(tallExpanded.useHeroMilestoneStyle)

        // 只有進度卡單獨顯示時，才啟用放大 Hero 樣式填滿視覺空間
        val soloMilestone = io.github.bojiunwang.dreambar.widget.DreamWidgetMilestoneLayoutSpec.resolve(
            widgetHeightDp = 240f,
            showAnyKpi = false,
            showMilestone = true,
            showBankSummary = false,
            shownBanksCount = 0,
            fillWithoutSprite = true
        )
        assertTrue(soloMilestone.expandMilestoneToFill)
        assertTrue(soloMilestone.useHeroMilestoneStyle)
    }

    @Test
    fun widgetThemeResolver_mapsFollowAppThemeAcrossModesAndInflatesThemedRemoteViews() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val parent = android.widget.FrameLayout(context)

        // 1. 關閉跟隨 App 主題：保留系統 Material You 預設（colorProviders = null）
        val systemDefault = io.github.bojiunwang.dreambar.widget.DreamWidgetThemeResolver.resolve(
            context = context,
            followAppTheme = false,
            themeMode = io.github.bojiunwang.dreambar.domain.model.ThemeMode.DARK,
            dynamicColorEnabled = false
        )
        assertFalse(systemDefault.useCustomColors)
        assertEquals(null, systemDefault.colorProviders)

        // 2. 開啟跟隨 App 主題 + 純粹霜白鎖定深色：day/night 皆應鎖定為 DarkColors
        val lockedDark = io.github.bojiunwang.dreambar.widget.DreamWidgetThemeResolver.resolve(
            context = context,
            followAppTheme = true,
            themeMode = io.github.bojiunwang.dreambar.domain.model.ThemeMode.DARK,
            dynamicColorEnabled = false
        )
        assertTrue(lockedDark.useCustomColors)
        assertNotNull(lockedDark.colorProviders)
        assertEquals(lockedDark.progressFillLight, lockedDark.progressFillDark)
        assertEquals(lockedDark.spriteTextLight, lockedDark.spriteTextDark)

        // 3. 開啟跟隨 App 主題 + 純粹霜白鎖定淺色：day/night 皆應鎖定為 LightColors 且與深色不同
        val lockedLight = io.github.bojiunwang.dreambar.widget.DreamWidgetThemeResolver.resolve(
            context = context,
            followAppTheme = true,
            themeMode = io.github.bojiunwang.dreambar.domain.model.ThemeMode.LIGHT,
            dynamicColorEnabled = false
        )
        assertTrue(lockedLight.useCustomColors)
        assertEquals(lockedLight.progressFillLight, lockedLight.progressFillDark)
        assertNotEquals(lockedLight.progressFillLight, lockedDark.progressFillDark)

        // 4. 開啟跟隨 App 主題 + 純粹霜白跟隨系統深淺：day 與 night 應保留不同色彩以利桌面原生切換
        val systemFrost = io.github.bojiunwang.dreambar.widget.DreamWidgetThemeResolver.resolve(
            context = context,
            followAppTheme = true,
            themeMode = io.github.bojiunwang.dreambar.domain.model.ThemeMode.SYSTEM,
            dynamicColorEnabled = false
        )
        assertTrue(systemFrost.useCustomColors)
        assertNotEquals(systemFrost.progressFillLight, systemFrost.progressFillDark)
        assertNotEquals(systemFrost.progressTrackLightOnPrimary, systemFrost.progressTrackDarkOnPrimary)

        // 5. 驗證「跟隨 App 主題」模式下的零閃爍進度條 RemoteViews 可正常 inflate 與 reapply（非原生 ProgressBar）
        val themedProgressRv = io.github.bojiunwang.dreambar.widget.DreamWidgetProgressBarFactory.buildRemoteViews(
            context = context,
            progress = 0.72f,
            onPrimaryContainer = true,
            themeSpec = lockedDark
        )
        val themedProgressView = themedProgressRv.apply(context, parent)
        val trackImage = themedProgressView.findViewById<android.widget.ImageView>(R.id.widget_progress_track_themed)
        val fillImage = themedProgressView.findViewById<android.widget.ImageView>(R.id.widget_progress_fill_themed)
        assertNotNull("主題進度條底軌應以 ImageView 呈現", trackImage)
        assertNotNull("主題進度條填滿層應以 ImageView + ClipDrawable 呈現", fillImage)
        assertEquals(7_200, fillImage.drawable.level)
        themedProgressRv.reapply(context, themedProgressView)
        assertEquals(7_200, fillImage.drawable.level)

        // 6. 驗證「跟隨 App 主題」模式下的小精靈互動舞台 RemoteViews 可正常套用主題文字與跑道色
        val themedSpriteRv = DreamWidgetSpriteRenderer.buildWalkingRemoteViews(
            context = context,
            state = DreamWidgetSpriteState.DEFAULT,
            sizeBucket = DreamWidgetSizeBucket.WIDE_4X2,
            bubbleText = "跟隨深色主題巡邏中",
            themeSpec = lockedDark
        )
        val themedSpriteView = themedSpriteRv.apply(context, parent)
        val bubbleTextView = themedSpriteView.findViewById<android.widget.TextView>(R.id.widget_sprite_bubble_text)
        assertNotNull(bubbleTextView)
        assertEquals("跟隨深色主題巡邏中", bubbleTextView.text.toString())
        assertEquals(lockedDark.spriteTextLight, bubbleTextView.currentTextColor)
    }

    /**
     * 驗證「跟隨 App 主題 + 動態配色」各模式色盤解析正確，且 PreferencesRepository Flow
     * 能於 Active Glance Session 期間即時推播動態配色與預設模板變更。
     */
    @Test
    fun widgetThemeResolver_dynamicColorAndReactivePreferencesFlowsUpdateImmediately() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val expectedDynamicLight = dynamicLightColorScheme(context)
        val expectedDynamicDark = dynamicDarkColorScheme(context)

        val systemDynamic = io.github.bojiunwang.dreambar.widget.DreamWidgetThemeResolver.resolve(
            context = context,
            followAppTheme = true,
            themeMode = io.github.bojiunwang.dreambar.domain.model.ThemeMode.SYSTEM,
            dynamicColorEnabled = true
        )
        assertTrue(systemDynamic.useCustomColors)
        assertNotNull(systemDynamic.colorProviders)
        assertEquals(expectedDynamicLight.primary.toArgb(), systemDynamic.progressFillLight)
        assertEquals(expectedDynamicDark.primary.toArgb(), systemDynamic.progressFillDark)

        val lightDynamic = io.github.bojiunwang.dreambar.widget.DreamWidgetThemeResolver.resolve(
            context = context,
            followAppTheme = true,
            themeMode = io.github.bojiunwang.dreambar.domain.model.ThemeMode.LIGHT,
            dynamicColorEnabled = true
        )
        assertEquals(expectedDynamicLight.primary.toArgb(), lightDynamic.progressFillLight)
        assertEquals(expectedDynamicLight.primary.toArgb(), lightDynamic.progressFillDark)

        val darkDynamic = io.github.bojiunwang.dreambar.widget.DreamWidgetThemeResolver.resolve(
            context = context,
            followAppTheme = true,
            themeMode = io.github.bojiunwang.dreambar.domain.model.ThemeMode.DARK,
            dynamicColorEnabled = true
        )
        assertEquals(expectedDynamicDark.primary.toArgb(), darkDynamic.progressFillLight)
        assertEquals(expectedDynamicDark.primary.toArgb(), darkDynamic.progressFillDark)

        val repo = PreferencesRepository(context)
        val initialPrefs = repo.preferencesFlow.first()
        val originalDynamicColor = initialPrefs.dynamicColorEnabled
        val originalThemeMode = initialPrefs.themeMode
        val originalDefaultConfig = repo.loadDefaultWidgetConfig()
        try {
            repo.setDynamicColorEnabled(false)
            assertFalse(repo.preferencesFlow.first().dynamicColorEnabled)
            repo.setDynamicColorEnabled(true)
            assertTrue(repo.preferencesFlow.first().dynamicColorEnabled)

            repo.setThemeMode(io.github.bojiunwang.dreambar.domain.model.ThemeMode.LIGHT)
            assertEquals(
                io.github.bojiunwang.dreambar.domain.model.ThemeMode.LIGHT,
                repo.preferencesFlow.first().themeMode
            )
            repo.setThemeMode(io.github.bojiunwang.dreambar.domain.model.ThemeMode.DARK)
            assertEquals(
                io.github.bojiunwang.dreambar.domain.model.ThemeMode.DARK,
                repo.preferencesFlow.first().themeMode
            )

            val updatedTemplate = DreamWidgetDisplayConfig.DEFAULT.copy(followAppTheme = true)
            repo.saveDefaultWidgetConfig(updatedTemplate)
            assertTrue(repo.defaultWidgetConfigFlow.first().followAppTheme)
        } finally {
            // 還原測試寫入的 DataStore 狀態，避免污染同一個 Robolectric 測試進程內其他 UI 測試
            repo.setDynamicColorEnabled(originalDynamicColor)
            repo.setThemeMode(originalThemeMode)
            repo.saveDefaultWidgetConfig(originalDefaultConfig)
        }
    }

    /**
     * 回歸測試（重現桌面小工具實機截圖情境）：
     * 當展開型小工具已開啟「雙 KPI ＋ 含下月釋出預算的 3 行進度卡 ＋ 日常小帳」時，
     * 在 4×3 或緊湊 4×4（如 280dp～356dp）高度下若硬塞小精靈舞台，底部會被壓縮到只剩單行對話條、
     * 完全看不到精靈本尊與互動跑道。此測試驗證空間不足時必須自動隱藏小精靈，直到拉高至足夠顯示完整舞台（≥ 370dp）才出現。
     */
    @Test
    fun spriteSpaceCalculator_hidesSpriteWhenHeightCannotFitInteractiveStageAndPreservesMilestoneSpace() {
        val snapshot = DreamWidgetSnapshot(
            monthlyDueTotal = 23_766L,
            remainingDebtTotal = 67_127L,
            overallProgress = 0.62f,
            estimatedPayoffMonth = "2027-09",
            nextMonthFreedAmount = 2_195L,
            activeCount = 9,
            paidOffCount = 3,
            upcomingBanks = emptyList(),
            hasAnyRecord = true,
            isAllPaidOff = false,
            updatedTimeText = "14:30",
            dailyMonthTotal = 0L,
            dailyMonthlyBudget = null,
            dailyBudgetUsageRatio = 0f
        )
        val screenshotConfig = DreamWidgetDisplayConfig(
            showMonthlyDue = true,
            showRemainingDebt = true,
            showProgressBar = true,
            showEstimatedPayoff = true,
            showNextMonthFreed = true,
            showBankSummary = false,
            showDailyExpenses = true
        )

        // 280dp / 310dp / 336dp / 356dp 皆不足以同時顯示氣泡＋精靈角色＋互動跑道，應隱藏小精靈
        listOf(280f, 310f, 336f, 356f).forEach { heightDp ->
            assertFalse(
                "高度 ${heightDp}dp 在 KPI＋3行進度＋日常小帳下剩餘空間不足，不應顯示只剩台詞條的小精靈",
                DreamWidgetSpaceCalculator.shouldShowSpritePlayground(
                    sizeBucket = DreamWidgetSizeBucket.EXPANDED_4X4,
                    config = screenshotConfig,
                    snapshot = snapshot,
                    dreamSpriteEnabled = true,
                    widgetHeightDp = heightDp
                )
            )
        }

        // 拉高至 370dp 時剩餘高度 ≥ 84dp，可完整呈現精靈與跑道互動區，應顯示小精靈
        assertTrue(
            "高度 370dp 足以呈現完整精靈互動舞台時應顯示小精靈",
            DreamWidgetSpaceCalculator.shouldShowSpritePlayground(
                sizeBucket = DreamWidgetSizeBucket.EXPANDED_4X4,
                config = screenshotConfig,
                snapshot = snapshot,
                dreamSpriteEnabled = true,
                widgetHeightDp = 370f
            )
        )

        // 關閉日常小帳後，即使在 310dp 高度也騰出充足舞台空間，小精靈可自然現身
        val withoutDailyConfig = screenshotConfig.copy(showDailyExpenses = false)
        assertTrue(
            DreamWidgetSpaceCalculator.shouldShowSpritePlayground(
                sizeBucket = DreamWidgetSizeBucket.EXPANDED_4X4,
                config = withoutDailyConfig,
                snapshot = snapshot,
                dreamSpriteEnabled = true,
                widgetHeightDp = 310f
            )
        )

        // 寬版 4×2 若被壓縮到較矮高度（150dp），即使僅開單一 KPI 也不應硬塞裁切精靈
        val onlyKpiConfig = DreamWidgetDisplayConfig(
            showMonthlyDue = true,
            showRemainingDebt = false,
            showProgressBar = false,
            showEstimatedPayoff = false,
            showNextMonthFreed = false,
            showBankSummary = false,
            showDailyExpenses = false
        )
        assertFalse(
            DreamWidgetSpaceCalculator.shouldShowSpritePlayground(
                sizeBucket = DreamWidgetSizeBucket.WIDE_4X2,
                config = onlyKpiConfig,
                snapshot = snapshot,
                dreamSpriteEnabled = true,
                widgetHeightDp = 150f
            )
        )
        assertTrue(
            DreamWidgetSpaceCalculator.shouldShowSpritePlayground(
                sizeBucket = DreamWidgetSizeBucket.WIDE_4X2,
                config = onlyKpiConfig,
                snapshot = snapshot,
                dreamSpriteEnabled = true,
                widgetHeightDp = 196f
            )
        )

        // 同時顯示日常小帳且小精靈隱藏時（300dp 高度），KPI 不應搶佔 50% 高度，確保 3 行進度卡文字完整不截斷
        val layoutSpec = io.github.bojiunwang.dreambar.widget.DreamWidgetMilestoneLayoutSpec.resolve(
            widgetHeightDp = 300f,
            showAnyKpi = true,
            showMilestone = true,
            showBankSummary = false,
            shownBanksCount = 0,
            fillWithoutSprite = true,
            showDailyExpenses = true
        )
        assertFalse("300dp 含日常小帳時 KPI 應維持自然高度避免擠壓 3 行進度卡", layoutSpec.expandKpiToFill)
        assertTrue("進度卡應吸收剩餘高度以完整置中顯示 3 行文字", layoutSpec.expandMilestoneToFill)
    }

    /**
     * 回歸測試（4×2 與 2×2 圓夢進度條直向化修正）：
     * 確保 4×2 改為「標題列在上、滿寬進度條在下」後：
     * 1. 「日常小帳＋圓夢進度」（無 KPI）時進度卡自然吸收剩餘高度且隱藏擁擠小精靈；
     * 2. 「圓夢進度＋預計圓夢＋下月自由預算」（無 KPI）時於第 3 行完整保留下月自由預算；
     * 3. 同時開啟 KPI＋進度＋日常時切換為緊湊密度避免擠壓裁切；
     * 4. 2×2 單開進度條（196dp）仍保有足夠空間顯示小精靈互動舞台。
     */
    @Test
    fun wideLayoutSpec_preservesProgressLabelExpandsWithDailyAndAvoidsDroppingNextMonthFreed() {
        val snapshot = DreamWidgetSnapshot(
            monthlyDueTotal = 23_766L,
            remainingDebtTotal = 67_127L,
            overallProgress = 0.62f,
            estimatedPayoffMonth = "2027-09",
            nextMonthFreedAmount = 2_195L,
            activeCount = 9,
            paidOffCount = 3,
            upcomingBanks = emptyList(),
            hasAnyRecord = true,
            isAllPaidOff = false,
            updatedTimeText = "14:30",
            dailyMonthTotal = 4_280L,
            dailyMonthlyBudget = 15_000L,
            dailyBudgetUsageRatio = 4_280f / 15_000f
        )

        // 1. 4×2 日常小帳＋圓夢進度（無 KPI）
        val dailyAndProgressConfig = DreamWidgetDisplayConfig(
            showMonthlyDue = false,
            showRemainingDebt = false,
            showProgressBar = true,
            showEstimatedPayoff = false,
            showNextMonthFreed = false,
            showBankSummary = false,
            showDailyExpenses = true
        )
        assertFalse(
            "4×2 開啟日常小帳＋雙行圓夢進度卡（196dp）剩餘空間不足，應隱藏小精靈並由進度卡填滿",
            DreamWidgetSpaceCalculator.shouldShowSpritePlayground(
                sizeBucket = DreamWidgetSizeBucket.WIDE_4X2,
                config = dailyAndProgressConfig,
                snapshot = snapshot,
                dreamSpriteEnabled = true,
                widgetHeightDp = 196f
            )
        )
        val dailyProgressSpec = io.github.bojiunwang.dreambar.widget.DreamWidgetWideLayoutSpec.resolve(
            config = dailyAndProgressConfig,
            showAnyKpi = false,
            showMilestoneFooter = true,
            showWideBanks = false,
            showSpritePlayground = false
        )
        assertTrue("無 KPI 時進度卡應吸收剩餘高度消除底部空洞", dailyProgressSpec.expandMilestoneToFill)
        assertFalse("無 KPI 時不需縮減進度卡密度", dailyProgressSpec.compactDensity)
        assertEquals(
            io.github.bojiunwang.dreambar.widget.WideMilestoneSecondaryKind.NONE,
            dailyProgressSpec.inlineSecondaryKind
        )

        // 2. 4×2 圓夢進度＋預計圓夢＋下月自由預算（無 KPI）
        val fullMilestoneNoKpiConfig = DreamWidgetDisplayConfig(
            showMonthlyDue = false,
            showRemainingDebt = false,
            showProgressBar = true,
            showEstimatedPayoff = true,
            showNextMonthFreed = true,
            showBankSummary = false,
            showDailyExpenses = false
        )
        val fullMilestoneSpec = io.github.bojiunwang.dreambar.widget.DreamWidgetWideLayoutSpec.resolve(
            config = fullMilestoneNoKpiConfig,
            showAnyKpi = false,
            showMilestoneFooter = true,
            showWideBanks = false,
            showSpritePlayground = false
        )
        assertEquals(
            io.github.bojiunwang.dreambar.widget.WideMilestoneSecondaryKind.PAYOFF,
            fullMilestoneSpec.inlineSecondaryKind
        )
        assertTrue("無 KPI＋日常衝突時應於第 3 行完整保留下月自由預算", fullMilestoneSpec.showThirdLineNextMonthFreed)

        // 3. 4×2 同時開啟 KPI＋進度＋日常
        val denseWideConfig = DreamWidgetDisplayConfig(
            showMonthlyDue = true,
            showRemainingDebt = true,
            showProgressBar = true,
            showEstimatedPayoff = true,
            showNextMonthFreed = true,
            showBankSummary = false,
            showDailyExpenses = true
        )
        val denseWideSpec = io.github.bojiunwang.dreambar.widget.DreamWidgetWideLayoutSpec.resolve(
            config = denseWideConfig,
            showAnyKpi = true,
            showMilestoneFooter = true,
            showWideBanks = false,
            showSpritePlayground = false
        )
        assertTrue("同時開啟 KPI＋進度＋日常時應採緊湊密度", denseWideSpec.compactDensity)
        assertFalse("同時開啟 KPI＋進度＋日常時 KPI 不應搶佔剩餘高度", denseWideSpec.expandKpiToFill)
        assertFalse("同時開啟 KPI＋進度＋日常時省略第 3 行避免高度裁切", denseWideSpec.showThirdLineNextMonthFreed)

        // 4. 2×2 單開進度條（196dp）改為標題＋滿寬進度條後仍保留足夠小精靈空間
        val soloProgressConfig = DreamWidgetDisplayConfig(
            showMonthlyDue = false,
            showRemainingDebt = false,
            showProgressBar = true,
            showEstimatedPayoff = false,
            showNextMonthFreed = false,
            showBankSummary = false,
            showDailyExpenses = false
        )
        assertTrue(
            "2×2 單開雙行進度條（196dp）仍應保有足夠空間顯示小精靈舞台",
            DreamWidgetSpaceCalculator.shouldShowSpritePlayground(
                sizeBucket = DreamWidgetSizeBucket.COMPACT_2X2,
                config = soloProgressConfig,
                snapshot = snapshot,
                dreamSpriteEnabled = true,
                widgetHeightDp = 196f
            )
        )
    }

    /**
     * 回歸測試（實機 4×2 高度 229dp 截圖重現）：
     * 1. 驗證 `DreamWidgetSizeResolver.resolveSizeBucket` 將 229dp／249dp 的實機 4×2 正確分派至 `WIDE_4X2`，
     *    而非誤入 `EXPANDED_4X4` 壓扁 3 行圓夢進度卡。
     * 2. 驗證 `DreamWidgetWideLayoutSpec` 於 229f 標準密集 4×2 與 196f 超緊湊 4×2 皆不會對進度卡套用 `weight` 壓扁，
     *    並依高度正確切換 3 段垂直預算。
     * 3. 驗證 `DreamWidgetMilestoneLayoutSpec` 於緊湊展開高度（255f）啟用 compactDense、
     *    於防禦高度（229f）禁止壓扁進度卡，且於充裕 4×3（355f）維持標準平衡排版。
     */
    @Test
    fun sizeBucketAndDenseSpecs_prevent4x2MilestoneClippingOnRealDeviceHeights() {
        // 1. 尺寸分類門檻驗證（與 EXPANDED_SIZE = 250dp × 250dp 對齊）
        assertEquals(
            DreamWidgetSizeBucket.WIDE_4X2,
            io.github.bojiunwang.dreambar.widget.DreamWidgetSizeResolver.resolveSizeBucket(
                androidx.compose.ui.unit.DpSize(406.dp, 229.dp)
            )
        )
        assertEquals(
            DreamWidgetSizeBucket.WIDE_4X2,
            io.github.bojiunwang.dreambar.widget.DreamWidgetSizeResolver.resolveSizeBucket(
                androidx.compose.ui.unit.DpSize(406.dp, 249.dp)
            )
        )
        assertEquals(
            DreamWidgetSizeBucket.EXPANDED_4X4,
            io.github.bojiunwang.dreambar.widget.DreamWidgetSizeResolver.resolveSizeBucket(
                androidx.compose.ui.unit.DpSize(406.dp, 250.dp)
            )
        )
        assertEquals(
            DreamWidgetSizeBucket.EXPANDED_4X4,
            io.github.bojiunwang.dreambar.widget.DreamWidgetSizeResolver.resolveSizeBucket(
                androidx.compose.ui.unit.DpSize(406.dp, 355.dp)
            )
        )
        assertEquals(
            DreamWidgetSizeBucket.COMPACT_2X2,
            io.github.bojiunwang.dreambar.widget.DreamWidgetSizeResolver.resolveSizeBucket(
                androidx.compose.ui.unit.DpSize(180.dp, 196.dp)
            )
        )

        // 2. 4×2 密集組合（KPI + 進度 + 預計圓夢 + 下月自由預算 + 日常小帳）
        val denseWideConfig = DreamWidgetDisplayConfig(
            showMonthlyDue = true,
            showRemainingDebt = true,
            showProgressBar = true,
            showEstimatedPayoff = true,
            showNextMonthFreed = true,
            showBankSummary = false,
            showDailyExpenses = true
        )
        val standard229 = io.github.bojiunwang.dreambar.widget.DreamWidgetWideLayoutSpec.resolve(
            config = denseWideConfig,
            showAnyKpi = true,
            showMilestoneFooter = true,
            showWideBanks = false,
            showSpritePlayground = false,
            widgetHeightDp = 229f
        )
        assertTrue(standard229.compactDensity)
        assertFalse(standard229.ultraCompactDensity)
        assertFalse(standard229.hideHeaderSubtitle)
        assertFalse("229dp 4×2 密集排版不應對進度卡套用 weight", standard229.expandMilestoneToFill)
        assertFalse("229dp 4×2 密集排版不應對 KPI 套用 weight", standard229.expandKpiToFill)
        assertEquals(
            io.github.bojiunwang.dreambar.widget.WideMilestoneSecondaryKind.PAYOFF,
            standard229.inlineSecondaryKind
        )
        assertFalse(standard229.showThirdLineNextMonthFreed)
        assertTrue(standard229.centerBodyVertically)
        assertEquals(10, standard229.outerVerticalPaddingDp)
        assertEquals(6, standard229.kpiVerticalPaddingDp)
        assertEquals(6, standard229.progressBarHeightDp)

        val ultraCompact196 = io.github.bojiunwang.dreambar.widget.DreamWidgetWideLayoutSpec.resolve(
            config = denseWideConfig,
            showAnyKpi = true,
            showMilestoneFooter = true,
            showWideBanks = false,
            showSpritePlayground = false,
            widgetHeightDp = 196f
        )
        assertTrue(ultraCompact196.compactDensity)
        assertTrue(ultraCompact196.ultraCompactDensity)
        assertTrue(ultraCompact196.hideHeaderSubtitle)
        assertEquals(8, ultraCompact196.outerVerticalPaddingDp)
        assertEquals(4, ultraCompact196.sectionGapDp)
        assertEquals(5, ultraCompact196.milestoneVerticalPaddingDp)
        assertFalse(ultraCompact196.expandMilestoneToFill)

        // 3. Expanded 密集組合高度防呆（255f 緊湊 4×3 / 229f 防禦邊界 / 355f 充裕 4×3）
        val compact4x3 = io.github.bojiunwang.dreambar.widget.DreamWidgetMilestoneLayoutSpec.resolve(
            widgetHeightDp = 255f,
            showAnyKpi = true,
            showMilestone = true,
            showBankSummary = false,
            shownBanksCount = 0,
            fillWithoutSprite = true,
            showDailyExpenses = true
        )
        assertTrue(compact4x3.compactDense)
        assertFalse(compact4x3.expandKpiToFill)
        assertTrue(compact4x3.expandMilestoneToFill)
        assertEquals(6, compact4x3.sectionGapDp)
        assertEquals(6, compact4x3.milestoneVerticalPaddingDp)
        assertEquals(6, compact4x3.kpiVerticalPaddingDp)

        val defensive229 = io.github.bojiunwang.dreambar.widget.DreamWidgetMilestoneLayoutSpec.resolve(
            widgetHeightDp = 229f,
            showAnyKpi = true,
            showMilestone = true,
            showBankSummary = false,
            shownBanksCount = 0,
            fillWithoutSprite = true,
            showDailyExpenses = true
        )
        assertTrue(defensive229.compactDense)
        assertFalse("若於 <245dp 含 KPI＋日常被呼叫，禁止對進度卡套用 weight 以防裁切", defensive229.expandMilestoneToFill)

        val roomy355 = io.github.bojiunwang.dreambar.widget.DreamWidgetMilestoneLayoutSpec.resolve(
            widgetHeightDp = 355f,
            showAnyKpi = true,
            showMilestone = true,
            showBankSummary = false,
            shownBanksCount = 0,
            fillWithoutSprite = true,
            showDailyExpenses = true
        )
        assertFalse(roomy355.compactDense)
        assertTrue(roomy355.expandKpiToFill)
        assertTrue(roomy355.expandMilestoneToFill)
        assertEquals(10, roomy355.sectionGapDp)
    }
}
