package io.github.bojiunwang.dreambar.ui.viewmodel

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bojiunwang.dreambar.core.AppCheckVerificationException
import io.github.bojiunwang.dreambar.core.CrashReporter
import io.github.bojiunwang.dreambar.core.hasValidSessionAppCheck
import io.github.bojiunwang.dreambar.core.invalidateSessionAppCheck
import io.github.bojiunwang.dreambar.core.verifyAppCheckBeforeAiCall
import io.github.bojiunwang.dreambar.data.remote.AiFeaturePausedException
import io.github.bojiunwang.dreambar.data.remote.AiTemplateNotFoundException
import io.github.bojiunwang.dreambar.data.remote.FirebaseDreamSpriteAdvisor
import io.github.bojiunwang.dreambar.domain.engine.BibleWisdomCatalog
import io.github.bojiunwang.dreambar.domain.engine.CoachLearningProfileEngine
import io.github.bojiunwang.dreambar.domain.engine.DebtInsightTriggerEngine
import io.github.bojiunwang.dreambar.domain.engine.SpriteLedgerContextBuilder
import io.github.bojiunwang.dreambar.domain.model.AiInteractionLog
import io.github.bojiunwang.dreambar.domain.model.AiInteractionType
import io.github.bojiunwang.dreambar.domain.model.AiModelConfig
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.BibleVerseHistoryStore
import io.github.bojiunwang.dreambar.domain.model.CoachLearningStore
import io.github.bojiunwang.dreambar.domain.model.DailySpritePool
import io.github.bojiunwang.dreambar.domain.model.DailySpriteWhisper
import io.github.bojiunwang.dreambar.domain.model.DebtAnalysisBundle
import io.github.bojiunwang.dreambar.domain.model.DebtTriggerType
import io.github.bojiunwang.dreambar.domain.model.DreamSpriteAdvisor
import io.github.bojiunwang.dreambar.domain.model.FollowUpActionType
import io.github.bojiunwang.dreambar.domain.model.GapFillType
import io.github.bojiunwang.dreambar.domain.model.MAX_DAILY_SPRITE_WHISPERS
import io.github.bojiunwang.dreambar.domain.model.PrepaymentStrategy
import io.github.bojiunwang.dreambar.domain.model.SpriteDailyPoolStore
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
import io.github.bojiunwang.dreambar.domain.model.UserFinancialCoachProfile
import io.github.bojiunwang.dreambar.domain.model.WhatIfScenario
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/**
 * 檔案層級：Presentation / 圓夢小精靈 2.0「結構化互動分析＋人設快取＋What-If 試算＋學習歷程」狀態管理（DreamSpriteViewModel）
 * 套用模式：MVVM + Unidirectional Data Flow + Local Deterministic Engine + Smart Per-Persona Cache
 *
 * 為什麼這樣設計（Why）：
 * 1. 將「本地確定性試算與觸發點（DebtInsightTriggerEngine）」與「Firebase AI Logic 結構化輸出」解耦：
 *    所有金額、省息、期數與現金流解放日皆由本地純 Kotlin 計算，確保零數學幻覺且離線也可降級運作。
 * 2. 支援 6 種教練人設（含「毒舌醒腦」）一鍵切換：若今日已以該人設生成過相同帳本指紋的分析，直接從本地池
 *    零 Token 秒切；並保留每日最多 10 句配額上限與跨日自動重置。
 * 3. 詳細記錄使用者的微決策選擇、追問與 What-If 行為（CoachLearningStore），本地蒸餾為輕量偏好畫像注入
 *    後續 Prompt，同時支援一鍵「重設 AI 學習歷程」。
 */
private const val TAG = "DreamSpriteViewModel"

/**
 * 記憶體內預設儲存（供單元測試或無持久層情境使用）。
 */
class InMemorySpriteDailyPoolStore : SpriteDailyPoolStore {
    private var cached: DailySpritePool? = null
    override suspend fun loadPool(dateKey: String, languageTag: String): DailySpritePool {
        val current = cached
        return if (current != null && current.dateKey == dateKey && current.languageTag == languageTag) {
            current
        } else {
            DailySpritePool(dateKey = dateKey, languageTag = languageTag)
        }
    }

    override suspend fun savePool(pool: DailySpritePool) {
        cached = pool.copy(whispers = pool.whispers.take(AiModelConfig.MAX_SPRITE_MAX_DAILY_WHISPERS))
    }

    override suspend fun clearPool() {
        cached = null
    }
}

/**
 * 記憶體內預設聖經經文章節黑名單儲存（供單元測試或無持久層情境使用）。
 */
class InMemoryBibleVerseHistoryStore : BibleVerseHistoryStore {
    private var recentRefs: List<String> = emptyList()

    override suspend fun loadRecentBibleRefs(): List<String> = recentRefs

    override suspend fun saveRecentBibleRefs(refs: List<String>) {
        recentRefs = refs.distinct()
    }
}

/**
 * 記憶體內預設 AI 學習歷程儲存（供單元測試或未注入 Repository 時使用）。
 */
class InMemoryCoachLearningStore : CoachLearningStore {
    private val logs = mutableListOf<AiInteractionLog>()
    private var profile = UserFinancialCoachProfile()

    override suspend fun loadLogs(): List<AiInteractionLog> {
        return logs.sortedByDescending { it.createdAt }
    }

    override suspend fun loadProfile(): UserFinancialCoachProfile = profile

    override suspend fun recordInteraction(
        log: AiInteractionLog,
        updatedProfile: UserFinancialCoachProfile
    ): Result<Unit> {
        logs += log
        profile = updatedProfile
        return Result.success(Unit)
    }

    override suspend fun resetAllLearning(): Result<Unit> {
        logs.clear()
        profile = UserFinancialCoachProfile()
        return Result.success(Unit)
    }
}

/**
 * 預設安全驗證實作：同一次開啟 App 期間首次呼叫 Gemini AI 前透過 reCAPTCHA / App Check 驗證，
 * 驗證通過且權杖尚未接近過期前免重複驗證；若發生 403 / App Check 錯誤則自動清除並重驗。
 */
class FirebaseRecaptchaAppCheckVerifier : SpriteSecurityVerifier {
    override fun isSessionVerified(): Boolean = hasValidSessionAppCheck()

    override suspend fun verifyBeforeAi() {
        verifyAppCheckBeforeAiCall()
    }

    override fun invalidateSession() {
        invalidateSessionAppCheck()
    }
}

/**
 * What-If 即時試算沙盒目前展開的模式。
 */
enum class SpriteWhatIfMode {
    NONE,
    MORTGAGE_PREPAY,
    INSTALLMENT_PAYOFF,
    NEW_INSTALLMENT
}

