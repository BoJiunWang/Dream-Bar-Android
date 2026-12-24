package io.github.bojiunwang.dreambar

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.DebtAnalysisBundle
import io.github.bojiunwang.dreambar.domain.model.DreamSpriteAdvisor
import io.github.bojiunwang.dreambar.domain.model.FollowUpActionType
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.SpriteFollowUpChip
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * 檔案層級：Test / 圓夢小精靈真實 DataStore（PreferencesRepository）每日語錄持久化回歸測試
 * 套用模式：Persistence Round-Trip & Restart Regression Test（Robolectric + Real DataStore）
 *
 * 為什麼這樣設計（Why）：
 * 既有的 `InteractiveAiEnginesTest` 僅使用記憶體版 `InMemorySpriteDailyPoolStore`，無法抓出真實 DataStore
 * JSON 序列化／反序列化、重建 ViewModel（模擬重開 App）與缺口補齊／微決策清理流程中的持久化回歸問題。
 * 本測試直接注入真實的 `PreferencesRepository(context)`，驗證：
 * 1. 分析完成後關閉重開或模擬重啟 App（新建 ViewModel），每日配額（如 `1/10`）與完整分析內容皆不會歸零；
 * 2. 點選微決策後重開小精靈或重啟 App，僅移除微決策按鈕區（`microDecision == null`），分析內文、追問晶片與配額完整保留；
 * 3. 點選缺口補齊後重開小精靈或重啟 App，僅移除已補齊的缺口卡片（`gapFillPrompt == null`），配額與歷史分析絕不歸零。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DreamSpriteDailyPoolPersistenceTest {

    private val mainDispatcher = UnconfinedTestDispatcher()
    private lateinit var preferencesRepository: PreferencesRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        preferencesRepository = PreferencesRepository(context)
        runBlocking { preferencesRepository.clearPool() }
    }

    @After
    fun tearDown() {
        runBlocking { preferencesRepository.clearPool() }
        Dispatchers.resetMain()
    }

    private suspend fun awaitCondition(timeoutMs: Long = 3_000L, predicate: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            delay(20L)
        }
        assertTrue("Condition was not met within ${timeoutMs}ms", predicate())
    }

    private fun sampleSnapshot(): SpriteLedgerSnapshot = SpriteLedgerSnapshot(
        installmentMonthlyDue = 3_000L,
        installmentRemainingDebt = 6_000L,
        installmentActiveCount = 1,
        installmentPaidOffCount = 0,
        installmentOverallProgress = 0.5f,
        installmentNextMonthFreed = 0L,
        installmentEstimatedPayoffMonth = "2027-02",
        activeInstallments = listOf(
            InstallmentItem(
                id = "inst-macbook",
                itemName = "MacBook Air",
                bankName = "玉山銀行",
                totalAmount = 12_000L,
                totalPeriods = 4,
                remainingPeriods = 2,
                amountPerPeriod = 3_000L,
                billingDay = 15,
                purchaseDate = "2026-10-01",
                category = "ELECTRONICS",
                interestRate = 0.0,
                trueZeroAprConfirmed = null
            )
        ),
        mortgagePortfolio = MortgageAmortizationEngine.calculatePortfolio(emptyList()),
        incomePortfolio = io.github.bojiunwang.dreambar.domain.engine.IncomeEngine.summarize(
            records = listOf(
                io.github.bojiunwang.dreambar.domain.model.IncomeRecord(
                    id = "inc-pool-test",
                    title = "本業薪資",
                    category = io.github.bojiunwang.dreambar.domain.model.IncomeCategory.SALARY.name,
                    kind = io.github.bojiunwang.dreambar.domain.model.IncomeKind.FIXED_MONTHLY,
                    amount = 60_000L,
                    receivedDate = "2026-12-01"
                )
            ),
            includeBonusInBurdenRatio = false,
            referenceDate = LocalDate.of(2026, 12, 9)
        ),
        language = AppLanguage.ZH_TW,
        voiceStyle = SpriteVoiceStyle.WARM_HUMOR,
        todayDate = LocalDate.of(2026, 12, 9)
    )

    private fun fakeAdvisor(): DreamSpriteAdvisor = object : DreamSpriteAdvisor {
        override suspend fun generateStructuredInsight(
            snapshot: SpriteLedgerSnapshot,
            lens: SpriteInsightLens,
            analysisBundle: DebtAnalysisBundle,
            previousSpeech: String?,
            whatIfScenario: WhatIfScenario?,
            onStatusChunk: (String) -> Unit
        ): StructuredSpriteInsight = StructuredSpriteInsight(
            headline = "MacBook Air 再繳 2 期就圓夢！",
            body = "目前每月分期支出 NT$3,000，佔月預算 5%，節奏非常穩健。",
            mood = SpriteMood.HAPPY,
            highlightRecordType = TargetRecordType.INSTALLMENT,
            highlightRecordId = "inst-macbook",
            highlightRecordName = "MacBook Air",
            highlightCtaLabel = "查看分期",
            followUpChips = listOf(
                SpriteFollowUpChip(
                    chipId = "chip_cashflow",
                    label = "預覽繳完後月支出",
                    actionType = FollowUpActionType.PREVIEW_PAYOFF_CASHFLOW,
                    targetRecordId = "inst-macbook",
                    targetRecordType = TargetRecordType.INSTALLMENT
                )
            ),
            microDecision = SpriteMicroDecision(
                questionKey = "macbook_freed_cashflow",
                prompt = "兩個月後每月多出 NT$3,000，想優先怎麼安排？",
                optionAKey = "emergency_fund",
                optionALabel = "存進緊急預備金",
                optionAFeedback = "把安全網築厚，圓夢更安心！",
                optionBKey = "treat_self",
                optionBLabel = "先犒賞自己一頓",
                optionBFeedback = "適度慶祝也能維持好節奏！"
            )
        )
    }

    private val passVerifier = object : SpriteSecurityVerifier {
        override fun isSessionVerified(): Boolean = true
        override suspend fun verifyBeforeAi() = Unit
    }

    @Test
    fun `real DataStore preserves quota and analysis across reopen, restart, micro-decision, and gap-fill`() = runBlocking {
        val todayKey = "2026-12-09"
        val snap = sampleSnapshot()
        val learningStore = InMemoryCoachLearningStore()

        val vm1 = DreamSpriteViewModel(
            advisor = fakeAdvisor(),
            poolStore = preferencesRepository,
            securityVerifier = passVerifier,
            bibleVerseHistoryStore = preferencesRepository,
            learningStore = learningStore,
            todayProvider = { todayKey }
        )

        // 1. 首次開啟並分析 → 應為 1/10，且同時帶有微決策與 0% 分期缺口提示
        vm1.onSpriteTapped(snap)
        awaitCondition { vm1.uiState.value.isExpanded }
        vm1.analyzeSelectedLens(snap)
        awaitCondition { !vm1.uiState.value.isStreaming && vm1.uiState.value.dailyGeneratedCount == 1 }
        assertEquals("MacBook Air 再繳 2 期就圓夢！", vm1.uiState.value.structuredInsight?.headline)
        assertNotNull(vm1.uiState.value.structuredInsight?.microDecision)
        assertNotNull(vm1.uiState.value.structuredInsight?.gapFillPrompt)

        // 2. 點選微決策選項 A → 立刻顯示回饋，並在 DataStore 僅清除 microDecision
        val decision = vm1.uiState.value.structuredInsight!!.microDecision!!
        vm1.onMicroDecisionSelected(decision, isOptionA = true)
        awaitCondition {
            val saved = preferencesRepository.loadPool(todayKey, AppLanguage.ZH_TW.tag)
            saved.whispers.size == 1 && saved.whispers.first().structuredInsight?.microDecision == null
        }

        // 3. 模擬重開 App（全新 DreamSpriteViewModel 實例）→ 仍必須是 1/10 且保留分析，僅微決策區塊消失
        val vm2 = DreamSpriteViewModel(
            advisor = fakeAdvisor(),
            poolStore = preferencesRepository,
            securityVerifier = passVerifier,
            bibleVerseHistoryStore = preferencesRepository,
            learningStore = learningStore,
            todayProvider = { todayKey }
        )
        vm2.onSpriteTapped(snap)
        awaitCondition { vm2.uiState.value.isExpanded && vm2.uiState.value.dailyGeneratedCount == 1 }
        assertEquals(1, vm2.uiState.value.dailyGeneratedCount)
        assertEquals("MacBook Air 再繳 2 期就圓夢！", vm2.uiState.value.structuredInsight?.headline)
        assertEquals("目前每月分期支出 NT$3,000，佔月預算 5%，節奏非常穩健。", vm2.uiState.value.structuredInsight?.body)
        assertEquals(1, vm2.uiState.value.structuredInsight?.followUpChips?.size)
        assertNull(vm2.uiState.value.structuredInsight?.microDecision)
        assertNotNull(vm2.uiState.value.structuredInsight?.gapFillPrompt)

        // 4. 回答缺口補齊提示 → 絕不可清空每日池；再次重開 App（全新 vm3）仍須保留 1/10 與分析全文
        val gapPrompt = vm2.uiState.value.structuredInsight!!.gapFillPrompt!!
        vm2.onGapFillAnswered(
            gapPrompt = gapPrompt,
            choiceIndex = 0,
            onPersistMortgageLockIn = { _, _, _ -> },
            onPersistInstallmentZeroApr = { _, _, _ -> }
        )
        awaitCondition {
            val saved = preferencesRepository.loadPool(todayKey, AppLanguage.ZH_TW.tag)
            saved.whispers.size == 1 && saved.whispers.first().structuredInsight?.gapFillPrompt == null
        }

        val vm3 = DreamSpriteViewModel(
            advisor = fakeAdvisor(),
            poolStore = preferencesRepository,
            securityVerifier = passVerifier,
            bibleVerseHistoryStore = preferencesRepository,
            learningStore = learningStore,
            todayProvider = { todayKey }
        )
        vm3.onSpriteTapped(snap)
        awaitCondition { vm3.uiState.value.isExpanded && vm3.uiState.value.dailyGeneratedCount == 1 }
        assertEquals(1, vm3.uiState.value.dailyGeneratedCount)
        assertEquals("MacBook Air 再繳 2 期就圓夢！", vm3.uiState.value.structuredInsight?.headline)
        assertNull(vm3.uiState.value.structuredInsight?.microDecision)
        assertNull(vm3.uiState.value.structuredInsight?.gapFillPrompt)

        // 5. 重設 AI 學習歷程 → 僅清除學習紀錄與畫像，絕不可清空 DataStore 內的今日使用次數（1/10）與歷史分析
        var resetDone = false
        vm3.resetAiLearning { resetDone = true }
        awaitCondition { resetDone }
        assertEquals(1, vm3.uiState.value.dailyGeneratedCount)
        assertEquals(0, vm3.uiState.value.coachProfile.totalInteractions)
        assertTrue(learningStore.loadLogs().isEmpty())

        val vm4 = DreamSpriteViewModel(
            advisor = fakeAdvisor(),
            poolStore = preferencesRepository,
            securityVerifier = passVerifier,
            bibleVerseHistoryStore = preferencesRepository,
            learningStore = learningStore,
            todayProvider = { todayKey }
        )
        vm4.onSpriteTapped(snap)
        awaitCondition { vm4.uiState.value.isExpanded && vm4.uiState.value.dailyGeneratedCount == 1 }
        assertEquals(1, vm4.uiState.value.dailyGeneratedCount)
        assertEquals("MacBook Air 再繳 2 期就圓夢！", vm4.uiState.value.structuredInsight?.headline)
        assertNull(vm4.uiState.value.structuredInsight?.microDecision)
        assertNull(vm4.uiState.value.structuredInsight?.gapFillPrompt)
    }
}
