package io.github.bojiunwang.dreambar.data.remote

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import io.github.bojiunwang.dreambar.domain.model.AiModelConfig
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigProvider
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.ParsedStatementDocument
import io.github.bojiunwang.dreambar.domain.model.RenderedStatementPage
import io.github.bojiunwang.dreambar.domain.model.StatementAiParser
import io.github.bojiunwang.dreambar.domain.model.StatementImportErrorReason
import io.github.bojiunwang.dreambar.domain.model.StatementImportException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

/**
 * 檔案層級：Data / Firebase AI Logic（Gemini 多模態）信用卡 PDF 帳單結構化解析實作
 * 套用模式：Adapter Pattern + Split-Timeout Automatic Failover Strategy
 * 原生 API：Firebase AI Logic (`Firebase.ai`) + Structured Output (`Schema.obj`) + Multimodal Images
 *
 * 為什麼這樣設計（Why）：
 * 1. 將使用者勾選的帳單頁面渲染成清晰頁圖（搭配 Android 15 原生提取文字輔助），送入支援多模態的
 *    Gemini 模型（模型名稱、`ThinkingLevel` 與逾時皆由 [AiModelConfigProvider] / Firebase Remote Config 動態提供；
 *    出廠預設為 `gemini-helium` + `ThinkingLevel.MEDIUM`（25 秒逾時）與自動容錯備援 `gemini-3.5-flash-lite`
 *    + `ThinkingLevel.MINIMAL`（35 秒逾時）），即使面對複雜多欄表格或掃描圖檔也能精準擷取銀行、繳款日與逐筆消費。
 * 2. 透過 `responseMimeType = "application/json"` 與 `responseSchema = Schema.obj(...)` 強制回傳純淨 JSON，
 *    並以 `generateContentStream()` 串流收集結果，無須任何正則剝離或手動 API Key 設定。
 */
private const val TAG = "StatementAiParser"
private const val STATEMENT_MAX_OUTPUT_TOKENS = 8192

