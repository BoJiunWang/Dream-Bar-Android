package io.github.bojiunwang.dreambar

import android.graphics.Bitmap
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ServerException
import io.github.bojiunwang.dreambar.data.remote.AiFeaturePausedException
import io.github.bojiunwang.dreambar.data.remote.AiTemplateModelRunner
import io.github.bojiunwang.dreambar.data.remote.AiTemplateNotFoundException
import io.github.bojiunwang.dreambar.data.remote.FirebaseAiModelConfigProvider
import io.github.bojiunwang.dreambar.data.remote.FirebaseDreamSpriteAdvisor
import io.github.bojiunwang.dreambar.data.remote.FirebaseStatementAiParser
import io.github.bojiunwang.dreambar.domain.engine.DebtInsightTriggerEngine
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.model.AiModelConfig
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigProvider
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigRefreshResult
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigSnapshot
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigSource
import io.github.bojiunwang.dreambar.domain.model.AiModelFetchStatus
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.RenderedStatementPage
import io.github.bojiunwang.dreambar.domain.model.SpriteInsightLens
import io.github.bojiunwang.dreambar.domain.model.SpriteLedgerSnapshot
import io.github.bojiunwang.dreambar.domain.model.StatementImportErrorReason
import io.github.bojiunwang.dreambar.domain.model.StatementImportException
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / Firebase AI Logic Server Prompt Templates 整合與契約驗證測試
 * 套用模式：Fake Runner (DIP) + Robolectric JVM Test + Dotprompt Contract Audit
 * 原生 API：`org.json.JSONObject`、`android.graphics.Bitmap`、Kotlin Coroutines Test
 *
 * 為什麼這樣設計（Why）：
 * 1. 驗證 `FirebaseDreamSpriteAdvisor` 與 `FirebaseStatementAiParser` 皆正確讀取 `AiModelConfigProvider`
 *    的主／備援 Template ID、送出完整變數契約、在暫時性錯誤／主模板逾時時自動切換備援，且遇到 404 時立即回報。
 * 2. 以與 `firebase-ai-18.3.0` `TemplateGenerativeModel` 完全一致的 `org.json.JSONObject(inputs)` 序列化驗證
 *    `statementPages` 巢狀多模態陣列結構，避免執行期序列化異常。
 * 3. 自動把關 `firebase-prompt-templates/` 目錄下的 4 份 `.prompt` 模板檔皆包含必要 Frontmatter 與變數佔位符。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirebaseServerPromptTemplateTest {

    private class StaticModelConfigProvider(
        private val config: AiModelConfig = AiModelConfig.DEFAULT
    ) : AiModelConfigProvider {
        private val snapshot = AiModelConfigSnapshot(
            config = config,
            source = AiModelConfigSource.REMOTE,
            lastFetchStatus = AiModelFetchStatus.SUCCESS
        )
        override val configSnapshot: StateFlow<AiModelConfigSnapshot> = MutableStateFlow(snapshot)
        override fun currentConfig(): AiModelConfig = config
        override suspend fun refreshNow(): AiModelConfigRefreshResult =
            AiModelConfigRefreshResult(snapshot = snapshot, activatedNewConfig = false)
    }

    /** Firebase AI SDK 的錯誤類別建構子為 internal，測試層透過反射產生真實型別以完整驗證錯誤分類分支。 */
    private fun createServerException(message: String): ServerException {
        val ctor = ServerException::class.java.getDeclaredConstructor(String::class.java, Throwable::class.java)
        ctor.isAccessible = true
        return ctor.newInstance(message, null)
    }

    private fun createQuotaExceededException(message: String): QuotaExceededException {
        val ctor = QuotaExceededException::class.java.getDeclaredConstructor(String::class.java, Throwable::class.java)
        ctor.isAccessible = true
        return ctor.newInstance(message, null)
    }

    private fun sampleSpriteSnapshot(): SpriteLedgerSnapshot = SpriteLedgerSnapshot(
        installmentMonthlyDue = 5_000L,
        installmentRemainingDebt = 25_000L,
        installmentActiveCount = 1,
        installmentPaidOffCount = 1,
        installmentOverallProgress = 0.5f,
        installmentNextMonthFreed = 0L,
        installmentEstimatedPayoffMonth = "2027-05",
        activeInstallments = listOf(
            InstallmentItem(
                id = "inst-1",
                itemName = "MacBook Air",
                bankName = "玉山銀行",
                totalAmount = 60_000L,
                totalPeriods = 12,
                remainingPeriods = 5,
                amountPerPeriod = 5_000L,
                billingDay = 15,
                purchaseDate = "2026-05-01",
                category = "ELECTRONICS"
            )
        ),
        bankSettings = listOf(
            BankSetting(id = "bank-1", bankName = "玉山銀行", statementClosingDay = 10, paymentDueDay = 25)
        ),
        mortgagePortfolio = MortgageAmortizationEngine.calculatePortfolio(
            loans = emptyList(),
            referenceDate = LocalDate.of(2026, 12, 23)
        ),
        incomePortfolio = io.github.bojiunwang.dreambar.domain.engine.IncomeEngine.summarize(
            records = listOf(
                io.github.bojiunwang.dreambar.domain.model.IncomeRecord(
                    id = "inc-1",
                    title = "本業薪資",
                    category = io.github.bojiunwang.dreambar.domain.model.IncomeCategory.SALARY.name,
                    kind = io.github.bojiunwang.dreambar.domain.model.IncomeKind.FIXED_MONTHLY,
                    amount = 60_000L,
                    receivedDate = "2026-12-01"
                )
            ),
            includeBonusInBurdenRatio = false,
            referenceDate = LocalDate.of(2026, 12, 23)
        ),
        language = AppLanguage.ZH_TW,
        todayDate = LocalDate.of(2026, 12, 23)
    )

    private val validSpriteJson = """
        {
          "headline": "玉山分期穩穩前進中！",
          "body": "MacBook Air 已經解鎖一半囉，月支出只佔預算 8.3%，節奏很健康✨",
          "recommendedActionTitle": "維持目前節奏",
          "recommendedActionSubtitle": "下月自由資金充裕",
          "targetRecordType": "INSTALLMENT",
          "targetRecordId": "inst-1"
        }
    """.trimIndent()

    private val validStatementJson = """
        {
          "bankName": "玉山銀行",
          "statementMonth": "2026-12",
          "statementClosingDay": 10,
          "paymentDueDay": 25,
          "items": [
            {
              "merchantName": "星巴克咖啡",
              "kind": "SINGLE",
              "transactionDate": "2026-12-08",
              "amount": 165,
              "suggestedDailyCategory": "FOOD_DRINK",
              "suggestedInstallmentCategory": "OTHER",
              "rawLineNote": ""
            }
          ]
        }
    """.trimIndent()

    @Test
    fun spriteAdvisor_routesPrimaryTemplateAndFailsOverOnTransientError() = runTest {
        val calledTemplates = mutableListOf<String>()
        val capturedInputs = mutableListOf<Map<String, Any>>()
        val runner = AiTemplateModelRunner { templateId, inputs, onChunk ->
            calledTemplates += templateId
            capturedInputs += inputs
            if (templateId == AiModelConfig.DEFAULT_SPRITE_PRIMARY_TEMPLATE_ID) {
                throw createServerException("HTTP 503 Service Unavailable")
            }
            onChunk(validSpriteJson)
            validSpriteJson
        }
        val advisor = FirebaseDreamSpriteAdvisor(
            modelConfigProvider = StaticModelConfigProvider(),
            templateRunner = runner
        )
        val snap = sampleSpriteSnapshot()
        val insight = advisor.generateStructuredInsight(
            snapshot = snap,
            lens = SpriteInsightLens.HOLISTIC_DEEP,
            analysisBundle = DebtInsightTriggerEngine.analyze(snap),
            previousSpeech = null
        )

        assertEquals(
            listOf(
                AiModelConfig.DEFAULT_SPRITE_PRIMARY_TEMPLATE_ID,
                AiModelConfig.DEFAULT_SPRITE_FALLBACK_TEMPLATE_ID
            ),
            calledTemplates
        )
        assertEquals("玉山分期穩穩前進中！", insight.headline)
        assertTrue(capturedInputs.first().containsKey("ledgerDigest"))
        assertTrue(capturedInputs.first().containsKey("voiceStyle"))
        assertTrue(capturedInputs.first().containsKey("priorityTriggers"))
    }

    @Test
    fun spriteAdvisor_failsOverWhenPrimaryTemplateTimesOut() = runTest {
        val calledTemplates = mutableListOf<String>()
        val shortTimeoutConfig = AiModelConfig.DEFAULT.copy(
            primaryTimeoutMs = 500L,
            fallbackTimeoutMs = 5_000L
        )
        val runner = AiTemplateModelRunner { templateId, _, onChunk ->
            calledTemplates += templateId
            if (templateId == shortTimeoutConfig.spritePrimaryTemplateId) {
                delay(2_000L)
            }
            onChunk(validSpriteJson)
            validSpriteJson
        }
        val advisor = FirebaseDreamSpriteAdvisor(
            modelConfigProvider = StaticModelConfigProvider(shortTimeoutConfig),
            templateRunner = runner
        )
        val snap = sampleSpriteSnapshot()
        val insight = advisor.generateStructuredInsight(
            snapshot = snap,
            lens = SpriteInsightLens.DREAM_PROGRESS,
            analysisBundle = DebtInsightTriggerEngine.analyze(snap),
            previousSpeech = null
        )

        assertEquals(
            listOf(
                shortTimeoutConfig.spritePrimaryTemplateId,
                shortTimeoutConfig.spriteFallbackTemplateId
            ),
            calledTemplates
        )
        assertEquals("玉山分期穩穩前進中！", insight.headline)
    }

    @Test
    fun spriteAdvisor_autoDowngradesToBuiltInV1WhenRemoteV2Returns404() = runTest {
        val calledTemplates = mutableListOf<String>()
        val remoteV2Config = AiModelConfig.DEFAULT.copy(
            spritePrimaryTemplateId = "dream-sprite-structured-v2",
            spriteFallbackTemplateId = "dream-sprite-structured-fallback-v2"
        )
        val runner = AiTemplateModelRunner { templateId, _, onChunk ->
            calledTemplates += templateId
            if (templateId.endsWith("-v2")) {
                throw createServerException("HTTP 404 NOT_FOUND: Template '$templateId' does not exist")
            }
            onChunk(validSpriteJson)
            validSpriteJson
        }
        val advisor = FirebaseDreamSpriteAdvisor(
            modelConfigProvider = StaticModelConfigProvider(remoteV2Config),
            templateRunner = runner
        )
        val snap = sampleSpriteSnapshot()
        val insight = advisor.generateStructuredInsight(
            snapshot = snap,
            lens = SpriteInsightLens.HOLISTIC_DEEP,
            analysisBundle = DebtInsightTriggerEngine.analyze(snap),
            previousSpeech = null
        )

        assertEquals(
            listOf(
                "dream-sprite-structured-v2",
                "dream-sprite-structured-fallback-v2",
                AiModelConfig.DEFAULT_SPRITE_PRIMARY_TEMPLATE_ID
            ),
            calledTemplates
        )
        assertEquals("玉山分期穩穩前進中！", insight.headline)
    }

    @Test
    fun spriteAdvisor_throwsTemplateNotFoundWhenAllCandidatesReturn404AndFailsFastOn403() = runTest {
        val notFoundCalls = mutableListOf<String>()
        val notFoundAdvisor = FirebaseDreamSpriteAdvisor(
            modelConfigProvider = StaticModelConfigProvider(),
            templateRunner = AiTemplateModelRunner { templateId, _, _ ->
                notFoundCalls += templateId
                throw createServerException("HTTP 404 NOT_FOUND: Template does not exist")
            }
        )
        val snap = sampleSpriteSnapshot()

        try {
            notFoundAdvisor.generateStructuredInsight(
                snapshot = snap,
                lens = SpriteInsightLens.HOLISTIC_DEEP,
                analysisBundle = DebtInsightTriggerEngine.analyze(snap),
                previousSpeech = null
            )
            fail("Expected AiTemplateNotFoundException")
        } catch (e: AiTemplateNotFoundException) {
            assertEquals(AiModelConfig.DEFAULT_SPRITE_PRIMARY_TEMPLATE_ID, e.templateId)
            // 預設設定僅有去重後的 2 組 v1 候選模板，兩組皆 404 才回報缺模板
            assertEquals(
                listOf(
                    AiModelConfig.DEFAULT_SPRITE_PRIMARY_TEMPLATE_ID,
                    AiModelConfig.DEFAULT_SPRITE_FALLBACK_TEMPLATE_ID
                ),
                notFoundCalls
            )
        }

        // 非暫時性 403 / App Check 錯誤必須在第一次就快速失敗，不重試後續降級鏈
        val authFailCalls = mutableListOf<String>()
        val authFailAdvisor = FirebaseDreamSpriteAdvisor(
            modelConfigProvider = StaticModelConfigProvider(
                AiModelConfig.DEFAULT.copy(spritePrimaryTemplateId = "dream-sprite-structured-v2")
            ),
            templateRunner = AiTemplateModelRunner { templateId, _, _ ->
                authFailCalls += templateId
                throw createServerException("HTTP 403 Forbidden: App Check token invalid")
            }
        )
        try {
            authFailAdvisor.generateStructuredInsight(
                snapshot = snap,
                lens = SpriteInsightLens.HOLISTIC_DEEP,
                analysisBundle = DebtInsightTriggerEngine.analyze(snap),
                previousSpeech = null
            )
            fail("Expected ServerException(403)")
        } catch (_: ServerException) {
            assertEquals(listOf("dream-sprite-structured-v2"), authFailCalls)
        }
    }

    @Test
    fun emergencyKillSwitchesBlockSpriteAndStatementAiWithoutInvokingRunner() = runTest {
        var spriteRunnerCalls = 0
        val pausedSpriteAdvisor = FirebaseDreamSpriteAdvisor(
            modelConfigProvider = StaticModelConfigProvider(
                AiModelConfig.DEFAULT.copy(spriteAiEnabled = false)
            ),
            templateRunner = AiTemplateModelRunner { _, _, _ ->
                spriteRunnerCalls++
                validSpriteJson
            }
        )
        val snap = sampleSpriteSnapshot()
        try {
            pausedSpriteAdvisor.generateStructuredInsight(
                snapshot = snap,
                lens = SpriteInsightLens.HOLISTIC_DEEP,
                analysisBundle = DebtInsightTriggerEngine.analyze(snap),
                previousSpeech = null
            )
            fail("Expected AiFeaturePausedException")
        } catch (e: AiFeaturePausedException) {
            assertEquals("sprite", e.featureName)
            assertEquals(0, spriteRunnerCalls)
        }

        var statementRunnerCalls = 0
        var bitmapEncodeCalls = 0
        val pausedStatementParser = FirebaseStatementAiParser(
            modelConfigProvider = StaticModelConfigProvider(
                AiModelConfig.DEFAULT.copy(statementParserAiEnabled = false)
            ),
            templateRunner = AiTemplateModelRunner { _, _, _ ->
                statementRunnerCalls++
                validStatementJson
            },
            bitmapEncoder = {
                bitmapEncodeCalls++
                "YmFzZTY0"
            }
        )
        val page = RenderedStatementPage(
            pageIndex = 0,
            bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888),
            extractedTextHint = ""
        )
        try {
            pausedStatementParser.parseStatementPages(
                pages = listOf(page),
                knownBanks = emptyList(),
                customDailyCategories = emptyList(),
                customInstallmentCategories = emptyList(),
                isEnglish = false
            )
            fail("Expected StatementImportException(AI_TEMPORARILY_PAUSED)")
        } catch (e: StatementImportException) {
            assertEquals(StatementImportErrorReason.AI_TEMPORARILY_PAUSED, e.reason)
            assertEquals(0, statementRunnerCalls)
            assertEquals(0, bitmapEncodeCalls)
        }
    }

    @Test
    fun statementParser_encodesNestedStatementPagesAndStripsMarkdownJsonFence() = runTest {
        val calledTemplates = mutableListOf<String>()
        var capturedInputs: Map<String, Any>? = null
        val runner = AiTemplateModelRunner { templateId, inputs, _ ->
            calledTemplates += templateId
            capturedInputs = inputs
            "```json\n$validStatementJson\n```"
        }
        val parser = FirebaseStatementAiParser(
            modelConfigProvider = StaticModelConfigProvider(),
            templateRunner = runner,
            bitmapEncoder = { "ZmFrZV9qcGVnX2J5dGVz" }
        )
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val page = RenderedStatementPage(
            pageIndex = 1,
            bitmap = bitmap,
            extractedTextHint = "玉山銀行 12/08 星巴克咖啡 165"
        )

        val parsed = parser.parseStatementPages(
            pages = listOf(page),
            knownBanks = listOf("玉山銀行"),
            customDailyCategories = listOf("咖啡充電"),
            customInstallmentCategories = listOf("攝影器材"),
            isEnglish = false
        )

        assertEquals(listOf(AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID), calledTemplates)
        assertEquals("玉山銀行", parsed.bankName)
        assertEquals("2026-12", parsed.statementMonth)
        assertEquals(1, parsed.items.size)
        assertEquals("星巴克咖啡", parsed.items.first().merchantName)
        assertEquals(165L, parsed.items.first().amount)

        // 驗證與 firebase-ai-18.3.0 TemplateGenerativeModel 相同的 org.json.JSONObject 序列化結果
        val inputs = requireNotNull(capturedInputs)
        val serialized = JSONObject(inputs)
        assertEquals("zh-TW", serialized.getString("language"))
        assertEquals("2", serialized.getString("selectedPageNumbers"))
        val pagesArray = serialized.getJSONArray("statementPages")
        assertEquals(1, pagesArray.length())
        val firstPageJson = pagesArray.getJSONObject(0)
        assertEquals(2, firstPageJson.getInt("pageNumber"))
        assertEquals("image/jpeg", firstPageJson.getString("mimeType"))
        assertEquals("ZmFrZV9qcGVnX2J5dGVz", firstPageJson.getString("imageBase64"))
        assertEquals("玉山銀行 12/08 星巴克咖啡 165", firstPageJson.getString("extractedTextHint"))
    }

    @Test
    fun statementParser_failsOverOnQuotaExceededAndMaps404ToAiTemplateNotFound() = runTest {
        val failoverCalls = mutableListOf<String>()
        val failoverParser = FirebaseStatementAiParser(
            modelConfigProvider = StaticModelConfigProvider(),
            templateRunner = AiTemplateModelRunner { templateId, _, _ ->
                failoverCalls += templateId
                if (templateId == AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID) {
                    throw createQuotaExceededException("429 Quota exceeded")
                }
                validStatementJson
            },
            bitmapEncoder = { "YmFzZTY0" }
        )
        val page = RenderedStatementPage(
            pageIndex = 0,
            bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888),
            extractedTextHint = ""
        )
        val doc = failoverParser.parseStatementPages(
            pages = listOf(page),
            knownBanks = emptyList(),
            customDailyCategories = emptyList(),
            customInstallmentCategories = emptyList(),
            isEnglish = false
        )
        assertNotNull(doc)
        assertEquals(
            listOf(
                AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID,
                AiModelConfig.DEFAULT_STATEMENT_FALLBACK_TEMPLATE_ID
            ),
            failoverCalls
        )

        // 遠端切換至尚未發佈的 v2 帳單模板時，404 自動降級回內建 v1 主模板不中斷
        val v2DowngradeCalls = mutableListOf<String>()
        val v2DowngradeParser = FirebaseStatementAiParser(
            modelConfigProvider = StaticModelConfigProvider(
                AiModelConfig.DEFAULT.copy(
                    statementPrimaryTemplateId = "statement-parser-v2",
                    statementFallbackTemplateId = "statement-parser-fallback-v2"
                )
            ),
            templateRunner = AiTemplateModelRunner { templateId, _, _ ->
                v2DowngradeCalls += templateId
                if (templateId.endsWith("-v2")) {
                    throw createServerException("404 NOT_FOUND template missing")
                }
                validStatementJson
            },
            bitmapEncoder = { "YmFzZTY0" }
        )
        val downgradedDoc = v2DowngradeParser.parseStatementPages(
            pages = listOf(page),
            knownBanks = emptyList(),
            customDailyCategories = emptyList(),
            customInstallmentCategories = emptyList(),
            isEnglish = false
        )
        assertNotNull(downgradedDoc)
        assertEquals(
            listOf(
                "statement-parser-v2",
                "statement-parser-fallback-v2",
                AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID
            ),
            v2DowngradeCalls
        )

        val notFoundCalls = mutableListOf<String>()
        val notFoundParser = FirebaseStatementAiParser(
            modelConfigProvider = StaticModelConfigProvider(),
            templateRunner = AiTemplateModelRunner { templateId, _, _ ->
                notFoundCalls += templateId
                throw createServerException("404 NOT_FOUND template missing")
            },
            bitmapEncoder = { "YmFzZTY0" }
        )
        try {
            notFoundParser.parseStatementPages(
                pages = listOf(page),
                knownBanks = emptyList(),
                customDailyCategories = emptyList(),
                customInstallmentCategories = emptyList(),
                isEnglish = true
            )
            fail("Expected StatementImportException(AI_TEMPLATE_NOT_FOUND)")
        } catch (e: StatementImportException) {
            assertEquals(StatementImportErrorReason.AI_TEMPLATE_NOT_FOUND, e.reason)
            assertEquals(
                listOf(
                    AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID,
                    AiModelConfig.DEFAULT_STATEMENT_FALLBACK_TEMPLATE_ID
                ),
                notFoundCalls
            )
        }
    }

    @Test
    fun firebaseConsoleDotpromptFilesExistAndMatchClientInputContracts() {
        val templatesDir = listOf(
            File("firebase-prompt-templates"),
            File("../firebase-prompt-templates")
        ).firstOrNull { it.isDirectory }
        assertNotNull("firebase-prompt-templates 目錄必須存在", templatesDir)

        val spriteTemplates = listOf(
            "${AiModelConfig.DEFAULT_SPRITE_PRIMARY_TEMPLATE_ID}.prompt",
            "${AiModelConfig.DEFAULT_SPRITE_FALLBACK_TEMPLATE_ID}.prompt"
        )
        spriteTemplates.forEach { fileName ->
            val file = File(templatesDir, fileName)
            assertTrue("缺少小精靈模板檔：$fileName", file.exists())
            val content = file.readText(Charsets.UTF_8)
            assertTrue(content.contains("model:"))
            assertTrue(content.contains("input:"))
            assertTrue(content.contains("output:"))
            assertTrue(content.contains("""{{role "system"}}"""))
            assertTrue(content.contains("""{{role "user"}}"""))
            assertTrue(content.contains("{{ledgerDigest}}"))
            assertTrue(content.contains("{{voiceStyle}}"))
            assertTrue(content.contains("{{priorityTriggers}}"))
            assertTrue(content.contains("{{recentBibleRefs}}"))
            assertTrue("小精靈模板 $fileName 必須支援 DAILY_EXPENSE 焦點類型", content.contains("DAILY_EXPENSE"))
            assertTrue("小精靈模板 $fileName 必須支援 OPEN_DAILY_EXPENSES 互動晶片", content.contains("OPEN_DAILY_EXPENSES"))
        }

        val statementTemplates = listOf(
            "${AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID}.prompt",
            "${AiModelConfig.DEFAULT_STATEMENT_FALLBACK_TEMPLATE_ID}.prompt"
        )
        statementTemplates.forEach { fileName ->
            val file = File(templatesDir, fileName)
            assertTrue("缺少帳單解析模板檔：$fileName", file.exists())
            val content = file.readText(Charsets.UTF_8)
            assertTrue(content.contains("model:"))
            assertTrue(content.contains("input:"))
            assertTrue(content.contains("output:"))
            assertTrue(content.contains("""{{role "system"}}"""))
            assertTrue(content.contains("""{{role "user"}}"""))
            assertTrue(content.contains("{{#each statementPages}}"))
            assertTrue(content.contains("{{media type=mimeType data=imageBase64}}"))
            assertTrue(content.contains("{{allowedDailyCategories}}"))
            assertTrue(content.contains("{{allowedInstallmentCategories}}"))
        }

        assertTrue("缺少 Firebase Console 上架指引 README.md", File(templatesDir, "README.md").exists())

        // 驗證可直接匯入 Firebase Console 的 remoteconfig.template.json 鍵名與預設值與 App 100% 一致
        val remoteConfigFile = File(templatesDir, "remoteconfig.template.json")
        assertTrue("缺少 remoteconfig.template.json", remoteConfigFile.exists())
        val rcRoot = JSONObject(remoteConfigFile.readText(Charsets.UTF_8))
        val groups = rcRoot.getJSONObject("parameterGroups")
        val extractedDefaults = mutableMapOf<String, String>()
        val groupNames = groups.keys()
        while (groupNames.hasNext()) {
            val groupName = groupNames.next()
            val params = groups.getJSONObject(groupName).getJSONObject("parameters")
            val paramKeys = params.keys()
            while (paramKeys.hasNext()) {
                val key = paramKeys.next()
                val paramObj = params.getJSONObject(key)
                extractedDefaults[key] = paramObj.getJSONObject("defaultValue").getString("value")
            }
        }
        assertEquals(FirebaseAiModelConfigProvider.ALL_KEYS, extractedDefaults.keys)
        assertEquals(
            AiModelConfig.DEFAULT_SPRITE_PRIMARY_TEMPLATE_ID,
            extractedDefaults[FirebaseAiModelConfigProvider.KEY_SPRITE_PRIMARY_TEMPLATE_ID]
        )
        assertEquals(
            AiModelConfig.DEFAULT_SPRITE_FALLBACK_TEMPLATE_ID,
            extractedDefaults[FirebaseAiModelConfigProvider.KEY_SPRITE_FALLBACK_TEMPLATE_ID]
        )
        assertEquals(
            AiModelConfig.DEFAULT_STATEMENT_PRIMARY_TEMPLATE_ID,
            extractedDefaults[FirebaseAiModelConfigProvider.KEY_STATEMENT_PRIMARY_TEMPLATE_ID]
        )
        assertEquals(
            AiModelConfig.DEFAULT_STATEMENT_FALLBACK_TEMPLATE_ID,
            extractedDefaults[FirebaseAiModelConfigProvider.KEY_STATEMENT_FALLBACK_TEMPLATE_ID]
        )
        assertEquals(
            AiModelConfig.DEFAULT_PRIMARY_TIMEOUT_MS.toString(),
            extractedDefaults[FirebaseAiModelConfigProvider.KEY_PRIMARY_TIMEOUT_MS]
        )
        assertEquals(
            AiModelConfig.DEFAULT_FALLBACK_TIMEOUT_MS.toString(),
            extractedDefaults[FirebaseAiModelConfigProvider.KEY_FALLBACK_TIMEOUT_MS]
        )
        assertEquals(
            AiModelConfig.DEFAULT_SPRITE_MAX_DAILY_WHISPERS.toString(),
            extractedDefaults[FirebaseAiModelConfigProvider.KEY_SPRITE_MAX_DAILY_WHISPERS]
        )
        assertEquals(
            AiModelConfig.DEFAULT_SPRITE_AI_ENABLED.toString(),
            extractedDefaults[FirebaseAiModelConfigProvider.KEY_SPRITE_AI_ENABLED]
        )
        assertEquals(
            AiModelConfig.DEFAULT_STATEMENT_PARSER_AI_ENABLED.toString(),
            extractedDefaults[FirebaseAiModelConfigProvider.KEY_STATEMENT_PARSER_AI_ENABLED]
        )
    }
}
