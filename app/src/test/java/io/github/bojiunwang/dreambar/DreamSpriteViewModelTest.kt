package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DebtAnalysisBundle
import io.github.bojiunwang.dreambar.domain.model.DreamSpriteAdvisor
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.ScopedLedgerAnalysis
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisScope
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisThread
import io.github.bojiunwang.dreambar.domain.model.SpriteFollowUpReply
import io.github.bojiunwang.dreambar.domain.model.SpriteFollowUpResult
import io.github.bojiunwang.dreambar.domain.model.SpriteRawLedgerInput
import io.github.bojiunwang.dreambar.domain.model.SpriteRuntimeConfig
import io.github.bojiunwang.dreambar.domain.model.SpriteScopedInsightResult
import io.github.bojiunwang.dreambar.domain.model.SpriteSecurityVerifier
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.StructuredSpriteInsight
import io.github.bojiunwang.dreambar.ui.viewmodel.DreamSpriteViewModel
import io.github.bojiunwang.dreambar.ui.viewmodel.InMemoryBibleVerseHistoryStore
import io.github.bojiunwang.dreambar.ui.viewmodel.InMemorySpriteDailySessionStore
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * 測試層級：JVM Coroutine ViewModel Test — [DreamSpriteViewModel] 配額、生命週期、帳號切換與 What-If 驗證。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DreamSpriteViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val refDate = LocalDate.of(2026, 12, 15)
    private val refYm = YearMonth.of(2026, 12)
    private var todayStr = "2026-12-15"

    private class FakeVerifier : SpriteSecurityVerifier {
        override fun isSessionVerified(): Boolean = true
        override suspend fun verifyBeforeAi() = Unit
    }

    private class FakeAdvisor : DreamSpriteAdvisor {
        var scopedCalls = 0
        var followUpCalls = 0
        var failNextFollowUp = false
        var returnOfflineFallback = false
        var nextOffTopic = false
        var nextBody = "箴言 21:5 穩步前行"

        override suspend fun generateScopedInsight(
            analysis: ScopedLedgerAnalysis,
            analysisBundle: DebtAnalysisBundle,
            runtimeConfig: SpriteRuntimeConfig,
            recentBibleRefs: List<String>,
            previousSpeechSummary: String?,
            onStatusChunk: (String) -> Unit
        ): SpriteScopedInsightResult {
            scopedCalls++
            return SpriteScopedInsightResult(
                insight = StructuredSpriteInsight(
                    headline = "分析完成",
                    body = nextBody,
                    suggestedFollowUps = listOf("拆解美食充電"),
                    isOfflineLocalFallback = returnOfflineFallback
                ),
                templateId = "dream-sprite-scoped-v2",
                failoverTier = "PRIMARY",
                usedOfflineFallback = returnOfflineFallback
            )
        }

        override suspend fun sendFollowUpTurn(
            thread: SpriteAnalysisThread,
            sanitizedQuestion: String,
            runtimeConfig: SpriteRuntimeConfig,
            recentBibleRefs: List<String>,
            onStatusChunk: (String) -> Unit
        ): SpriteFollowUpResult {
            followUpCalls++
            if (failNextFollowUp) throw RuntimeException("network error")
            return SpriteFollowUpResult(
                reply = SpriteFollowUpReply(
                    reply = "追問回覆",
                    isOffTopic = nextOffTopic
                ),
                templateId = "dream-sprite-followup-v1",
                failoverTier = "PRIMARY"
            )
        }
    }

    private fun sampleInput(extraExpense: Boolean = false): SpriteRawLedgerInput {
        val expenses = buildList {
            add(DailyExpense("e1", "午餐", 500L, "FOOD", DailyPaymentMethod.CASH, "", "2026-12-03"))
            if (extraExpense) {
                add(DailyExpense("e2", "晚餐", 900L, "FOOD", DailyPaymentMethod.CASH, "", "2026-12-04"))
            }
        }
        return SpriteRawLedgerInput(
            allInstallments = listOf(
                InstallmentItem("i1", "耳機", "玉山銀行", 6000L, 6, 3, 1000L, billingDay = 25, purchaseDate = "2026-09-01", category = "3C")
            ),
            allDailyExpenses = expenses,
            bankSettings = emptyList(),
            bookkeepingAccounts = emptyList(),
            accountTransfers = emptyList(),
            mortgages = emptyList(),
            charityDonations = emptyList(),
            incomeRecords = emptyList()
        )
    }

    @Before
    fun setUp() {
        todayStr = "2026-12-15"
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `scoped init cache hit empty scope and follow-up quota invariants`() = runTest {
        val advisor = FakeAdvisor()
        val store = InMemorySpriteDailySessionStore()
        val bibleStore = InMemoryBibleVerseHistoryStore()
        val vm = DreamSpriteViewModel(
            advisor = advisor,
            sessionStore = store,
            securityVerifier = FakeVerifier(),
            bibleVerseHistoryStore = bibleStore,
            todayProvider = { todayStr },
            ioDispatcher = testDispatcher
        )
        val input = sampleInput()
        val cfg = SpriteRuntimeConfig(AppLanguage.ZH_TW, refDate, voiceStyle = SpriteVoiceStyle.BIBLE_WISDOM, maxDailyWhispersOverride = 3)

        vm.onSpriteTapped(input, cfg)
        advanceUntilIdle()

        // 1. 首輪成功消耗 1 次額度，並寫入聖經經文去重清單
        vm.applyScopeAndAnalyze(SpriteAnalysisScope.defaultCurrentMonth(refYm), input, cfg)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.aiCallsUsedToday)
        assertEquals(1, advisor.scopedCalls)
        assertTrue(bibleStore.loadRecentBibleRefs().isNotEmpty())

        // 2. 同日同範圍同語氣同指紋快取命中 → 0 額度
        vm.applyScopeAndAnalyze(SpriteAnalysisScope.defaultCurrentMonth(refYm), input, cfg)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.aiCallsUsedToday)
        assertEquals(1, advisor.scopedCalls)

        // 3. 空範圍本地攔截 → 0 額度
        vm.applyScopeAndAnalyze(SpriteAnalysisScope.create(YearMonth.of(2026, 8), YearMonth.of(2026, 9), "台新銀行", refYm), input, cfg)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isEmptyScope)
        assertEquals(1, vm.uiState.value.aiCallsUsedToday)

        // 4. 失敗的追問保留草稿且不扣額度
        vm.updateComposerDraft("為什麼餐飲偏高？")
        advisor.failNextFollowUp = true
        vm.sendFollowUp("為什麼餐飲偏高？", input, cfg)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.aiCallsUsedToday)
        assertEquals("為什麼餐飲偏高？", vm.uiState.value.composerDraft)

        // 5. 越界追問（isOffTopic=true）仍扣 1 次額度
        advisor.failNextFollowUp = false
        advisor.nextOffTopic = true
        vm.sendFollowUp("明天台股會漲嗎？", input, cfg)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.aiCallsUsedToday)

        // 6. What-If 結果改以一般追問送出，達 3/3 後 canAskAiFromWhatIf 變為 false
        vm.openWhatIfSandbox(input, refDate)
        assertTrue(vm.uiState.value.canAskAiFromWhatIf)
        vm.submitWhatIfToAi(input, cfg)
        advanceUntilIdle()
        assertEquals(3, vm.uiState.value.aiCallsUsedToday)
        assertTrue(vm.uiState.value.isDailyLimitReached)
        assertFalse(vm.uiState.value.canAskAiFromWhatIf)
    }

    @Test
    fun `offline json fallback does not charge quota and does not persist thread`() = runTest {
        val advisor = FakeAdvisor().apply { returnOfflineFallback = true }
        val vm = DreamSpriteViewModel(
            advisor = advisor,
            sessionStore = InMemorySpriteDailySessionStore(),
            securityVerifier = FakeVerifier(),
            todayProvider = { todayStr },
            ioDispatcher = testDispatcher
        )
        val input = sampleInput()
        val cfg = SpriteRuntimeConfig(AppLanguage.ZH_TW, refDate)

        vm.onSpriteTapped(input, cfg)
        advanceUntilIdle()
        vm.applyScopeAndAnalyze(SpriteAnalysisScope.defaultCurrentMonth(refYm), input, cfg)
        advanceUntilIdle()

        assertEquals(0, vm.uiState.value.aiCallsUsedToday)
        assertTrue(vm.uiState.value.todayThreads.isEmpty())
        assertTrue(vm.uiState.value.lastOfflineFallbackInsight != null)
    }

    @Test
    fun `ON_RESUME rollover defers while sheet open and onAccountSwitching clears state`() = runTest {
        val advisor = FakeAdvisor()
        val vm = DreamSpriteViewModel(
            advisor = advisor,
            sessionStore = InMemorySpriteDailySessionStore(),
            securityVerifier = FakeVerifier(),
            todayProvider = { todayStr },
            ioDispatcher = testDispatcher
        )
        val input = sampleInput()
        val cfg = SpriteRuntimeConfig(AppLanguage.ZH_TW, refDate)

        vm.onSpriteTapped(input, cfg)
        advanceUntilIdle()
        vm.applyScopeAndAnalyze(SpriteAnalysisScope.defaultCurrentMonth(refYm), input, cfg)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.aiCallsUsedToday)

        // 開啟中跨日：不突兀清空，只標記 pendingDateRollover = true
        todayStr = "2026-12-16"
        vm.onResumeCheckDateRollover()
        assertTrue(vm.uiState.value.pendingDateRollover)
        assertEquals(1, vm.uiState.value.todayThreads.size)

        // 收合後 ON_RESUME：立刻清理
        vm.closeSheet()
        vm.onResumeCheckDateRollover()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.pendingDateRollover)
        assertEquals(0, vm.uiState.value.aiCallsUsedToday)
        assertTrue(vm.uiState.value.todayThreads.isEmpty())

        // 切換帳號清理
        vm.onAccountSwitching()
        assertNull(vm.uiState.value.activeThreadId)
        assertEquals("", vm.uiState.value.composerDraft)
    }
}
