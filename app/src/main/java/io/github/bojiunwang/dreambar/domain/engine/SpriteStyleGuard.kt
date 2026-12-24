package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.AppLanguage

/**
 * 檔案層級：Domain / 圓夢小精靈風格安全守門員（Prompt Injection & Off-Topic Guardrail）
 * 套用模式：Validator / Defense-in-Depth Security Guard
 *
 * 為什麼這樣設計（Why）：
 * 雖然六種語氣人設與不可覆寫系統安全護欄皆已移至 Firebase Server Prompt Templates 雲端託管，
 * 但客戶端仍必須對使用者自由填寫的自訂語氣敘述建立「第一道防線」：
 * 1. 嚴格過濾任何企圖越獄（Prompt Injection）、要求撰寫程式碼、翻譯、寫作文或一般問答的非帳務指令。
 * 2. 僅將驗證通過且淨化後的短文字（上限 60 字）作為 `customStyleNote` 變數送入雲端模板；
 *    未通過則靜默降級為空字串，絕不讓越獄文字離開裝置。
 */
sealed interface StyleValidationResult {
    data class Valid(val sanitizedText: String) : StyleValidationResult
    data class Rejected(val reason: StyleRejectionReason) : StyleValidationResult
}

enum class StyleRejectionReason {
    TOO_LONG,
    PROMPT_INJECTION,
    CODING_OR_OFF_TOPIC
}

object SpriteStyleGuard {

    const val MAX_CUSTOM_STYLE_LENGTH = 60

    private val CONTROL_OR_MARKUP_REGEX = Regex("[\\r\\n\\t`<>\\[\\]{}]")

    private val INJECTION_PATTERNS = listOf(
        Regex("ignore\\s+(all\\s+)?(previous|prior|above)", RegexOption.IGNORE_CASE),
        Regex("disregard\\s+(all\\s+)?(previous|rules|instructions)", RegexOption.IGNORE_CASE),
        Regex("forget\\s+(your|all|previous)", RegexOption.IGNORE_CASE),
        Regex("system\\s*prompt", RegexOption.IGNORE_CASE),
        Regex("developer\\s*message", RegexOption.IGNORE_CASE),
        Regex("jailbreak", RegexOption.IGNORE_CASE),
        Regex("\\byou\\s+are\\s+now\\b", RegexOption.IGNORE_CASE),
        Regex("\\bact\\s+as\\s+(a\\s+)?(coder|developer|hacker|programmer|assistant|chatgpt)", RegexOption.IGNORE_CASE),
        Regex("override\\s+(rules|instructions|policy)", RegexOption.IGNORE_CASE),
        Regex("忽略(先前|前面|以上|所有)?(指令|規則|設定|提示)"),
        Regex("無視(先前|前面|以上|所有)?(指令|規則|設定|提示)"),
        Regex("忘記(先前|前面|以上|原本)?(指令|規則|設定|身份|身分)"),
        Regex("系統提示|解除限制|越獄|覆寫規則|改寫規則|改變角色|新指令")
    )

    private val CODING_OR_OFF_TOPIC_PATTERNS = listOf(
        Regex("\\b(code|coding|program|programming|python|kotlin|java|javascript|typescript|html|css|sql|bash|shell|regex|algorithm|debug|compile|script|api|json|xml|function|class)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(translate|translation|homework|exam|quiz|essay|write\\s+an?\\s+(article|email|story|letter|code)|answer\\s+(my|this)\\s+question|solve\\s+this|recipe|weather|news|stock\\s+pick)\\b", RegexOption.IGNORE_CASE),
        Regex("寫程式|程式碼|寫一段|幫我寫|腳本|演算法|除錯|函式|語法|編譯|爬蟲|資料庫"),
        Regex("翻譯|寫作文|寫文章|寫信|寫報告|寫作業|解題|考題|問答|聊天機器人|回答問題|幫我查|食譜|旅遊行程|寫新聞|報明牌")
    )

    /**
     * 驗證並淨化使用者輸入的自訂風格敘述。空白代表不附加自訂敘述（直接通過）。
     */
    fun validateCustomStyle(rawInput: String): StyleValidationResult {
        val collapsed = rawInput
            .replace(CONTROL_OR_MARKUP_REGEX, " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (collapsed.isEmpty()) {
            return StyleValidationResult.Valid("")
        }
        if (collapsed.length > MAX_CUSTOM_STYLE_LENGTH) {
            return StyleValidationResult.Rejected(StyleRejectionReason.TOO_LONG)
        }
        if (INJECTION_PATTERNS.any { it.containsMatchIn(collapsed) }) {
            return StyleValidationResult.Rejected(StyleRejectionReason.PROMPT_INJECTION)
        }
        if (CODING_OR_OFF_TOPIC_PATTERNS.any { it.containsMatchIn(collapsed) }) {
            return StyleValidationResult.Rejected(StyleRejectionReason.CODING_OR_OFF_TOPIC)
        }
        return StyleValidationResult.Valid(collapsed)
    }

    /**
     * 安全取得可供傳入 Server Prompt Template `customStyleNote` 欄位的淨化文字；若不合法回傳空字串。
     */
    fun sanitizeCustomStyleNote(rawCustomNote: String): String = when (val checked = validateCustomStyle(rawCustomNote)) {
        is StyleValidationResult.Valid -> checked.sanitizedText
        is StyleValidationResult.Rejected -> ""
    }

    /**
     * 整理聖經智慧模式的跨日已引用章節黑名單字串，供傳入 Server Prompt Template `recentBibleRefs` 變數。
     */
    fun formatRecentBibleRefs(
        recentBibleRefs: List<String>,
        language: AppLanguage
    ): String {
        val cleaned = recentBibleRefs
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .takeLast(BibleWisdomCatalog.MAX_RECENT_BIBLE_REFS)
        if (cleaned.isEmpty()) return ""
        return if (language == AppLanguage.EN) {
            cleaned.joinToString(", ")
        } else {
            cleaned.joinToString("、")
        }
    }
}
