package com.example.data.repository

import android.util.Log
import com.example.domain.model.DocumentAnalysisResult
import com.example.domain.model.DocumentChatMessage
import com.example.domain.model.ExtractedInstallmentDraft
import com.example.domain.model.InstallmentCategory
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * 檔案層級：Data / Firebase AI Logic 帳單文件解析與問答儲存庫
 * 套用模式：Repository Pattern + Fallback Strategy Pattern
 * 原生 API：Firebase AI Logic (Gemini API + App Check)、ZipInputStream (Office 文件純文字擷取)
 *
 * 為什麼這樣設計（Why）：
 * 1. 使用 Firebase.ai 搭配 App Check，完全無需用戶端 API Key 或後端 Express 代理伺服器。
 * 2. 以 by lazy 延遲初始化主模型（gemini-4-hydrogen, ThinkingLevel.LOW）與備援模型
 *    （gemini-3.5-flash-lite, ThinkingLevel.MINIMAL），透過分段逾時（25s / 35s）提升高載容錯。
 * 3. 採用 Schema.obj 強制 Structured JSON 串流解析，並原生支援 PDF、圖片與 Office 文件文字擷取。
 */
class AiDocumentRepository {

    companion object {
        private const val TAG = "AiDocumentRepo"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        const val MAX_FILE_SIZE_BYTES = 20 * 1024 * 1024 // 20 MB inline payload limit

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    data class UploadedDocumentPayload(
        val fileName: String,
        val mimeType: String,
        val rawBytes: ByteArray?,
        val extractedText: String?
    )

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "documentTitle" to Schema.string(description = "Concise title of the billing statement or document"),
            "documentType" to Schema.string(description = "Document category such as 信用卡帳單, 分期明細, or 電子發票"),
            "summary" to Schema.string(description = "Clear Traditional Chinese or English executive summary of the document"),
            "keyHighlights" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 key financial highlights extracted from the document"
            ),
            "suggestedQuestions" to Schema.array(
                items = Schema.string(),
                description = "3 helpful follow-up questions the user might ask about this bill"
            ),
            "extractedInstallments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "itemName" to Schema.string(description = "Name of the installment item or merchant"),
                        "bankName" to Schema.string(description = "Issuing bank name"),
                        "totalAmount" to Schema.integer(description = "Total purchase amount in integer currency"),
                        "totalPeriods" to Schema.integer(description = "Total number of installment periods"),
                        "remainingPeriods" to Schema.integer(description = "Remaining unpaid periods"),
                        "amountPerPeriod" to Schema.integer(description = "Monthly payment per period"),
                        "billingDay" to Schema.integer(description = "Monthly billing or closing day 1-31"),
                        "purchaseDate" to Schema.string(description = "Purchase date in YYYY-MM-DD format"),
                        "category" to Schema.enumeration(
                            values = InstallmentCategory.entries.map { it.name },
                            description = "Spending category enum"
                        ),
                        "notes" to Schema.string(description = "Optional remarks such as interest rate or period progress")
                    ),
                    optionalProperties = listOf("notes", "purchaseDate", "billingDay")
                ),
                description = "All credit card installment plans found in the document"
            )
        )
    )

    private fun analysisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = analysisSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun chatConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryAnalysisModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = analysisConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackAnalysisModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = analysisConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = chatConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = chatConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    /**
     * 準備文件負載：PDF 與圖片直接保留位元組供多模態 inlineData 使用；
     * Office 文件（.docx/.xlsx/.pptx）由內建 ZipInputStream 擷取 XML 純文字確保精準解析。
     */
    fun preparePayload(fileName: String, mimeType: String, bytes: ByteArray): UploadedDocumentPayload {
        val lowerName = fileName.lowercase(Locale.US)
        val isOfficeZip = lowerName.endsWith(".docx") ||
            lowerName.endsWith(".xlsx") ||
            lowerName.endsWith(".pptx") ||
            mimeType.contains("officedocument")

        if (isOfficeZip) {
            val extracted = extractTextFromOfficeZip(bytes)
            return UploadedDocumentPayload(
                fileName = fileName,
                mimeType = "text/plain",
                rawBytes = null,
                extractedText = extracted.ifBlank { "Unable to extract readable text from $fileName" }
            )
        }
        if (mimeType.startsWith("text/") || lowerName.endsWith(".csv") || lowerName.endsWith(".txt")) {
            return UploadedDocumentPayload(
                fileName = fileName,
                mimeType = "text/plain",
                rawBytes = null,
                extractedText = bytes.toString(Charsets.UTF_8)
            )
        }
        return UploadedDocumentPayload(
            fileName = fileName,
            mimeType = mimeType.ifBlank { "application/pdf" },
            rawBytes = bytes,
            extractedText = null
        )
    }

    /**
     * 串流分析帳單文件並回傳結構化摘要、重點、建議提問與分期草稿清單。
     */
    suspend fun analyzeDocument(
        payload: UploadedDocumentPayload,
        preferEnglish: Boolean
    ): DocumentAnalysisResult {
        val languageDirective = if (preferEnglish) {
            "Respond in clear English."
        } else {
            "請以繁體中文（zh-TW）撰寫標題、類型、摘要、關鍵重點與建議提問。"
        }
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        val promptContent = buildDocumentContent(
            payload = payload,
            instruction = """
                You are a financial bill & credit card installment analyzer.
                Analyze the attached document carefully. Today's date is $todayStr.
                Extract all installment payment entries (分期付款明細). If a period progress like "第3/12期" is shown, totalPeriods=12 and remainingPeriods=9 (or 12 - currentPeriod).
                If totalAmount is missing, compute totalAmount = amountPerPeriod * totalPeriods.
                If no installment items are explicitly listed, return an empty extractedInstallments array and explain clearly in summary.
                $languageDirective
            """.trimIndent()
        )

        val jsonString = runWithFallback(
            primary = primaryAnalysisModel,
            fallback = fallbackAnalysisModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI model returned an empty analysis response.")
        }

        return parseAnalysisJson(payload.fileName, jsonString, todayStr)
    }

    /**
     * 依原始文件上下文與最近 8 則對話歷史進行多輪串流問答。
     */
    suspend fun askDocumentQuestionStream(
        payload: UploadedDocumentPayload,
        history: List<DocumentChatMessage>,
        question: String,
        preferEnglish: Boolean,
        onChunk: (String) -> Unit
    ): String {
        val langRule = if (preferEnglish) {
            "Answer strictly based on the attached document in English. If the document does not mention the requested information, state clearly that it is not recorded in the document."
        } else {
            "請嚴格根據附加的原始文件內容，以繁體中文回答使用者提問。若文件中未記載相關資訊，請明確告知「文件中未記載此資訊」，切勿臆測或編造數字。"
        }

        val documentSeedTurn = buildDocumentContent(
            payload = payload,
            instruction = "Reference document (${payload.fileName}) for Q&A. $langRule"
        )
        val modelAckTurn = content("model") {
            text(if (preferEnglish) "I have reviewed the document and am ready to answer your questions." else "我已詳細閱讀這份文件，請隨時針對帳單或分期細節提問。")
        }

        val recentHistory = history.takeLast(8).map { msg ->
            content(if (msg.isUser) "user" else "model") {
                text(msg.text)
            }
        }
        val fullHistory = listOf(documentSeedTurn, modelAckTurn) + recentHistory

        val reply = runWithFallback(
            primary = primaryChatModel,
            fallback = fallbackChatModel
        ) { model ->
            val chat = model.startChat(history = fullHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(question).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }

        if (reply.isBlank()) {
            throw IllegalStateException("AI model returned an empty reply.")
        }
        return reply
    }

    private fun buildDocumentContent(
        payload: UploadedDocumentPayload,
        instruction: String
    ): Content = content("user") {
        if (payload.rawBytes != null) {
            inlineData(payload.rawBytes, payload.mimeType)
        }
        if (!payload.extractedText.isNullOrBlank()) {
            text("--- Document Content (${payload.fileName}) ---\n${payload.extractedText.take(60_000)}\n--- End ---")
        }
        text(instruction)
    }

    private fun parseAnalysisJson(
        fileName: String,
        jsonString: String,
        todayStr: String
    ): DocumentAnalysisResult {
        val root = JSONObject(jsonString)
        val highlightsArr = root.optJSONArray("keyHighlights")
        val highlights = buildList {
            if (highlightsArr != null) {
                for (i in 0 until highlightsArr.length()) {
                    val s = highlightsArr.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }

        val questionsArr = root.optJSONArray("suggestedQuestions")
        val questions = buildList {
            if (questionsArr != null) {
                for (i in 0 until questionsArr.length()) {
                    val s = questionsArr.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }

        val instArr = root.optJSONArray("extractedInstallments")
        val drafts = buildList {
            if (instArr != null) {
                for (i in 0 until instArr.length()) {
                    val obj = instArr.optJSONObject(i) ?: continue
                    val itemName = obj.optString("itemName", "").trim()
                    if (itemName.isEmpty()) continue
                    val bankName = obj.optString("bankName", "").trim().ifEmpty { "信用卡銀行" }
                    val totalPeriods = obj.optInt("totalPeriods", 1).coerceIn(1, 360)
                    val remainingPeriods = obj.optInt("remainingPeriods", totalPeriods)
                        .coerceIn(0, totalPeriods)
                    val rawTotal = obj.optLong("totalAmount", 0L)
                    val rawPerPeriod = obj.optLong("amountPerPeriod", 0L)
                    val amountPerPeriod = when {
                        rawPerPeriod > 0L -> rawPerPeriod
                        rawTotal > 0L -> ((rawTotal + totalPeriods / 2) / totalPeriods).coerceAtLeast(1L)
                        else -> 1000L
                    }
                    val totalAmount = if (rawTotal > 0L) rawTotal else amountPerPeriod * totalPeriods

                    add(
                        ExtractedInstallmentDraft(
                            draftId = "draft_${UUID.randomUUID().toString().take(8)}",
                            selected = true,
                            itemName = itemName.take(120),
                            bankName = bankName.take(60),
                            totalAmount = totalAmount.coerceIn(1L, 100_000_000L),
                            totalPeriods = totalPeriods,
                            remainingPeriods = remainingPeriods,
                            amountPerPeriod = amountPerPeriod.coerceIn(0L, 100_000_000L),
                            billingDay = obj.optInt("billingDay", 15).coerceIn(1, 31),
                            purchaseDate = obj.optString("purchaseDate", todayStr).ifBlank { todayStr }.take(20),
                            category = InstallmentCategory.fromRaw(obj.optString("category", "OTHER")),
                            notes = obj.optString("notes", "").take(500)
                        )
                    )
                }
            }
        }

        return DocumentAnalysisResult(
            fileName = fileName,
            documentTitle = root.optString("documentTitle", fileName).ifBlank { fileName },
            documentType = root.optString("documentType", "帳單文件"),
            summary = root.optString("summary", ""),
            keyHighlights = highlights,
            suggestedQuestions = questions,
            extractedInstallments = drafts
        )
    }

    /**
     * 從 OOXML 壓縮封包（.docx / .xlsx / .pptx）擷取可讀文字，零第三方依賴。
     */
    private fun extractTextFromOfficeZip(bytes: ByteArray): String {
        val sb = StringBuilder()
        val xmlTagRegex = Regex("<[^>]+>")
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name.lowercase(Locale.US)
                    val isContentXml = name.endsWith(".xml") && (
                        name.startsWith("word/document") ||
                            name.startsWith("xl/sharedstrings") ||
                            name.startsWith("xl/worksheets/sheet") ||
                            name.startsWith("ppt/slides/slide")
                        )
                    if (isContentXml) {
                        val xmlText = zis.readBytes().toString(Charsets.UTF_8)
                        val stripped = xmlText
                            .replace(Regex("</(w:p|row|a:p|si)>"), "\n")
                            .replace(xmlTagRegex, " ")
                            .replace("&amp;", "&")
                            .replace("&lt;", "<")
                            .replace("&gt;", ">")
                            .replace(Regex("[ \\t]+"), " ")
                            .trim()
                        if (stripped.isNotEmpty()) {
                            sb.appendLine(stripped)
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Office XML extraction failed", e)
        }
        return sb.toString()
    }
}
