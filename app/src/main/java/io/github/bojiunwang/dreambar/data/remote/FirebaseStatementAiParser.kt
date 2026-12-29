package io.github.bojiunwang.dreambar.data.remote

import android.graphics.Bitmap
import android.util.Base64
import io.github.bojiunwang.dreambar.domain.model.AiModelConfig
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigProvider
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.ParsedStatementDocument
import io.github.bojiunwang.dreambar.domain.model.RenderedStatementPage
import io.github.bojiunwang.dreambar.domain.model.StatementAiParser
import io.github.bojiunwang.dreambar.domain.model.StatementImportErrorReason
import io.github.bojiunwang.dreambar.domain.model.StatementImportException
import java.io.ByteArrayOutputStream

/**
 * 檔案層級：Data / Firebase AI Logic Server Prompt Templates 多模態信用卡 PDF 帳單解析實作
 * 套用模式：Adapter Pattern + Multi-Tier Automatic Failover Strategy + Dependency Inversion
 * 原生 API：Firebase AI Logic (`Firebase.ai.templateGenerativeModel()`) + Multimodal Inline Base64 Images
 *
 * 為什麼這樣設計（Why）：
 * 1. 將帳單萃取規則、排除條件與結構化 JSON Output Schema 全面託管於 Firebase Console Server Prompt Templates
 *    （預設主模板 `statement-parser-v1`、備援模板 `statement-parser-fallback-v1`），客戶端僅傳送已渲染頁圖之
 *    JPEG Base64 編碼、原生提取文字輔助與分類清單變數，未來優化辨識準確率免改 code 免發版。
 * 2. 主／備援 Template ID、分段逾時與緊急開關皆由 [AiModelConfigProvider]（Firebase Remote Config）動態提供；
 *    若遠端暫停帳單 AI 解析，立即在編碼前阻斷並回報 [StatementImportErrorReason.AI_TEMPORARILY_PAUSED]；
 *    若遠端新版模板 404 或逾時／429／503，則依序自動降級至遠端備援與內建 `v1` 穩定模板。
 */
private const val TAG = "StatementAiParser"
private const val STATEMENT_JPEG_QUALITY = 82
private const val STATEMENT_IMAGE_MIME_TYPE = "image/jpeg"

