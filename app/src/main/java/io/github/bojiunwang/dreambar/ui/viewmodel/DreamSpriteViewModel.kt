package io.github.bojiunwang.dreambar.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.core.AppCheckVerificationException
import io.github.bojiunwang.dreambar.core.CrashReporter
import io.github.bojiunwang.dreambar.core.hasValidSessionAppCheck
import io.github.bojiunwang.dreambar.core.invalidateSessionAppCheck
import io.github.bojiunwang.dreambar.core.verifyAppCheckBeforeAiCall
import io.github.bojiunwang.dreambar.data.remote.AiFeaturePausedException
import io.github.bojiunwang.dreambar.data.remote.AiTemplateNotFoundException
import io.github.bojiunwang.dreambar.data.remote.FirebaseDreamSpriteAdvisor
import io.github.bojiunwang.dreambar.domain.engine.BibleWisdomCatalog
import io.github.bojiunwang.dreambar.domain.engine.DebtInsightTriggerEngine
import io.github.bojiunwang.dreambar.domain.engine.SpriteFollowUpGuard
import io.github.bojiunwang.dreambar.domain.engine.SpriteFollowUpGuard.FollowUpRejectionReason
import io.github.bojiunwang.dreambar.domain.engine.SpriteFollowUpGuard.FollowUpValidationResult
import io.github.bojiunwang.dreambar.domain.engine.SpriteLedgerContextBuilder
import io.github.bojiunwang.dreambar.domain.engine.SpriteScopeAggregationEngine
import io.github.bojiunwang.dreambar.domain.model.AiInteractionLog
import io.github.bojiunwang.dreambar.domain.model.AiModelConfig
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.BibleVerseHistoryStore
import io.github.bojiunwang.dreambar.domain.model.CoachLearningStore
import io.github.bojiunwang.dreambar.domain.model.DailySpriteSessionSnapshot
import io.github.bojiunwang.dreambar.domain.model.DreamSpriteAdvisor
import io.github.bojiunwang.dreambar.domain.model.MAX_DAILY_SPRITE_WHISPERS
import io.github.bojiunwang.dreambar.domain.model.PrepaymentStrategy
import io.github.bojiunwang.dreambar.domain.model.ScopedLedgerAnalysis
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisScope
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisThread
import io.github.bojiunwang.dreambar.domain.model.SpriteChatMessage
import io.github.bojiunwang.dreambar.domain.model.SpriteChatRole
import io.github.bojiunwang.dreambar.domain.model.SpriteDailySessionStore
import io.github.bojiunwang.dreambar.domain.model.SpriteGapFillPrompt
import io.github.bojiunwang.dreambar.domain.model.SpriteMood
import io.github.bojiunwang.dreambar.domain.model.SpriteRawLedgerInput
import io.github.bojiunwang.dreambar.domain.model.SpriteRuntimeConfig
import io.github.bojiunwang.dreambar.domain.model.SpriteScopeMode
import io.github.bojiunwang.dreambar.domain.model.SpriteSecurityVerifier
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.StructuredSpriteInsight
import io.github.bojiunwang.dreambar.domain.model.UserFinancialCoachProfile
import io.github.bojiunwang.dreambar.domain.model.WhatIfScenario
import io.github.bojiunwang.dreambar.ui.model.UiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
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
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/**
 * 檔案層級：Presentation / 圓夢小精靈區間分析與多輪追問狀態管理（DreamSpriteViewModel）
 * 套用模式：MVVM + UDF + Single In-Flight Gate + Mutex Atomic Quota
 *
 * 為什麼這樣設計（Why）：
 * 1. 每則討論串綁定不可變範圍（`scopeKey`），首輪分析、自由打字追問與 What-If「請小精靈解讀」
 *    共用 `(ownerScope, dateKey)` 每日對話額度；快取命中、空範圍、本機攔截與失敗不扣額度。
 * 2. 面板收合僅切換 `isSheetExpanded = false`，不取消正在收尾的已計費請求（完成後以 `NonCancellable`
 *    原子寫回 Room）；登出／切換帳號則由 `MainActivity` 顯式呼叫 `onAccountSwitching()` 清理狀態。
 */
class InMemorySpriteDailySessionStore : SpriteDailySessionStore {
    private var snapshot: DailySpriteSessionSnapshot? = null

    override suspend fun loadSession(todayDateKey: String): DailySpriteSessionSnapshot {
        val current = snapshot
        return if (current != null && current.dateKey == todayDateKey) {
            current
        } else {
            DailySpriteSessionSnapshot(dateKey = todayDateKey)
        }
    }

