package io.github.bojiunwang.dreambar

import android.content.Context
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.test.core.app.ApplicationProvider
import io.github.bojiunwang.dreambar.core.LocaleHelper
import io.github.bojiunwang.dreambar.data.local.LedgerDatabase
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.domain.model.AccountTransfer
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.DailyBudgetStatus
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyQuickTemplate
import io.github.bojiunwang.dreambar.domain.model.IncomeKind
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import java.text.NumberFormat
import java.util.Locale
import io.github.bojiunwang.dreambar.widget.BookkeepingFeedbackDismissScheduler
import io.github.bojiunwang.dreambar.widget.BookkeepingWidgetDataProvider
import io.github.bojiunwang.dreambar.widget.BookkeepingWidgetDisplayConfig
import io.github.bojiunwang.dreambar.widget.BookkeepingWidgetFeedbackBanner
import io.github.bojiunwang.dreambar.widget.BookkeepingWidgetStateKeys
import io.github.bojiunwang.dreambar.widget.DreamWidgetIntentContract
import io.github.bojiunwang.dreambar.widget.DreamWidgetLaunchAction
import io.github.bojiunwang.dreambar.widget.LogQuickTemplateWidgetAction
import io.github.bojiunwang.dreambar.widget.RefreshBookkeepingWidgetAction
import io.github.bojiunwang.dreambar.widget.UndoQuickTemplateWidgetAction
import io.github.bojiunwang.dreambar.widget.formatSignedCurrency
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
 * 檔案層級：Test / 第二種獨立「日常記帳快手」桌面小工具單元與整合回歸測試
 * 套用模式：AAA（Arrange-Act-Assert）回歸測試
 * 原生 API：Jetpack Room、Jetpack DataStore Preferences、RemoteViews LayoutInflater、Intent Deep Link
 *
 * 為什麼這樣設計（Why）：
 * 1. 驗證「日常記帳快手」小工具自訂顯示設定（至少保留 1 項防呆、JSON 往返、單卡覆寫與預設模板繼承）。
 * 2. 驗證純 Kotlin 快照計算（今日花費、月預算進度與每日可用、收支結餘、淨資產與已繳清／未繳卡費排除、
 *    超支分類警示、常用快捷模板與近期消費明細排序）。
 * 3. 驗證 5 項 Deep Link / ActionCallback 反射契約、一鍵快捷入帳與復原實際寫入／刪除 Room 流程，
 *    以及靜態預覽 XML 與中英文語系格式化字串正確性。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DailyBookkeepingWidgetTest {

    @Test
    fun displayConfig_allContentDisabled_recoversTodayAndBudgetSafeguard() {
        val emptyConfig = BookkeepingWidgetDisplayConfig(
            showTodayAndBudget = false,
            showCashflowSummary = false,
            showNetAssetsAndCards = false,
            showCategoryAlerts = false,
            showRecentExpenses = false,
            showQuickTemplates = false,
            showQuickActions = false,
            followAppTheme = true
        )

        val safe = emptyConfig.ensureAtLeastOneSectionEnabled()

        assertTrue("全部內容區塊關閉時須自動保留今日花費與預算避免空白卡", safe.showTodayAndBudget)
        assertEquals(1, safe.enabledContentSectionCount)
        assertFalse(safe.showQuickActions)
        assertTrue(safe.followAppTheme)
    }

    @Test
    fun displayConfig_jsonAndPerWidgetPreferencesRoundTrip() {
        val custom = BookkeepingWidgetDisplayConfig(
            showTodayAndBudget = true,
            showCashflowSummary = false,
            showNetAssetsAndCards = true,
            showCategoryAlerts = true,
            showRecentExpenses = false,
            showQuickTemplates = true,
            showQuickActions = false,
            followAppTheme = true
        )

        val decodedJson = BookkeepingWidgetDisplayConfig.fromJsonString(custom.toJsonString())
        assertEquals(custom, decodedJson)
        assertEquals(
            BookkeepingWidgetDisplayConfig.DEFAULT,
            BookkeepingWidgetDisplayConfig.fromJsonString("{invalid_json")
        )

        val prefs = mutablePreferencesOf()
        val inherited = BookkeepingWidgetStateKeys.readDisplayConfig(prefs, fallbackDefault = custom)
        assertEquals("未初始化的小工具應繼承工具箱預設模板", custom, inherited)

        val override = custom.copy(
            showCashflowSummary = true,
            showRecentExpenses = true,
            followAppTheme = false
        )
        BookkeepingWidgetStateKeys.writeDisplayConfig(prefs, override)
        val restored = BookkeepingWidgetStateKeys.readDisplayConfig(
            prefs = prefs,
            fallbackDefault = BookkeepingWidgetDisplayConfig.DEFAULT
        )
        assertEquals("單卡自訂完成後應獨立於預設模板保存", override, restored)
    }

    @Test
    fun feedbackBanner_roundTripAndTtlExpiryWorkAsExpected() {
        val prefs = mutablePreferencesOf()
        val now = 1_700_000_000_000L
        val banner = BookkeepingWidgetFeedbackBanner(
            expenseId = "dexp_test_1",
            title = "美式咖啡",
            amount = 85L,
            loggedAtMillis = now
        )

        BookkeepingWidgetStateKeys.writeFeedbackBanner(prefs, banner)
        assertEquals(banner, BookkeepingWidgetStateKeys.readFeedbackBanner(prefs, nowMillis = now + 3_000L))
        assertNull(
            "超過 TTL 後應自動失效不再顯示過期復原橫幅",
            BookkeepingWidgetStateKeys.readFeedbackBanner(
                prefs,
                nowMillis = now + BookkeepingWidgetFeedbackBanner.FEEDBACK_TTL_MS + 1_000L
            )
        )

        BookkeepingWidgetStateKeys.clearFeedbackBanner(prefs)
        assertNull(BookkeepingWidgetStateKeys.readFeedbackBanner(prefs, nowMillis = now + 100L))
    }

    @Test
    fun dataProvider_buildsCompleteSnapshotExcludingSettledCreditCardBills() {
        val referenceDate = LocalDate.of(2026, 6, 15)
        val accounts = listOf(
            BookkeepingAccount(
                id = "acc_cash",
                name = "現金錢包",
                type = BookkeepingAccountType.CASH,
                initialBalance = 10_000L
            ),
            BookkeepingAccount(
                id = "acc_bank",
                name = "台新活存",
                type = BookkeepingAccountType.BANK,
                initialBalance = 100_000L,
                linkedBankName = "台新銀行"
            ),
            BookkeepingAccount(
                id = "acc_card_esun",
                name = "玉山銀行",
                type = BookkeepingAccountType.CREDIT_CARD,
                initialBalance = 0L,
                linkedBankName = "玉山銀行"
            ),
            BookkeepingAccount(
                id = "acc_card_ctbc",
                name = "中國信託",
                type = BookkeepingAccountType.CREDIT_CARD,
                initialBalance = 0L,
                linkedBankName = "中國信託"
            )
        )
        val expenses = listOf(
            // 今日 2 筆消費（合計 420）
            DailyExpense(
                id = "e1",
                title = "午餐便當",
                amount = 180L,
                category = "餐飲美食",
                paymentMethod = DailyPaymentMethod.CASH,
                expenseDate = "2026-06-15",
                accountId = "acc_cash",
                updatedAt = 300L
            ),
            DailyExpense(
                id = "e2",
                title = "拿鐵咖啡",
                amount = 240L,
                category = "餐飲美食",
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山銀行",
                expenseDate = "2026-06-15",
                accountId = "acc_card_esun",
                updatedAt = 400L
            ),
            // 本月未繳卡費（玉山 5,000、中信 8,200）
            DailyExpense(
                id = "e3",
                title = "聚餐烤肉",
                amount = 5_000L,
                category = "餐飲美食",
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山銀行",
                expenseDate = "2026-06-10",
                accountId = "acc_card_esun",
                updatedAt = 200L
            ),
            DailyExpense(
                id = "e4",
                title = "高鐵通勤",
                amount = 8_200L,
                category = "交通通勤",
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "中國信託",
                expenseDate = "2026-06-08",
                accountId = "acc_card_ctbc",
                updatedAt = 150L
            ),
            // 已繳清歷史帳單（不可計入待繳卡費餘額）
            DailyExpense(
                id = "e5",
                title = "上期已繳帳單",
                amount = 9_999L,
                category = "居家生活",
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山銀行",
                expenseDate = "2026-05-20",
                accountId = "acc_card_esun",
                cardBillSettled = true,
                updatedAt = 100L
            )
        )
        val incomes = listOf(
            IncomeRecord(
                id = "inc_1",
                title = "六月薪資",
                category = "SALARY",
                kind = IncomeKind.FIXED_MONTHLY,
                amount = 60_000L,
                receivedDate = "2026-06-05",
                accountId = "acc_bank"
            )
        )
        val transfers = listOf(
            AccountTransfer(
                id = "tr_1",
                fromAccountId = "acc_bank",
                toAccountId = "acc_card_esun",
                amount = 1_000L,
                transferDate = "2026-06-12"
            )
        )

        val snapshot = BookkeepingWidgetDataProvider.buildSnapshot(
            allExpenses = expenses,
            allIncomes = incomes,
            allTransfers = transfers,
            accounts = accounts,
            monthlyBudget = 20_000L,
            categoryBudgets = mapOf(
                "餐飲美食" to 5_000L, // 5420 / 5000 = 108% -> EXCEEDED
                "交通通勤" to 10_000L // 8200 / 10000 = 82% -> WARNING
            ),
            isEnglish = false,
            referenceDate = referenceDate,
            updatedTimeText = "12:30"
        )

        assertTrue(snapshot.hasAnyRecord)
        assertEquals(420L, snapshot.todayTotal)
        assertEquals(2, snapshot.todayCount)
        assertEquals(13_620L, snapshot.monthTotal)
        assertEquals(60_000L, snapshot.monthIncomeTotal)
        assertEquals(46_380L, snapshot.monthNetBalance)
        assertEquals(20_000L, snapshot.monthlyBudget)
        assertNotNull("設定月預算且尚未超支時應算出剩餘每日可用預算", snapshot.suggestedDailyAllowance)
        assertTrue(snapshot.suggestedDailyAllowance!! > 0L)

        // 待繳卡費：中信 8,200 排第一；玉山 240 + 5,000 - 1,000 繳卡費 = 4,240（完全排除已繳清 9,999）
        assertEquals(2, snapshot.unpaidCreditCards.size)
        assertEquals("中國信託", snapshot.unpaidCreditCards[0].displayName)
        assertEquals(8_200L, snapshot.unpaidCreditCards[0].unpaidBalance)
        assertEquals("玉山銀行", snapshot.unpaidCreditCards[1].displayName)
        assertEquals(4_240L, snapshot.unpaidCreditCards[1].unpaidBalance)
        assertEquals(12_440L, snapshot.totalCreditCardDebt)

        // 分類預算警示：餐飲超支優先、交通 82% 警示次之
        assertEquals(2, snapshot.categoryAlerts.size)
        assertEquals(DailyBudgetStatus.EXCEEDED, snapshot.categoryAlerts[0].status)
        assertEquals(DailyBudgetStatus.WARNING, snapshot.categoryAlerts[1].status)

        // 近期明細按日期 + updatedAt 倒序：拿鐵咖啡(06/15, 400) -> 午餐便當(06/15, 300)
        assertEquals("拿鐵咖啡", snapshot.recentExpenses[0].title)
        assertEquals("午餐便當", snapshot.recentExpenses[1].title)

        // 空資料狀態應判定 hasAnyRecord == false
        val emptySnapshot = BookkeepingWidgetDataProvider.buildSnapshot(
            allExpenses = emptyList(),
            referenceDate = referenceDate
        )
        assertFalse(emptySnapshot.hasAnyRecord)
        assertEquals(0L, emptySnapshot.todayTotal)
    }

    @Test
    fun intentContractAndActionCallbacks_satisfyAllDeepLinksAndReflectionContracts() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val cases = listOf(
            DreamWidgetIntentContract.createDashboardIntent(context) to DreamWidgetLaunchAction.OPEN_DASHBOARD,
            DreamWidgetIntentContract.createQuickAddIntent(context) to DreamWidgetLaunchAction.QUICK_ADD_INSTALLMENT,
            DreamWidgetIntentContract.createDailyExpensesIntent(context) to DreamWidgetLaunchAction.OPEN_DAILY_EXPENSES,
            DreamWidgetIntentContract.createQuickAddDailyExpenseIntent(context) to DreamWidgetLaunchAction.QUICK_ADD_DAILY_EXPENSE,
            DreamWidgetIntentContract.createScanInvoiceIntent(context) to DreamWidgetLaunchAction.SCAN_TAIWAN_INVOICE,
            DreamWidgetIntentContract.createQuickTransferIntent(context) to DreamWidgetLaunchAction.QUICK_ADD_TRANSFER,
            DreamWidgetIntentContract.createImportStatementIntent(context) to DreamWidgetLaunchAction.IMPORT_PDF_STATEMENT
        )
        cases.forEach { (intent, expectedAction) ->
            assertEquals(expectedAction, DreamWidgetIntentContract.parseAction(intent))
        }

        // Glance RunCallbackAction 透過公開無參建構子反射實例化，必須全部通過
        assertNotNull(RefreshBookkeepingWidgetAction::class.java.getDeclaredConstructor().newInstance())
        assertNotNull(LogQuickTemplateWidgetAction::class.java.getDeclaredConstructor().newInstance())
        assertNotNull(UndoQuickTemplateWidgetAction::class.java.getDeclaredConstructor().newInstance())
    }

    @Test
    fun feedbackDismissScheduler_cancelsPriorJobsAndRunsOnlyLatest() {
        val key = "bk_widget_rapid_quick_log"
        val executedCount = AtomicInteger(0)
        val latch = CountDownLatch(1)

        BookkeepingFeedbackDismissScheduler.schedule(key, delayMs = 200L) {
            executedCount.incrementAndGet()
        }
        BookkeepingFeedbackDismissScheduler.schedule(key, delayMs = 200L) {
            executedCount.incrementAndGet()
        }
        BookkeepingFeedbackDismissScheduler.schedule(key, delayMs = 60L) {
            executedCount.incrementAndGet()
            latch.countDown()
        }

        assertTrue("最後一次入帳的自動收合任務應如期完成", latch.await(2, TimeUnit.SECONDS))
        Thread.sleep(250L)
        assertEquals("連續點擊快捷模板不應殘留舊收合任務", 1, executedCount.get())
    }

    @Test
    fun quickTemplateBackgroundLogAndUndo_persistAndRemoveInRoomAndDataStore() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dao = LedgerDatabase.getInstance(context).ledgerDao()
        val prefsRepo = PreferencesRepository(context)
        val originalTemplateConfig = prefsRepo.loadDefaultBookkeepingWidgetConfig()

        val testDate = LocalDate.of(2026, 7, 1)
        val template = DailyQuickTemplate(
            id = "tpl_coffee",
            title = "便利商店冰美式",
            amount = 55L,
            category = "餐飲美食",
            subcategory = "咖啡飲品",
            accountId = "",
            paymentMethod = DailyPaymentMethod.MOBILE_PAY,
            tags = listOf("上班日")
        )
        var savedId: String? = null
        try {
            // 1. 驗證桌面一鍵快捷入帳寫入 Room 並立即反映在快照
            val saved = BookkeepingWidgetDataProvider.logQuickTemplateExpense(
                context = context,
                template = template,
                referenceDate = testDate
            )
            savedId = saved.id
            val afterLog = BookkeepingWidgetDataProvider.loadSnapshot(context, referenceDate = testDate)
            assertTrue(
                "一鍵入帳後應立即出現在本地 Room 快照今日花費",
                afterLog.todayTotal >= 55L
            )
            assertTrue(
                "一鍵入帳品項應出現在近期明細",
                afterLog.recentExpenses.any { it.id == saved.id && it.title == "便利商店冰美式" }
            )

            // 2. 驗證桌面一鍵復原確實從 Room 刪除該筆紀錄
            BookkeepingWidgetDataProvider.undoLoggedExpense(context, saved.id)
            savedId = null
            val remaining = dao.getDailyExpensesOnce(LedgerDatabase.GUEST_SCOPE)
            assertFalse("復原後 Room 不應再包含該筆支出", remaining.any { it.id == saved.id })

            // 3. 驗證工具箱預設模板 DataStore 持久化
            val customDefault = BookkeepingWidgetDisplayConfig.DEFAULT.copy(
                showCashflowSummary = false,
                followAppTheme = true
            )
            prefsRepo.saveDefaultBookkeepingWidgetConfig(customDefault)
            assertEquals(customDefault, prefsRepo.defaultBookkeepingWidgetConfigFlow.first())
            assertEquals(customDefault, prefsRepo.loadDefaultBookkeepingWidgetConfig())
        } finally {
            if (savedId != null) {
                BookkeepingWidgetDataProvider.undoLoggedExpense(context, savedId)
            }
            prefsRepo.saveDefaultBookkeepingWidgetConfig(originalTemplateConfig)
        }
    }

    @Test
    fun staticPreviewLayoutAndBilingualStrings_inflateAndFormatCleanly() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val parent = FrameLayout(baseContext)
        val previewView = LayoutInflater.from(baseContext)
            .inflate(R.layout.widget_daily_bookkeeping_preview, parent, false)
        assertNotNull("靜態小工具選擇器預覽版面應可正常 inflate", previewView)

        val zhContext = LocaleHelper.wrapContext(baseContext, AppLanguage.ZH_TW)
        val enContext = LocaleHelper.wrapContext(baseContext, AppLanguage.EN)

        // 驗證無格式參數之說明文字不會出現雙重百分比（80%%）
        val zhAlertDesc = zhContext.getString(R.string.bookkeeping_widget_toggle_alerts_desc)
        val enAlertDesc = enContext.getString(R.string.bookkeeping_widget_toggle_alerts_desc)
        assertTrue(zhAlertDesc.contains("80%"))
        assertFalse(zhAlertDesc.contains("80%%"))
        assertTrue(enAlertDesc.contains("80%"))
        assertFalse(enAlertDesc.contains("80%%"))

        // 驗證含百分比與金額佔位符之格式字串在雙語環境下皆不拋出 IllegalFormatException
        val zhOver = zhContext.getString(R.string.bookkeeping_widget_cat_over_fmt, "餐飲", 112, "600")
        val enOver = enContext.getString(R.string.bookkeeping_widget_cat_over_fmt, "Dining", 112, "600")
        val zhWarn = zhContext.getString(R.string.bookkeeping_widget_cat_warn_fmt, "交通", 85)
        val enWarn = enContext.getString(R.string.bookkeeping_widget_cat_warn_fmt, "Transit", 85)
        assertTrue(zhOver.contains("112%"))
        assertTrue(enOver.contains("112%"))
        assertTrue(zhWarn.contains("85%"))
        assertTrue(enWarn.contains("85%"))

        val numFmt = NumberFormat.getIntegerInstance(Locale.US)
        assertEquals("+NT$1,200", formatSignedCurrency(1_200L, numFmt, forcePlus = true))
        assertEquals("-NT$350", formatSignedCurrency(-350L, numFmt, forcePlus = true))
        assertEquals("NT$0", formatSignedCurrency(0L, numFmt, forcePlus = true))

        // 驗證正向語氣、100% 剛好達標與單張／多張待繳卡費字串契約
        assertEquals("自由節奏中", zhContext.getString(R.string.bookkeeping_widget_budget_unset))
        assertEquals("Free-pace mode", enContext.getString(R.string.bookkeeping_widget_budget_unset))
        assertTrue(zhContext.getString(R.string.bookkeeping_widget_cat_over_fmt, "餐飲", 108, "500").contains("小小超速"))
        assertTrue(enContext.getString(R.string.bookkeeping_widget_cat_over_fmt, "Dining", 108, "500").contains("Slightly over"))
        assertTrue(enContext.getString(R.string.bookkeeping_widget_budget_over_fmt, "500").contains("Slightly over"))
        assertEquals("本月安心額度剛好達標", zhContext.getString(R.string.bookkeeping_widget_budget_reached))
        assertEquals("Monthly pace 100% reached", enContext.getString(R.string.bookkeeping_widget_budget_reached))
        assertEquals("國泰卡 待繳 $8,400", zhContext.getString(R.string.bookkeeping_widget_single_card_fmt, "國泰卡", "8,400"))
        assertEquals("Cathay Card due $8,400", enContext.getString(R.string.bookkeeping_widget_single_card_fmt, "Cathay Card", "8,400"))
        assertEquals("桌面小工具（日常記帳快手）", zhContext.getString(R.string.bookkeeping_widget_tools_card_title))
        assertEquals("Home Screen Widget (Daily Quick Ledger)", enContext.getString(R.string.bookkeeping_widget_tools_card_title))

        // 驗證 100% 剛好達標快照（overBudgetAmount == 0L、overAmount == 0L）
        val exactSnapshot = BookkeepingWidgetDataProvider.buildSnapshot(
            allExpenses = listOf(
                DailyExpense(
                    id = "exact_1",
                    title = "月費",
                    amount = 10_000L,
                    category = "餐飲美食",
                    paymentMethod = DailyPaymentMethod.CASH,
                    expenseDate = "2026-06-10"
                )
            ),
            monthlyBudget = 10_000L,
            categoryBudgets = mapOf("餐飲美食" to 10_000L),
            referenceDate = LocalDate.of(2026, 6, 15)
        )
        assertEquals(DailyBudgetStatus.EXCEEDED, exactSnapshot.budgetStatus)
        assertEquals(0L, exactSnapshot.overBudgetAmount)
        assertEquals(0L, exactSnapshot.categoryAlerts.first().overAmount)
    }
}
