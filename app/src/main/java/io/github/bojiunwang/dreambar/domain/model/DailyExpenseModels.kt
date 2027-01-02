package io.github.bojiunwang.dreambar.domain.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import io.github.bojiunwang.dreambar.R

/**
 * 檔案層級：Domain / 一般日常記帳領域模型層
 * 套用模式：Value Object Pattern + Immutable Domain Model + Sealed State Pattern
 *
 * 為什麼這樣設計（Why）：
 * 一般日常消費涵蓋現金、行動支付、轉帳與一次付清信用卡，不需要分期期數、利率或清償進度欄位。
 * 將日常支出（[DailyExpense]）與固定開銷範本（[RecurringExpenseTemplate]）獨立建模為純 Kotlin
 * 不可變資料類別，可徹底隔離負債分期邏輯、加速 Jetpack Compose 重組最佳化，並支援快速 JVM 單元測試。
 */

/**
 * 帳本頁雙模式分頁鍵：整合於「帳本」主分頁頂部切換，不增加底部導覽負擔。
 */
enum class LedgerSubTab {
    INSTALLMENTS,
    DAILY_EXPENSES
}

/**
 * 日常支出付款方式：
 * - [CASH]：現金付款（不歸戶銀行帳單）
 * - [CREDIT_CARD]：信用卡一次付清（若有填寫銀行名稱且開啟總覽併入開關，會自動歸戶至該銀行當月帳單）
 * - [MOBILE_PAY]：行動支付（LINE Pay、街口、Apple Pay 等非信用卡帳單或另計）
 * - [BANK_TRANSFER]：銀行轉帳／簽帳金融卡（即時扣款，不歸戶信用卡帳單）
 */
enum class DailyPaymentMethod {
    CASH,
    CREDIT_CARD,
    MOBILE_PAY,
    BANK_TRANSFER;

    fun supportsBankAssociation(): Boolean =
        this == CREDIT_CARD || this == MOBILE_PAY || this == BANK_TRANSFER

    fun supportsExternalTransfer(): Boolean =
        this == BANK_TRANSFER || this == MOBILE_PAY
}

/**
 * 內建 9 種日常支出生活分類（搭配正向有趣中英雙語標籤，並支援使用者自訂最多 20 種分類）。
 *
 * 資料庫與 Firestore 一律儲存標準 Enum 名稱（如 `"FOOD"`），確保語系切換自動翻譯；
 * 自訂分類則原樣保留並截斷至 40 字元（對齊 firestore.rules）。
 */