    override suspend fun saveSession(snapshot: DailySpriteSessionSnapshot) {
        this.snapshot = snapshot
    }

    override suspend fun purgeExpiredBefore(todayDateKey: String) {
        val current = snapshot
        if (current != null && current.dateKey < todayDateKey) {
            snapshot = null
        }
    }
}

class InMemoryBibleVerseHistoryStore : BibleVerseHistoryStore {
    private var recentRefs: List<String> = emptyList()
    override suspend fun loadRecentBibleRefs(): List<String> = recentRefs
    override suspend fun saveRecentBibleRefs(refs: List<String>) {
        recentRefs = refs.distinct()
    }
}

class InMemoryCoachLearningStore : CoachLearningStore {
    private val logs = mutableListOf<AiInteractionLog>()
    private var profile = UserFinancialCoachProfile()
    override suspend fun loadLogs(): List<AiInteractionLog> = logs.sortedByDescending { it.createdAt }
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

class FirebaseRecaptchaAppCheckVerifier : SpriteSecurityVerifier {
    override fun isSessionVerified(): Boolean = hasValidSessionAppCheck()
    override suspend fun verifyBeforeAi() {
        verifyAppCheckBeforeAiCall()
    }
    override fun invalidateSession() = invalidateSessionAppCheck()
}

/** What-If 本地即時試算沙盒展開模式。 */
enum class SpriteWhatIfMode {
    NONE,
    MORTGAGE_PREPAY,
    INSTALLMENT_PAYOFF,
    NEW_INSTALLMENT
}

@Immutable
data class DreamSpriteUiState(
    val isSheetExpanded: Boolean = false,
    val isScopePickerOpen: Boolean = false,
    val isScopePickerDirty: Boolean = false,
    val mood: SpriteMood = SpriteMood.IDLE,
    val selectedScope: SpriteAnalysisScope = SpriteAnalysisScope.defaultCurrentMonth(YearMonth.now()),
    val selectedVoiceStyle: SpriteVoiceStyle = SpriteVoiceStyle.WARM_HUMOR,
    val todayThreads: List<SpriteAnalysisThread> = emptyList(),
    val activeThreadId: String? = null,
    val aiCallsUsedToday: Int = 0,
    val maxDailyCalls: Int = MAX_DAILY_SPRITE_WHISPERS,
    val spriteAiEnabled: Boolean = AiModelConfig.DEFAULT_SPRITE_AI_ENABLED,
    val composerDraft: String = "",
    val isEmptyScope: Boolean = false,
    val isLedgerStale: Boolean = false,
    val isVerifyingSecurity: Boolean = false,
    val isStreaming: Boolean = false,
    val streamingPreviewText: String = "",
    val errorMessage: UiText? = null,
    val followUpError: UiText? = null,
    val pendingDateRollover: Boolean = false,
    val activeWhatIfMode: SpriteWhatIfMode = SpriteWhatIfMode.NONE,
    val availableWhatIfModes: List<SpriteWhatIfMode> = emptyList(),
    val whatIfTargetRecordId: String? = null,
    val whatIfMortgageExtraAmount: Long = 100_000L,
    val whatIfMortgageStrategy: PrepaymentStrategy = PrepaymentStrategy.SHORTEN_TERM,
    val whatIfNewItemAmount: Long = 30_000L,
    val whatIfNewItemPeriods: Int = 12,
    val whatIfScenario: WhatIfScenario? = null,
    val currentAnalysis: ScopedLedgerAnalysis? = null,
    val lastOfflineFallbackInsight: StructuredSpriteInsight? = null
) {
    val activeThread: SpriteAnalysisThread?
        get() = todayThreads.firstOrNull { it.id == activeThreadId }

    val activeThreadMessages: List<SpriteChatMessage>
        get() = activeThread?.messages.orEmpty()

    val isDailyLimitReached: Boolean
        get() = aiCallsUsedToday >= maxDailyCalls

    val canSendFollowUp: Boolean
        get() = activeThread != null &&
            !isEmptyScope &&
            !isDailyLimitReached &&
            !isStreaming &&
            spriteAiEnabled

    val canAskAiFromWhatIf: Boolean
        get() = activeThread != null &&
            !isDailyLimitReached &&
            !isStreaming &&
            spriteAiEnabled

    val isDirty: Boolean
        get() = composerDraft.isNotBlank() || (isScopePickerOpen && isScopePickerDirty)
}

class DreamSpriteViewModel(
    private val advisor: DreamSpriteAdvisor = FirebaseDreamSpriteAdvisor(),
    private val sessionStore: SpriteDailySessionStore = InMemorySpriteDailySessionStore(),
    private val securityVerifier: SpriteSecurityVerifier = FirebaseRecaptchaAppCheckVerifier(),
    private val bibleVerseHistoryStore: BibleVerseHistoryStore = InMemoryBibleVerseHistoryStore(),
    private val learningStore: CoachLearningStore = InMemoryCoachLearningStore(),
    private val todayProvider: () -> String = { LocalDate.now().toString() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DreamSpriteUiState(
            selectedScope = SpriteAnalysisScope.defaultCurrentMonth(
                YearMonth.from(LocalDate.parse(todayProvider()))
            )
        )
    )
    val uiState: StateFlow<DreamSpriteUiState> = _uiState.asStateFlow()

    private val sessionMutex = Mutex()
    private var loadedDateKey: String? = null
    private var activeJob: Job? = null

    /** 開啟面板時載入當日 session、處理 pendingDateRollover 並同步當前範圍狀態。 */
    fun onSpriteTapped(input: SpriteRawLedgerInput, runtimeConfig: SpriteRuntimeConfig) {
        val todayKey = todayProvider()
        val refYm = YearMonth.from(runtimeConfig.todayDate)
        _uiState.update {
            it.copy(
                isSheetExpanded = true,
                isScopePickerOpen = false,
                selectedVoiceStyle = runtimeConfig.voiceStyle,
                maxDailyCalls = runtimeConfig.effectiveMaxDailyWhispers,
                spriteAiEnabled = runtimeConfig.spriteAiEnabled,
                errorMessage = null,
                followUpError = null
            )
        }
        viewModelScope.launch {
            ensureSessionLoaded(todayKey, refYm)
            refreshCurrentAnalysis(input, _uiState.value.selectedScope, runtimeConfig.todayDate)
        }
    }

    /** 收合面板但不取消進行中的 AI 請求（背景完成後仍會寫回 Room）。 */
    fun closeSheet() {
        _uiState.update {
            it.copy(
                isSheetExpanded = false,
                isScopePickerOpen = false,
                isScopePickerDirty = false
            )
        }
    }

    /** 登出／切換帳號時顯式取消進行中任務並清空記憶體狀態。 */
    fun onAccountSwitching() {
        activeJob?.cancel()
        activeJob = null
        loadedDateKey = null
        val refYm = YearMonth.from(LocalDate.parse(todayProvider()))
        _uiState.value = DreamSpriteUiState(
            selectedScope = SpriteAnalysisScope.defaultCurrentMonth(refYm)
        )
    }

    /** `ON_RESUME` 換日守衛：面板關閉時立即清理；開啟中跨日僅設 `pendingDateRollover = true`。 */
    fun onResumeCheckDateRollover() {
        val todayKey = todayProvider()
        val prevKey = loadedDateKey ?: return
        if (prevKey == todayKey) return

        if (_uiState.value.isSheetExpanded) {
            _uiState.update { it.copy(pendingDateRollover = true) }
            CrashReporter.log("sprite_date_rollover state=pending")
        } else {
            viewModelScope.launch {
                sessionMutex.withLock {
                    sessionStore.purgeExpiredBefore(todayKey)
                    loadedDateKey = todayKey
                    val refYm = YearMonth.from(LocalDate.parse(todayKey))
                    _uiState.update {
                        it.copy(
                            todayThreads = emptyList(),
                            activeThreadId = null,
                            aiCallsUsedToday = 0,
                            pendingDateRollover = false,
                            selectedScope = SpriteAnalysisScope.defaultCurrentMonth(refYm),
                            lastOfflineFallbackInsight = null,
                            isLedgerStale = false,
                            composerDraft = ""
                        )
                    }
                }
                CrashReporter.log("sprite_date_rollover state=cleared")
            }
        }
    }

    fun openScopePicker() {
        _uiState.update { it.copy(isScopePickerOpen = true, isScopePickerDirty = false) }
    }

    fun closeScopePicker() {
        _uiState.update { it.copy(isScopePickerOpen = false, isScopePickerDirty = false) }
    }

    fun setScopePickerDirty(dirty: Boolean) {
        _uiState.update { it.copy(isScopePickerDirty = dirty) }
    }

    fun updateComposerDraft(draft: String) {
        _uiState.update {
            it.copy(
                composerDraft = draft.take(SpriteFollowUpGuard.MAX_FOLLOW_UP_LENGTH),
                followUpError = null
            )
        }
    }

    fun selectVoiceStyle(style: SpriteVoiceStyle) {
        _uiState.update { it.copy(selectedVoiceStyle = style) }
    }

    fun selectThread(threadId: String, input: SpriteRawLedgerInput, todayDate: LocalDate = LocalDate.now()) {
        val target = _uiState.value.todayThreads.firstOrNull { it.id == threadId } ?: return
        _uiState.update {
            it.copy(
                activeThreadId = target.id,
                selectedScope = target.scope,
                isScopePickerOpen = false,
                followUpError = null,
                errorMessage = null,
                lastOfflineFallbackInsight = null,
                activeWhatIfMode = SpriteWhatIfMode.NONE,
                whatIfScenario = null
            )
        }
        viewModelScope.launch {
            refreshCurrentAnalysis(input, target.scope, todayDate)
        }
    }

    /** 單步驟套用新範圍並發起首輪範圍分析（同日同範圍同指紋同語氣命中快取不扣額度）。 */
    fun applyScopeAndAnalyze(
        scope: SpriteAnalysisScope,
        input: SpriteRawLedgerInput,
        runtimeConfig: SpriteRuntimeConfig
    ) {
        if (activeJob?.isActive == true) return
        val requestDateKey = todayProvider()
        val refYm = YearMonth.from(runtimeConfig.todayDate)

        _uiState.update {
            it.copy(
                selectedScope = scope,
                isScopePickerOpen = false,
                isScopePickerDirty = false,
                errorMessage = null,
                followUpError = null,
                lastOfflineFallbackInsight = null,
                activeWhatIfMode = SpriteWhatIfMode.NONE,
                whatIfScenario = null
            )
        }

        activeJob = viewModelScope.launch {
            ensureSessionLoaded(requestDateKey, refYm)
            val analysis = withContext(ioDispatcher) {
                SpriteScopeAggregationEngine.aggregate(input, scope, runtimeConfig.todayDate)
            }
            _uiState.update {
                it.copy(
                    currentAnalysis = analysis,
                    isEmptyScope = analysis.isEmptyScope,
                    isLedgerStale = false,
                    maxDailyCalls = runtimeConfig.effectiveMaxDailyWhispers,
                    spriteAiEnabled = runtimeConfig.spriteAiEnabled
                )
            }

            // 空範圍本地攔截，0 額度
            if (analysis.isEmptyScope) {
                return@launch
            }

            // 同日同 scopeKey + voiceStyle + ledgerFingerprint 快取命中 → 切換既有串，0 額度
            val cached = _uiState.value.todayThreads.firstOrNull {
                it.scope.scopeKey == scope.scopeKey &&
                    it.voiceStyle == runtimeConfig.voiceStyle &&
                    it.ledgerFingerprint == analysis.ledgerFingerprint
            }
            if (cached != null) {
                _uiState.update {
                    it.copy(
                        activeThreadId = cached.id,
                        mood = cached.rootInsight.mood,
                        isLedgerStale = false
                    )
                }
                return@launch
            }

            if (!runtimeConfig.spriteAiEnabled) {
                _uiState.update {
                    it.copy(errorMessage = UiText.StringResource(R.string.sprite_err_paused))
                }
                return@launch
            }

            if (_uiState.value.aiCallsUsedToday >= runtimeConfig.effectiveMaxDailyWhispers) {
                _uiState.update {
                    it.copy(
                        errorMessage = UiText.StringResource(
                            R.string.sprite_quota_reached_notice,
                            listOf(runtimeConfig.effectiveMaxDailyWhispers)
                        )
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    isStreaming = true,
                    mood = SpriteMood.THINKING,
                    streamingPreviewText = "",
                    errorMessage = null
                )
            }

            try {
                if (!securityVerifier.isSessionVerified()) {
                    _uiState.update { it.copy(isVerifyingSecurity = true) }
                    securityVerifier.verifyBeforeAi()
                    _uiState.update { it.copy(isVerifyingSecurity = false) }
                }

                val bundle = withContext(ioDispatcher) {
                    DebtInsightTriggerEngine.analyze(analysis, input, runtimeConfig.language)
                }
                val digest = withContext(ioDispatcher) {
                    SpriteLedgerContextBuilder.buildScopedDigest(analysis, bundle, runtimeConfig.language)
                }
                val recentBibleRefs = if (runtimeConfig.voiceStyle == SpriteVoiceStyle.BIBLE_WISDOM) {
                    bibleVerseHistoryStore.loadRecentBibleRefs()
                } else {
                    emptyList()
                }
                val previousSummary = SpriteLedgerContextBuilder.buildPreviousSpeechSummary(_uiState.value.todayThreads)

                val result = advisor.generateScopedInsight(
                    analysis = analysis,
                    analysisBundle = bundle,
                    runtimeConfig = runtimeConfig,
                    recentBibleRefs = recentBibleRefs,
                    previousSpeechSummary = previousSummary,
                    onStatusChunk = { chunk ->
                        _uiState.update { it.copy(streamingPreviewText = chunk) }
                    }
                )

                // JSON 解析降級至離線卡片：不扣額度且不寫入持久討論串
                if (result.usedOfflineFallback) {
                    _uiState.update {
                        it.copy(
                            isStreaming = false,
                            isVerifyingSecurity = false,
                            mood = result.insight.mood,
                            lastOfflineFallbackInsight = result.insight,
                            streamingPreviewText = ""
                        )
                    }
                    return@launch
                }

                if (runtimeConfig.voiceStyle == SpriteVoiceStyle.BIBLE_WISDOM) {
                    updateBibleVerseRefs(result.insight.combinedPlainText, recentBibleRefs)
                }

                val newThread = SpriteAnalysisThread(
                    id = "thr_${UUID.randomUUID().toString().take(12)}",
                    dateKey = requestDateKey,
                    languageTag = runtimeConfig.language.tag,
                    scope = scope,
                    scopeMode = analysis.scopeMode,
                    scopeLabel = analysis.scopeLabel,
                    scopeManifest = analysis.scopeManifest,
                    voiceStyle = runtimeConfig.voiceStyle,
                    ledgerFingerprint = analysis.ledgerFingerprint,
                    digestSnapshot = digest,
                    aliasLookup = bundle.aliases,
                    rootInsight = result.insight
                )

                withContext(NonCancellable) {
                    sessionMutex.withLock {
                        if (requestDateKey != todayProvider()) return@withLock
                        val newUsed = _uiState.value.aiCallsUsedToday + 1
                        val updatedThreads = _uiState.value.todayThreads + newThread
                        sessionStore.saveSession(
                            DailySpriteSessionSnapshot(
                                dateKey = requestDateKey,
                                aiCallsUsedToday = newUsed,
                                threads = updatedThreads
                            )
                        )
                        _uiState.update {
                            it.copy(
                                isStreaming = false,
                                isVerifyingSecurity = false,
                                streamingPreviewText = "",
                                mood = result.insight.mood,
                                todayThreads = updatedThreads,
                                activeThreadId = newThread.id,
                                aiCallsUsedToday = newUsed,
                                lastOfflineFallbackInsight = null,
                                isLedgerStale = false
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    _uiState.update {
                        it.copy(
                            isStreaming = false,
                            isVerifyingSecurity = false,
                            mood = SpriteMood.GENTLE_CARE,
                            errorMessage = UiText.StringResource(R.string.sprite_err_timeout)
                        )
                    }
                } else {
                    throw e
                }
            } catch (e: Exception) {
                if (e is AppCheckVerificationException) {
                    securityVerifier.invalidateSession()
                }
                _uiState.update {
                    it.copy(
                        isStreaming = false,
                        isVerifyingSecurity = false,
                        streamingPreviewText = "",
                        mood = SpriteMood.GENTLE_CARE,
                        errorMessage = mapErrorToUiText(e)
                    )
                }
            } finally {
                activeJob = null
            }
        }
    }

    /** 針對當前活躍討論串送出自由打字追問（失敗保留草稿且不扣額度）。 */
    fun sendFollowUp(
        rawQuestion: String,
        input: SpriteRawLedgerInput,
        runtimeConfig: SpriteRuntimeConfig
    ) {
        if (activeJob?.isActive == true) return
        val thread = _uiState.value.activeThread ?: return
        val requestDateKey = todayProvider()
        val requestThreadId = thread.id

        // 若開啟面板期間跨過午夜，送出前先執行換日重置並提示
        if (_uiState.value.pendingDateRollover || loadedDateKey != requestDateKey) {
            onSpriteTapped(input, runtimeConfig)
            _uiState.update { it.copy(followUpError = UiText.StringResource(R.string.sprite_date_rollover_notice)) }
            return
        }

        val validated = SpriteFollowUpGuard.validate(rawQuestion)
        if (validated is FollowUpValidationResult.Rejected) {
            val res = when (validated.reason) {
                FollowUpRejectionReason.BLANK -> R.string.sprite_followup_blank_error
                FollowUpRejectionReason.JAILBREAK_ATTEMPT -> R.string.sprite_followup_guard_rejected
            }
            _uiState.update { it.copy(followUpError = UiText.StringResource(res)) }
            return
        }
        val sanitizedQuestion = (validated as FollowUpValidationResult.Valid).sanitizedText

        if (!runtimeConfig.spriteAiEnabled) {
            _uiState.update { it.copy(followUpError = UiText.StringResource(R.string.sprite_err_paused)) }
            return
        }

        if (_uiState.value.aiCallsUsedToday >= runtimeConfig.effectiveMaxDailyWhispers) {
            _uiState.update {
                it.copy(
                    followUpError = UiText.StringResource(
                        R.string.sprite_quota_reached_notice,
                        listOf(runtimeConfig.effectiveMaxDailyWhispers)
                    )
                )
            }
            return
        }

        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isStreaming = true,
                    mood = SpriteMood.THINKING,
                    followUpError = null,
                    streamingPreviewText = ""
                )
            }
            try {
                if (!securityVerifier.isSessionVerified()) {
                    _uiState.update { it.copy(isVerifyingSecurity = true) }
                    securityVerifier.verifyBeforeAi()
                    _uiState.update { it.copy(isVerifyingSecurity = false) }
                }

                val recentBibleRefs = if (runtimeConfig.voiceStyle == SpriteVoiceStyle.BIBLE_WISDOM) {
                    bibleVerseHistoryStore.loadRecentBibleRefs()
                } else {
                    emptyList()
                }

                val result = advisor.sendFollowUpTurn(
                    thread = thread,
                    sanitizedQuestion = sanitizedQuestion,
                    runtimeConfig = runtimeConfig,
                    recentBibleRefs = recentBibleRefs,
                    onStatusChunk = { chunk ->
                        _uiState.update { it.copy(streamingPreviewText = chunk) }
                    }
                )

                if (runtimeConfig.voiceStyle == SpriteVoiceStyle.BIBLE_WISDOM) {
                    updateBibleVerseRefs(result.reply.reply, recentBibleRefs)
                }

                val nextTurnIndex = (thread.messages.maxOfOrNull { it.turnIndex } ?: 0) + 1
                val userMsg = SpriteChatMessage(
                    id = "msg_u_${UUID.randomUUID().toString().take(8)}",
                    turnIndex = nextTurnIndex,
                    role = SpriteChatRole.USER,
                    text = sanitizedQuestion
                )
                val modelMsg = SpriteChatMessage(
                    id = "msg_m_${UUID.randomUUID().toString().take(8)}",
                    turnIndex = nextTurnIndex,
                    role = SpriteChatRole.MODEL,
                    text = result.reply.reply,
                    mood = result.reply.mood,
                    referencedRecordType = result.reply.referencedRecordType,
                    referencedRecordId = result.reply.referencedRecordId,
                    referencedCtaLabel = result.reply.referencedCtaLabel,
                    suggestedFollowUps = result.reply.suggestedFollowUps,
                    isOffTopic = result.reply.isOffTopic
                )

                withContext(NonCancellable) {
                    sessionMutex.withLock {
                        if (requestDateKey != todayProvider()) return@withLock
                        val newUsed = _uiState.value.aiCallsUsedToday + 1
                        val updatedThreads = _uiState.value.todayThreads.map { t ->
                            if (t.id == requestThreadId) {
                                t.copy(
                                    messages = t.messages + userMsg + modelMsg,
                                    voiceStyle = runtimeConfig.voiceStyle,
                                    updatedAt = System.currentTimeMillis()
                                )
                            } else {
                                t
                            }
                        }
                        sessionStore.saveSession(
                            DailySpriteSessionSnapshot(
                                dateKey = requestDateKey,
                                aiCallsUsedToday = newUsed,
                                threads = updatedThreads
                            )
                        )
                        _uiState.update { state ->
                            state.copy(
                                isStreaming = false,
                                isVerifyingSecurity = false,
                                streamingPreviewText = "",
                                mood = if (state.activeThreadId == requestThreadId) result.reply.mood else state.mood,
                                todayThreads = updatedThreads,
                                aiCallsUsedToday = newUsed,
                                composerDraft = if (state.activeThreadId == requestThreadId) "" else state.composerDraft,
                                followUpError = null
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    _uiState.update {
                        it.copy(
                            isStreaming = false,
                            isVerifyingSecurity = false,
                            streamingPreviewText = "",
                            mood = SpriteMood.GENTLE_CARE,
                            followUpError = UiText.StringResource(R.string.sprite_err_timeout)
                        )
                    }
                } else {
                    throw e
                }
            } catch (e: Exception) {
                if (e is AppCheckVerificationException) {
                    securityVerifier.invalidateSession()
                }
                _uiState.update {
                    it.copy(
                        isStreaming = false,
                        isVerifyingSecurity = false,
                        streamingPreviewText = "",
                        mood = SpriteMood.GENTLE_CARE,
                        followUpError = mapErrorToUiText(e)
                    )
                }
            } finally {
                activeJob = null
            }
        }
    }

    /** 開啟預設當月全帳本地 What-If 試算（即使 10/10 或尚無 Turn 0 亦可開啟）。 */
    fun openWhatIfSandbox(input: SpriteRawLedgerInput, todayDate: LocalDate = LocalDate.now()) {
        val modes = computeAvailableWhatIfModes(input)
        val initialMode = modes.firstOrNull() ?: SpriteWhatIfMode.NEW_INSTALLMENT
        selectWhatIfMode(initialMode, input, todayDate)
    }

    fun closeWhatIfSandbox() {
        _uiState.update { it.copy(activeWhatIfMode = SpriteWhatIfMode.NONE, whatIfScenario = null) }
    }

    fun selectWhatIfMode(mode: SpriteWhatIfMode, input: SpriteRawLedgerInput, todayDate: LocalDate = LocalDate.now()) {
        val analysis = _uiState.value.currentAnalysis
            ?: SpriteScopeAggregationEngine.aggregate(input, _uiState.value.selectedScope, todayDate)
        val modes = computeAvailableWhatIfModes(input)
        val scenario = when (mode) {
            SpriteWhatIfMode.MORTGAGE_PREPAY -> {
                val loan = input.mortgages.maxByOrNull { it.principalAmount } ?: return
                DebtInsightTriggerEngine.simulateMortgagePrepayment(
                    loan = loan,
                    extraAmount = _uiState.value.whatIfMortgageExtraAmount,
                    strategy = _uiState.value.whatIfMortgageStrategy,
                    referenceDate = todayDate
                )
            }

            SpriteWhatIfMode.INSTALLMENT_PAYOFF -> {
                val item = input.allInstallments.filter { !it.isPaidOff }.maxByOrNull { it.remainingAmount } ?: return
                DebtInsightTriggerEngine.simulateInstallmentPayoff(item, analysis)
            }

            SpriteWhatIfMode.NEW_INSTALLMENT -> DebtInsightTriggerEngine.simulateNewInstallment(
                simulatedTotalAmount = _uiState.value.whatIfNewItemAmount,
                simulatedPeriods = _uiState.value.whatIfNewItemPeriods,
                analysis = analysis
            )

            SpriteWhatIfMode.NONE -> null
        }
        val targetId = when (scenario) {
            is WhatIfScenario.MortgageExtraPrepayment -> scenario.loanId
            is WhatIfScenario.InstallmentPayoffPreview -> scenario.itemId
            else -> null
        }
        _uiState.update {
            it.copy(
                activeWhatIfMode = mode,
                availableWhatIfModes = modes,
                whatIfTargetRecordId = targetId,
                whatIfScenario = scenario
            )
        }
    }

    fun updateWhatIfMortgagePrepay(
        extraAmount: Long,
        strategy: PrepaymentStrategy,
        input: SpriteRawLedgerInput,
        todayDate: LocalDate = LocalDate.now()
    ) {
        val loanId = _uiState.value.whatIfTargetRecordId
        val loan = input.mortgages.firstOrNull { it.id == loanId }
            ?: input.mortgages.maxByOrNull { it.principalAmount }
            ?: return
        val scenario = DebtInsightTriggerEngine.simulateMortgagePrepayment(loan, extraAmount, strategy, todayDate)
        _uiState.update {
            it.copy(
                whatIfMortgageExtraAmount = extraAmount,
                whatIfMortgageStrategy = strategy,
                whatIfScenario = scenario
            )
        }
    }

    fun updateWhatIfNewInstallment(
        totalAmount: Long,
        periods: Int,
        input: SpriteRawLedgerInput,
        todayDate: LocalDate = LocalDate.now()
    ) {
        val analysis = _uiState.value.currentAnalysis
            ?: SpriteScopeAggregationEngine.aggregate(input, _uiState.value.selectedScope, todayDate)
        val scenario = DebtInsightTriggerEngine.simulateNewInstallment(totalAmount, periods, analysis)
        _uiState.update {
            it.copy(
                whatIfNewItemAmount = totalAmount,
                whatIfNewItemPeriods = periods,
                whatIfScenario = scenario
            )
        }
    }

    /** What-If Option A1：將預計算結果轉為一般追問送進當前活躍討論串。 */
    fun submitWhatIfToAi(input: SpriteRawLedgerInput, runtimeConfig: SpriteRuntimeConfig) {
        val scenario = _uiState.value.whatIfScenario ?: return
        if (!_uiState.value.canAskAiFromWhatIf) return
        val question = SpriteLedgerContextBuilder.formatWhatIfAsFollowUpQuestion(
            scenario = scenario,
            isEn = runtimeConfig.language == AppLanguage.EN
        )
        _uiState.update { it.copy(activeWhatIfMode = SpriteWhatIfMode.NONE, whatIfScenario = null) }
        sendFollowUp(question, input, runtimeConfig)
    }

    /** 完成缺口補齊後自活躍討論串移除提示卡並持久化至 `threadsJson`。 */
    fun markGapFillAnswered(prompt: SpriteGapFillPrompt) {
        val threadId = _uiState.value.activeThreadId ?: return
        viewModelScope.launch {
            sessionMutex.withLock {
                val dateKey = loadedDateKey ?: todayProvider()
                val updatedThreads = _uiState.value.todayThreads.map { t ->
                    if (t.id == threadId && t.rootInsight.gapFillPrompt?.targetRecordId == prompt.targetRecordId) {
                        t.copy(rootInsight = t.rootInsight.copy(gapFillPrompt = null))
                    } else {
                        t
                    }
                }
                sessionStore.saveSession(
                    DailySpriteSessionSnapshot(
                        dateKey = dateKey,
                        aiCallsUsedToday = _uiState.value.aiCallsUsedToday,
                        threads = updatedThreads
                    )
                )
                _uiState.update { it.copy(todayThreads = updatedThreads) }
            }
        }
    }

    fun resetAiLearning() {
        viewModelScope.launch {
            learningStore.resetAllLearning()
        }
    }

    private suspend fun ensureSessionLoaded(todayKey: String, refYm: YearMonth) {
        sessionMutex.withLock {
            if (loadedDateKey != todayKey || _uiState.value.pendingDateRollover) {
                val loaded = sessionStore.loadSession(todayKey)
                loadedDateKey = todayKey
                val activeId = loaded.threads.lastOrNull()?.id
                _uiState.update {
                    it.copy(
                        todayThreads = loaded.threads,
                        activeThreadId = if (it.pendingDateRollover) activeId else (it.activeThreadId ?: activeId),
                        aiCallsUsedToday = loaded.aiCallsUsedToday,
                        pendingDateRollover = false,
                        selectedScope = if (it.pendingDateRollover) {
                            SpriteAnalysisScope.defaultCurrentMonth(refYm)
                        } else {
                            it.selectedScope
                        }
                    )
                }
            }
        }
    }

    private suspend fun refreshCurrentAnalysis(
        input: SpriteRawLedgerInput,
        scope: SpriteAnalysisScope,
        todayDate: LocalDate
    ) {
        val analysis = withContext(ioDispatcher) {
            SpriteScopeAggregationEngine.aggregate(input, scope, todayDate)
        }
        val active = _uiState.value.activeThread
        val isStale = active != null &&
            active.scope.scopeKey == scope.scopeKey &&
            active.ledgerFingerprint != analysis.ledgerFingerprint
        _uiState.update {
            it.copy(
                currentAnalysis = analysis,
                isEmptyScope = analysis.isEmptyScope,
                isLedgerStale = isStale,
                availableWhatIfModes = computeAvailableWhatIfModes(input)
            )
        }
    }

    private fun computeAvailableWhatIfModes(input: SpriteRawLedgerInput): List<SpriteWhatIfMode> = buildList {
        if (input.mortgages.isNotEmpty()) add(SpriteWhatIfMode.MORTGAGE_PREPAY)
        if (input.allInstallments.any { !it.isPaidOff }) add(SpriteWhatIfMode.INSTALLMENT_PAYOFF)
        add(SpriteWhatIfMode.NEW_INSTALLMENT)
    }

    private suspend fun updateBibleVerseRefs(text: String, existing: List<String>) {
        val found = BibleWisdomCatalog.extractBibleReferences(text)
        if (found.isNotEmpty()) {
            val merged = BibleWisdomCatalog.mergeRecentReferences(existing = existing, newlyExtracted = found)
            bibleVerseHistoryStore.saveRecentBibleRefs(merged)
        }
    }

    private fun mapErrorToUiText(e: Exception): UiText = when (e) {
        is AiFeaturePausedException -> UiText.StringResource(R.string.sprite_err_paused)
        is AiTemplateNotFoundException -> UiText.StringResource(R.string.sprite_err_template_missing)
        is AppCheckVerificationException -> UiText.StringResource(R.string.sprite_err_recaptcha_failed)
        is TimeoutCancellationException -> UiText.StringResource(R.string.sprite_err_timeout)
        else -> UiText.StringResource(R.string.sprite_err_connection)
    }
}
