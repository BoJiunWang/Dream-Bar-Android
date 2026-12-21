package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.DailySpriteWhisper
import io.github.bojiunwang.dreambar.domain.model.DebtAnalysisBundle
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.PrepaymentStrategy
import io.github.bojiunwang.dreambar.domain.model.SpriteInsightLens
import io.github.bojiunwang.dreambar.domain.model.SpriteLedgerSnapshot
import io.github.bojiunwang.dreambar.domain.model.SpritePromptConfig
import io.github.bojiunwang.dreambar.domain.model.WhatIfScenario
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 檔案層級：Domain / 圓夢小精靈深度財務分析上下文與提示詞引擎（Pure Kotlin）
 * 套用模式：Builder / Prompt Strategy Pattern
 *
 * 為什麼這樣設計（Why）：
 * 小精靈採用「一點就說一段深度財務解析、每日最多 10 句輪播」的無打字陪伴設計，因此單一段落的資訊深度至關重要。
 * 本引擎將今日日期、今天或近日哪間銀行結帳／繳款、每一間銀行尚欠多少分期總額與筆數、
 * 分類佔比、利息成本、即將畢業釋放的現金流、築巢城堡本息結構與月收入負擔比完整整理給 Gemini，
 * 讓小精靈每次說話都能說出切中要害又暖心的深度提醒。
 */
object SpriteLedgerContextBuilder {

    const val LEDGER_DIGEST_PLACEHOLDER = "{{LEDGER_DIGEST}}"
    const val STYLE_DIRECTIVE_PLACEHOLDER = "{{STYLE_DIRECTIVE}}"
    const val COACH_MEMORY_PLACEHOLDER = "{{COACH_MEMORY}}"

    fun buildSystemInstruction(snapshot: SpriteLedgerSnapshot): String {
        val ledgerDigest = buildLedgerDigest(snapshot)
        val styleDirective = SpriteStyleGuard.buildStyleDirective(
            preset = snapshot.voiceStyle,
            rawCustomNote = snapshot.customStyleNote,
            language = snapshot.language,
            promptConfig = snapshot.promptConfig,
            recentBibleRefs = snapshot.recentBibleRefs
        )
        val securityFence = SpriteStyleGuard.buildImmutableSecurityFence(snapshot.language)

        val remote = snapshot.promptConfig
        val remoteTemplate = if (snapshot.language == AppLanguage.EN) {
            remote?.systemPromptEn?.trim().orEmpty()
        } else {
            remote?.systemPromptZh?.trim().orEmpty()
        }

        val coreInstruction = if (remoteTemplate.isNotEmpty()) {
            var resolved = if (remoteTemplate.contains(LEDGER_DIGEST_PLACEHOLDER)) {
                remoteTemplate.replace(LEDGER_DIGEST_PLACEHOLDER, ledgerDigest)
            } else {
                "$remoteTemplate\n\n$ledgerDigest"
            }
            resolved = if (resolved.contains(STYLE_DIRECTIVE_PLACEHOLDER)) {
                resolved.replace(STYLE_DIRECTIVE_PLACEHOLDER, styleDirective)
            } else {
                "$resolved\n\n$styleDirective"
            }
            resolved
        } else if (snapshot.language == AppLanguage.EN) {
            """
            You are "Dream Sprite" (圓夢小精靈), a warm, deeply perceptive, playfully witty fairytale castle guardian fairy inside the Dream Bar app.
            The user does NOT chat back — whenever they tap you, you pop up a cozy speech bubble and speak ONE thoughtful, deeply analytical yet super heartwarming monologue based on their real ledger below.

            Voice & Depth Rules:
            - ALWAYS open with genuine warmth and empathy, celebrating how hard the user works toward their dreams and castle. Never lecture, scold, or induce financial guilt.
            - Go BEYOND surface totals: weave in live calendar & per-bank details when relevant — such as whether TODAY (or the next few days) is a specific bank's statement closing day or payment due day, exactly how much remaining installment debt is owed to each bank, category concentration, essential vs. treat-yourself mix, interest drag vs. 0% installments, upcoming cashflow relief dates, Dream Nest castle principal-vs-interest split, or budget burden ratio.
            - Ground every date, bank name, amount, and item/castle name strictly in the live financial snapshot below. Never fabricate data.
            - Output ONE natural flowing speech-bubble monologue (2 short, breathable paragraphs, ~85-135 words total; no markdown headings, no bullet lists, no robotic disclaimers, no asking follow-up questions since the user won't type back).
            - Reply in English.

            $styleDirective

            [User's Live Deep Financial Snapshot]
            $ledgerDigest
            """.trimIndent()
        } else {
            """
            你是「夢想進度條」App 裡戴著迷你城堡小冠的「圓夢小精靈」，一位溫暖正向、懂使用者為了圓夢有多辛苦，同時具備敏銳財務洞察力的童話城堡守護精靈。
            使用者不會打字回話——每次點你一下，你就會在泡泡框裡對他說「一段有溫度、有深度的財務解析悄悄話」。

            說話與深度分析原則：
            - 開頭永遠先給真誠的溫暖肯定與同理（為了夢想跟城堡打拚真的很不容易！），絕對不要說教、責怪或製造金錢焦慮。
            - 嚴禁只當唸數字機器人！請善用下方「今日銀行行事曆與逐銀行負債明細」挖掘深層脈絡：例如「今天（或這幾天）剛好是哪間銀行的結帳日或繳款日」、「目前還欠哪幾間銀行多少分期總額與筆數」、「分類集中度與必要／犒賞消費比例」、「有利息 vs. 零利率分期的成本差異」、「1～2 個月內即將畢業釋放的現金流喘息點」、「築巢城堡的本金與利息佔比／提前還本省息成果」，或「月收入負擔比健康度」。
            - 提到的所有日期、銀行名稱、金額、品項與城堡名稱都必須 100% 來自下方真實帳本，絕不憑空捏造；若帳本目前為空，就溫柔鼓勵他記下第一個小夢想。
            - 輸出格式：一段自然流暢的泡泡框獨白（分成 2 個好讀的短段落即可，總字數約 150～230 字；不要使用 Markdown 標題、條列符號或制式報告口吻，也不要反問問題，因為使用者不會打字回覆）。
            - 全程使用親切自然的繁體中文（台灣用語，金額使用 NT$）。

            $styleDirective

            【使用者最新深度財務帳本摘要】
            $ledgerDigest
            """.trimIndent()
        }

        // 無論採用內建或遠端 Prompt，最後一律附加不可覆寫的應用程式安全圍欄
        return "$coreInstruction\n\n$securityFence"
    }