@Immutable
data class DreamSpriteUiState(
    val isExpanded: Boolean = false,
    val mood: SpriteMood = SpriteMood.IDLE,
    val activeLens: SpriteInsightLens = SpriteInsightLens.HOLISTIC_DEEP,
    val selectedLens: SpriteInsightLens = SpriteInsightLens.HOLISTIC_DEEP,
    val activeVoiceStyle: SpriteVoiceStyle = SpriteVoiceStyle.WARM_HUMOR,
    val selectedVoiceStyle: SpriteVoiceStyle = SpriteVoiceStyle.WARM_HUMOR,
    val cachedStylesToday: Set<SpriteVoiceStyle> = emptySet(),
    val speechText: String = "",
    val structuredInsight: StructuredSpriteInsight? = null,
    val analysisBundle: DebtAnalysisBundle? = null,
    val isVerifyingSecurity: Boolean = false,
    val isStreaming: Boolean = false,
    val errorMessage: String? = null,
    val isUsingOfflineFallback: Boolean = false,
    val dailyWhispers: List<DailySpriteWhisper> = emptyList(),
    val currentWhisperIndex: Int = 0,
    val maxDailyCount: Int = MAX_DAILY_SPRITE_WHISPERS,
    val selectedDecisionOptionKey: String? = null,
    val selectedDecisionFeedback: String? = null,
    val activeWhatIfMode: SpriteWhatIfMode = SpriteWhatIfMode.NONE,
    val whatIfTargetRecordId: String? = null,
    val whatIfMortgageExtraAmount: Long = 100_000L,
    val whatIfMortgageStrategy: PrepaymentStrategy = PrepaymentStrategy.SHORTEN_TERM,
    val whatIfNewItemAmount: Long = 30_000L,
    val whatIfNewItemPeriods: Int = 12,
    val whatIfScenario: WhatIfScenario? = null,
    val coachProfile: UserFinancialCoachProfile = UserFinancialCoachProfile(),
    val recentLogs: List<AiInteractionLog> = emptyList()
) {
    val dailyGeneratedCount: Int get() = dailyWhispers.size
    val isDailyLimitReached: Boolean get() = dailyWhispers.size >= maxDailyCount
    val canBrowsePrevious: Boolean get() = dailyWhispers.size > 1 && !isStreaming
    val canBrowseNext: Boolean get() = dailyWhispers.size > 1 && !isStreaming
    val hasPendingLensChange: Boolean get() = speechText.isNotBlank() && selectedLens != activeLens
    val hasPendingVoiceStyleChange: Boolean
        get() = speechText.isNotBlank() && selectedVoiceStyle != activeVoiceStyle
    val hasPendingSelectionChange: Boolean
        get() = hasPendingLensChange || hasPendingVoiceStyleChange
}

