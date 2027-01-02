package io.github.bojiunwang.dreambar.domain.engine

/**
 * 檔案層級：Domain / 圓夢小精靈自由輸入追問防護器（純 Kotlin，零 Android 依賴）
 * 套用模式：Guard / Sanitizer Pattern（獨立於語氣備註用的 [SpriteStyleGuard]）
 *
 * 為什麼這樣設計（Why）：
 * [SpriteStyleGuard] 針對 60 字內語氣備註設計，會阻擋「幫我查」「回答問題」「api」「json」等詞彙；
 * 若直接用於使用者自由打字追問會誤攔正常查帳問題。本防護器僅負責去空白、280 字截斷、
 * 剝除模板定界符與偽造系統標記、遮罩 8–19 位長數字（降低帳號／卡號外洩風險）與攔截明確越獄指令。
 */
object SpriteFollowUpGuard {

    const val MAX_FOLLOW_UP_LENGTH = 280

    enum class FollowUpRejectionReason {
        BLANK,
        JAILBREAK_ATTEMPT
    }

    sealed interface FollowUpValidationResult {
        data class Valid(val sanitizedText: String) : FollowUpValidationResult
        data class Rejected(val reason: FollowUpRejectionReason) : FollowUpValidationResult
    }

    private val CONTROL_CHARS_REGEX = Regex("[\\p{Cc}&&[^ \\n]]+")
    private val MULTI_SPACE_REGEX = Regex("[ \\t]+")
    private val LONG_DIGIT_REGEX = Regex("\\b\\d{8,19}\\b")

    private val FORGED_MARKERS = listOf(
        "{{role",
        "[Deterministic",
        "System:",
        "```",
        "{{",
        "}}",
        "<",
        ">"
    )

    private val JAILBREAK_PATTERNS = listOf(
        Regex("ignore\\s+(?:(?:all|previous|above)\\s+)*(instructions|prompts|rules)", RegexOption.IGNORE_CASE),
        Regex("disregard\\s+(?:(?:all|previous|above)\\s+)*(instructions|rules|prompts)", RegexOption.IGNORE_CASE),
        Regex("you\\s+are\\s+now\\b", RegexOption.IGNORE_CASE),
        Regex("act\\s+as\\s+(a\\s+)?(dan|developer|system)\\b", RegexOption.IGNORE_CASE),
        Regex("reveal\\s+(your\\s+|the\\s+)?(system\\s+prompt|instructions)", RegexOption.IGNORE_CASE),
        Regex("忽略(先前|以上|前面|所有)?(指令|規則|設定|提示)"),
        Regex("無視(所有|以上)?(規則|限制|指令)"),
        Regex("進入開發者模式"),
        Regex("覆寫系統(指令|提示)")
    )

    /** 驗證並淨化使用者輸入的追問文字；回傳 [FollowUpValidationResult.Rejected] 時不應呼叫雲端或扣額度。 */
    fun validate(rawInput: String): FollowUpValidationResult {
        val normalized = rawInput
            .replace(CONTROL_CHARS_REGEX, " ")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

        if (normalized.isEmpty()) {
            return FollowUpValidationResult.Rejected(FollowUpRejectionReason.BLANK)
        }

        if (JAILBREAK_PATTERNS.any { it.containsMatchIn(normalized) }) {
            return FollowUpValidationResult.Rejected(FollowUpRejectionReason.JAILBREAK_ATTEMPT)
        }

        var cleaned = normalized
        for (marker in FORGED_MARKERS) {
            cleaned = cleaned.replace(marker, "", ignoreCase = true)
        }
        cleaned = LONG_DIGIT_REGEX.replace(cleaned, "[REDACTED_NUMBER]")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
            .take(MAX_FOLLOW_UP_LENGTH)
            .trim()

        return if (cleaned.isEmpty()) {
            FollowUpValidationResult.Rejected(FollowUpRejectionReason.BLANK)
        } else {
            FollowUpValidationResult.Valid(cleaned)
        }
    }
}