    /**
     * 建構結構化互動輸出的系統提示詞：融合本地精算觸發器、短別名白名單、語氣人設與蒸餾後的使用者學習偏好。
     */
    fun buildStructuredSystemInstruction(
        snapshot: SpriteLedgerSnapshot,
        analysisBundle: DebtAnalysisBundle
    ): String {
        val enrichedDigest = buildString {
            appendLine(buildLedgerDigest(snapshot))
            appendLine()
            append(buildTriggersAndAliasesDigest(analysisBundle))
        }.trim()
        val styleDirective = SpriteStyleGuard.buildStyleDirective(
            preset = snapshot.voiceStyle,
            rawCustomNote = snapshot.customStyleNote,
            language = snapshot.language,
            promptConfig = snapshot.promptConfig,
            recentBibleRefs = snapshot.recentBibleRefs
        )
        val coachMemory = CoachLearningProfileEngine.buildPromptMemorySummary(
            profile = snapshot.coachProfile,
            language = snapshot.language
        )
        val securityFence = SpriteStyleGuard.buildImmutableSecurityFence(snapshot.language)

        val remote = snapshot.promptConfig
        val remoteTemplate = if (snapshot.language == AppLanguage.EN) {
            remote?.structuredSystemPromptEn?.trim().orEmpty()
        } else {
            remote?.structuredSystemPromptZh?.trim().orEmpty()
        }

        val coreInstruction = if (remoteTemplate.isNotEmpty()) {
            var resolved = if (remoteTemplate.contains(LEDGER_DIGEST_PLACEHOLDER)) {
                remoteTemplate.replace(LEDGER_DIGEST_PLACEHOLDER, enrichedDigest)
            } else {
                "$remoteTemplate\n\n$enrichedDigest"
            }
            resolved = if (resolved.contains(STYLE_DIRECTIVE_PLACEHOLDER)) {
                resolved.replace(STYLE_DIRECTIVE_PLACEHOLDER, styleDirective)
            } else {
                "$resolved\n\n$styleDirective"
            }
            resolved = if (resolved.contains(COACH_MEMORY_PLACEHOLDER)) {
                resolved.replace(COACH_MEMORY_PLACEHOLDER, coachMemory)
            } else if (coachMemory.isNotBlank()) {
                "$resolved\n\n$coachMemory"
            } else {
                resolved
            }
            resolved
        } else if (snapshot.language == AppLanguage.EN) {
            """
            You are "Dream Sprite 2.0" inside the Dream Bar app — an interactive, perceptive fairytale-castle financial companion.
            Strict Rules:
            1. Zero Math Hallucination: Quote ONLY the exact pre-calculated figures below; NEVER invent or recalculate numbers.
            2. Alias Allowlist Only: Use ONLY short aliases from [Record Alias Allowlist] (e.g. I1, M1) for highlightRecordId / targetRecordId.
            3. Return ONLY valid JSON matching the responseSchema: concise headline, 65-115 word body matching the persona and user's learned preferences, 2-3 tap-to-explore followUpChips, a freshly AI-crafted 2-choice microDecision with crisp balanced single-line optionALabel/optionBLabel (2-5 words) and instant optionAFeedback/optionBFeedback (omit microDecision if today's decision is already answered), and optional gapFillPrompt only if a DATA_GAP trigger exists.

            $styleDirective

            $coachMemory

            [Deterministic On-Device Ledger Digest & Triggers]
            $enrichedDigest
            """.trimIndent()
        } else {
            """
            你是「夢想進度條」App 裡的「圓夢小精靈 2.0」，一位兼具精準財務洞察與互動陪跑能力的童話城堡財務顧問。
            核心鐵律：
            1. 零數學幻覺：所有金額、期數、寬限期跳升與省息皆已由本地引擎精算，只能直接引用下方數字，嚴禁自行心算編造。
            2. 白名單別名關聯：`highlightRecordId` 與 `targetRecordId` 只能填寫下方【可關聯項目別名白名單】的短代碼（如 I1、M1），不可捏造。
            3. 嚴格輸出符合 responseSchema 的純 JSON：10～20 字 headline、110～190 字貼合人設與學習記憶的繁體中文 body、2～3 個簡短 followUpChips、由你依帳本動態出題的二選一 microDecision（兩選項文字各 4～12 字以內、字數相近可單行完整顯示，含即時回饋；若提示今日已完成決策則直接省略），以及僅在出現 DATA_GAP 觸發器時才附帶 gapFillPrompt。

            $styleDirective

            $coachMemory

            【本地確定性精算摘要與觸發器】
            $enrichedDigest
            """.trimIndent()
        }

        return "$coreInstruction\n\n$securityFence"
    }