class DreamSpriteViewModel(
    private val advisor: DreamSpriteAdvisor = FirebaseDreamSpriteAdvisor(),
    private val poolStore: SpriteDailyPoolStore = InMemorySpriteDailyPoolStore(),
    private val securityVerifier: SpriteSecurityVerifier = FirebaseRecaptchaAppCheckVerifier(),
    private val bibleVerseHistoryStore: BibleVerseHistoryStore = InMemoryBibleVerseHistoryStore(),
    private val learningStore: CoachLearningStore = InMemoryCoachLearningStore(),
    private val todayProvider: () -> String = { LocalDate.now().toString() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(DreamSpriteUiState())
    val uiState: StateFlow<DreamSpriteUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null
    private var lastShownPoolIndex: Int = -1
    private var hasExplicitVoiceStyleSelection: Boolean = false

    /**
     * 串列化所有「今日語錄池」的讀寫鎖，避免快速關閉／重開小精靈或作答微決策、缺口補齊時發生競態覆寫。
     */
    private val poolMutex = Mutex()
    private var loadedPoolDateKey: String? = null
    private var loadedPoolLangTag: String? = null
    private val answeredDecisionDatesInSession = mutableSetOf<String>()
    private val answeredDecisionKeysInSession = mutableSetOf<String>()
    private val answeredGapKeysInSession = mutableSetOf<Pair<GapFillType, String>>()

    /**
     * 點擊懸浮城堡小精靈：
     * - 泡泡已開啟 → 收合回待命。
     * - 泡泡關閉 → 展開互動面板、在本地即時掃描觸發點與學習畫像，並載入今日已保存語錄（不自動消耗 AI 次數）。
     */
    fun onSpriteTapped(snapshot: SpriteLedgerSnapshot) {
        if (_uiState.value.isExpanded) {
            closeBubble()
            return
        }
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            val today = todayProvider()
            val langTag = snapshot.language.tag
            val dailyCap = snapshot.effectiveMaxDailyWhispers
            val analysisBundle = DebtInsightTriggerEngine.analyze(snapshot)
            val coachProfile = runCatching { learningStore.loadProfile() }.getOrDefault(UserFinancialCoachProfile())
            val recentLogs = runCatching { learningStore.loadLogs().take(30) }.getOrDefault(emptyList())

            val existing = poolMutex.withLock {
                val loaded = runCatching {
                    poolStore.loadPool(dateKey = today, languageTag = langTag).whispers
                }.getOrDefault(emptyList())
                if (loaded.isNotEmpty()) {
                    loadedPoolDateKey = today
                    loadedPoolLangTag = langTag
                    loaded
                } else if (
                    loadedPoolDateKey == today &&
                    loadedPoolLangTag.equals(langTag, ignoreCase = true) &&
                    _uiState.value.dailyWhispers.isNotEmpty()
                ) {
                    // 防呆：同一天、同語系若記憶體已有今日分析但暫時讀空，立即回補持久化而不歸零為 0/10
                    val preserved = _uiState.value.dailyWhispers
                    withContext(NonCancellable) {
                        try {
                            poolStore.savePool(
                                DailySpritePool(
                                    dateKey = today,
                                    languageTag = langTag,
                                    whispers = preserved
                                )
                            )
                        } catch (_: Throwable) {
                            // 持久化回補失敗不阻斷目前記憶體語錄顯示
                        }
                    }
                    preserved
                } else {
                    loadedPoolDateKey = today
                    loadedPoolLangTag = langTag
                    emptyList()
                }
            }
            val cachedStyles = existing.map { it.voiceStyle }.toSet()

            if (existing.isNotEmpty()) {
                val targetIndex = when {
                    lastShownPoolIndex in existing.indices -> lastShownPoolIndex
                    else -> existing.indexOfLast { it.voiceStyle == snapshot.voiceStyle }
                        .takeIf { it >= 0 } ?: existing.lastIndex
                }
                showCachedWhisperAt(
                    whispers = existing,
                    index = targetIndex,
                    snapshot = snapshot,
                    dailyCap = dailyCap,
                    analysisBundle = analysisBundle,
                    coachProfile = coachProfile,
                    recentLogs = recentLogs,
                    cachedStyles = cachedStyles
                )
            } else {
                hasExplicitVoiceStyleSelection = false
                _uiState.update {
                    it.copy(
                        isExpanded = true,
                        mood = SpriteMood.IDLE,
                        activeVoiceStyle = snapshot.voiceStyle,
                        selectedVoiceStyle = snapshot.voiceStyle,
                        cachedStylesToday = emptySet(),
                        speechText = "",
                        structuredInsight = null,
                        analysisBundle = analysisBundle,
                        isVerifyingSecurity = false,
                        isStreaming = false,
                        errorMessage = null,
                        isUsingOfflineFallback = false,
                        dailyWhispers = emptyList(),
                        currentWhisperIndex = 0,
                        maxDailyCount = dailyCap,
                        selectedDecisionOptionKey = null,
                        selectedDecisionFeedback = null,
                        activeWhatIfMode = SpriteWhatIfMode.NONE,
                        whatIfScenario = null,
                        coachProfile = coachProfile,
                        recentLogs = recentLogs
                    )
                }
            }
        }
    }

    /**
     * 在泡泡框內點選深度分析選項：僅切換待套用選項，按下「開始分析」按鈕後才真正執行分析。
     */
    fun selectLens(lens: SpriteInsightLens) {
        if (_uiState.value.isStreaming) return
        _uiState.update { state ->
            state.copy(
                selectedLens = lens,
                errorMessage = null
            )
        }
    }

    /**
     * 在泡泡框內單選 AI 教練風格（含「毒舌醒腦」共 6 種風格）：
     * 與下方分析視角（`selectLens`）保持一致的兩段式單選流程——僅更新待套用風格（`selectedVoiceStyle`），
     * 不立即送出 AI 分析也不消耗每日配額，待使用者確認風格與視角後按下「開始分析／套用並分析」才正式套用。
     */
    fun selectVoiceStyle(style: SpriteVoiceStyle, snapshot: SpriteLedgerSnapshot? = null) {
        if (_uiState.value.isStreaming) return
        hasExplicitVoiceStyleSelection = true
        _uiState.update { state ->
            val hasDisplayedInsight = state.speechText.isNotBlank() || state.structuredInsight != null
            state.copy(
                selectedVoiceStyle = style,
                activeVoiceStyle = if (hasDisplayedInsight) state.activeVoiceStyle else style,
                errorMessage = null
            )
        }
    }

    /**
     * 按下「開始分析／套用並分析」按鈕：套用目前單選的教練風格與剖析維度，執行 reCAPTCHA 驗證並向 Gemini 產生結構化深度解析
     * （若切換至今日已快取且帳本未變的風格＋維度組合則零 Token 秒切；若當日已達 10 句上限則從今日語錄池輪播）。
     */
    fun analyzeSelectedLens(snapshot: SpriteLedgerSnapshot) {
        val currentState = _uiState.value
        val targetStyle = if (hasExplicitVoiceStyleSelection) {
            currentState.selectedVoiceStyle
        } else {
            snapshot.voiceStyle
        }
        val isPendingStyleSwitch =
            (currentState.speechText.isNotBlank() || currentState.structuredInsight != null) &&
                targetStyle != currentState.activeVoiceStyle
        hasExplicitVoiceStyleSelection = false
        triggerNextOrRotate(
            snapshot = snapshot.copy(voiceStyle = targetStyle),
            preferredLens = currentState.selectedLens,
            whatIfScenario = null,
            allowCachedStyleReuse = isPendingStyleSwitch
        )
    }

    /**
     * 在今日已收藏的語錄中翻回上一句（純本地零消耗）。
     */
    fun showPreviousWhisper(snapshot: SpriteLedgerSnapshot) {
        val list = _uiState.value.dailyWhispers
        if (list.size <= 1 || _uiState.value.isStreaming) return
        val nextIdx = (_uiState.value.currentWhisperIndex - 1 + list.size) % list.size
        showCachedWhisperAt(list, nextIdx, snapshot)
    }

    /**
     * 在今日已收藏的語錄中翻到下一句（純本地零消耗）。
     */
    fun showNextCachedWhisper(snapshot: SpriteLedgerSnapshot) {
        val list = _uiState.value.dailyWhispers
        if (list.size <= 1 || _uiState.value.isStreaming) return
        val nextIdx = (_uiState.value.currentWhisperIndex + 1) % list.size
        showCachedWhisperAt(list, nextIdx, snapshot)
    }

    /**
     * 錯誤重試：重新以目前選取的分析選項向 Gemini 請求深度分析。
     */
    fun retryCurrentInsight(snapshot: SpriteLedgerSnapshot) {
        analyzeSelectedLens(snapshot)
    }

    /**
     * 點擊互動追問 Chip：
     * - 聯動帳本卡片（聚焦分期或房貸）
     * - 展開本地即時 What-If 試算沙盒（房貸提前還款／分期提早結清／模擬新增分期）
     * - 或直接切換下一個深度剖析角度
     */
    fun onFollowUpChipClicked(
        chip: SpriteFollowUpChip,
        snapshot: SpriteLedgerSnapshot,
        onFocusRecord: (TargetRecordType, String) -> Unit
    ) {
        if (_uiState.value.isStreaming) return

        // 非同步記錄互動歷程（不阻塞 UI 回應）
        viewModelScope.launch {
            val (profile, logs) = appendInteractionAndDistill(
                log = AiInteractionLog(
                    id = newLogId(),
                    type = AiInteractionType.FOLLOW_UP_CHIP_TAPPED,
                    triggerType = _uiState.value.analysisBundle?.triggers?.firstOrNull()?.type,
                    targetRecordType = chip.targetRecordType,
                    targetRecordId = chip.targetRecordId,
                    questionKey = chip.chipId,
                    selectedOptionKey = chip.actionType.name,
                    selectedOptionLabel = chip.label
                ),
                fallbackVoiceStyle = _uiState.value.activeVoiceStyle
            )
            _uiState.update { it.copy(coachProfile = profile, recentLogs = logs) }
        }

        when (chip.actionType) {
            FollowUpActionType.FOCUS_RECORD -> {
                val targetId = chip.targetRecordId
                val targetType = chip.targetRecordType
                if (targetType == TargetRecordType.DAILY_EXPENSE) {
                    closeBubble()
                    onFocusRecord(TargetRecordType.DAILY_EXPENSE, targetId.orEmpty())
                } else if (!targetId.isNullOrBlank() && targetType != TargetRecordType.NONE) {
                    closeBubble()
                    onFocusRecord(targetType, targetId)
                }
            }

            FollowUpActionType.OPEN_DAILY_EXPENSES -> {
                closeBubble()
                onFocusRecord(TargetRecordType.DAILY_EXPENSE, chip.targetRecordId.orEmpty())
            }

            FollowUpActionType.PREVIEW_PAYOFF_CASHFLOW -> {
                val item = snapshot.activeInstallments.firstOrNull { it.id == chip.targetRecordId }
                    ?: snapshot.activeInstallments.minByOrNull { it.remainingPeriods }
                if (item != null) {
                    val scenario = DebtInsightTriggerEngine.simulateInstallmentPayoff(snapshot, item.id)
                    if (scenario != null) {
                        _uiState.update {
                            it.copy(
                                activeWhatIfMode = SpriteWhatIfMode.INSTALLMENT_PAYOFF,
                                whatIfTargetRecordId = item.id,
                                whatIfScenario = scenario
                            )
                        }
                    }
                }
            }

            FollowUpActionType.OPEN_WHAT_IF_PREPAY -> {
                val loanSummary = snapshot.mortgagePortfolio.loanSummaries.firstOrNull {
                    it.loan.id == chip.targetRecordId && !it.isPaidOff
                } ?: snapshot.mortgagePortfolio.loanSummaries.firstOrNull { !it.isPaidOff }
                if (loanSummary != null) {
                    val extra = _uiState.value.whatIfMortgageExtraAmount
                    val strategy = _uiState.value.whatIfMortgageStrategy
                    val scenario = DebtInsightTriggerEngine.simulateMortgagePrepayment(
                        loan = loanSummary.loan,
                        extraAmount = extra,
                        strategy = strategy,
                        referenceDate = snapshot.todayDate
                    )
                    _uiState.update {
                        it.copy(
                            activeWhatIfMode = SpriteWhatIfMode.MORTGAGE_PREPAY,
                            whatIfTargetRecordId = loanSummary.loan.id,
                            whatIfScenario = scenario
                        )
                    }
                }
            }

            FollowUpActionType.OPEN_WHAT_IF_NEW_ITEM -> {
                val amount = _uiState.value.whatIfNewItemAmount
                val periods = _uiState.value.whatIfNewItemPeriods
                val scenario = DebtInsightTriggerEngine.simulateNewInstallment(
                    snapshot = snapshot,
                    totalAmount = amount,
                    periods = periods
                )
                _uiState.update {
                    it.copy(
                        activeWhatIfMode = SpriteWhatIfMode.NEW_INSTALLMENT,
                        whatIfTargetRecordId = null,
                        whatIfScenario = scenario
                    )
                }
            }

            FollowUpActionType.ASK_NEXT_ANGLE -> {
                val lenses = SpriteInsightLens.entries
                val nextLens = lenses[(_uiState.value.activeLens.ordinal + 1) % lenses.size]
                selectLens(nextLens)
                analyzeSelectedLens(snapshot)
            }
        }
    }

    /**
     * 點擊二選一微決策選項：
     * 1. 若本次對話已做過決策，直接忽略重複點擊，避免同一題目被重複計入學習歷程；
     * 2. 當次展開期間保留選中回饋讓使用者完整閱讀，同時只把快取池中的「微決策按鈕區塊（`microDecision`）」清空，
     *    完整保留當日所有分析內容與 `X/10` 配額進度；
     * 3. 使用 `NonCancellable + poolMutex` 優先將清理後的語錄池寫入持久化儲存，確保立刻關閉重開也能生效，
     *    再同步將決策記錄寫入學習歷程並蒸餾偏好畫像。
     */
    fun onMicroDecisionSelected(
        decision: SpriteMicroDecision,
        isOptionA: Boolean
    ) {
        // 防止同一次開啟泡泡內重複點擊 A/B 造成重複決策記錄
        if (_uiState.value.selectedDecisionOptionKey != null) return

        val choiceKey = if (isOptionA) decision.optionAKey else decision.optionBKey
        val choiceLabel = if (isOptionA) decision.optionALabel else decision.optionBLabel
        val feedback = if (isOptionA) decision.optionAFeedback else decision.optionBFeedback
        val today = todayProvider()
        val normalizedQuestionKey = decision.questionKey.trim()

        answeredDecisionDatesInSession += today
        if (normalizedQuestionKey.isNotEmpty()) {
            answeredDecisionKeysInSession += normalizedQuestionKey
        }

        // 先於記憶體內同步移除今日快取清單中的 microDecision（保留目前畫面中的 structuredInsight 以顯示剛選中的回饋）
        val cleanedInMemory = stripMicroDecisions(_uiState.value.dailyWhispers)
        _uiState.update {
            it.copy(
                selectedDecisionOptionKey = choiceKey,
                selectedDecisionFeedback = feedback,
                dailyWhispers = cleanedInMemory
            )
        }

        viewModelScope.launch {
            // 第一時間以 NonCancellable + Mutex 寫回僅移除 microDecision 的語錄池，不等慢速雲端 I/O，
            // 確保使用者馬上關閉再重開小精靈時，先前的分析與 X/10 進度完整保留，僅不再顯示微決策按鈕區。
            val persistedCleaned = withContext(NonCancellable) {
                updatePersistedDailyPoolLocked(
                    today = today,
                    fallbackWhispers = cleanedInMemory,
                    transform = ::stripMicroDecisions
                )
            }

            val (profile, logs) = withContext(NonCancellable) {
                appendInteractionAndDistill(
                    log = AiInteractionLog(
                        id = newLogId(),
                        type = AiInteractionType.MICRO_DECISION,
                        triggerType = _uiState.value.analysisBundle?.triggers?.firstOrNull()?.type,
                        questionKey = decision.questionKey,
                        selectedOptionKey = choiceKey,
                        selectedOptionLabel = choiceLabel,
                        contextMetricsJson = """{"date":"$today"}"""
                    ),
                    fallbackVoiceStyle = _uiState.value.activeVoiceStyle
                )
            }

            _uiState.update {
                it.copy(
                    coachProfile = profile,
                    recentLogs = logs,
                    dailyWhispers = if (persistedCleaned.isNotEmpty()) persistedCleaned else it.dailyWhispers
                )
            }
        }
    }

    /**
     * What-If 沙盒：拖拉房貸提前還款金額或切換「縮短期數／降低月付」時純本地即時重算（60fps 零延遲）。
     */
    fun updateWhatIfMortgagePrepay(
        extraAmount: Long,
        strategy: PrepaymentStrategy,
        snapshot: SpriteLedgerSnapshot
    ) {
        val targetId = _uiState.value.whatIfTargetRecordId
        val loanSummary = snapshot.mortgagePortfolio.loanSummaries.firstOrNull {
            it.loan.id == targetId && !it.isPaidOff
        } ?: snapshot.mortgagePortfolio.loanSummaries.firstOrNull { !it.isPaidOff }
            ?: return

        val scenario = DebtInsightTriggerEngine.simulateMortgagePrepayment(
            loan = loanSummary.loan,
            extraAmount = extraAmount,
            strategy = strategy,
            referenceDate = snapshot.todayDate
        )
        _uiState.update {
            it.copy(
                activeWhatIfMode = SpriteWhatIfMode.MORTGAGE_PREPAY,
                whatIfTargetRecordId = loanSummary.loan.id,
                whatIfMortgageExtraAmount = extraAmount,
                whatIfMortgageStrategy = strategy,
                whatIfScenario = scenario
            )
        }
    }

    /**
     * What-If 沙盒：拖拉模擬新增分期金額或切換期數時純本地即時重算。
     */
    fun updateWhatIfNewInstallment(
        totalAmount: Long,
        periods: Int,
        snapshot: SpriteLedgerSnapshot
    ) {
        val scenario = DebtInsightTriggerEngine.simulateNewInstallment(
            snapshot = snapshot,
            totalAmount = totalAmount,
            periods = periods
        )
        _uiState.update {
            it.copy(
                activeWhatIfMode = SpriteWhatIfMode.NEW_INSTALLMENT,
                whatIfNewItemAmount = totalAmount,
                whatIfNewItemPeriods = periods,
                whatIfScenario = scenario
            )
        }
    }

    fun closeWhatIfSandbox() {
        _uiState.update {
            it.copy(
                activeWhatIfMode = SpriteWhatIfMode.NONE,
                whatIfScenario = null
            )
        }
    }

    /**
     * 確認目前 What-If 試算情境，將精準試算結果交給 Gemini 產生專屬風險提醒與行動解讀。
     */
    fun confirmWhatIfForAi(snapshot: SpriteLedgerSnapshot) {
        val scenario = _uiState.value.whatIfScenario ?: return
        val style = _uiState.value.selectedVoiceStyle
        hasExplicitVoiceStyleSelection = false
        val (choiceKey, choiceLabel, targetType) = when (scenario) {
            is WhatIfScenario.MortgageExtraPrepayment -> Triple(
                if (scenario.strategy == PrepaymentStrategy.SHORTEN_TERM) "shorten_term" else "reduce_payment",
                "${scenario.loanName} +NT$${scenario.extraAmount}",
                TargetRecordType.MORTGAGE
            )
            is WhatIfScenario.InstallmentPayoffPreview -> Triple(
                "clear_installment",
                scenario.itemName,
                TargetRecordType.INSTALLMENT
            )
            is WhatIfScenario.NewInstallmentStressTest -> Triple(
                "new_installment_stress",
                "NT$${scenario.simulatedTotalAmount} / ${scenario.simulatedPeriods}m",
                TargetRecordType.NONE
            )
        }
        viewModelScope.launch {
            val (profile, logs) = appendInteractionAndDistill(
                log = AiInteractionLog(
                    id = newLogId(),
                    type = AiInteractionType.WHAT_IF_CONFIRMED,
                    targetRecordType = targetType,
                    targetRecordId = _uiState.value.whatIfTargetRecordId,
                    questionKey = "what_if_confirmed",
                    selectedOptionKey = choiceKey,
                    selectedOptionLabel = choiceLabel
                ),
                fallbackVoiceStyle = style
            )
            _uiState.update { it.copy(coachProfile = profile, recentLogs = logs) }
        }
        triggerNextOrRotate(
            snapshot = snapshot.copy(voiceStyle = style),
            preferredLens = _uiState.value.selectedLens,
            whatIfScenario = scenario
        )
    }

    /**
     * Phase 3 主動反問補齊資料缺口：
     * 使用者點選快速單選 Chip（例如房貸綁約期 0/2/3 年、或分期是否真 0 利率）後，
     * 立刻透過回呼寫回 Room + Firestore，僅移除今日快取語錄中已補齊的該缺口提示卡片，
     * 絕不清空今日已生成的分析內容與 `X/10` 配額進度。
     */
    fun onGapFillAnswered(
        gapPrompt: SpriteGapFillPrompt,
        choiceIndex: Int,
        onPersistMortgageLockIn: (loanId: String, lockInPeriodMonths: Int?, penaltyRate: Double) -> Unit,
        onPersistInstallmentZeroApr: (itemId: String, isTrueZeroApr: Boolean, handlingFee: Long) -> Unit
    ) {
        val choiceLabel = gapPrompt.quickChoices.getOrNull(choiceIndex).orEmpty()
        val today = todayProvider()
        val targetType = when (gapPrompt.gapType) {
            GapFillType.MORTGAGE_LOCK_IN -> {
                val (months, penalty) = when (choiceIndex) {
                    0 -> 0 to 0.0
                    1 -> 24 to 1.0
                    else -> 36 to 1.0
                }
                onPersistMortgageLockIn(gapPrompt.targetRecordId, months, penalty)
                TargetRecordType.MORTGAGE
            }

            GapFillType.INSTALLMENT_ZERO_APR -> {
                val isTrueZeroApr = choiceIndex == 0
                onPersistInstallmentZeroApr(gapPrompt.targetRecordId, isTrueZeroApr, 0L)
                TargetRecordType.INSTALLMENT
            }
        }

        val gapKey = gapPrompt.gapType to gapPrompt.targetRecordId
        answeredGapKeysInSession += gapKey

        // 立即從目前顯示的卡片與今日語錄清單隱藏已補齊的該筆缺口提示，完整保留所有歷史分析與配額計數
        val cleanedInMemory = stripMatchingGapFill(_uiState.value.dailyWhispers, gapPrompt)
        _uiState.update { state ->
            state.copy(
                structuredInsight = state.structuredInsight?.copy(gapFillPrompt = null),
                dailyWhispers = cleanedInMemory
            )
        }

        viewModelScope.launch {
            // 僅更新已保存語錄池中的該筆 gapFillPrompt，絕不呼叫 clearPool() 導致重開變回 0/10
            val persistedCleaned = withContext(NonCancellable) {
                updatePersistedDailyPoolLocked(
                    today = today,
                    fallbackWhispers = cleanedInMemory
                ) { whispers -> stripMatchingGapFill(whispers, gapPrompt) }
            }

            val (profile, logs) = withContext(NonCancellable) {
                appendInteractionAndDistill(
                    log = AiInteractionLog(
                        id = newLogId(),
                        type = AiInteractionType.GAP_FILLED,
                        targetRecordType = targetType,
                        targetRecordId = gapPrompt.targetRecordId,
                        questionKey = gapPrompt.gapType.name,
                        selectedOptionKey = "${gapPrompt.gapType.name}_$choiceIndex",
                        selectedOptionLabel = choiceLabel.ifEmpty { "$choiceIndex" }
                    ),
                    fallbackVoiceStyle = _uiState.value.activeVoiceStyle
                )
            }
            _uiState.update {
                it.copy(
                    coachProfile = profile,
                    recentLogs = logs,
                    dailyWhispers = if (persistedCleaned.isNotEmpty()) persistedCleaned else it.dailyWhispers
                )
            }
        }
    }

    /**
     * 一鍵重設 AI 學習歷程：清除本地與雲端的互動紀錄與偏好畫像，讓後續新分析回歸初始偏好；
     * 同時完整保留今日語錄池與當日已使用次數（`X/10`），不因重設學習而歸零配額或清空歷史分析。
     */
    fun resetAiLearning(onComplete: () -> Unit = {}) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            withContext(NonCancellable) {
                poolMutex.withLock {
                    try {
                        learningStore.resetAllLearning()
                    } catch (_: Throwable) {
                    }
                    answeredDecisionDatesInSession.clear()
                    answeredDecisionKeysInSession.clear()
                }
            }
            _uiState.update { state ->
                val currentWhisper = state.dailyWhispers.getOrNull(state.currentWhisperIndex)
                state.copy(
                    structuredInsight = currentWhisper?.structuredInsight ?: state.structuredInsight,
                    selectedDecisionOptionKey = null,
                    selectedDecisionFeedback = null,
                    coachProfile = UserFinancialCoachProfile(),
                    recentLogs = emptyList(),
                    errorMessage = null
                )
            }
            onComplete()
        }
    }

    fun closeBubble() {
        activeJob?.cancel()
        activeJob = null
        _uiState.update {
            it.copy(
                isExpanded = false,
                isVerifyingSecurity = false,
                isStreaming = false,
                mood = SpriteMood.IDLE
            )
        }
    }

    private suspend fun appendInteractionAndDistill(
        log: AiInteractionLog,
        fallbackVoiceStyle: SpriteVoiceStyle
    ): Pair<UserFinancialCoachProfile, List<AiInteractionLog>> {
        return runCatching {
            val existingLogs = learningStore.loadLogs()
            val allLogs = listOf(log) + existingLogs
            val distilled = CoachLearningProfileEngine.distillProfile(
                logs = allLogs,
                fallbackStyle = fallbackVoiceStyle
            )
            learningStore.recordInteraction(log, distilled)
            distilled to allLogs.take(30)
        }.getOrElse {
            _uiState.value.coachProfile to _uiState.value.recentLogs
        }
    }

    private fun triggerNextOrRotate(
        snapshot: SpriteLedgerSnapshot,
        preferredLens: SpriteInsightLens?,
        whatIfScenario: WhatIfScenario?,
        allowCachedStyleReuse: Boolean = false
    ) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            executeAiAnalysis(
                snapshot = snapshot,
                preferredLens = preferredLens,
                whatIfScenario = whatIfScenario,
                allowCachedStyleReuse = allowCachedStyleReuse
            )
        }
    }

    private suspend fun executeAiAnalysis(
        snapshot: SpriteLedgerSnapshot,
        preferredLens: SpriteInsightLens?,
        whatIfScenario: WhatIfScenario?,
        allowCachedStyleReuse: Boolean = false
    ) {
        val today = todayProvider()
        val langTag = snapshot.language.tag
        val dailyCap = snapshot.effectiveMaxDailyWhispers
        val analysisBundle = DebtInsightTriggerEngine.analyze(snapshot)
        val (coachProfile, recentLogs) = if (allowCachedStyleReuse) {
            appendInteractionAndDistill(
                log = AiInteractionLog(
                    id = newLogId(),
                    type = AiInteractionType.PERSONA_SELECTED,
                    questionKey = "persona_switch",
                    selectedOptionKey = snapshot.voiceStyle.name,
                    selectedOptionLabel = snapshot.voiceStyle.name
                ),
                fallbackVoiceStyle = snapshot.voiceStyle
            )
        } else {
            val loadedProfile = runCatching { learningStore.loadProfile() }.getOrDefault(_uiState.value.coachProfile)
            val loadedLogs = runCatching { learningStore.loadLogs().take(30) }.getOrDefault(_uiState.value.recentLogs)
            loadedProfile to loadedLogs
        }
        val existing = poolMutex.withLock {
            val loaded = runCatching {
                poolStore.loadPool(dateKey = today, languageTag = langTag).whispers
            }.getOrDefault(emptyList())
            loadedPoolDateKey = today
            loadedPoolLangTag = langTag
            loaded
        }
        val cachedStyles = existing.map { it.voiceStyle }.toSet()

        // 若使用者切換風格並按下「套用並分析」，優先命中今日同風格＋同維度＋同帳本指紋的本地快取（零重複 Token 消耗）
        if (allowCachedStyleReuse && whatIfScenario == null) {
            val freshMatchIndex = existing.indexOfLast { w ->
                w.voiceStyle == snapshot.voiceStyle &&
                    (preferredLens == null || w.lens == preferredLens) &&
                    (w.ledgerFingerprint.isBlank() || w.ledgerFingerprint == analysisBundle.ledgerFingerprint)
            }
            val fallbackStyleIndex = if (existing.size >= dailyCap) {
                existing.indexOfLast { it.voiceStyle == snapshot.voiceStyle }
            } else {
                -1
            }
            val hitIndex = if (freshMatchIndex >= 0) freshMatchIndex else fallbackStyleIndex
            if (hitIndex >= 0) {
                showCachedWhisperAt(
                    whispers = existing,
                    index = hitIndex,
                    snapshot = snapshot,
                    dailyCap = dailyCap,
                    analysisBundle = analysisBundle,
                    coachProfile = coachProfile,
                    recentLogs = recentLogs,
                    cachedStyles = cachedStyles
                )
                return
            }
        }

        // 已達今日上限（預設 10 句，可由遠端 Prompt 檔調整）：直接從今日深度語錄池內輪播
        if (existing.size >= dailyCap && whatIfScenario == null) {
            val targetIndex = pickRotationIndex(existing, preferredLens, snapshot.voiceStyle)
            showCachedWhisperAt(
                whispers = existing,
                index = targetIndex,
                snapshot = snapshot,
                dailyCap = dailyCap,
                analysisBundle = analysisBundle,
                coachProfile = coachProfile,
                recentLogs = recentLogs,
                cachedStyles = cachedStyles
            )
            return
        }

        // 遠端緊急開關已暫停小精靈雲端 AI：不執行安全驗證與雲端請求，保留今日快取語錄與試算沙盒，改顯示親切保養提示
        if (!snapshot.spriteAiEnabled) {
            _uiState.update { state ->
                state.copy(
                    isExpanded = true,
                    activeVoiceStyle = snapshot.voiceStyle,
                    selectedVoiceStyle = snapshot.voiceStyle,
                    cachedStylesToday = cachedStyles,
                    mood = SpriteMood.GENTLE_CARE,
                    analysisBundle = analysisBundle,
                    isVerifyingSecurity = false,
                    isStreaming = false,
                    errorMessage = buildAiPausedMessage(snapshot.language),
                    isUsingOfflineFallback = false,
                    dailyWhispers = existing,
                    maxDailyCount = dailyCap,
                    coachProfile = coachProfile,
                    recentLogs = recentLogs
                )
            }
            return
        }

        // 未達今日額度：選取下一個深度分析視角向 Gemini 生成全新結構化剖析
        val lenses = SpriteInsightLens.entries
        val chosenLens = preferredLens ?: lenses[existing.size % lenses.size]
        val previousSummary = SpriteLedgerContextBuilder.buildPreviousSpeechSummary(existing)

        val needsSecurityCheck = !securityVerifier.isSessionVerified()
        _uiState.update {
            it.copy(
                isExpanded = true,
                activeLens = chosenLens,
                activeVoiceStyle = snapshot.voiceStyle,
                selectedVoiceStyle = snapshot.voiceStyle,
                cachedStylesToday = cachedStyles,
                mood = SpriteMood.THINKING,
                speechText = "",
                structuredInsight = null,
                analysisBundle = analysisBundle,
                isVerifyingSecurity = needsSecurityCheck,
                isStreaming = true,
                errorMessage = null,
                isUsingOfflineFallback = false,
                selectedDecisionOptionKey = null,
                selectedDecisionFeedback = null,
                dailyWhispers = existing,
                currentWhisperIndex = existing.size.coerceAtMost(dailyCap - 1),
                maxDailyCount = dailyCap,
                coachProfile = coachProfile,
                recentLogs = recentLogs
            )
        }

        try {
            // 第一道安全關卡：同一次開啟 App 尚未驗證（或權杖過期）時，呼叫 AI 前先通過 reCAPTCHA / App Check
            if (needsSecurityCheck) {
                securityVerifier.verifyBeforeAi()
                _uiState.update { state ->
                    state.copy(isVerifyingSecurity = false)
                }
            }

            // 若選擇「聖經智慧」語氣且尚未帶入黑名單，載入跨日最近 10 則已引用章節
            val existingBibleRefs = if (snapshot.voiceStyle == SpriteVoiceStyle.BIBLE_WISDOM) {
                snapshot.recentBibleRefs.ifEmpty { bibleVerseHistoryStore.loadRecentBibleRefs() }
            } else {
                emptyList()
            }
            val answeredToday = hasAnsweredMicroDecisionToday(recentLogs, today) ||
                today in answeredDecisionDatesInSession
            val answeredKeys = answeredDecisionKeys(recentLogs) + answeredDecisionKeysInSession
            val effectiveSnapshot = snapshot.copy(
                recentBibleRefs = if (snapshot.voiceStyle == SpriteVoiceStyle.BIBLE_WISDOM) {
                    existingBibleRefs
                } else {
                    snapshot.recentBibleRefs
                },
                coachProfile = coachProfile,
                microDecisionAnsweredToday = answeredToday,
                recentAnsweredDecisionKeys = answeredKeys.take(10)
            )

            val rawInsight = advisor.generateStructuredInsight(
                snapshot = effectiveSnapshot,
                lens = chosenLens,
                analysisBundle = analysisBundle,
                previousSpeech = previousSummary,
                whatIfScenario = whatIfScenario,
                onStatusChunk = { accumulated ->
                    val trimmed = accumulated.trimStart()
                    if (trimmed.isNotEmpty() && !trimmed.startsWith("{") && !trimmed.startsWith("```")) {
                        _uiState.update { state ->
                            state.copy(speechText = accumulated)
                        }
                    }
                }
            )

            val displayText = if (rawInsight.headline.isBlank()) {
                rawInsight.body.trim()
            } else {
                rawInsight.combinedPlainText.trim()
            }
            if (displayText.isEmpty()) {
                CrashReporter.log("[DreamSprite] Empty Gemini response for lens=${chosenLens.name}")
                handleFailure(
                    errorMsg = if (effectiveSnapshot.language == AppLanguage.EN) {
                        "Dream Sprite got distracted mid-sentence — tap again to hear the rest!"
                    } else {
                        "小精靈剛剛分神沒說完話，再點一次試試看！"
                    },
                    offlineFallback = DebtInsightTriggerEngine.buildOfflineFallbackInsight(effectiveSnapshot, analysisBundle),
                    analysisBundle = analysisBundle
                )
                return
            }

            // 若為真實結構化回覆且模型未產生缺口反問，自動補上本地偵測到的缺口單選題（Phase 3）；
            // 若今日已完成微決策（或題目鍵已作答過），強制隱藏 microDecision 不再重複打擾。
            val gapEnriched = if (rawInsight.headline.isNotBlank() && rawInsight.gapFillPrompt == null) {
                val gapTrigger = analysisBundle.triggers.firstOrNull {
                    it.type == DebtTriggerType.DATA_GAP_MORTGAGE_LOCK_IN ||
                        it.type == DebtTriggerType.DATA_GAP_INSTALLMENT_ZERO_APR
                }
                rawInsight.copy(
                    gapFillPrompt = gapTrigger?.let {
                        DebtInsightTriggerEngine.buildLocalGapPrompt(
                            trigger = it,
                            isEn = effectiveSnapshot.language == AppLanguage.EN
                        )
                    }
                )
            } else {
                rawInsight
            }
            val latestAnsweredToday = answeredToday || today in answeredDecisionDatesInSession
            val latestAnsweredKeys = answeredKeys + answeredDecisionKeysInSession
            val suppressDecision = latestAnsweredToday ||
                (gapEnriched.microDecision?.questionKey?.trim() in latestAnsweredKeys)
            val enrichedInsight = if (suppressDecision && gapEnriched.microDecision != null) {
                gapEnriched.copy(microDecision = null)
            } else {
                gapEnriched
            }

            val newWhisper = DailySpriteWhisper(
                lens = chosenLens,
                text = displayText,
                voiceStyle = effectiveSnapshot.voiceStyle,
                structuredInsight = enrichedInsight,
                ledgerFingerprint = analysisBundle.ledgerFingerprint,
                learningVersion = coachProfile.learningVersion
            )

            // 使用 NonCancellable + Mutex 讀取最新語錄池再附加保存，避免在分析剛完成時關閉泡泡導致寫入中斷或覆蓋微決策清理結果
            val updatedList = withContext(NonCancellable) {
                poolMutex.withLock {
                    val latestExisting = runCatching {
                        poolStore.loadPool(dateKey = today, languageTag = langTag).whispers
                    }.getOrDefault(existing).ifEmpty { existing }
                    val mergedList = (latestExisting + newWhisper).take(dailyCap)
                    poolStore.savePool(
                        DailySpritePool(
                            dateKey = today,
                            languageTag = langTag,
                            whispers = mergedList
                        )
                    )
                    loadedPoolDateKey = today
                    loadedPoolLangTag = langTag
                    mergedList
                }
            }

            // AI 成功回覆後自動擷取本次引用到的聖經章節，滾動寫入跨日黑名單（最多 10 則）
            if (effectiveSnapshot.voiceStyle == SpriteVoiceStyle.BIBLE_WISDOM) {
                val extractedRefs = BibleWisdomCatalog.extractBibleReferences(displayText)
                if (extractedRefs.isNotEmpty()) {
                    val merged = BibleWisdomCatalog.mergeRecentReferences(
                        existing = existingBibleRefs,
                        newlyExtracted = extractedRefs
                    )
                    withContext(NonCancellable) {
                        bibleVerseHistoryStore.saveRecentBibleRefs(merged)
                    }
                }
            }
            val newIndex = updatedList.lastIndex
            lastShownPoolIndex = newIndex

            _uiState.update { state ->
                state.copy(
                    isExpanded = true,
                    activeLens = chosenLens,
                    selectedLens = chosenLens,
                    activeVoiceStyle = effectiveSnapshot.voiceStyle,
                    selectedVoiceStyle = effectiveSnapshot.voiceStyle,
                    cachedStylesToday = updatedList.map { it.voiceStyle }.toSet(),
                    speechText = displayText,
                    structuredInsight = enrichedInsight,
                    analysisBundle = analysisBundle,
                    isVerifyingSecurity = false,
                    isStreaming = false,
                    mood = inferMoodAfterReply(effectiveSnapshot),
                    errorMessage = null,
                    isUsingOfflineFallback = false,
                    dailyWhispers = updatedList,
                    currentWhisperIndex = newIndex,
                    maxDailyCount = dailyCap,
                    coachProfile = coachProfile,
                    recentLogs = recentLogs
                )
            }
        } catch (e: AppCheckVerificationException) {
            try {
                Log.e(TAG, "Pre-AI reCAPTCHA App Check verification failed", e)
            } catch (_: Throwable) {
            }
            val message = when {
                e.cooldownSeconds > 0L && snapshot.language == AppLanguage.EN ->
                    "reCAPTCHA security check was triggered too quickly (${e.detailMessage}). Please wait ~${e.cooldownSeconds}s and try again!"
                e.cooldownSeconds > 0L ->
                    "reCAPTCHA 安全小檢查剛才太頻繁啦（${e.detailMessage}），稍候約 ${e.cooldownSeconds} 秒再試一次喔！"
                snapshot.language == AppLanguage.EN ->
                    "reCAPTCHA security check hit a snag (${e.detailMessage}) — check your connection and try again!"
                else ->
                    "reCAPTCHA 安全小檢查暫時沒過關（${e.detailMessage}），確認網路後再試一次吧！"
            }
            handleFailure(errorMsg = message, offlineFallback = null, analysisBundle = analysisBundle)
        } catch (e: AiFeaturePausedException) {
            handleFailure(
                errorMsg = buildAiPausedMessage(snapshot.language),
                offlineFallback = null,
                analysisBundle = analysisBundle
            )
        } catch (e: AiTemplateNotFoundException) {
            CrashReporter.recordNonFatal("DreamSpriteTemplateNotFound", e)
            try {
                Log.e(TAG, "Firebase Server Prompt Template '${e.templateId}' not found", e)
            } catch (_: Throwable) {
            }
            val message = if (snapshot.language == AppLanguage.EN) {
                "Cloud AI prompt template '${e.templateId}' is not published in Firebase Console yet. Please create it in Firebase AI Logic → Prompt templates and retry."
            } else {
                "尚未在 Firebase Console 找到雲端 AI 模板「${e.templateId}」，請先於 Firebase AI Logic → Prompt templates 建立後再試。"
            }
            handleFailure(errorMsg = message, offlineFallback = null, analysisBundle = analysisBundle)
        } catch (e: TimeoutCancellationException) {
            CrashReporter.recordNonFatal("DreamSpriteTimeout", e)
            try {
                Log.e(TAG, "Dream Sprite Gemini request timed out after fallback", e)
            } catch (_: Throwable) {
            }
            handleFailure(
                errorMsg = if (snapshot.language == AppLanguage.EN) {
                    "Dream Sprite took a quick breather while connecting — please try again!"
                } else {
                    "連線逾時了，小精靈剛剛飛得有點喘，請再試一次！"
                },
                offlineFallback = DebtInsightTriggerEngine.buildOfflineFallbackInsight(snapshot, analysisBundle),
                analysisBundle = analysisBundle
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msgLower = e.message.orEmpty().lowercase()
            if ("app check" in msgLower ||
                "appcheck" in msgLower ||
                "recaptcha" in msgLower ||
                "403" in msgLower
            ) {
                securityVerifier.invalidateSession()
            }
            CrashReporter.recordNonFatal("DreamSpriteGeminiInference", e)
            try {
                Log.e(TAG, "Dream Sprite Gemini inference failed", e)
            } catch (_: Throwable) {
            }
            handleFailure(
                errorMsg = e.localizedMessage ?: if (snapshot.language == AppLanguage.EN) {
                    "Dream Sprite's cloud signal blinked — tap again in a moment!"
                } else {
                    "小精靈雲端訊號暫時斷線了，稍後再點我一次吧！"
                },
                offlineFallback = DebtInsightTriggerEngine.buildOfflineFallbackInsight(snapshot, analysisBundle),
                analysisBundle = analysisBundle
            )
        }
    }

    private fun pickRotationIndex(
        whispers: List<DailySpriteWhisper>,
        preferredLens: SpriteInsightLens?,
        preferredStyle: SpriteVoiceStyle? = null
    ): Int {
        if (whispers.isEmpty()) return 0
        if (preferredLens != null && preferredStyle != null) {
            val exactMatches = whispers.mapIndexedNotNull { idx, item ->
                if (item.lens == preferredLens && item.voiceStyle == preferredStyle) idx else null
            }
            if (exactMatches.isNotEmpty()) {
                return exactMatches.firstOrNull { it > lastShownPoolIndex } ?: exactMatches.first()
            }
        }
        if (preferredLens != null) {
            val matchingIndices = whispers.mapIndexedNotNull { idx, item ->
                if (item.lens == preferredLens) idx else null
            }
            if (matchingIndices.isNotEmpty()) {
                val nextMatch = matchingIndices.firstOrNull { it > lastShownPoolIndex }
                    ?: matchingIndices.first()
                return nextMatch
            }
        }
        if (preferredStyle != null) {
            val styleMatches = whispers.mapIndexedNotNull { idx, item ->
                if (item.voiceStyle == preferredStyle) idx else null
            }
            if (styleMatches.isNotEmpty()) {
                return styleMatches.firstOrNull { it > lastShownPoolIndex } ?: styleMatches.first()
            }
        }
        return (lastShownPoolIndex + 1) % whispers.size
    }

    private fun showCachedWhisperAt(
        whispers: List<DailySpriteWhisper>,
        index: Int,
        snapshot: SpriteLedgerSnapshot,
        dailyCap: Int = snapshot.effectiveMaxDailyWhispers,
        analysisBundle: DebtAnalysisBundle? = _uiState.value.analysisBundle ?: DebtInsightTriggerEngine.analyze(snapshot),
        coachProfile: UserFinancialCoachProfile = _uiState.value.coachProfile,
        recentLogs: List<AiInteractionLog> = _uiState.value.recentLogs,
        cachedStyles: Set<SpriteVoiceStyle> = whispers.map { it.voiceStyle }.toSet()
    ) {
        if (whispers.isEmpty()) return
        val safeIdx = index.coerceIn(0, whispers.lastIndex)
        val whisper = whispers[safeIdx]
        val today = todayProvider()
        val answeredToday = hasAnsweredMicroDecisionToday(recentLogs, today) ||
            today in answeredDecisionDatesInSession
        val answeredKeys = answeredDecisionKeys(recentLogs) + answeredDecisionKeysInSession
        val rawStructured = whisper.structuredInsight
        val decisionStripped = if (
            rawStructured?.microDecision != null &&
            (answeredToday || rawStructured.microDecision.questionKey.trim() in answeredKeys)
        ) {
            rawStructured.copy(microDecision = null)
        } else {
            rawStructured
        }
        val displayedStructured = if (
            decisionStripped?.gapFillPrompt != null &&
            (decisionStripped.gapFillPrompt.gapType to decisionStripped.gapFillPrompt.targetRecordId) in answeredGapKeysInSession
        ) {
            decisionStripped.copy(gapFillPrompt = null)
        } else {
            decisionStripped
        }
        lastShownPoolIndex = safeIdx
        hasExplicitVoiceStyleSelection = false
        _uiState.update {
            it.copy(
                isExpanded = true,
                activeLens = whisper.lens,
                selectedLens = whisper.lens,
                activeVoiceStyle = whisper.voiceStyle,
                selectedVoiceStyle = whisper.voiceStyle,
                cachedStylesToday = cachedStyles,
                speechText = whisper.text,
                structuredInsight = displayedStructured,
                analysisBundle = analysisBundle,
                isVerifyingSecurity = false,
                isStreaming = false,
                mood = inferMoodAfterReply(snapshot),
                errorMessage = null,
                isUsingOfflineFallback = false,
                selectedDecisionOptionKey = null,
                selectedDecisionFeedback = null,
                dailyWhispers = whispers,
                currentWhisperIndex = safeIdx,
                maxDailyCount = dailyCap,
                coachProfile = coachProfile,
                recentLogs = recentLogs
            )
        }
    }

    /**
     * 在 `poolMutex` 鎖保護下，針對今日已保存的語錄池進行局部欄位清理（例如僅移除 `microDecision` 或已作答的 `gapFillPrompt`），
     * 確保歷史分析全文、追問 Chips 與 `X/10` 每日配額完全保留而不被覆寫或歸零。
     */
    private suspend fun updatePersistedDailyPoolLocked(
        today: String,
        fallbackWhispers: List<DailySpriteWhisper>,
        transform: (List<DailySpriteWhisper>) -> List<DailySpriteWhisper>
    ): List<DailySpriteWhisper> = poolMutex.withLock {
        val candidateTags = buildList {
            loadedPoolLangTag?.let { add(it) }
            AppLanguage.entries.forEach { lang ->
                if (none { it.equals(lang.tag, ignoreCase = true) }) {
                    add(lang.tag)
                }
            }
        }
        val persistedEntry = candidateTags.firstNotNullOfOrNull { tag ->
            val pool = runCatching { poolStore.loadPool(today, tag) }.getOrNull()
            if (pool != null && pool.whispers.isNotEmpty()) tag to pool.whispers else null
        }

        val targetLangTag = persistedEntry?.first ?: loadedPoolLangTag ?: AppLanguage.ZH_TW.tag
        val sourceWhispers = persistedEntry?.second ?: fallbackWhispers
        if (sourceWhispers.isEmpty()) return@withLock emptyList()

        val cleaned = transform(sourceWhispers)
        try {
            poolStore.savePool(
                DailySpritePool(
                    dateKey = today,
                    languageTag = targetLangTag,
                    whispers = cleaned
                )
            )
            loadedPoolDateKey = today
            loadedPoolLangTag = targetLangTag
        } catch (_: Throwable) {
            // 持久化失敗時仍回傳清理後清單，維持記憶體狀態一致
        }
        cleaned
    }

    private fun stripMicroDecisions(whispers: List<DailySpriteWhisper>): List<DailySpriteWhisper> =
        whispers.map { whisper ->
            val insight = whisper.structuredInsight
            if (insight?.microDecision != null) {
                whisper.copy(structuredInsight = insight.copy(microDecision = null))
            } else {
                whisper
            }
        }

    private fun stripMatchingGapFill(
        whispers: List<DailySpriteWhisper>,
        answeredPrompt: SpriteGapFillPrompt
    ): List<DailySpriteWhisper> =
        whispers.map { whisper ->
            val insight = whisper.structuredInsight
            val existingGap = insight?.gapFillPrompt
            if (
                existingGap != null &&
                existingGap.gapType == answeredPrompt.gapType &&
                existingGap.targetRecordId == answeredPrompt.targetRecordId
            ) {
                whisper.copy(structuredInsight = insight.copy(gapFillPrompt = null))
            } else {
                whisper
            }
        }

    private fun handleFailure(
        errorMsg: String,
        offlineFallback: StructuredSpriteInsight?,
        analysisBundle: DebtAnalysisBundle?
    ) {
        _uiState.update { state ->
            state.copy(
                isVerifyingSecurity = false,
                isStreaming = false,
                mood = SpriteMood.GENTLE_CARE,
                errorMessage = errorMsg,
                structuredInsight = offlineFallback,
                analysisBundle = analysisBundle ?: state.analysisBundle,
                isUsingOfflineFallback = offlineFallback != null
            )
        }
    }

    private fun hasAnsweredMicroDecisionToday(
        logs: List<AiInteractionLog>,
        today: String
    ): Boolean = logs.any { log ->
        if (log.type != AiInteractionType.MICRO_DECISION) return@any false
        if (log.contextMetricsJson.contains("\"date\":\"$today\"")) return@any true
        runCatching {
            Instant.ofEpochMilli(log.createdAt)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .toString() == today
        }.getOrDefault(false)
    }

    private fun answeredDecisionKeys(logs: List<AiInteractionLog>): Set<String> =
        logs.asSequence()
            .filter { it.type == AiInteractionType.MICRO_DECISION }
            .map { it.questionKey.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    private fun inferMoodAfterReply(snapshot: SpriteLedgerSnapshot): SpriteMood {
        val ratio = snapshot.monthlyBurdenRatioPercent
        return when {
            ratio != null && ratio >= 50.0 -> SpriteMood.GENTLE_CARE
            else -> SpriteMood.HAPPY
        }
    }

    private fun buildAiPausedMessage(language: AppLanguage): String =
        if (language == AppLanguage.EN) {
            "Dream Sprite's cloud AI is getting a quick tune-up and will be back shortly. You can still browse today's saved whispers or explore the What-If simulator!"
        } else {
            "圓夢小精靈的雲端 AI 正在例行升級保養中，稍後就會回來！你仍可瀏覽今日已收藏的悄悄話或使用情境試算。"
        }

    private fun newLogId(): String = "ailog_${UUID.randomUUID().toString().replace("-", "").take(12)}"
}