enum class DailyExpenseCategory(
    @StringRes val labelRes: Int,
    val zhLabel: String,
    val enLabel: String
) {
    FOOD(
        labelRes = R.string.daily_cat_food,
        zhLabel = "美食充電",
        enLabel = "Foodie Fuel"
    ),
    TRANSPORT(
        labelRes = R.string.daily_cat_transport,
        zhLabel = "移動漫遊",
        enLabel = "On the Go"
    ),
    GROCERIES(
        labelRes = R.string.daily_cat_groceries,
        zhLabel = "日常補給",
        enLabel = "Daily Stockup"
    ),
    SHOPPING(
        labelRes = R.string.daily_cat_shopping,
        zhLabel = "質感好物",
        enLabel = "Nice Finds"
    ),
    ENTERTAINMENT(
        labelRes = R.string.daily_cat_entertainment,
        zhLabel = "快樂時光",
        enLabel = "Fun Times"
    ),
    HEALTH(
        labelRes = R.string.daily_cat_health,
        zhLabel = "健康能量",
        enLabel = "Wellness Boost"
    ),
    HOUSING_BILLS(
        labelRes = R.string.daily_cat_housing_bills,
        zhLabel = "小窩帳單",
        enLabel = "Cozy Home Bills"
    ),
    LEARNING(
        labelRes = R.string.daily_cat_learning,
        zhLabel = "升級充電",
        enLabel = "Level Up"
    ),
    OTHER(
        labelRes = R.string.daily_cat_other,
        zhLabel = "生活彩蛋",
        enLabel = "Life Surprises"
    );

    companion object {
        const val MAX_CATEGORY_LENGTH = 40
        private val WHITESPACE_REGEX = Regex("\\s+")

        // 預建不可變查表，避免在大量明細彙總時反覆執行 Regex / Matcher / StringBuilder 配置
        private val presetLookupByCompactKey: Map<String, DailyExpenseCategory> = buildMap {
            DailyExpenseCategory.entries.forEach { preset ->
                put(preset.name.lowercase(), preset)
                put(compactKey(preset.zhLabel), preset)
                put(compactKey(preset.enLabel), preset)
            }
        }

        private fun compactKey(value: String): String =
            value.trim().replace(WHITESPACE_REGEX, "").lowercase()

        fun findPresetOrNull(raw: String?): DailyExpenseCategory? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            // 快路徑：多數儲存值直接是枚舉名或標準標籤，免走 Regex
            presetLookupByCompactKey[trimmed.lowercase()]?.let { return it }
            return presetLookupByCompactKey[compactKey(trimmed)]
        }

        fun normalizeForStorage(raw: String?): String {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return OTHER.name
            return findPresetOrNull(trimmed)?.name ?: trimmed.take(MAX_CATEGORY_LENGTH)
        }

        fun displayLabel(raw: String?, isEnglish: Boolean): String {
            val preset = findPresetOrNull(raw)
            if (preset != null) {
                return if (isEnglish) preset.enLabel else preset.zhLabel
            }
            val trimmed = raw?.trim().orEmpty()
            return trimmed.ifEmpty { if (isEnglish) OTHER.enLabel else OTHER.zhLabel }
        }

        fun isCustom(raw: String?): Boolean {
            val trimmed = raw?.trim().orEmpty()
            return trimmed.isNotEmpty() && findPresetOrNull(trimmed) == null
        }

        fun isSameCategory(a: String?, b: String?): Boolean =
            normalizeForStorage(a).equals(normalizeForStorage(b), ignoreCase = true)
    }
}

/**
 * 單筆日常支出紀錄（不可變領域模型）。
 *
 * - [accountId]：關聯的記帳帳戶 ID；舊版相容資料為空字串時，會透過 [paymentMethod] 與 [bankName] 自動歸戶至對應帳戶。
 * - [subcategory]：次分類標籤（例如「美食充電 → 午餐／咖啡手搖」），選填且相容舊資料。
 * - [tags]：專案或事件標籤清單（例如 `旅遊`、`公司報帳`、`寵物`），支援多標籤跨分類彙總統計。
 * - [invoiceNumber]：掃描台灣電子發票 QR Code 時自動帶入的發票字軌號碼（如 `AB12345678`），選填。
 * - [recurringTemplateId] 與 [generatedCycle]（格式 `YYYY-MM`）用於標示由固定開銷範本自動帶入的項目。
 */