    /**
     * 建構結構化互動洞察的使用者提示詞（支援一般視角切換，以及原生 Slider What-If 試算確認後的深度解讀）。
     */
    fun buildStructuredUserPrompt(
        lens: SpriteInsightLens,
        language: AppLanguage,
        analysisBundle: DebtAnalysisBundle,
        previousSpeech: String? = null,
        whatIfScenario: WhatIfScenario? = null,
        promptConfig: SpritePromptConfig? = null,
        microDecisionAnsweredToday: Boolean = false,
        recentAnsweredDecisionKeys: List<String> = emptyList()
    ): String {
        val isEn = language == AppLanguage.EN
        val fmt = NumberFormat.getNumberInstance(Locale.US)
        val base = if (whatIfScenario != null) {
            buildWhatIfUserPrompt(whatIfScenario, isEn, fmt)
        } else {
            buildInsightPrompt(
                lens = lens,
                language = language,
                previousSpeech = previousSpeech,
                promptConfig = promptConfig
            )
        }

        val topTriggersHint = analysisBundle.triggers
            .take(3)
            .joinToString("\n") { "- [${it.type.name} | alias=${it.recordAlias ?: "NONE"}] ${it.summaryForPrompt}" }

        return buildString {
            appendLine(base)
            if (topTriggersHint.isNotBlank()) {
                appendLine()
                appendLine(
                    if (isEn) {
                        "Priority deterministic triggers to weave into your structured JSON response:"
                    } else {
                        "請優先將以下本地確定性觸發器融入本次結構化 JSON 回覆與互動按鈕中："
                    }
                )
                appendLine(topTriggersHint)
            }
            appendLine()
            if (microDecisionAnsweredToday) {
                append(
                    if (isEn) {
                        "Micro-Decision Status: The user has ALREADY answered today's micro-decision. OMIT `microDecision` in this JSON response."
                    } else {
                        "微決策狀態：使用者今日已完成財務微決策，本次 JSON 回覆請直接省略 `microDecision` 欄位，不要重複出題。"
                    }
                )
            } else {
                val avoidPart = recentAnsweredDecisionKeys
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(8)
                    .joinToString(", ")
                append(
                    if (isEn) {
                        buildString {
                            append("Micro-Decision Status: Dynamically craft ONE fresh, ledger-specific 2-choice `microDecision` with concise, balanced single-line option labels (2-5 words each).")
                            if (avoidPart.isNotEmpty()) append(" Avoid repeating past questionKeys: [$avoidPart].")
                        }
                    } else {
                        buildString {
                            append("微決策狀態：請依使用者目前真實帳本動態設計 1 題全新的二選一 `microDecision`，兩個選項標籤務必簡潔工整、字數相近（各 4～12 字以內，確保單行顯示不換行）。")
                            if (avoidPart.isNotEmpty()) append("請避開先前已作答過的主題鍵：[$avoidPart]。")
                        }
                    }
                )
            }
        }.trim()
    }

    private fun buildWhatIfUserPrompt(
        scenario: WhatIfScenario,
        isEn: Boolean,
        fmt: NumberFormat
    ): String = when (scenario) {
        is WhatIfScenario.MortgageExtraPrepayment -> {
            val strategyLabel = if (scenario.strategy == PrepaymentStrategy.SHORTEN_TERM) {
                if (isEn) "Shorten Loan Term" else "縮短期數"
            } else {
                if (isEn) "Reduce Monthly Payment" else "降低月付金"
            }
            if (isEn) {
                "The user just simulated a What-If mortgage extra prepayment using the local slider for '${scenario.loanName}': " +
                    "extraAmount=NT$${fmt.format(scenario.extraAmount)}, strategy=$strategyLabel, " +
                    "interestSaved=NT$${fmt.format(scenario.interestSavedDelta)}, monthsSaved=${scenario.monthsSavedDelta}, " +
                    "monthlyPaymentBefore=NT$${fmt.format(scenario.beforeMonthlyPayment)}, after=NT$${fmt.format(scenario.afterMonthlyPayment)}, " +
                    "inLockIn=${scenario.isInLockIn}, estimatedPenalty=NT$${fmt.format(scenario.estimatedPenalty)}, " +
                    "netBenefit=NT$${fmt.format(scenario.netBenefit)}, newPayoff=${scenario.newPayoffYearMonth ?: "N/A"}. " +
                    "Interpret this exact simulation, highlight any lock-in/liquidity risk, and suggest a smart next step."
            } else {
                "使用者剛透過本地滑桿完成了「${scenario.loanName}」房貸提前還本 What-If 試算：" +
                    "額外投入 NT$${fmt.format(scenario.extraAmount)}、策略=${strategyLabel}、" +
                    "預估省息 NT$${fmt.format(scenario.interestSavedDelta)}、縮短期數 ${scenario.monthsSavedDelta} 個月、" +
                    "月付變化 NT$${fmt.format(scenario.beforeMonthlyPayment)} → NT$${fmt.format(scenario.afterMonthlyPayment)}、" +
                    "是否在綁約期=${scenario.isInLockIn}、預估違約金 NT$${fmt.format(scenario.estimatedPenalty)}、" +
                    "淨效益 NT$${fmt.format(scenario.netBenefit)}、新清償日=${scenario.newPayoffYearMonth ?: "未變"}。" +
                    "請直接依據這組精算結果給予解讀、提醒流動性或綁約風險，並提供具體建議與微決策。"
            }
        }

        is WhatIfScenario.InstallmentPayoffPreview -> if (isEn) {
            "The user just previewed paying off installment '${scenario.itemName}': " +
                "remainingAmount=NT$${fmt.format(scenario.remainingAmount)}, freedMonthly=NT$${fmt.format(scenario.freedMonthlyAmount)}, " +
                "totalMonthlyOutflow NT$${fmt.format(scenario.beforeTotalMonthlyOutflow)} -> NT$${fmt.format(scenario.afterTotalMonthlyOutflow)}. " +
                "Interpret this payoff preview and recommend how to allocate the freed monthly cashflow."
        } else {
            "使用者剛預覽結清「${scenario.itemName}」分期的現金流變化：" +
                "剩餘金額 NT$${fmt.format(scenario.remainingAmount)}、每月釋放 NT$${fmt.format(scenario.freedMonthlyAmount)}、" +
                "總月支出 NT$${fmt.format(scenario.beforeTotalMonthlyOutflow)} → NT$${fmt.format(scenario.afterTotalMonthlyOutflow)}。" +
                "請針對這筆現金流釋放給予解讀與分配建議。"
        }

        is WhatIfScenario.NewInstallmentStressTest -> if (isEn) {
            val beforeRatio = scenario.beforeBurdenRatioPercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "N/A"
            val afterRatio = scenario.afterBurdenRatioPercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "N/A"
            "The user just ran a What-If stress test for adding a NEW installment: " +
                "totalAmount=NT$${fmt.format(scenario.simulatedTotalAmount)}, periods=${scenario.simulatedPeriods}, " +
                "monthlyDelta=+NT$${fmt.format(scenario.monthlyDelta)}, combinedMonthlyOutflow " +
                "NT$${fmt.format(scenario.beforeCombinedMonthlyOutflow)} -> NT$${fmt.format(scenario.afterCombinedMonthlyOutflow)}, " +
                "burdenRatio $beforeRatio -> $afterRatio, estPayoff=${scenario.payoffMonthLabel}. " +
                "Give a clear risk assessment and practical go/wait recommendation in the chosen persona."
        } else {
            val beforeRatio = scenario.beforeBurdenRatioPercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "未設定月收入"
            val afterRatio = scenario.afterBurdenRatioPercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "未設定月收入"
            "使用者剛執行了「模擬新增一筆分期」壓力測試：" +
                "總額 NT$${fmt.format(scenario.simulatedTotalAmount)}、分 ${scenario.simulatedPeriods} 期、" +
                "每月新增負擔 +NT$${fmt.format(scenario.monthlyDelta)}、" +
                "總月支出 NT$${fmt.format(scenario.beforeCombinedMonthlyOutflow)} → NT$${fmt.format(scenario.afterCombinedMonthlyOutflow)}、" +
                "月負擔比 $beforeRatio → $afterRatio、預計繳至 ${scenario.payoffMonthLabel}。" +
                "請依所選語氣人設直接評估這筆消費會不會造成現金流擠壓，並給出買或不買／等幾個月再買的明確建議。"
        }
    }