private val STMT_TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val STMT_NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val STMT_TRANSIENT_PHRASES = listOf(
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

class FirebaseStatementAiParser(
    private val modelConfigProvider: AiModelConfigProvider = FirebaseAiModelConfigProvider.shared
) : StatementAiParser {

    // 延遲初始化 Firebase.ai，避免於類別建構期過早觸發 Firebase 實例化
    private val aiBackend by lazy { Firebase.ai }

    private fun createStructuredModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = aiBackend.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = buildStatementSchema()
            maxOutputTokens = STATEMENT_MAX_OUTPUT_TOKENS
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content {
            text(systemPrompt)
        }
    )

    private fun buildStatementSchema(): Schema = Schema.obj(
        properties = mapOf(
            "bankName" to Schema.string(
                description = "Issuing bank name detected on the statement (e.g. 玉山銀行, 國泰世華銀行, 中國信託, 台新銀行, 台北富邦, 永豐銀行).",
                nullable = true
            ),
            "statementMonth" to Schema.string(
                description = "Billing statement year-month in YYYY-MM format (convert ROC year by adding 1911).",
                nullable = true
            ),
            "statementClosingDay" to Schema.integer(
                description = "Statement closing day of month (1-31) if printed on the statement.",
                nullable = true
            ),
            "paymentDueDay" to Schema.integer(
                description = "Payment due day of month (1-31) if printed on the statement.",
                nullable = true
            ),
            "items" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "merchantName" to Schema.string("Clean, human-readable merchant or item name without extra whitespace."),
                        "transactionDate" to Schema.string("Transaction date in YYYY-MM-DD format (convert ROC year + 1911)."),
                        "amount" to Schema.integer("Current billed positive TWD integer amount for this line item (for installments, this is THIS period's billed amount)."),
                        "kind" to Schema.enumeration(
                            values = listOf("SINGLE", "INSTALLMENT"),
                            description = "INSTALLMENT if the line shows installment periods such as 3/12, 第3期/共12期, or 分期; otherwise SINGLE."
                        ),
                        "currentPeriod" to Schema.integer(
                            description = "For INSTALLMENT only: current billed period index (e.g. 3 in 3/12).",
                            nullable = true
                        ),
                        "totalPeriods" to Schema.integer(
                            description = "For INSTALLMENT only: total number of periods (e.g. 12 in 3/12).",
                            nullable = true
                        ),
                        "totalInstallmentAmount" to Schema.integer(
                            description = "For INSTALLMENT only: original total installment principal if printed on the statement, else null.",
                            nullable = true
                        ),
                        "suggestedDailyCategory" to Schema.string(
                            description = "Best matching daily expense category code from the allowed list (e.g. FOOD, TRANSPORT, GROCERIES, SHOPPING, ENTERTAINMENT, HEALTH, HOUSING_BILLS, LEARNING, OTHER, or user's custom category)."
                        ),
                        "suggestedInstallmentCategory" to Schema.string(
                            description = "Best matching installment category code from the allowed list (ELECTRONICS, APPLIANCES, TRAVEL, INSURANCE_MEDICAL, EDUCATION, SHOPPING, OTHER, or user's custom category)."
                        ),
                        "rawLineNote" to Schema.string(
                            description = "Optional concise note such as foreign currency detail, card last-4 digits, or original installment notation.",
                            nullable = true
                        )
                    ),
                    optionalProperties = listOf(
                        "currentPeriod",
                        "totalPeriods",
                        "totalInstallmentAmount",
                        "rawLineNote"
                    )
                ),
                description = "All real purchase and installment charge items found on the selected pages."
            ),
            "warnings" to Schema.array(
                items = Schema.string("Short friendly warning if a page was blurry, lacked transaction rows, or contained ambiguous dates/amounts."),
                description = "Optional warnings for the user in their UI language."
            )
        ),
        optionalProperties = listOf(
            "bankName",
            "statementMonth",
            "statementClosingDay",
            "paymentDueDay",
            "warnings"
        )
    )

    override suspend fun parseStatementPages(
        pages: List<RenderedStatementPage>,
        knownBanks: List<String>,
        customDailyCategories: List<String>,
        customInstallmentCategories: List<String>,
        isEnglish: Boolean
    ): ParsedStatementDocument {
        require(pages.isNotEmpty()) { "At least one page is required for AI statement parsing." }

        val systemPrompt = buildSystemInstruction(
            knownBanks = knownBanks,
            customDailyCategories = customDailyCategories,
            customInstallmentCategories = customInstallmentCategories,
            isEnglish = isEnglish
        )

        // 每次解析即時讀取最新生效的 Remote Config 模型設定，確保雲端切換後立即套用
        val modelConfig = modelConfigProvider.currentConfig()
        val primaryModel = createStructuredModel(
            modelName = modelConfig.primaryModel,
            level = modelConfig.primaryThinkingLevel.toFirebaseThinkingLevel(),
            systemPrompt = systemPrompt
        )
        val fallbackModel = createStructuredModel(
            modelName = modelConfig.fallbackModel,
            level = modelConfig.fallbackThinkingLevel.toFirebaseThinkingLevel(),
            systemPrompt = systemPrompt
        )

        val multimodalPrompt = content {
            text(
                buildString {
                    appendLine("Extract the issuing bank metadata and every real purchase/installment charge from these credit card statement page(s).")
                    appendLine("Selected page numbers: ${pages.joinToString(", ") { it.pageNumber.toString() }}")
                    appendLine("Strictly ignore non-charge summary rows (previous balance, auto-debit payments, cashback/points rebates, negative refunds, total due rows, promotional text).")
                }
            )
            pages.forEach { page ->
                text("=== Statement Page ${page.pageNumber} ===")
                image(page.bitmap)
                if (page.extractedTextHint.isNotBlank()) {
                    text("Native extracted text hint for Page ${page.pageNumber}:\n${page.extractedTextHint}")
                }
            }
        }

        val rawJson = runWithFallback(
            primary = primaryModel,
            fallback = fallbackModel,
            modelConfig = modelConfig
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(multimodalPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        return ParsedStatementDocument.fromJsonString(rawJson)
            ?: throw StatementImportException(StatementImportErrorReason.AI_FORMAT_INVALID)
    }

    private fun buildSystemInstruction(
        knownBanks: List<String>,
        customDailyCategories: List<String>,
        customInstallmentCategories: List<String>,
        isEnglish: Boolean
    ): String {
        val presetDaily = DailyExpenseCategory.entries.joinToString(", ") { "${it.name}(${it.zhLabel}/${it.enLabel})" }
        val presetInst = InstallmentCategory.entries.joinToString(", ") { "${it.name}(${it.zhLabel}/${it.enLabel})" }
        val bankHint = knownBanks.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "(none yet)"
        val customDailyHint = customDailyCategories.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "(none)"
        val customInstHint = customInstallmentCategories.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "(none)"
        val langLabel = if (isEnglish) "English" else "Traditional Chinese (繁體中文)"

        return buildString {
            appendLine("You are an expert credit card statement extraction engine for Taiwan and international statements.")
            appendLine("Return strictly valid JSON matching the provided schema.")
            appendLine("Extraction rules:")
            appendLine("1. Identify bankName, statementMonth (YYYY-MM), statementClosingDay (1-31), and paymentDueDay (1-31) if visible on any page. Convert ROC years (e.g. 115年 -> 2026).")
            appendLine("2. Extract ONLY positive purchase charges and installment billed rows. DO NOT include: 上期應繳總額/前期結欠, 銀行扣款/自動扣繳/已繳款, 現金回饋/點數折抵/刷卡金折抵/負數退款, 本期應繳總額/小計/合計, 循環利率說明或廣告文字.")
            appendLine("3. Detect installments accurately: look for period markers like '3/12', '03/12', '第3期/共12期', '分期', '特店分期', or installment tables. Set kind='INSTALLMENT', currentPeriod, totalPeriods, amount = current period billed TWD amount, and totalInstallmentAmount if shown.")
            appendLine("4. For normal one-time purchases (including subscriptions, Uber, dining, convenience stores, utilities), set kind='SINGLE' and leave currentPeriod/totalPeriods null.")
            appendLine("5. Keep merchantName clean and concise (strip meaningless terminal IDs or repeated bank prefixes when obvious, while keeping recognizable brand names).")
            appendLine("6. Existing user bank names for reference (if the statement matches one, prefer the exact bank name): $bankHint")
            appendLine("7. Allowed daily expense categories: $presetDaily. User custom daily categories: $customDailyHint")
            appendLine("8. Allowed installment categories: $presetInst. User custom installment categories: $customInstHint")
            appendLine("9. Write any warnings in $langLabel with a warm, helpful tone.")
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message ||
                "appcheck" in message ||
                "recaptcha" in message ||
                STMT_NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)
            ) {
                return false
            }
            return STMT_TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                STMT_TRANSIENT_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        modelConfig: AiModelConfig,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(modelConfig.primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary statement model (${modelConfig.primaryModel}) timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary statement model (${modelConfig.primaryModel}) hit transient error; falling back", e)
        }
        return withTimeout(modelConfig.fallbackTimeoutMs) { block(fallback) }
    }
}