@Immutable
data class DailyExpense(
    val id: String,
    val title: String,
    val amount: Long,
    val category: String,
    val paymentMethod: DailyPaymentMethod = DailyPaymentMethod.CASH,
    val bankName: String = "",
    val expenseDate: String,
    val notes: String = "",
    val recurringTemplateId: String? = null,
    val generatedCycle: String? = null,
    val accountId: String = "",
    val subcategory: String = "",
    val tags: List<String> = emptyList(),
    val invoiceNumber: String = "",
    /** 標示此筆信用卡消費所屬帳單是否已繳清；為 true 時仍計入支出與分類統計，但不再計入信用卡待繳負債餘額。 */
    val cardBillSettled: Boolean = false,
    /**
     * 信用卡帳單歸屬期別覆寫（格式 `YYYY-MM`，代表該銀行該月結帳之帳單，例如 `"2026-12"`）。
     * 預設 `null` 表示自動依消費日與銀行結帳日推算；當店家延遲請款（例如結帳日 21 日但 11/20 消費實際歸入 12 月帳單）
     * 或匯入 PDF 帳單時可顯式指定，確保各銀行本期帳單精準對應實際帳單歸屬。
     */
    val billingCycle: String? = null,
    /** 對外轉帳跨行手續費（口徑 A：僅扣帳戶餘額與月淨結餘，不灌水分類預算；負數折抵或非轉帳類強制為 0）。 */
    val transferFee: Long = 0L,
    /** 對外轉帳收款對象名稱（選填，最多 60 字；嚴禁送入 AI Prompt 或 Crashlytics log）。 */
    val counterpartyName: String = "",
    /** 對外轉帳收款銀行名稱（選填，最多 60 字；嚴格與己方付款銀行 [bankName] 分離）。 */
    val counterpartyBank: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val isFromRecurringTemplate: Boolean
        get() = !recurringTemplateId.isNullOrBlank()

    val isCreditCardWithBank: Boolean
        get() = paymentMethod == DailyPaymentMethod.CREDIT_CARD && bankName.isNotBlank()

    /** 是否為負數刷卡折抵／現金回饋／退貨刷退紀錄（同步扣減當期銀行帳單與日常支出淨額）。 */
    val isRebateOrRefund: Boolean
        get() = amount < 0L

    /** 受保護的跨行手續費：非正數消費或非轉帳／行動支付方式強制歸零。 */
    val safeTransferFee: Long
        get() = if (amount > 0L && paymentMethod.supportsExternalTransfer()) {
            transferFee.coerceIn(0L, io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine.MAX_AMOUNT)
        } else {
            0L
        }

    /** 是否包含對外轉出資訊（對象、對方銀行或跨行手續費）。 */
    val hasExternalTransferInfo: Boolean
        get() = safeTransferFee > 0L || counterpartyName.isNotBlank() || counterpartyBank.isNotBlank()
}

/**
 * 記帳帳戶型態（CWMoney 主流多帳戶資產模型）：
 * - [CASH]：現金錢包
 * - [BANK]：活存／銀行帳戶
 * - [E_WALLET]：電子支付／行動錢包（悠遊付、一卡通、街口餘額等）
 * - [CREDIT_CARD]：信用卡（屬於負債／待繳帳單型帳戶，刷卡累積帳單金額）
 * - [INVESTMENT]：投資／證券交割帳戶
 */
enum class BookkeepingAccountType(
    @StringRes val labelRes: Int,
    val zhLabel: String,
    val enLabel: String,
    val isLiability: Boolean = false
) {
    CASH(labelRes = R.string.account_type_cash, zhLabel = "現金錢包", enLabel = "Cash Wallet", isLiability = false),
    BANK(labelRes = R.string.account_type_bank, zhLabel = "活存銀行", enLabel = "Bank Account", isLiability = false),
    E_WALLET(labelRes = R.string.account_type_ewallet, zhLabel = "行動支付", enLabel = "Mobile Pay", isLiability = false),
    CREDIT_CARD(labelRes = R.string.account_type_credit_card, zhLabel = "信用卡", enLabel = "Credit Card", isLiability = true),
    INVESTMENT(labelRes = R.string.account_type_investment, zhLabel = "投資帳戶", enLabel = "Investment", isLiability = false);

    fun toDefaultPaymentMethod(): DailyPaymentMethod = when (this) {
        CASH -> DailyPaymentMethod.CASH
        BANK, INVESTMENT -> DailyPaymentMethod.BANK_TRANSFER
        E_WALLET -> DailyPaymentMethod.MOBILE_PAY
        CREDIT_CARD -> DailyPaymentMethod.CREDIT_CARD
    }

    fun displayLabel(isEnglish: Boolean): String = if (isEnglish) enLabel else zhLabel
}