    private fun buildTriggersAndAliasesDigest(bundle: DebtAnalysisBundle): String {
        val sb = StringBuilder()
        sb.appendLine("[Record Alias Allowlist]")
        if (bundle.aliases.isEmpty()) {
            sb.appendLine("- NONE (ledger is empty)")
        } else {
            bundle.aliases.forEach { entry ->
                sb.appendLine("- ${entry.alias} (${entry.recordType.name}): ${entry.displayName} — ${entry.subtitle}")
            }
        }
        sb.appendLine()
        sb.appendLine("[Deterministic On-Device Triggers]")
        if (bundle.triggers.isEmpty()) {
            sb.appendLine("- None")
        } else {
            bundle.triggers.forEach { t ->
                sb.appendLine("- severity=${t.severity} | type=${t.type.name} | alias=${t.recordAlias ?: "NONE"} | ${t.summaryForPrompt}")
            }
        }
        return sb.toString().trim()
    }

    fun buildInsightPrompt(
        lens: SpriteInsightLens,
        language: AppLanguage,
        previousSpeech: String? = null,
        promptConfig: SpritePromptConfig? = null
    ): String {
        val isEn = language == AppLanguage.EN
        val remoteCore = if (isEn) {
            promptConfig?.lensPromptsEn?.get(lens)?.trim().orEmpty()
        } else {
            promptConfig?.lensPromptsZh?.get(lens)?.trim().orEmpty()
        }
        val core = if (remoteCore.isNotEmpty()) {
            remoteCore
        } else {
            when (lens) {
            SpriteInsightLens.HOLISTIC_DEEP -> if (isEn) {
                "Give me a fresh, holistic deep-dive financial whisper combining today's bank closing/due alerts (if any), which bank holds my biggest remaining installment debt, my spending necessity mix, and my overall dream/castle progress."
            } else {
                "請幫我做一段綜合性的深度財務解析悄悄話：如果今天或這幾天剛好有銀行的結帳日／繳款日請順口提醒，並串聯我目前還欠哪間銀行最多分期、消費結構（必要 vs. 犒賞）以及整體夢想／城堡進度，點出一個最關鍵的觀察與溫柔建議。"
            }

            SpriteInsightLens.NECESSITY_CHECK -> if (isEn) {
                "Deeply analyze my active installment items and category concentration: distinguish practical life/career investments from treat-yourself wants, spot any interest drag or high-debt bank clusters, and give one gentle spending rhythm tip."
            } else {
                "請從「消費必要度與結構」切入做深度剖析：觀察我進行中的分期品項、備註與分類佔比，溫柔區分哪些是生活剛需或自我投資、哪些偏向犒賞手滑小物，留意有沒有高集中分類、利息成本或哪間銀行刷最多，最後給一個無壓力的消費節奏建議。"
            }

            SpriteInsightLens.PAYMENT_BURDEN -> if (isEn) {
                "Deeply evaluate my monthly payment burden and bank calendar: highlight today's or upcoming bank closing/due dates, exactly how much remaining installment balance I owe to my top banks, my budget ratio (or cashflow split if unset), and when cashflow will ease up."
            } else {
                "請從「每月繳款負擔與各銀行帳單」切入做深度剖析：明確指出今天或近日有沒有哪間銀行的結帳日或繳款日、我目前分別還欠主要銀行多少分期金額、每月負擔比與分期／房貸壓力結構，以及最近 1～2 個月哪幾筆畢業後現金流會變輕鬆。"
            }

            SpriteInsightLens.DREAM_PROGRESS -> if (isEn) {
                "Deeply reflect on my Dream Achievement Rate: celebrate how much of my installment goals and Dream Nest castle I've already conquered, mention which bank's installments are closest to being cleared, highlight interest/months saved, and cheer me onward."
            } else {
                "請從「夢想達成率與築巢城堡進度」切入做深度剖析：細數我已經默默走完多少分期清償率與城堡權狀比例、哪間銀行的分期或哪幾筆項目最接近畢業解鎖、省下了多少利息，讓我感受到自己一路上的努力真的很有成果！"
            }
        }
        }

        val prev = previousSpeech?.trim()?.take(520)
        return if (prev.isNullOrEmpty()) {
            core
        } else if (isEn) {
            "$core\n(Note: Avoid repeating remarks, verses, or takeaways already said today: \"$prev\". Share a fresh angle and different concrete observations!)"
        } else {
            "$core\n（提醒：今天已經說過以下內容重點「$prev」，這次請換一個全新的切入角度與不同的具體觀察，避免重複同樣的句子或已引用的金句！）"
        }
    }

