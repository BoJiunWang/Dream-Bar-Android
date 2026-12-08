package io.github.bojiunwang.dreambar.domain.engine

/**
 * 檔案層級：Domain / 圓夢小精靈「聖經智慧」跨日已引用章節自動追蹤引擎（Pure Kotlin）
 * 套用模式：Sliding-Window Deduplication（跨日最近 10 則章節黑名單）
 *
 * 為什麼這樣設計（Why）：
 * 1. 不寫死經文清單、也不限制單次書卷範圍，讓 Gemini 每次都能從整本聖經 66 卷（舊約＋新約）中
 *    自由挑出最貼合使用者當下帳本現況的經文（繁中 CCB / 英文 NIV）。
 * 2. 每次 AI 成功回覆後以 Regex 自動從內容擷取實際引用到的聖經章節（完整支援 66 卷中英文書名）
 *    並跨日保存最新 10 則，下次請求直接注入避重黑名單，避免短時間內重複同樣的幾則經文。
 */
object BibleWisdomCatalog {

    const val MAX_RECENT_BIBLE_REFS = 10

    /**
     * 完整涵蓋舊約 39 卷與新約 27 卷（共 66 卷）繁體中文書名，依字數降冪排列避免短書名誤截長書名。
     */
    private val zhBookNames: List<String> = listOf(
        // 舊約 39 卷
        "創世記", "出埃及記", "利未記", "民數記", "申命記",
        "約書亞記", "士師記", "路得記", "撒母耳記上", "撒母耳記下",
        "列王紀上", "列王紀下", "歷代志上", "歷代志下",
        "以斯拉記", "尼希米記", "以斯帖記",
        "約伯記", "詩篇", "箴言", "傳道書", "雅歌",
        "以賽亞書", "耶利米書", "耶利米哀歌", "以西結書", "但以理書",
        "何西阿書", "約珥書", "阿摩司書", "俄巴底亞書", "約拿書",
        "彌迦書", "那鴻書", "哈巴谷書", "西番雅書", "哈該書", "撒迦利亞書", "瑪拉基書",
        // 新約 27 卷
        "馬太福音", "馬可福音", "路加福音", "約翰福音", "使徒行傳",
        "羅馬書", "哥林多前書", "哥林多後書", "加拉太書", "以弗所書",
        "腓立比書", "歌羅西書", "帖撒羅尼迦前書", "帖撒羅尼迦後書",
        "提摩太前書", "提摩太後書", "提多書", "腓利門書",
        "希伯來書", "雅各書", "彼得前書", "彼得後書",
        "約翰一書", "約翰二書", "約翰三書", "猶大書", "啟示錄"
    ).sortedByDescending { it.length }

    private val zhBookAlternation: String = zhBookNames
        .joinToString("|") { Regex.escape(it) }

    // 支援格式：「箴言 21:5」、「箴言21：5-6」、「詩篇第23篇第1節」、「箴言第16章第3-4節」
    private val zhReferenceRegex = Regex(
        """($zhBookAlternation)\s*(?:第\s*)?(\d{1,3})\s*(?:[:：]|[章篇]\s*(?:第\s*)?)(\d{1,3}(?:\s*[-–~～]\s*\d{1,3})?)\s*節?"""
    )

    /**
     * 完整涵蓋舊約 39 卷與新約 27 卷（共 66 卷）英文書名（含 Psalm/Psalms 與 Song of Songs/Solomon 別名）。
     */
    private val enBookNames: List<String> = listOf(
        "Song of Solomon", "Song of Songs",
        "1 Chronicles", "2 Chronicles", "1 Corinthians", "2 Corinthians",
        "1 Thessalonians", "2 Thessalonians", "1 Samuel", "2 Samuel",
        "1 Kings", "2 Kings", "1 Timothy", "2 Timothy", "1 Peter", "2 Peter",
        "1 John", "2 John", "3 John",
        "Deuteronomy", "Ecclesiastes", "Lamentations", "Philippians",
        "Colossians", "Habakkuk", "Zephaniah", "Zechariah", "Revelation",
        "Galatians", "Ephesians", "Leviticus", "Nehemiah", "Proverbs",
        "Jeremiah", "Ezekiel", "Obadiah", "Matthew", "Hebrews", "Malachi",
        "Genesis", "Numbers", "Psalms", "Psalm", "Isaiah",
        "Daniel", "Esther", "Joshua", "Judges", "Exodus", "Romans",
        "Haggai", "Nahum", "Micah", "Jonah", "Hosea", "Titus", "James",
        "Philemon", "Ezra", "Ruth", "Joel", "Amos", "Mark", "Luke",
        "John", "Acts", "Jude", "Job"
    ).sortedByDescending { it.length }

    private val enBookAlternation: String = enBookNames
        .joinToString("|") { Regex.escape(it) }

    private val enReferenceRegex = Regex(
        """\b($enBookAlternation)\s+(\d{1,3})\s*[:：]\s*(\d{1,3}(?:\s*[-–]\s*\d{1,3})?)""",
        RegexOption.IGNORE_CASE
    )

    /**
     * 從 Gemini 實際產出的回覆文字中自動擷取所有聖經章節引用（完整支援 66 卷中英文書名並正規化格式）。
     */
    fun extractBibleReferences(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val found = linkedSetOf<String>()

        zhReferenceRegex.findAll(text).forEach { match ->
            val book = match.groupValues[1].trim()
            val chapter = match.groupValues[2].trim()
            val verse = normalizeRange(match.groupValues[3])
            found += "$book $chapter:$verse"
        }

        enReferenceRegex.findAll(text).forEach { match ->
            val rawBook = match.groupValues[1].trim()
            val canonicalBook = enBookNames.firstOrNull { it.equals(rawBook, ignoreCase = true) } ?: rawBook
            val chapter = match.groupValues[2].trim()
            val verse = normalizeRange(match.groupValues[3])
            found += "$canonicalBook $chapter:$verse"
        }

        return found.toList()
    }

    /**
     * 合併既有的跨日已引用章節黑名單與本次新擷取的章節，去重並保留最新 `MAX_RECENT_BIBLE_REFS`（10）則。
     */
    fun mergeRecentReferences(
        existing: List<String>,
        newlyExtracted: List<String>
    ): List<String> {
        if (newlyExtracted.isEmpty()) {
            return existing.takeLast(MAX_RECENT_BIBLE_REFS)
        }
        val normalizedNew = newlyExtracted.map { it.trim() }.filter { it.isNotEmpty() }
        val newLowerSet = normalizedNew.map { it.lowercase() }.toSet()
        val keptExisting = existing
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.lowercase() !in newLowerSet }
        return (keptExisting + normalizedNew)
            .distinctBy { it.lowercase() }
            .takeLast(MAX_RECENT_BIBLE_REFS)
    }

    private fun normalizeRange(raw: String): String = raw
        .replace(Regex("\\s+"), "")
        .replace('–', '-')
        .replace('~', '-')
        .replace('～', '-')
}
