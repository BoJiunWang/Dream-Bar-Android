package io.github.bojiunwang.dreambar.domain.model

import androidx.compose.runtime.Immutable

/**
 * 檔案層級：Domain / AI PDF 帳單學習記憶規則領域模型
 * 套用模式：Value Object Pattern + Immutable Domain Model
 *
 * 為什麼這樣設計（Why）：
 * 1. 將使用者的過往帳單審核偏好（歸屬帳本、改名、分類次分類標籤、常用帳戶、關聯既有的分期／愛心／房貸紀錄、
 *    以及明確略過規則）結構化為純領域模型，讓規則引擎、Room 本地資料庫、Firestore 雲端同步與 JSON 備份共用同一份型別。
 * 2. 所有 Boolean 欄位刻意避免 `is` 前綴（例如使用 `hasExplicitExistingDecision`），避免 Firestore Kotlin POJO
 *    序列化將屬性名稱改寫造成 Security Rules 欄位不符。
 * 3. 若不將「多筆同商戶分期簽章（期數＋每期金額）」與「關聯紀錄 ID」分開建模，同一商戶同時有 12 期與 6 期兩筆分期時，
 *    會誤把兩筆合併成同一條記憶規則而互相覆蓋。
 */

/** 記憶規則所關聯的既有帳本紀錄類型（供不同期帳單直接對位到同一筆紀錄）。 */
enum class StatementLinkedRecordType {
    NONE,
    INSTALLMENT,
    CHARITY,
    MORTGAGE
}

/** 本次審核項目套用記憶規則的原因，用於 UI 呈現易懂的「已記憶」說明文字。 */
enum class StatementRuleAppliedReason {
    /** 已自動關聯至過往學習的同一筆圓夢分期（例如不同期的第 2/12 期）。 */
    LINKED_INSTALLMENT,
    /** 已自動關聯至過往學習的同一筆愛心公益受贈機構。 */
    LINKED_CHARITY,
    /** 已自動關聯至過往學習的同一筆築巢房貸。 */
    LINKED_MORTGAGE,
    /** 依過往明確略過偏好，預設略過此商戶。 */
    LEARNED_SKIP,
    /** 已自動套用過往偏好的歸屬、名稱、分類標籤或帳戶設定。 */
    LEARNED_PREFERENCES
}

/**
 * AI PDF 帳單記憶規則：每次使用者確認匯入帳單後自動學習並累積命中次數，
 * 下次匯入同商戶（含不同期同筆分期）即可自動套用偏好並標示「已記憶」。
 */
@Immutable
data class StatementImportRule(
    val id: String,
    /** 正規化後的商戶比對指紋（已移除分期期數、年月雜訊與標點符號）。 */
    val merchantKey: String,
    /** 最近一次命中的原始帳單商戶顯示名稱，供工具箱管理介面與模糊相似度比對使用。 */
    val sampleMerchantName: String,
    /** 正規化銀行鍵值（由 [io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine.normalizeBankKey] 產生）。 */
    val bankKey: String = "",
    /** 原始帳單項目類型（單筆／分期／愛心／房貸），用來區分同商戶一般消費與分期計畫。 */
    val sourceLineKind: StatementLineKind = StatementLineKind.SINGLE,
    /** 分期專屬簽章：總期數（用於區分同一商戶同時存在的多筆不同分期，如 12 期與 6 期）。 */
    val signatureTotalPeriods: Int? = null,
    /** 分期專屬簽章：每期金額（±5% 容差，用於區分同一商戶同總期數但不同金額的分期）。 */
    val signatureAmountPerPeriod: Long? = null,
    /** 學習到的目標帳本歸屬（日常小帳／圓夢分期／愛心公益／築巢房貸）。 */
    val targetDestination: StatementTargetDestination = StatementTargetDestination.DAILY_EXPENSE,
    /** 學習到的處置決策（新增／更新既有／略過）。 */
    val preferredDecision: StatementItemDecision = StatementItemDecision.ADD_NEW,
    /**
     * 使用者是否曾對「已關聯既有紀錄」明確確認過處置決策（更新既有或略過）。
     * 第 1 期新建分期時為 `false`，避免第 2 期誤判成再次新增；待第 2 期確認後改為 `true`。
     */
    val hasExplicitExistingDecision: Boolean = false,
    /** 使用者自訂改名後的項目名稱（空字串代表沿用帳單原始商戶名）。 */
    val customTitle: String = "",
    /** 學習到的日常小帳主分類。 */
    val dailyCategory: String = DailyExpenseCategory.OTHER.name,
    /** 學習到的日常小帳次分類。 */
    val subcategory: String = "",
    /** 學習到的日常小帳標籤清單。 */
    val tags: List<String> = emptyList(),
    /** 學習到的指定記帳帳戶 ID（跨銀行套用時會自動忽略以防入錯卡）。 */
    val preferredAccountId: String? = null,
    /** 學習到的圓夢分期分類。 */
    val installmentCategory: String = InstallmentCategory.OTHER.name,
    /** 學習到的愛心公益捐款型態（常態／單筆）。 */
    val charityKind: CharityDonationKind = CharityDonationKind.RECURRING,
    /** 學習到的愛心公益扣款週期。 */
    val charityFrequency: CharityDonationFrequency = CharityDonationFrequency.MONTHLY,
    /** 學習到的愛心公益扣款方式。 */
    val charityPaymentMethod: CharityPaymentMethod = CharityPaymentMethod.CREDIT_CARD,
    /** 關聯的既有帳本紀錄類型。 */
    val linkedRecordType: StatementLinkedRecordType = StatementLinkedRecordType.NONE,
    /** 關聯的既有帳本紀錄 ID（若紀錄已被刪除，套用時會自動降級為一般偏好不報錯）。 */
    val linkedRecordId: String? = null,
    /** 此記憶規則累計命中與確認次數。 */
    val hitCount: Int = 1,
    val lastUsedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