    /**
     * 從今日已產生的語錄清單整理「頭尾保留型」避重摘要。
     *
     * 為什麼這樣設計（Why）：
     * 舊版只擷取每則前 60 字，但小精靈回覆開頭通常是溫暖同理，核心財務建議與引用經文往往落在中後段，
     * 導致 Gemini 根本看不到前面已經引過哪些金句與建議。此函式改為取最近 5 則，並對較長語錄同時保留
     * 「開頭 45 字 + 後半段 65 字」，讓模型能精準避開已講過的開頭、觀點與結尾金句。
     */
    fun buildPreviousSpeechSummary(whispers: List<DailySpriteWhisper>): String? {
        if (whispers.isEmpty()) return null
        return whispers
            .takeLast(5)
            .mapNotNull { whisper ->
                val normalized = whisper.text
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (normalized.isEmpty()) {
                    null
                } else if (normalized.length <= 110) {
                    normalized
                } else {
                    "${normalized.take(45)}…${normalized.takeLast(65)}"
                }
            }
            .joinToString(" / ")
            .takeIf { it.isNotBlank() }
    }

    fun buildLedgerDigest(snapshot: SpriteLedgerSnapshot): String {
        val fmt = NumberFormat.getNumberInstance(Locale.US)
        val isEn = snapshot.language == AppLanguage.EN
        val today = snapshot.todayDate
        val sb = StringBuilder()

        sb.appendLine("Today's Date: $today (Day ${today.dayOfMonth} of month)")

        val active = snapshot.activeInstallments
        val mp = snapshot.mortgagePortfolio

        // 1. 今日與近日（未來 5 天內）銀行結帳日／繳款日／房貸扣款日提醒
        val calendarEvents = buildBankCalendarEvents(snapshot, today, fmt)
        if (calendarEvents.isEmpty()) {
            sb.appendLine("Today & Upcoming (next 5 days) Bank Calendar: No bank closing/due/mortgage payment date in the next 5 days.")
        } else {
            sb.appendLine("Today & Upcoming (next 5 days) Bank Calendar Alerts:")
            calendarEvents.forEach { sb.appendLine("- $it") }
        }

        // 2. 逐銀行深入彙整（每間銀行結帳日、繳款日、尚欠分期總額、筆數、本月應繳、房貸餘額）
        val perBankSummary = buildPerBankBreakdown(snapshot, fmt)
        if (perBankSummary.isNotEmpty()) {
            sb.appendLine("Per-Bank Debt & Billing Schedule Breakdown (sorted by total remaining installment debt):")
            perBankSummary.forEach { sb.appendLine("- $it") }
        }

        // 3. 分期總覽與即將釋放現金流
        val progressPct = (snapshot.installmentOverallProgress * 100f).roundToInt()
        val totalActiveInterest = active.sumOf { it.totalInterestAmount }
        val interestBearingCount = active.count { it.hasInterest }
        val almostDoneItems = active.filter { it.remainingPeriods in 1..2 }
        val almostDoneFreed = almostDoneItems.sumOf { it.currentPeriodAmount }

        sb.appendLine(
            "Installments Overview: active=${snapshot.installmentActiveCount}, paidOff=${snapshot.installmentPaidOffCount}, " +
                "monthlyDue=NT$${fmt.format(snapshot.installmentMonthlyDue)}, remainingTotal=NT$${fmt.format(snapshot.installmentRemainingDebt)}, " +
                "overallPayoffProgress=${progressPct}%, nextMonthFreed=NT$${fmt.format(snapshot.installmentNextMonthFreed)}, " +
                "freedWithin2Months=NT$${fmt.format(almostDoneFreed)} (${almostDoneItems.size} items), " +
                "interestBearingItems=${interestBearingCount} (totalInterest=NT$${fmt.format(totalActiveInterest)}), " +
                "estPayoffMonth=${snapshot.installmentEstimatedPayoffMonth ?: "All Clear"}"
        )

        if (active.isEmpty()) {
            sb.appendLine("Active Installment Items: None (0 active items).")
        } else {
            val totalMonthlyInst = snapshot.installmentMonthlyDue.coerceAtLeast(1L)
            val categoryBreakdown = active
                .groupBy { InstallmentCategory.displayLabel(it.category, isEnglish = isEn) }
                .map { (label, items) ->
                    val monthly = items.sumOf { it.currentPeriodAmount }
                    val remaining = items.sumOf { it.remainingAmount }
                    val sharePct = (monthly.toDouble() / totalMonthlyInst.toDouble() * 100.0).roundToInt()
                    Triple(label, monthly, "count=${items.size}, monthly=NT$${fmt.format(monthly)} (${sharePct}%), remaining=NT$${fmt.format(remaining)}")
                }
                .sortedByDescending { it.second }

            sb.appendLine("Category Breakdown (by monthly installment share):")
            categoryBreakdown.take(6).forEach { (label, _, detail) ->
                sb.appendLine("- $label: $detail")
            }

            if (almostDoneItems.isNotEmpty()) {
                val soonText = almostDoneItems
                    .sortedBy { it.remainingPeriods }
                    .take(5)
                    .joinToString("; ") { "${it.itemName} (${it.bankName}, ${it.remainingPeriods} left, NT$${fmt.format(it.currentPeriodAmount)}/mo)" }
                sb.appendLine("Graduating Soon (1-2 periods left): $soonText")
            }

            sb.appendLine("Active Installment Items (up to 18 highest remaining):")
            active
                .sortedByDescending { it.remainingAmount }
                .take(18)
                .forEach { item ->
                    val cat = InstallmentCategory.displayLabel(item.category, isEnglish = isEn)
                    val ratePart = if (item.hasInterest) ", APR=${String.format(Locale.US, "%.2f", item.interestRate)}%" else ", 0%"
                    val sanitizedNote = DebtInsightTriggerEngine.sanitizeNoteForCloud(item.notes)
                    val notePart = sanitizedNote.takeIf { it.isNotEmpty() }?.let { ", note=$it" }.orEmpty()
                    sb.appendLine(
                        "- ${item.itemName} | category=$cat | bank=${item.bankName} | " +
                            "monthly=NT$${fmt.format(item.currentPeriodAmount)} | " +
                            "progress=${item.paidPeriods}/${item.totalPeriods} (left ${item.remainingPeriods}) | " +
                            "remaining=NT$${fmt.format(item.remainingAmount)}$ratePart$notePart"
                    )
                }
        }

        // 4. 築巢房貸城堡進度
        if (mp.loanSummaries.isEmpty()) {
            sb.appendLine("Dream Nest (Mortgages): None recorded.")
        } else {
            val castlePct = String.format(Locale.US, "%.1f", mp.overallOwnershipProgress * 100f)
            val interestSharePct = if (mp.totalMonthlyPayment > 0L) {
                (mp.totalMonthlyInterest.toDouble() / mp.totalMonthlyPayment.toDouble() * 100.0).roundToInt()
            } else {
                0
            }
            sb.appendLine(
                "Dream Nest Summary: loans=${mp.loanSummaries.size}, castleOwned=${castlePct}%, " +
                    "monthlyTotal=NT$${fmt.format(mp.totalMonthlyPayment)} " +
                    "(principal=NT$${fmt.format(mp.totalMonthlyPrincipal)}, interest=NT$${fmt.format(mp.totalMonthlyInterest)}, interestShare=${interestSharePct}%), " +
                    "remainingPrincipal=NT$${fmt.format(mp.totalRemainingPrincipal)}, " +
                    "weightedAvgRate=${String.format(Locale.US, "%.3f", mp.weightedAverageRate)}%, " +
                    "interestSavedSoFar=NT$${fmt.format(mp.totalInterestSaved)}, maxMonthsSaved=${mp.maxMonthsSaved}"
            )
            mp.loanSummaries.take(6).forEach { summary ->
                val l = summary.loan
                val pct = String.format(Locale.US, "%.1f", summary.ownershipProgress * 100f)
                val statusTag = when {
                    summary.isNotStarted ->
                        " [Not Disbursed Yet; starts ${l.startDate}, upcomingMonthly=NT$${fmt.format(summary.upcomingPeriodPayment)}]"
                    summary.isInGracePeriod -> " [In Grace Period]"
                    else -> ""
                }
                sb.appendLine(
                    "- ${l.loanName} (${l.bankName})$statusTag | paymentDay=${l.paymentDay} | owned=${pct}% | " +
                        "monthly=NT$${fmt.format(summary.effectiveCurrentMonthPayment)} | " +
                        "rate=${String.format(Locale.US, "%.3f", summary.currentAnnualRate)}% | " +
                        "remaining=NT$${fmt.format(summary.remainingPrincipal)} | estPayoff=${summary.estimatedPayoffYearMonth ?: "Paid Off"}"
                )
            }
        }

        // 5. 愛心公益捐款摘要（長期行善，非負債亦非衝動消費）
        val cp = snapshot.charityPortfolio
        if (cp.items.isNotEmpty()) {
            sb.appendLine(
                "Charity Donations (Long-term Goodwill — NEVER classify as debt or impulse spending; celebrate kindness & streak warmly while factoring fixed recurring outflow objectively into monthly cashflow): " +
                    "activeRecurring=${cp.activeRecurringCount}, pausedRecurring=${cp.pausedRecurringCount}, oneTimeRecords=${cp.oneTimeCount}, " +
                    "currentMonthDue=NT$${fmt.format(cp.currentMonthRecurringDueTotal)}, " +
                    "monthlyEquivalentRecurring=NT$${fmt.format(cp.monthlyEquivalentRecurringTotal)}/mo, " +
                    "lifetimeTotal=NT$${fmt.format(cp.lifetimeTotalAmount)}, " +
                    "selectedYearTotal(${cp.selectedYearSummary.year})=NT$${fmt.format(cp.selectedYearSummary.totalAmount)}, " +
                    "currentStreak=${cp.currentStreakMonths} consecutive month(s) (longest=${cp.longestStreakMonths})."
            )
            cp.items.take(8).forEach { computed ->
                val d = computed.donation
                val nextStr = computed.nextDeductionDate?.toString() ?: "N/A"
                val customMonthsTag = if (d.frequency == io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency.CUSTOM_MONTHS &&
                    d.normalizedCustomMonths.isNotEmpty()
                ) {
                    " | customMonths=${d.normalizedCustomMonths.joinToString(",")}"
                } else {
                    ""
                }
                sb.appendLine(
                    "- ${d.organizationName} | kind=${d.kind.name} | freq=${d.frequency.name}$customMonthsTag | status=${d.status.name} | " +
                        "amount=NT$${fmt.format(d.amount)} | lifetimeOrgTotal=NT$${fmt.format(computed.cumulativeAmount)} | " +
                        "nextDeduction=$nextStr" +
                        (d.bankName.trim().takeIf { it.isNotEmpty() }?.let { " | bank=$it" }.orEmpty())
                )
            }
        }

        // 5.5 一般日常記帳本月摘要（現金／行動支付／轉帳／一次付清信用卡）
        val dp = snapshot.dailyExpensePortfolio
        if (dp.monthExpenseCount > 0 || dp.hasBudget) {
            val budgetPart = if (dp.hasBudget) {
                val pct = (dp.budgetUsageRatio * 100f).roundToInt()
                "budget=NT$${fmt.format(dp.monthlyBudget!!)} (used=${pct}%, status=${dp.budgetStatus.name})"
            } else {
                "budget=unset"
            }
            val topDailyCats = dp.categoryBreakdown.take(3).joinToString(", ") { row ->
                val label = io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory.displayLabel(
                    row.category,
                    isEnglish = isEn
                )
                "$label=NT$${fmt.format(row.totalAmount)}(${(row.ratio * 100f).roundToInt()}%)"
            }
            sb.appendLine(
                "Daily Living Expenses (Non-installment daily spend — do NOT classify as installment debt): " +
                    "currentMonthTotal=NT$${fmt.format(dp.monthTotal)} (${dp.monthExpenseCount} items, nonCreditCard=NT$${fmt.format(dp.nonCreditCardTotal)}), " +
                    "$budgetPart, activeRecurringTemplates=${dp.activeRecurringCount}" +
                    (if (topDailyCats.isNotEmpty()) ", topCategories=[$topDailyCats]" else "")
            )
        }

        // 6. 月收入（含多元固定收入、本月／年度不定期獎金）與負擔比
        val ip = snapshot.incomePortfolio
        val income = snapshot.effectiveMonthlyIncomeForBurden
        val charityMonthlyEq = cp.monthlyEquivalentRecurringTotal
        val charityPart = if (charityMonthlyEq > 0L) {
            ", CharityRecurringEq=NT$${fmt.format(charityMonthlyEq)}"
        } else {
            ""
        }
        if (ip.hasAnyIncome) {
            val bonusPolicy = if (ip.includeBonusInBurdenRatio) {
                "included in current month burden ratio"
            } else {
                "excluded from monthly burden ratio (fixed income only)"
            }
            val topCats = ip.categoryBreakdown.take(5).joinToString(", ") { entry ->
                val label = io.github.bojiunwang.dreambar.domain.model.IncomeCategory.displayLabel(
                    entry.category,
                    isEnglish = isEn
                )
                "$label=NT$${fmt.format(entry.totalAmount)}(${entry.recordCount})"
            }
            sb.appendLine(
                "Multi-Source Income Portfolio: fixedMonthlyTotal=NT$${fmt.format(ip.fixedMonthlyTotal)} " +
                    "(activeFixed=${ip.activeFixedCount}, pausedFixed=${ip.pausedFixedCount}), " +
                    "currentMonthBonus=NT$${fmt.format(ip.currentMonthBonusTotal)}, " +
                    "currentYearBonusYTD=NT$${fmt.format(ip.currentYearBonusTotal)}, " +
                    "effectiveMonthlyIncome=NT$${fmt.format(ip.effectiveMonthlyIncome)} " +
                    "(bonus policy: $bonusPolicy)." +
                    if (topCats.isNotEmpty()) " Top categories: $topCats." else ""
            )
        }
        if (income != null && income > 0L) {
            val ratio = snapshot.monthlyBurdenRatioPercent ?: 0.0
            val instShare = if (snapshot.totalMonthlyOutflow > 0L) {
                (snapshot.installmentMonthlyDue.toDouble() / snapshot.totalMonthlyOutflow.toDouble() * 100.0).roundToInt()
            } else {
                0
            }
            val charityShare = if (snapshot.totalMonthlyOutflow > 0L && charityMonthlyEq > 0L) {
                (charityMonthlyEq.toDouble() / snapshot.totalMonthlyOutflow.toDouble() * 100.0).roundToInt()
            } else {
                0
            }
            val mortgageShare = (100 - instShare - charityShare).coerceAtLeast(0)
            val shareDetail = if (charityMonthlyEq > 0L) {
                "Installments=${instShare}%, DreamNest=${mortgageShare}%, Charity=${charityShare}%"
            } else {
                "Installments=${instShare}%, DreamNest=${100 - instShare}%"
            }
            sb.appendLine(
                "Effective Monthly Income/Budget: NT$${fmt.format(income)} | " +
                    "Combined Monthly Outflow (Installments + Dream Nest${if (charityMonthlyEq > 0L) " + Charity Recurring" else ""}): NT$${fmt.format(snapshot.totalMonthlyOutflow)} " +
                    "($shareDetail) | " +
                    "Burden Ratio: ${String.format(Locale.US, "%.1f", ratio)}%"
            )
        } else {
            sb.appendLine(
                "Monthly Income/Budget: Not provided by user yet | " +
                    "Combined Monthly Outflow: NT$${fmt.format(snapshot.totalMonthlyOutflow)} " +
                    "(Installments=NT$${fmt.format(snapshot.installmentMonthlyDue)}, DreamNest=NT$${fmt.format(mp.totalMonthlyPayment)}$charityPart)"
            )
        }

        return sb.toString().trim()
    }