/**
 * 記帳帳戶主檔（不可變領域模型）。
 *
 * 為什麼用「期初餘額 + 即時交易彙算」而非每次記帳直接覆寫 balance 欄位：
 * 確保刪除、編輯、雲端雙向同步或跨裝置合併時餘額永遠可重算且零漂移（Deterministic Derived Balance）。
 */
@Immutable
data class BookkeepingAccount(
    val id: String,
    val name: String,
    val type: BookkeepingAccountType,
    val initialBalance: Long = 0L,
    val linkedBankName: String = "",
    val includeInNetWorth: Boolean = true,
    val active: Boolean = true,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * 帳戶即時餘額與當月收支彙總（由 [io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine] 產出）。
 */
@Immutable
data class AccountBalanceSummary(
    val account: BookkeepingAccount,
    val currentBalance: Long,
    val monthExpenseTotal: Long = 0L,
    val monthIncomeTotal: Long = 0L,
    val monthTransferInTotal: Long = 0L,
    val monthTransferOutTotal: Long = 0L,
    val monthFeeTotal: Long = 0L,
    val monthSettledExpenseTotal: Long = 0L,
    val monthUnsettledExpenseTotal: Long = 0L,
    val transactionCount: Int = 0
)

/**
 * 帳戶間轉帳紀錄（支援手續費連動，本金絕不重複灌水至支出或收入統計）。
 *
 * 餘額連動規則：
 * - 來源帳戶 [fromAccountId] 扣除 `amount + fee`
 * - 目的帳戶 [toAccountId] 增加 `amount`
 * - 若目的帳戶為信用卡，代表「繳卡費」，自動沖減該信用卡的累積待繳餘額。
 */
@Immutable
data class AccountTransfer(
    val id: String,
    val fromAccountId: String,
    val toAccountId: String,
    val amount: Long,
    val fee: Long = 0L,
    val transferDate: String,
    val tags: List<String> = emptyList(),
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * 獨立「記帳」主分頁的四大檢視模式（對應底部 M3 Expressive Connected Button Group）。
 */
enum class DailyLedgerViewMode {
    LIST,
    CALENDAR,
    ACCOUNTS,
    STATS
}

/**
 * 快速記帳面板（計算機 Sheet）的三模式切換：支出／單筆收入／帳戶轉帳。
 */
enum class DailyQuickEntryMode {
    EXPENSE,
    INCOME,
    TRANSFER
}

/**
 * 轉帳分頁的三態子方向（Transfer Intent Router）：
 * - [INTERNAL]：本人自有帳戶互轉／繳卡費（寫入 `AccountTransfer`，不計入收支）
 * - [EXTERNAL_OUT]：從活存／行動支付轉給他人（寫入 `DailyExpense`，計入支出與分類預算）
 * - [EXTERNAL_IN]：他人轉帳入帳（寫入 `IncomeRecord` 單筆收入，計入收入與帳戶餘額）
 */
enum class TransferDirection {
    INTERNAL,
    EXTERNAL_OUT,
    EXTERNAL_IN
}

/**
 * 常用消費快捷模板（由近期高頻紀錄與啟用中固定範本自動排行產生，支援一鍵帶入計算機面板）。
 */
@Immutable
data class DailyQuickTemplate(
    val id: String,
    val title: String,
    val amount: Long,
    val category: String,
    val subcategory: String = "",
    val accountId: String = "",
    val paymentMethod: DailyPaymentMethod = DailyPaymentMethod.CASH,
    val bankName: String = "",
    val tags: List<String> = emptyList(),
    val useCount: Int = 1,
    val isFromRecurring: Boolean = false
)

/**
 * 月曆檢視單日格資料模型（供 7 欄日～六月曆格網渲染）。
 */
@Immutable
data class DailyCalendarCell(
    val dateIso: String,
    val dayOfMonth: Int,
    val inSelectedMonth: Boolean,
    val isToday: Boolean,
    val expenseTotal: Long = 0L,
    val incomeTotal: Long = 0L,
    val expenseCount: Int = 0,
    val transferCount: Int = 0
)

/**
 * 各分類獨立月預算執行狀況（驅動分類預算超支追蹤卡與健康／提醒／超支色階）。
 */
@Immutable
data class DailyCategoryBudgetSummary(
    val category: String,
    val budgetAmount: Long,
    val spentAmount: Long,
    val usageRatio: Float,
    val status: DailyBudgetStatus,
    val remainingAmount: Long,
    val overAmount: Long
)

/**
 * 專案與事件標籤（`#旅遊`、`#公司報帳` 等）跨分類月度統計明細。
 */
@Immutable
data class DailyTagBreakdown(
    val tag: String,
    val totalAmount: Long,
    val count: Int,
    val ratio: Float
)

/**
 * 統一時間軸明細項目（讓「明細」頁同時呈現一般消費與帳戶轉帳，並支援點擊編輯與左滑刪除）。
 */
@Immutable
sealed interface DailyLedgerEntry {
    val id: String
    val dateIso: String
    val updatedAt: Long

    @Immutable
    data class ExpenseEntry(val expense: DailyExpense) : DailyLedgerEntry {
        override val id: String get() = expense.id
        override val dateIso: String get() = expense.expenseDate.take(10)
        override val updatedAt: Long get() = expense.updatedAt
    }

    @Immutable
    data class TransferEntry(val transfer: AccountTransfer) : DailyLedgerEntry {
        override val id: String get() = transfer.id
        override val dateIso: String get() = transfer.transferDate.take(10)
        override val updatedAt: Long get() = transfer.updatedAt
    }

    @Immutable
    data class IncomeEntry(
        val income: IncomeRecord,
        val fixedCycleYearMonth: String? = null,
        val isDateOverridden: Boolean = false
    ) : DailyLedgerEntry {
        override val id: String
            get() = if (!fixedCycleYearMonth.isNullOrBlank()) {
                "${income.id}_$fixedCycleYearMonth"
            } else {
                income.id
            }
        override val dateIso: String get() = income.receivedDate.take(10)
        override val updatedAt: Long get() = income.updatedAt
    }

    /**
     * 自動帶入的週期帳單項目（房貸月付金、信用卡分期、愛心定期扣款、銀行信用卡帳單扣款）。
     * 比照固定薪資投影顯示於明細與月曆，點擊可針對單月調整扣款日、金額、扣款帳戶或略過。
     */
    @Immutable
    data class ScheduledBillEntry(
        val bill: ProjectedScheduledBill
    ) : DailyLedgerEntry {
        override val id: String get() = "sbill_${bill.overrideKey}"
        override val dateIso: String get() = bill.dateIso.take(10)
        override val updatedAt: Long
            get() = when (bill.kind) {
                ScheduledBillKind.CREDIT_CARD_BILL -> 4L
                ScheduledBillKind.MORTGAGE -> 3L
                ScheduledBillKind.INSTALLMENT -> 2L
                ScheduledBillKind.CHARITY -> 1L
            }
    }
}

/**
 * 統一按日分組的明細群組（同時含支出、轉帳與單筆收入／對外轉入，並分開計算小計）。
 */
@Immutable
data class DailyLedgerDayGroup(
    val dateIso: String,
    val expenseTotal: Long,
    val transferTotal: Long,
    val entries: List<DailyLedgerEntry>,
    val incomeTotal: Long = 0L
)

/**
 * 內建 9 大生活主分類之台灣常見雙語子分類預設集，並支援合併使用者自訂子分類。
 */
object DailySubcategoryPresets {
    const val MAX_SUBCATEGORY_LENGTH = 30
    const val MAX_CUSTOM_SUBCATEGORIES_PER_CATEGORY = 15

    private val PRESETS_ZH: Map<DailyExpenseCategory, List<String>> = mapOf(
        DailyExpenseCategory.FOOD to listOf("早餐", "午餐", "晚餐", "咖啡手搖", "聚餐宵夜", "點心零食"),
        DailyExpenseCategory.TRANSPORT to listOf("捷運公車", "計程車", "加油充電", "停車過路", "高鐵台鐵", "機車保養"),
        DailyExpenseCategory.GROCERIES to listOf("超市生鮮", "便利商店", "日用品", "量販補貨", "清潔洗沐"),
        DailyExpenseCategory.SHOPPING to listOf("服飾鞋包", "美妝保養", "3C 配件", "居家選物", "網購好物"),
        DailyExpenseCategory.ENTERTAINMENT to listOf("電影展覽", "串流訂閱", "遊戲娛樂", "旅遊出遊", "KTV 聚會"),
        DailyExpenseCategory.HEALTH to listOf("門診看病", "藥局保健", "運動健身", "牙科眼科"),
        DailyExpenseCategory.HOUSING_BILLS to listOf("房租管理費", "水電瓦斯", "電信網路", "居家修繕", "保險稅費"),
        DailyExpenseCategory.LEARNING to listOf("書籍雜誌", "線上課程", "進修考照", "AI／工具訂閱"),
        DailyExpenseCategory.OTHER to listOf("紅包禮金", "寵物照護", "家庭支援", "臨時雜支")
    )

    private val PRESETS_EN: Map<DailyExpenseCategory, List<String>> = mapOf(
        DailyExpenseCategory.FOOD to listOf("Breakfast", "Lunch", "Dinner", "Coffee & Drinks", "Dining Out", "Snacks"),
        DailyExpenseCategory.TRANSPORT to listOf("Transit", "Taxi / Ride", "Fuel / EV", "Parking & Toll", "Rail", "Maintenance"),
        DailyExpenseCategory.GROCERIES to listOf("Supermarket", "Convenience", "Household", "Bulk Restock", "Toiletries"),
        DailyExpenseCategory.SHOPPING to listOf("Apparel", "Beauty", "Tech Gear", "Home Goods", "Online Finds"),
        DailyExpenseCategory.ENTERTAINMENT to listOf("Movies & Art", "Streaming", "Gaming", "Travel", "Hangouts"),
        DailyExpenseCategory.HEALTH to listOf("Clinic", "Pharmacy", "Fitness", "Dental / Vision"),
        DailyExpenseCategory.HOUSING_BILLS to listOf("Rent & HOA", "Utilities", "Telecom & Net", "Repairs", "Insurance"),
        DailyExpenseCategory.LEARNING to listOf("Books", "Courses", "Exams", "Tools & AI"),
        DailyExpenseCategory.OTHER to listOf("Gifts", "Pets", "Family", "Misc")
    )

    fun presetsFor(categoryKey: String, isEnglish: Boolean): List<String> {
        val preset = DailyExpenseCategory.findPresetOrNull(categoryKey) ?: return emptyList()
        return if (isEnglish) PRESETS_EN[preset].orEmpty() else PRESETS_ZH[preset].orEmpty()
    }

    fun subcategoriesFor(
        categoryKey: String,
        customSubcategories: Map<String, List<String>>,
        isEnglish: Boolean
    ): List<String> {
        val normalizedKey = DailyExpenseCategory.normalizeForStorage(categoryKey)
        val defaults = presetsFor(normalizedKey, isEnglish)
        val customs = customSubcategories[normalizedKey].orEmpty()
            .map { normalizeSubcategory(it) }
            .filter { it.isNotEmpty() }
        return (defaults + customs).distinctBy { it.lowercase() }
    }

    fun normalizeSubcategory(raw: String?): String =
        raw?.trim()?.take(MAX_SUBCATEGORY_LENGTH).orEmpty()
}

/**
 * 專案／事件標籤正規化與 JSON 編解碼工具（支援多標籤 `#旅遊`、`#公司報帳`）。
 */
object DailyTagNormalizer {
    const val MAX_TAG_LENGTH = 24
    const val MAX_TAGS_PER_ITEM = 8
    const val MAX_TAGS_JSON_LENGTH = 512

    val SUGGESTED_ZH: List<String> = listOf("旅遊", "公司報帳", "聚餐分帳", "寵物", "禮物", "節日")
    val SUGGESTED_EN: List<String> = listOf("Travel", "Reimburse", "SplitBill", "Pets", "Gifts", "Holiday")

    fun normalizeTag(raw: String?): String {
        val stripped = raw.orEmpty()
            .trim()
            .removePrefix("#")
            .trim()
            .replace(Regex("\\s+"), " ")
        return stripped.take(MAX_TAG_LENGTH)
    }

    fun normalizeTags(rawTags: List<String>): List<String> =
        rawTags.map { normalizeTag(it) }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .take(MAX_TAGS_PER_ITEM)

    /**
     * 安全編碼為符合 Firestore `size() <= 512` 的合法 JSON 陣列，
     * 超過上限時從尾端整顆移除標籤，避免直接 `.take(512)` 截斷破壞 JSON 語法。
     */
    fun encodeTagsJson(tags: List<String>): String {
        val clean = normalizeTags(tags)
        if (clean.isEmpty()) return "[]"
        val included = mutableListOf<String>()
        for (tag in clean) {
            val candidate = org.json.JSONArray().apply {
                included.forEach { put(it) }
                put(tag)
            }.toString()
            if (candidate.length <= MAX_TAGS_JSON_LENGTH) {
                included.add(tag)
            } else {
                break
            }
        }
        return if (included.isEmpty()) "[]" else org.json.JSONArray(included).toString()
    }

    fun decodeTagsJson(rawJson: String?): List<String> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val t = normalizeTag(arr.optString(i, ""))
                    if (t.isNotEmpty()) add(t)
                }
            }.distinctBy { it.lowercase() }.take(MAX_TAGS_PER_ITEM)
        }.getOrDefault(emptyList())
    }
}

