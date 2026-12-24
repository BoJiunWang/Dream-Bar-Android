package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.domain.engine.CoachLearningProfileEngine
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.DebtInsightTriggerEngine
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.model.AiInteractionLog
import io.github.bojiunwang.dreambar.domain.model.AiInteractionType
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DebtAnalysisBundle
import io.github.bojiunwang.dreambar.domain.model.DebtTriggerType
import io.github.bojiunwang.dreambar.domain.model.DreamSpriteAdvisor
import io.github.bojiunwang.dreambar.domain.model.FollowUpActionType
import io.github.bojiunwang.dreambar.domain.model.GapFillType
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.PrepaymentStrategy
import io.github.bojiunwang.dreambar.domain.model.SpriteFollowUpChip
import io.github.bojiunwang.dreambar.domain.model.SpriteGapFillPrompt
import io.github.bojiunwang.dreambar.domain.model.SpriteInsightLens
import io.github.bojiunwang.dreambar.domain.model.SpriteLedgerSnapshot
import io.github.bojiunwang.dreambar.domain.model.SpriteMicroDecision
import io.github.bojiunwang.dreambar.domain.model.SpriteMood
import io.github.bojiunwang.dreambar.domain.model.SpriteSecurityVerifier
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.StructuredSpriteInsight
import io.github.bojiunwang.dreambar.domain.model.TargetRecordType
import io.github.bojiunwang.dreambar.domain.model.WhatIfScenario
import io.github.bojiunwang.dreambar.ui.viewmodel.DreamSpriteViewModel
import io.github.bojiunwang.dreambar.ui.viewmodel.InMemoryCoachLearningStore
import io.github.bojiunwang.dreambar.ui.viewmodel.InMemorySpriteDailyPoolStore
import io.github.bojiunwang.dreambar.ui.viewmodel.SpriteWhatIfMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/**
 * 檔案層級：Test / 圓夢小精靈 2.0 互動分析、確定性引擎、What-If 試算、學習歷程與人設快取單元測試
 * 套用模式：Deterministic Pure Engine Verification + Fake Collaborator ViewModel Tests
 *
 * 為什麼這樣設計（Why）：
 * 確保本地確定性試算零幻覺（畢業倒數、寬限期懸崖、違約金淨效益、白名單別名校驗、PII 脫敏），
 * 並驗證人設切換零 Token 快取、微決策學習蒸餾、缺口補齊回寫與一鍵重設學習功能皆正常運作。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@OptIn(ExperimentalCoroutinesApi::class)
class InteractiveAiEnginesTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun buildRichSnapshot(
        today: LocalDate = LocalDate.of(2026, 12, 8),
        lockInMonths: Int? = null,
        lockInConfirmed: Boolean = false,
        penaltyRate: Double = 0.0,
        graceMonths: Int = 26
    ): SpriteLedgerSnapshot {
        val inst1 = InstallmentItem(
            id = "inst-grad",
            itemName = "掃地機器人",
            bankName = "國泰世華",
            totalAmount = 24_000L,
            totalPeriods = 6,
            remainingPeriods = 1,
            amountPerPeriod = 4_000L,
            billingDay = 15,
            purchaseDate = "2026-07-01",
            category = "居家生活",
            interestRate = 0.0,
            trueZeroAprConfirmed = null
        )
        val inst2 = InstallmentItem(
            id = "inst-long",
            itemName = "筆電升級",
            bankName = "玉山銀行",
            totalAmount = 60_000L,
            totalPeriods = 12,
            remainingPeriods = 8,
            amountPerPeriod = 5_000L,
            billingDay = 10,
            purchaseDate = "2026-08-01",
            category = "3C 逸品",
            interestRate = 0.0,
            trueZeroAprConfirmed = true
        )
        val loan = MortgageLoan(
            id = "mort-castle",
            loanName = "幸福小宅",
            bankName = "臺灣銀行",
            principalAmount = 10_000_000L,
            totalMonths = 360,
            gracePeriodMonths = graceMonths,
            initialAnnualRate = 2.185,
            startDate = "2025-01-01",
            paymentDay = 10,
            lockInPeriodMonths = lockInMonths,
            earlyPrepaymentPenaltyRate = penaltyRate,
            lockInConfirmed = lockInConfirmed
        )
        val portfolio = MortgageAmortizationEngine.calculatePortfolio(
            loans = listOf(loan),
            referenceDate = today
        )
        return SpriteLedgerSnapshot(
            installmentMonthlyDue = 9_000L,
            installmentRemainingDebt = 44_000L,
            installmentActiveCount = 2,
            installmentPaidOffCount = 1,
            installmentOverallProgress = 0.5f,
            installmentNextMonthFreed = 4_000L,
            installmentEstimatedPayoffMonth = "2027-08",
            activeInstallments = listOf(inst1, inst2),
            mortgagePortfolio = portfolio,
            incomePortfolio = io.github.bojiunwang.dreambar.domain.engine.IncomeEngine.summarize(
                records = listOf(
                    io.github.bojiunwang.dreambar.domain.model.IncomeRecord(
                        id = "inc-interactive-test",
                        title = "本業薪資",
                        category = io.github.bojiunwang.dreambar.domain.model.IncomeCategory.SALARY.name,
                        kind = io.github.bojiunwang.dreambar.domain.model.IncomeKind.FIXED_MONTHLY,
                        amount = 70_000L,
                        receivedDate = "2026-12-01"
                    )
                ),
                includeBonusInBurdenRatio = false,
                referenceDate = today
            ),
            language = AppLanguage.ZH_TW,
            todayDate = today
        )
    }

    @Test
    fun `trigger engine detects graduating cashflow, grace cliff, data gaps, and redacts PII`() {
        val snap = buildRichSnapshot()
        val bundle = DebtInsightTriggerEngine.analyze(snap)

        assertTrue(bundle.triggers.any { it.type == DebtTriggerType.INSTALLMENT_GRADUATING_SOON })
        assertTrue(bundle.triggers.any { it.type == DebtTriggerType.MORTGAGE_GRACE_CLIFF_WARNING })
        assertTrue(bundle.triggers.any { it.type == DebtTriggerType.DATA_GAP_MORTGAGE_LOCK_IN })
        assertTrue(bundle.triggers.any { it.type == DebtTriggerType.DATA_GAP_INSTALLMENT_ZERO_APR })
        assertEquals("2027-01", bundle.nextCashflowReleaseMonth)
        assertEquals(4_000L, bundle.nextCashflowReleaseAmount)

        // 別名白名單校驗：合法短別名還原成真實 ID，捏造 ID 必須被清空
        val rawJson = """
            {
              "headline": "下個月現金流即將減壓！",
              "body": "掃地機器人只剩 1 期。",
              "mood": "HAPPY",
              "highlightRecordType": "INSTALLMENT",
              "highlightRecordId": "I2",
              "followUpChips": [
                {"chipId": "c1", "label": "檢視捏造卡片", "actionType": "FOCUS_RECORD", "targetRecordId": "FAKE_999", "targetRecordType": "INSTALLMENT"}
              ]
            }
        """.trimIndent()
        val parsed = StructuredSpriteInsight.fromJsonString(rawJson, bundle)
        assertNotNull(parsed)
        assertEquals("inst-grad", parsed!!.highlightRecordId)
        assertNull(parsed.followUpChips.first().targetRecordId)

        // PII 連續長數字遮罩測試
        val sanitized = DebtInsightTriggerEngine.sanitizeNoteForCloud("卡號 4111222233334444 聯絡 0912345678")
        assertFalse(sanitized.contains("4111222233334444"))
        assertFalse(sanitized.contains("0912345678"))
        assertTrue(sanitized.contains("[REDACTED]"))
    }

    @Test
    fun `what-if simulators compute accurate lock-in penalty, payoff relief, and new installment burden`() {
        val snap = buildRichSnapshot(
            lockInMonths = 36,
            lockInConfirmed = true,
            penaltyRate = 1.0,
            graceMonths = 0
        )
        val loan = snap.mortgagePortfolio.loanSummaries.first().loan

        val prepay = DebtInsightTriggerEngine.simulateMortgagePrepayment(
            loan = loan,
            extraAmount = 500_000L,
            strategy = PrepaymentStrategy.SHORTEN_TERM,
            referenceDate = snap.todayDate
        )
        assertTrue(prepay.isInLockIn)
        assertEquals(5_000L, prepay.estimatedPenalty)
        assertTrue(prepay.interestSavedDelta > 0L)
        assertEquals(prepay.interestSavedDelta - prepay.estimatedPenalty, prepay.netBenefit)
        assertTrue(prepay.monthsSavedDelta > 0)

        val payoff = DebtInsightTriggerEngine.simulateInstallmentPayoff(snap, "inst-grad")
        assertNotNull(payoff)
        assertEquals(4_000L, payoff!!.freedMonthlyAmount)
        assertEquals(snap.totalMonthlyOutflow - 4_000L, payoff.afterTotalMonthlyOutflow)

        val stress = DebtInsightTriggerEngine.simulateNewInstallment(snap, 36_000L, 12)
        assertEquals(3_000L, stress.monthlyDelta)
        assertEquals(snap.totalMonthlyOutflow + 3_000L, stress.afterCombinedMonthlyOutflow)
        assertTrue((stress.afterBurdenRatioPercent ?: 0.0) > (stress.beforeBurdenRatioPercent ?: 0.0))
    }

    @Test
    fun `coach learning engine distills preferences and formats bilingual prompt memory`() {
        val logs = listOf(
            AiInteractionLog(
                id = "l1",
                type = AiInteractionType.MICRO_DECISION,
                questionKey = "freed_cashflow",
                selectedOptionKey = "emergency_fund",
                selectedOptionLabel = "存進緊急預備金"
            ),
            AiInteractionLog(
                id = "l2",
                type = AiInteractionType.WHAT_IF_CONFIRMED,
                questionKey = "what_if_confirmed",
                selectedOptionKey = "shorten_term",
                selectedOptionLabel = "幸福小宅 +NT$300,000"
            ),
            AiInteractionLog(
                id = "l3",
                type = AiInteractionType.PERSONA_SELECTED,
                questionKey = "persona_switch",
                selectedOptionKey = SpriteVoiceStyle.SHARP_REALIST.name,
                selectedOptionLabel = SpriteVoiceStyle.SHARP_REALIST.name
            )
        )
        val profile = CoachLearningProfileEngine.distillProfile(logs)
        assertEquals(3, profile.totalInteractions)
        assertEquals(1, profile.preferEmergencyFundCount)
        assertEquals(1, profile.preferShortenTermCount)
        assertEquals(SpriteVoiceStyle.SHARP_REALIST, profile.preferredVoiceStyle)

        val zhMem = CoachLearningProfileEngine.buildPromptMemorySummary(profile, AppLanguage.ZH_TW)
        val enMem = CoachLearningProfileEngine.buildPromptMemorySummary(profile, AppLanguage.EN)
        assertTrue(zhMem.contains("緊急預備金"))
        assertTrue(enMem.contains("emergency_fund"))
    }

    @Test
    fun `viewModel caches per-persona insight, records micro-decisions, persists gap fills, and resets learning`() = runTest {
        var apiCalls = 0
        val fakeAdvisor = object : DreamSpriteAdvisor {
            override suspend fun generateStructuredInsight(
                snapshot: SpriteLedgerSnapshot,
                lens: SpriteInsightLens,
                analysisBundle: DebtAnalysisBundle,
                previousSpeech: String?,
                whatIfScenario: WhatIfScenario?,
                onStatusChunk: (String) -> Unit
            ): StructuredSpriteInsight {
                apiCalls++
                return StructuredSpriteInsight(
                    headline = "[${snapshot.voiceStyle.name}] 第 $apiCalls 次剖析",
                    body = "精算無誤的互動陪跑內容 #$apiCalls",
                    mood = SpriteMood.HAPPY,
                    followUpChips = listOf(
                        SpriteFollowUpChip(
                            chipId = "chip_prepay",
                            label = "試算房貸提前還本",
                            actionType = FollowUpActionType.OPEN_WHAT_IF_PREPAY,
                            targetRecordId = "mort-castle",
                            targetRecordType = TargetRecordType.MORTGAGE
                        )
                    ),
                    microDecision = SpriteMicroDecision(
                        questionKey = "freed_cashflow",
                        prompt = "下月釋放的 NT$4,000 想怎麼用？",
                        optionAKey = "emergency_fund",
                        optionALabel = "存進預備金",
                        optionAFeedback = "太穩健了，安全網越來越厚！",
                        optionBKey = "prepay_mortgage",
                        optionBLabel = "拿去還房貸",
                        optionBFeedback = "提早加速奪回夢想城堡權狀！"
                    )
                )
            }
        }
        val passVerifier = object : SpriteSecurityVerifier {
            override fun isSessionVerified(): Boolean = true
            override suspend fun verifyBeforeAi() = Unit
        }
        val learningStore = InMemoryCoachLearningStore()
        val poolStore = InMemorySpriteDailyPoolStore()
        val vm = DreamSpriteViewModel(
            advisor = fakeAdvisor,
            poolStore = poolStore,
            securityVerifier = passVerifier,
            learningStore = learningStore,
            todayProvider = { "2026-12-08" }
        )
        val snap = buildRichSnapshot()

        // 0. 離線降級絕不輸出硬編碼微決策題目（微決策由 AI 動態生成）
        val offlineBundle = DebtInsightTriggerEngine.analyze(snap)
        val offlineInsight = DebtInsightTriggerEngine.buildOfflineFallbackInsight(snap, offlineBundle)
        assertNull(offlineInsight.microDecision)

        // 1. 首次分析（WARM_HUMOR）消耗 1 次 API
        vm.onSpriteTapped(snap)
        advanceUntilIdle()
        vm.analyzeSelectedLens(snap)
        advanceUntilIdle()
        assertEquals(1, apiCalls)
        assertEquals(SpriteVoiceStyle.WARM_HUMOR, vm.uiState.value.activeVoiceStyle)
        assertNotNull(vm.uiState.value.structuredInsight?.gapFillPrompt)

        // 2. 切換風格到「毒舌醒腦」→ 僅單選切換待套用風格，不可自動送出 AI 分析
        vm.selectVoiceStyle(SpriteVoiceStyle.SHARP_REALIST, snap)
        advanceUntilIdle()
        assertEquals(1, apiCalls)
        assertEquals(SpriteVoiceStyle.WARM_HUMOR, vm.uiState.value.activeVoiceStyle)
        assertEquals(SpriteVoiceStyle.SHARP_REALIST, vm.uiState.value.selectedVoiceStyle)
        assertTrue(vm.uiState.value.hasPendingVoiceStyleChange)
        assertTrue(vm.uiState.value.hasPendingSelectionChange)

        // 2B. 按下「套用並分析」→ 才以「毒舌醒腦」正式呼叫 Gemini（今日尚未快取，消耗 1 次 API）
        vm.analyzeSelectedLens(snap)
        advanceUntilIdle()
        assertEquals(2, apiCalls)
        assertEquals(SpriteVoiceStyle.SHARP_REALIST, vm.uiState.value.activeVoiceStyle)
        assertEquals(SpriteVoiceStyle.SHARP_REALIST, vm.uiState.value.selectedVoiceStyle)
        assertFalse(vm.uiState.value.hasPendingSelectionChange)

        // 3. 單選切回 WARM_HUMOR → 一樣先僅選取不自動送出，按下「套用並分析」時命中今日同風格快取（零 API 消耗）
        vm.selectVoiceStyle(SpriteVoiceStyle.WARM_HUMOR, snap)
        advanceUntilIdle()
        assertEquals(2, apiCalls)
        assertEquals(SpriteVoiceStyle.SHARP_REALIST, vm.uiState.value.activeVoiceStyle)
        assertEquals(SpriteVoiceStyle.WARM_HUMOR, vm.uiState.value.selectedVoiceStyle)
        assertTrue(vm.uiState.value.hasPendingVoiceStyleChange)

        vm.analyzeSelectedLens(snap)
        advanceUntilIdle()
        assertEquals(2, apiCalls)
        assertEquals(SpriteVoiceStyle.WARM_HUMOR, vm.uiState.value.activeVoiceStyle)
        assertEquals(SpriteVoiceStyle.WARM_HUMOR, vm.uiState.value.selectedVoiceStyle)
        assertFalse(vm.uiState.value.hasPendingSelectionChange)

        // 4. 點擊二選一微決策 → 立即顯示回饋並蒸餾學習畫像，且鎖定防重複點擊另一選項
        val decision = vm.uiState.value.structuredInsight!!.microDecision!!
        vm.onMicroDecisionSelected(decision, isOptionA = true)
        advanceUntilIdle()
        assertEquals("emergency_fund", vm.uiState.value.selectedDecisionOptionKey)
        assertEquals("太穩健了，安全網越來越厚！", vm.uiState.value.selectedDecisionFeedback)
        assertEquals(1, vm.uiState.value.coachProfile.preferEmergencyFundCount)

        // 重複點擊選項 B 應直接被忽略，不可覆寫回饋或重複計入學習歷程
        vm.onMicroDecisionSelected(decision, isOptionA = false)
        advanceUntilIdle()
        assertEquals("emergency_fund", vm.uiState.value.selectedDecisionOptionKey)
        assertEquals(1, vm.uiState.value.coachProfile.preferEmergencyFundCount)
        assertEquals(0, vm.uiState.value.coachProfile.preferPrepayMortgageCount)

        // 4B. 關閉泡泡後下次重新開啟 → 必須保留 2/10 配額與先前的分析全文，僅清除已作答的微決策按鈕區
        val expectedHeadlineBeforeReopen = vm.uiState.value.structuredInsight!!.headline
        val expectedBodyBeforeReopen = vm.uiState.value.structuredInsight!!.body
        vm.closeBubble()
        vm.onSpriteTapped(snap)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.dailyGeneratedCount)
        assertEquals(expectedHeadlineBeforeReopen, vm.uiState.value.structuredInsight?.headline)
        assertEquals(expectedBodyBeforeReopen, vm.uiState.value.structuredInsight?.body)
        assertTrue(vm.uiState.value.speechText.isNotBlank())
        assertEquals(1, vm.uiState.value.structuredInsight?.followUpChips?.size)
        assertNull(vm.uiState.value.structuredInsight?.microDecision)

        // 5. 點擊追問晶片展開 What-If 房貸提前還本沙盒
        val chip = vm.uiState.value.structuredInsight!!.followUpChips.first()
        vm.onFollowUpChipClicked(chip, snap) { _, _ -> }
        advanceUntilIdle()
        assertEquals(SpriteWhatIfMode.MORTGAGE_PREPAY, vm.uiState.value.activeWhatIfMode)
        assertTrue(vm.uiState.value.whatIfScenario is WhatIfScenario.MortgageExtraPrepayment)

        // 6. Phase 3 缺口補齊回寫 → 絕不可清空今日語錄池，關閉重開後仍須保留 2/10 與分析全文，僅移除已作答的缺口提示
        var persistedLockInLoanId: String? = null
        var persistedLockInMonths: Int? = null
        val gap = SpriteGapFillPrompt(
            gapType = GapFillType.MORTGAGE_LOCK_IN,
            targetRecordId = "mort-castle",
            targetRecordName = "幸福小宅",
            question = "這筆房貸目前有綁約嗎？",
            quickChoices = listOf("無綁約", "綁約 2 年 (1%)", "綁約 3 年 (1%)")
        )
        vm.onGapFillAnswered(
            gapPrompt = gap,
            choiceIndex = 1,
            onPersistMortgageLockIn = { loanId, months, _ ->
                persistedLockInLoanId = loanId
                persistedLockInMonths = months
            },
            onPersistInstallmentZeroApr = { _, _, _ -> }
        )
        advanceUntilIdle()
        assertEquals("mort-castle", persistedLockInLoanId)
        assertEquals(24, persistedLockInMonths)
        assertEquals(2, vm.uiState.value.dailyGeneratedCount)

        vm.closeBubble()
        vm.onSpriteTapped(snap)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.dailyGeneratedCount)
        assertEquals(expectedHeadlineBeforeReopen, vm.uiState.value.structuredInsight?.headline)
        assertEquals(expectedBodyBeforeReopen, vm.uiState.value.structuredInsight?.body)
        assertNull(vm.uiState.value.structuredInsight?.microDecision)
        assertNull(vm.uiState.value.structuredInsight?.gapFillPrompt)

        // 7. 一鍵重設 AI 學習歷程 → 僅清空學習紀錄與畫像，當日使用次數（2/10）與歷史分析須完整保留
        var resetDone = false
        vm.resetAiLearning { resetDone = true }
        advanceUntilIdle()
        assertTrue(resetDone)
        assertEquals(2, vm.uiState.value.dailyGeneratedCount)
        assertEquals(0, vm.uiState.value.coachProfile.totalInteractions)
        assertTrue(learningStore.loadLogs().isEmpty())

        // 重設學習後關閉重開小精靈，仍須保留今日 2/10 次數與先前分析，不歸零為 0/10
        vm.closeBubble()
        vm.onSpriteTapped(snap)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.dailyGeneratedCount)
        assertEquals(expectedHeadlineBeforeReopen, vm.uiState.value.structuredInsight?.headline)
        assertNull(vm.uiState.value.structuredInsight?.microDecision)
    }

    @Test
    fun `daily expense triggers, D1-D5 alias allowlist, cache fingerprint, offline fallback, and OPEN_DAILY_EXPENSES navigation work end-to-end`() = runTest {
        val today = LocalDate.of(2026, 12, 18)
        val baseSnap = buildRichSnapshot(today = today)
        val baseFingerprint = DebtInsightTriggerEngine.computeLedgerFingerprint(baseSnap)

        val exceededDailyPortfolio = DailyExpenseEngine.summarize(
            allExpenses = listOf(
                DailyExpense(
                    id = "prev-exp-1",
                    title = "上月外食",
                    amount = 10_000L,
                    category = DailyExpenseCategory.FOOD.name,
                    paymentMethod = DailyPaymentMethod.CASH,
                    expenseDate = "2026-11-10"
                ),
                DailyExpense(
                    id = "curr-exp-big",
                    title = "年末聚餐大餐",
                    amount = 28_000L,
                    category = DailyExpenseCategory.FOOD.name,
                    paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                    bankName = "玉山銀行",
                    expenseDate = "2026-12-10"
                ),
                DailyExpense(
                    id = "curr-exp-2",
                    title = "冬季外套",
                    amount = 18_000L,
                    category = DailyExpenseCategory.SHOPPING.name,
                    paymentMethod = DailyPaymentMethod.MOBILE_PAY,
                    expenseDate = "2026-12-12"
                )
            ),
            templates = emptyList(),
            selectedMonth = YearMonth.of(2026, 12),
            monthlyBudget = 40_000L,
            referenceDate = today
        )
        val exceededSnap = baseSnap.copy(dailyExpensePortfolio = exceededDailyPortfolio)
        val exceededBundle = DebtInsightTriggerEngine.analyze(exceededSnap)

        // 1. 帳本指紋必須因日常小帳／預算變動而更新
        val exceededFingerprint = DebtInsightTriggerEngine.computeLedgerFingerprint(exceededSnap)
        assertFalse(baseFingerprint == exceededFingerprint)

        val budgetOnlyChangedPortfolio = DailyExpenseEngine.summarize(
            allExpenses = exceededDailyPortfolio.dayGroups.flatMap { it.expenses },
            templates = emptyList(),
            selectedMonth = YearMonth.of(2026, 12),
            monthlyBudget = 55_000L,
            referenceDate = today
        )
        val warningSnap = baseSnap.copy(dailyExpensePortfolio = budgetOnlyChangedPortfolio)
        val warningFingerprint = DebtInsightTriggerEngine.computeLedgerFingerprint(warningSnap)
        assertFalse(exceededFingerprint == warningFingerprint)

        // 2. 驗證 4 項日常小帳確定性觸發器：EXCEEDED / SURGE / TOTAL_CASHFLOW_DEFICIT 與 WARNING
        assertTrue(exceededBundle.triggers.any { it.type == DebtTriggerType.DAILY_BUDGET_EXCEEDED })
        assertTrue(exceededBundle.triggers.any { it.type == DebtTriggerType.DAILY_SPEND_SURGE })
        assertTrue(exceededBundle.triggers.any { it.type == DebtTriggerType.TOTAL_CASHFLOW_DEFICIT })

        val warningBundle = DebtInsightTriggerEngine.analyze(warningSnap)
        // 46,000 / 55,000 = 83.6% -> WARNING
        assertTrue(warningBundle.triggers.any { it.type == DebtTriggerType.DAILY_BUDGET_WARNING })

        // 3. D1..D5 短別名白名單校驗：合法別名還原成真實 DailyExpense.id、整體 DAILY_EXPENSE 允許空 ID、捏造 ID 必須拒絕
        val d1Entry = exceededBundle.aliases.firstOrNull { it.alias == "D1" }
        assertNotNull(d1Entry)
        assertEquals("curr-exp-big", d1Entry!!.realRecordId)
        assertEquals(TargetRecordType.DAILY_EXPENSE, d1Entry.recordType)

        val jsonWithD1 = """
            {
              "headline": "本月日常預算已超支！",
              "body": "年末聚餐大餐佔比最高，建議先檢視日常小帳。",
              "mood": "GENTLE_CARE",
              "highlightRecordType": "DAILY_EXPENSE",
              "highlightRecordId": "D1",
              "followUpChips": [
                {"chipId": "c_daily", "label": "檢視日常小帳", "actionType": "OPEN_DAILY_EXPENSES", "targetRecordType": "DAILY_EXPENSE"},
                {"chipId": "c_fake", "label": "捏造明細", "actionType": "FOCUS_RECORD", "targetRecordId": "D99", "targetRecordType": "DAILY_EXPENSE"}
              ]
            }
        """.trimIndent()
        val parsedD1 = StructuredSpriteInsight.fromJsonString(jsonWithD1, exceededBundle)
        assertNotNull(parsedD1)
        assertEquals(TargetRecordType.DAILY_EXPENSE, parsedD1!!.highlightRecordType)
        assertEquals("curr-exp-big", parsedD1.highlightRecordId)
        assertEquals(FollowUpActionType.OPEN_DAILY_EXPENSES, parsedD1.followUpChips[0].actionType)
        assertEquals(TargetRecordType.DAILY_EXPENSE, parsedD1.followUpChips[0].targetRecordType)
        assertNull(parsedD1.followUpChips[1].targetRecordId)

        val jsonOverallDaily = """
            {
              "headline": "日常小帳達 83% 提醒",
              "body": "剩下天數放慢節奏就沒問題。",
              "mood": "GENTLE_CARE",
              "highlightRecordType": "DAILY_EXPENSE",
              "highlightRecordId": "NONE",
              "followUpChips": [
                {"chipId": "c_daily_only", "label": "查看本月日常明細", "actionType": "OPEN_DAILY_EXPENSES"}
              ]
            }
        """.trimIndent()
        val parsedOverall = StructuredSpriteInsight.fromJsonString(jsonOverallDaily, warningBundle)
        assertNotNull(parsedOverall)
        assertEquals(TargetRecordType.DAILY_EXPENSE, parsedOverall!!.highlightRecordType)
        assertNull(parsedOverall.highlightRecordId)
        assertEquals(TargetRecordType.DAILY_EXPENSE, parsedOverall.followUpChips.first().targetRecordType)

        // 4. 離線降級卡片必須帶出日常預算超支／現金流警戒與 OPEN_DAILY_EXPENSES 晶片
        val offlineInsight = DebtInsightTriggerEngine.buildOfflineFallbackInsight(exceededSnap, exceededBundle)
        assertTrue(offlineInsight.followUpChips.any { it.actionType == FollowUpActionType.OPEN_DAILY_EXPENSES })
        assertTrue(offlineInsight.body.contains("日常") || offlineInsight.headline.contains("日常") || offlineInsight.headline.contains("現金流"))

        // 5. ViewModel 點擊 OPEN_DAILY_EXPENSES 晶片時，須關閉小精靈泡泡並回呼 onFocusRecord(DAILY_EXPENSE, "")
        val fakeAdvisor = object : DreamSpriteAdvisor {
            override suspend fun generateStructuredInsight(
                snapshot: SpriteLedgerSnapshot,
                lens: SpriteInsightLens,
                analysisBundle: DebtAnalysisBundle,
                previousSpeech: String?,
                whatIfScenario: WhatIfScenario?,
                onStatusChunk: (String) -> Unit
            ): StructuredSpriteInsight = parsedD1
        }
        val passVerifier = object : SpriteSecurityVerifier {
            override fun isSessionVerified(): Boolean = true
            override suspend fun verifyBeforeAi() = Unit
        }
        val vm = DreamSpriteViewModel(
            advisor = fakeAdvisor,
            poolStore = InMemorySpriteDailyPoolStore(),
            securityVerifier = passVerifier,
            learningStore = InMemoryCoachLearningStore(),
            todayProvider = { "2026-12-18" }
        )
        vm.onSpriteTapped(exceededSnap)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isExpanded)

        var navigatedType: TargetRecordType? = null
        var navigatedId: String? = null
        vm.onFollowUpChipClicked(
            chip = parsedD1.followUpChips.first(),
            snapshot = exceededSnap
        ) { type, id ->
            navigatedType = type
            navigatedId = id
        }
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isExpanded)
        assertEquals(TargetRecordType.DAILY_EXPENSE, navigatedType)
        assertEquals("", navigatedId)
    }
}