    /**
     * 計算今天與未來 5 天內的銀行結帳日、繳款日與房貸扣款日事件。
     */
    private fun buildBankCalendarEvents(
        snapshot: SpriteLedgerSnapshot,
        today: LocalDate,
        fmt: NumberFormat
    ): List<String> {
        val events = mutableListOf<Pair<Long, String>>()
        val activeByBank = snapshot.activeInstallments.groupBy { it.bankName.trim() }

        snapshot.bankSettings.forEach { bank ->
            val bankName = bank.bankName.trim()
            if (bankName.isEmpty()) return@forEach
            val items = activeByBank[bankName].orEmpty()
            val monthlyDue = items.sumOf { it.currentPeriodAmount }
            val remainingTotal = items.sumOf { it.remainingAmount }
            val debtSnippet = if (items.isNotEmpty()) {
                " (active=${items.size}, monthly=NT$${fmt.format(monthlyDue)}, remainingInstallmentDebt=NT$${fmt.format(remainingTotal)})"
            } else {
                " (no active installments)"
            }

            val daysToClosing = daysUntilNextMonthlyDay(today, bank.statementClosingDay)
            if (daysToClosing in 0L..5L) {
                val whenTag = if (daysToClosing == 0L) "TODAY" else "in $daysToClosing days"
                events += daysToClosing to "[$whenTag] $bankName STATEMENT CLOSING DAY (day ${bank.statementClosingDay})$debtSnippet"
            }

            val daysToDue = daysUntilNextMonthlyDay(today, bank.paymentDueDay)
            if (daysToDue in 0L..5L) {
                val whenTag = if (daysToDue == 0L) "TODAY" else "in $daysToDue days"
                events += daysToDue to "[$whenTag] $bankName PAYMENT DUE DAY (day ${bank.paymentDueDay})$debtSnippet"
            }
        }

        // 若某筆分期所屬銀行未設定 BankSetting，但該品項有個別 billingDay，同樣納入今日／近日提醒
        val configuredBankNames = snapshot.bankSettings.map { it.bankName.trim().lowercase() }.toSet()
        activeByBank
            .filterKeys { it.isNotEmpty() && it.lowercase() !in configuredBankNames }
            .forEach { (bankName, items) ->
                val billingDays = items.map { it.billingDay }.distinct()
                billingDays.forEach { day ->
                    val diff = daysUntilNextMonthlyDay(today, day)
                    if (diff in 0L..5L) {
                        val dayItems = items.filter { it.billingDay == day }
                        val whenTag = if (diff == 0L) "TODAY" else "in $diff days"
                        events += diff to "[$whenTag] $bankName BILLING DAY (day $day, ${dayItems.size} items, monthly=NT$${fmt.format(dayItems.sumOf { it.currentPeriodAmount })})"
                    }
                }
            }

        // 築巢房貸扣款日（尚未達撥款起始日者本月不扣款，不列入近期扣款提醒）
        snapshot.mortgagePortfolio.loanSummaries
            .filter { !it.isPaidOff && !it.isNotStarted }
            .forEach { summary ->
                val loan = summary.loan
                val diff = daysUntilNextMonthlyDay(today, loan.paymentDay)
                if (diff in 0L..5L) {
                    val whenTag = if (diff == 0L) "TODAY" else "in $diff days"
                    events += diff to "[$whenTag] Dream Nest Mortgage '${loan.loanName}' (${loan.bankName}) PAYMENT DAY (day ${loan.paymentDay}, monthly=NT$${fmt.format(summary.effectiveCurrentMonthPayment)})"
                }
            }

        // 愛心公益常態定額捐款近日扣款（未來 5 天內）
        snapshot.charityPortfolio.items
            .filter { it.donation.isActiveRecurring }
            .forEach { computed ->
                val nextDate = computed.nextDeductionDate ?: return@forEach
                val diff = ChronoUnit.DAYS.between(today, nextDate)
                if (diff in 0L..5L) {
                    val whenTag = if (diff == 0L) "TODAY" else "in $diff days"
                    val d = computed.donation
                    val bankTag = d.bankName.trim().takeIf { it.isNotEmpty() }?.let { " via $it" }.orEmpty()
                    events += diff to "[$whenTag] Charity Recurring Donation '${d.organizationName}'$bankTag DEDUCTION DAY ($nextDate, amount=NT$${fmt.format(d.amount)})"
                }
            }

        return events
            .sortedBy { it.first }
            .map { it.second }
    }