/**
 * 每月固定日常開銷範本（例如：房租、串流訂閱、電信費、健身房會費）。
 * 布林欄位刻意命名為 `active`（而非 `isActive`），以與 Firestore DTO 欄位名稱完全一致。
 */
@Immutable
data class RecurringExpenseTemplate(
    val id: String,
    val title: String,
    val amount: Long,
    val category: String,
    val paymentMethod: DailyPaymentMethod = DailyPaymentMethod.BANK_TRANSFER,
    val bankName: String = "",
    val dayOfMonth: Int = 1,
    val startDate: String,
    val active: Boolean = true,
    val notes: String = "",
    val lastGeneratedCycle: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * 月度日常預算使用狀態（驅動正向提示文案與語意色階）。
 */
enum class DailyBudgetStatus {
    UNSET,
    HEALTHY,
    WARNING,
    EXCEEDED
}

/**
 * 單一日期的支出分組（清單以「日期標題 + 當日小計」清晰呈現）。
 */
@Immutable
data class DailyExpenseDayGroup(
    val dateIso: String,
    val dayTotal: Long,
    val expenses: List<DailyExpense>
)

/**
 * 單一分類的月度統計（供分類佔比甜甜圈圖與 AI 上下文使用）。
 */
@Immutable
data class DailyExpenseCategoryBreakdown(
    val category: String,
    val totalAmount: Long,
    val count: Int,
    val ratio: Float
)

/**
 * 近 6 個月日常花費趨勢資料點（供長條趨勢圖與月預算基準線使用）。
 */
@Immutable
data class DailyExpenseMonthlyTrendPoint(
    val yearMonthKey: String,
    val axisLabel: String,
    val totalAmount: Long,
    val expenseCount: Int,
    val isSelectedMonth: Boolean
)

/**
 * 選定月份的完整日常記帳聚合摘要（由 [io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine] 產出）。
 */
@Immutable
data class DailyExpensePortfolioSummary(
    val selectedMonthKey: String = "",
    val monthTotal: Long = 0L,
    val monthExpenseCount: Int = 0,
    val monthIncomeTotal: Long = 0L,
    val monthNetBalance: Long = 0L,
    val monthTransferCount: Int = 0,
    val monthTransferFeeTotal: Long = 0L,
    val monthlyBudget: Long? = null,
    val budgetUsageRatio: Float = 0f,
    val budgetStatus: DailyBudgetStatus = DailyBudgetStatus.UNSET,
    val remainingBudget: Long = 0L,
    val overBudgetAmount: Long = 0L,
    val suggestedDailyAllowance: Long? = null,
    val remainingDaysInMonth: Int = 0,
    val paymentMethodTotals: Map<DailyPaymentMethod, Long> = emptyMap(),
    val creditCardBankTotals: Map<String, Long> = emptyMap(),
    val creditCardBankCounts: Map<String, Int> = emptyMap(),
    val nonCreditCardTotal: Long = 0L,
    val dayGroups: List<DailyExpenseDayGroup> = emptyList(),
    val ledgerDayGroups: List<DailyLedgerDayGroup> = emptyList(),
    val categoryBreakdown: List<DailyExpenseCategoryBreakdown> = emptyList(),
    val categoryBudgetSummaries: List<DailyCategoryBudgetSummary> = emptyList(),
    val tagBreakdown: List<DailyTagBreakdown> = emptyList(),
    val calendarCells: List<DailyCalendarCell> = emptyList(),
    val quickTemplates: List<DailyQuickTemplate> = emptyList(),
    val recentItemSuggestionsByCategory: Map<String, List<String>> = emptyMap(),
    val accountSummaries: List<AccountBalanceSummary> = emptyList(),
    val totalNetAssets: Long = 0L,
    val totalAssetBalance: Long = 0L,
    val totalCreditCardDebt: Long = 0L,
    val allUsedTags: List<String> = emptyList(),
    val monthlyTrend: List<DailyExpenseMonthlyTrendPoint> = emptyList(),
    val activeRecurringCount: Int = 0,
    val recurringMonthlyEstimate: Long = 0L,
    /** 純日常消費支出小計（不含房貸／分期／愛心自動帶入帳單），供總覽日常小帳卡與日常預算防重複計算。 */
    val monthDailyExpenseTotal: Long = monthTotal,
    /** 純日常消費筆數（不含房貸／分期／愛心自動帶入帳單），供總覽日常小帳卡與精靈上下文使用。 */
    val monthDailyExpenseCount: Int = monthExpenseCount,
    /** 本月自動帶入帳單支出小計（房貸＋信用卡分期＋愛心定期，不含卡費扣款轉帳）。 */
    val monthScheduledBillExpenseTotal: Long = 0L,
    /** 本月投影之全部自動帶入帳單清單（含已略過項目以便使用者重新開啟）。 */
    val projectedScheduledBills: List<ProjectedScheduledBill> = emptyList()
) {
    val hasBudget: Boolean get() = monthlyBudget != null && monthlyBudget > 0L
    val hasExpensesInMonth: Boolean get() = monthExpenseCount > 0 || monthScheduledBillExpenseTotal > 0L
    val hasDailyExpensesInMonth: Boolean get() = monthDailyExpenseCount > 0
}

/**
 * 自訂日常支出分類名稱驗證結果（Sealed State Pattern）。
 */
sealed interface DailyExpenseCategoryValidationResult {
    data class Valid(val normalizedName: String) : DailyExpenseCategoryValidationResult
    data object Empty : DailyExpenseCategoryValidationResult
    data object TooLong : DailyExpenseCategoryValidationResult
    data object DuplicateBuiltin : DailyExpenseCategoryValidationResult
    data object DuplicateCustom : DailyExpenseCategoryValidationResult
    data object LimitReached : DailyExpenseCategoryValidationResult
}