class FirebaseStatementAiParser(
    private val modelConfigProvider: AiModelConfigProvider = FirebaseAiModelConfigProvider.shared,
    private val templateRunner: AiTemplateModelRunner = FirebaseAiTemplateModelRunner(),
    private val bitmapEncoder: (Bitmap) -> String = ::encodeBitmapToJpegBase64
) : StatementAiParser {

    override suspend fun parseStatementPages(
        pages: List<RenderedStatementPage>,
        knownBanks: List<String>,
        customDailyCategories: List<String>,
        customInstallmentCategories: List<String>,
        isEnglish: Boolean
    ): ParsedStatementDocument {
        require(pages.isNotEmpty()) { "At least one page is required for AI statement parsing." }

        // 每次解析即時讀取最新生效的 Remote Config 模板路由與緊急開關；關閉時連 Base64 編碼與雲端呼叫都直接略過
        val modelConfig = modelConfigProvider.currentConfig()
        if (!modelConfig.statementParserAiEnabled) {
            throw StatementImportException(StatementImportErrorReason.AI_TEMPORARILY_PAUSED)
        }

        val inputs = buildStatementTemplateInputs(
            pages = pages,
            knownBanks = knownBanks,
            customDailyCategories = customDailyCategories,
            customInstallmentCategories = customInstallmentCategories,
            isEnglish = isEnglish
        )

        val rawJson = try {
            executeTemplateWithFailover(
                tag = TAG,
                runner = templateRunner,
                primaryTemplateId = modelConfig.statementPrimaryTemplateId,
                fallbackTemplateId = modelConfig.statementFallbackTemplateId,
                defaultPrimaryTemplateId = AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID,
                defaultFallbackTemplateId = AiModelConfig.DEFAULT_STATEMENT_FALLBACK_TEMPLATE_ID,
                modelConfig = modelConfig,
                inputs = inputs
            )
        } catch (e: AiTemplateNotFoundException) {
            throw StatementImportException(
                reason = StatementImportErrorReason.AI_TEMPLATE_NOT_FOUND,
                cause = e
            )
        }

        val cleanedJson = stripOptionalMarkdownJsonFence(rawJson)
        val parsed = ParsedStatementDocument.fromJsonString(cleanedJson)
            ?: throw StatementImportException(StatementImportErrorReason.AI_FORMAT_INVALID)
        val combinedHint = pages
            .mapNotNull { it.extractedTextHint.trim().takeIf(String::isNotEmpty) }
            .joinToString("\n")
            .take(8_000)
        return if (combinedHint.isNotEmpty() && parsed.rawExtractedTextHint.isEmpty()) {
            parsed.copy(rawExtractedTextHint = combinedHint)
        } else {
            parsed
        }
    }

    /**
     * 組裝傳送至 Firebase Server Prompt Template（`statement-parser-v1`）的輸入變數 Map。
     *
     * 新手重點：`statementPages` 為物件陣列，每個元素包含 `pageNumber`、`mimeType`、`imageBase64` 與
     * `extractedTextHint`，對應雲端 Dotprompt 模板中的 `{{#each statementPages}}` 與
     * `{{media type=mimeType data=imageBase64}}` 多模態注入語法。
     */
    internal fun buildStatementTemplateInputs(
        pages: List<RenderedStatementPage>,
        knownBanks: List<String>,
        customDailyCategories: List<String>,
        customInstallmentCategories: List<String>,
        isEnglish: Boolean
    ): Map<String, Any> {
        val presetDaily = DailyExpenseCategory.entries.joinToString(", ") {
            "${it.name}(${it.zhLabel}/${it.enLabel})"
        }
        val presetInst = InstallmentCategory.entries.joinToString(", ") {
            "${it.name}(${it.zhLabel}/${it.enLabel})"
        }
        val bankHint = knownBanks
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .takeIf { it.isNotEmpty() }
            ?.joinToString(", ")
            ?: "(none yet)"
        val customDailyHint = customDailyCategories
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .takeIf { it.isNotEmpty() }
            ?.joinToString(", ")
            ?: "(none)"
        val customInstHint = customInstallmentCategories
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .takeIf { it.isNotEmpty() }
            ?.joinToString(", ")
            ?: "(none)"

        val encodedPages: List<Map<String, Any>> = pages.map { page ->
            linkedMapOf(
                "pageNumber" to page.pageNumber,
                "mimeType" to STATEMENT_IMAGE_MIME_TYPE,
                "imageBase64" to bitmapEncoder(page.bitmap),
                "extractedTextHint" to page.extractedTextHint.trim()
            )
        }

        return linkedMapOf(
            "language" to if (isEnglish) "en" else "zh-TW",
            "selectedPageNumbers" to pages.joinToString(", ") { it.pageNumber.toString() },
            "knownBanks" to bankHint,
            "allowedDailyCategories" to presetDaily,
            "customDailyCategories" to customDailyHint,
            "allowedInstallmentCategories" to presetInst,
            "customInstallmentCategories" to customInstHint,
            "statementPages" to encodedPages
        )
    }

    companion object {
        internal fun encodeBitmapToJpegBase64(bitmap: Bitmap): String {
            val output = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, STATEMENT_JPEG_QUALITY, output)
            return Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
        }

        /** 防禦性剝除偶發的 ```json ... ``` 包裝，確保即使雲端模板未鎖定 JSON 格式也能穩定解析。 */
        internal fun stripOptionalMarkdownJsonFence(raw: String): String {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("```")) return trimmed
            val withoutOpening = trimmed
                .removePrefix("```json")
                .removePrefix("```JSON")
                .removePrefix("```")
                .trimStart()
            return withoutOpening.removeSuffix("```").trim()
        }
    }
}