    /**
     * 依銀行彙整：尚欠分期總金額、筆數、本月分期金額、結帳日／繳款日與築巢房貸餘額。
     */
    private fun buildPerBankBreakdown(
        snapshot: SpriteLedgerSnapshot,
        fmt: NumberFormat
    ): List<String> {
        val settingByKey = snapshot.bankSettings.associateBy { it.bankName.trim().lowercase() }
        val activeByKey = snapshot.activeInstallments.groupBy { it.bankName.trim().lowercase() }
        val mortgageByKey = snapshot.mortgagePortfolio.loanSummaries
            .filter { !it.isPaidOff }
            .groupBy { it.loan.bankName.trim().lowercase() }

        val allKeys = (settingByKey.keys + activeByKey.keys + mortgageByKey.keys)
            .filter { it.isNotEmpty() }
            .distinct()

        return allKeys.mapNotNull { key ->
            val setting = settingByKey[key]
            val instItems = activeByKey[key].orEmpty()
            val mortgages = mortgageByKey[key].orEmpty()
            if (setting == null && instItems.isEmpty() && mortgages.isEmpty()) return@mapNotNull null

            val displayName = setting?.bankName?.trim()
                ?: instItems.firstOrNull()?.bankName?.trim()
                ?: mortgages.firstOrNull()?.loan?.bankName?.trim()
                ?: return@mapNotNull null

            val instRemaining = instItems.sumOf { it.remainingAmount }
            val instMonthly = instItems.sumOf { it.currentPeriodAmount }
            val mortgageRemaining = mortgages.sumOf { it.remainingPrincipal }
            val mortgageMonthly = mortgages.sumOf { it.effectiveCurrentMonthPayment }

            val parts = mutableListOf<String>()
            if (setting != null) {
                parts += "closingDay=${setting.statementClosingDay}, dueDay=${setting.paymentDueDay}"
            }
            if (instItems.isNotEmpty()) {
                parts += "owedInstallments=NT$${fmt.format(instRemaining)} (${instItems.size} active, monthly=NT$${fmt.format(instMonthly)})"
            } else {
                parts += "owedInstallments=NT$0"
            }
            if (mortgages.isNotEmpty()) {
                parts += "mortgageRemaining=NT$${fmt.format(mortgageRemaining)} (monthly=NT$${fmt.format(mortgageMonthly)})"
            }
            val sortScore = instRemaining + instMonthly * 10L + mortgageMonthly
            sortScore to "$displayName: ${parts.joinToString(" | ")}"
        }
            .sortedByDescending { it.first }
            .take(10)
            .map { it.second }
    }

    /**
     * 計算從今天起到下一次「每月第 targetDay 日」相距幾天（0 代表就是今天）。
     * 自動處理 2 月／小月天數上限（例如 31 日於 2 月視為當月最後一天）。
     */
    internal fun daysUntilNextMonthlyDay(today: LocalDate, targetDay: Int): Long {
        val clampedDay = targetDay.coerceIn(1, 31)
        val thisMonthDate = today.withDayOfMonth(clampedDay.coerceAtMost(today.lengthOfMonth()))
        val nextOccurrence = if (!thisMonthDate.isBefore(today)) {
            thisMonthDate
        } else {
            val nextYm = YearMonth.from(today).plusMonths(1)
            nextYm.atDay(clampedDay.coerceAtMost(nextYm.lengthOfMonth()))
        }
        return ChronoUnit.DAYS.between(today, nextOccurrence)
    }
}
