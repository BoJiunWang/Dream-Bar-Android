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
import io.github.bojiunwang.dreambar.data.remote.FirebaseDreamSpriteAdvisor
import io.github.bojiunwang.dreambar.domain.engine.BibleWisdomCatalog
import io.github.bojiunwang.dreambar.domain.engine.SpriteLedgerContextBuilder
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.BibleVerseHistoryStore
import io.github.bojiunwang.dreambar.domain.model.DailySpritePool
import io.github.bojiunwang.dreambar.domain.model.DailySpriteWhisper
import io.github.bojiunwang.dreambar.domain.model.DreamSpriteAdvisor
import io.github.bojiunwang.dreambar.domain.model.MAX_DAILY_SPRITE_WHISPERS
import io.github.bojiunwang.dreambar.domain.model.SpriteDailyPoolStore
import io.github.bojiunwang.dreambar.domain.model.SpriteInsightLens
import io.github.bojiunwang.dreambar.domain.model.SpriteLedgerSnapshot
import io.github.bojiunwang.dreambar.domain.model.SpriteMood
import io.github.bojiunwang.dreambar.domain.model.SpriteSecurityVerifier
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 檔案層級：Presentation / 圓夢小精靈「每日最多 10 句深度解析＋輪播池」狀態管理（DreamSpriteViewModel）
 * 套用模式：MVVM + Unidirectional Data Flow + Daily Capped Whisper Pool
 *
 * 為什麼這樣設計（Why）：
 * 1. 使用者點擊城堡小精靈無需打字互動，每次都會獲得一段結合即時帳本的深度財務分析。
 * 2. 每天最多向 Gemini 產生 `MAX_DAILY_SPRITE_WHISPERS`（10 句）完全不同切入點的深度語錄並存入本地池；
 *    滿 10 句後再次點擊即零延遲從今日 10 句中輪播，隔天自動重置開啟新一輪分析。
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
        cached = pool.copy(whispers = pool.whispers.take(MAX_DAILY_SPRITE_WHISPERS))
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

@Immutable
data class DreamSpriteUiState(
    val isExpanded: Boolean = false,
    val mood: SpriteMood = SpriteMood.IDLE,
    val activeLens: SpriteInsightLens = SpriteInsightLens.HOLISTIC_DEEP,
    val selectedLens: SpriteInsightLens = SpriteInsightLens.HOLISTIC_DEEP,
    val speechText: String = "",
    val isVerifyingSecurity: Boolean = false,
    val isStreaming: Boolean = false,
    val errorMessage: String? = null,
    val dailyWhispers: List<DailySpriteWhisper> = emptyList(),
    val currentWhisperIndex: Int = 0,
    val maxDailyCount: Int = MAX_DAILY_SPRITE_WHISPERS
) {
    val dailyGeneratedCount: Int get() = dailyWhispers.size
    val isDailyLimitReached: Boolean get() = dailyWhispers.size >= maxDailyCount
    val canBrowsePrevious: Boolean get() = dailyWhispers.size > 1 && !isStreaming
    val canBrowseNext: Boolean get() = dailyWhispers.size > 1 && !isStreaming
    val hasPendingLensChange: Boolean get() = speechText.isNotBlank() && selectedLens != activeLens
}

class DreamSpriteViewModel(
    private val advisor: DreamSpriteAdvisor = FirebaseDreamSpriteAdvisor(),
    private val poolStore: SpriteDailyPoolStore = InMemorySpriteDailyPoolStore(),
    private val securityVerifier: SpriteSecurityVerifier = FirebaseRecaptchaAppCheckVerifier(),
    private val bibleVerseHistoryStore: BibleVerseHistoryStore = InMemoryBibleVerseHistoryStore(),
    private val todayProvider: () -> String = { LocalDate.now().toString() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(DreamSpriteUiState())
    val uiState: StateFlow<DreamSpriteUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null
    private var lastShownPoolIndex: Int = -1

    /**
     * 點擊懸浮城堡小精靈：
     * - 泡泡已開啟 → 收合回待命。
     * - 泡泡關閉 → 展開泡泡框並載入今日已保存語錄（不直接消耗 AI 次數），
     *   讓使用者先挑選分析選項，按下「開始分析」後才套用選項分析。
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
            val pool = poolStore.loadPool(dateKey = today, languageTag = langTag)
            val existing = pool.whispers
            if (existing.isNotEmpty()) {
                val targetIndex = if (lastShownPoolIndex in existing.indices) {
                    lastShownPoolIndex
                } else {
                    existing.lastIndex
                }
                showCachedWhisperAt(existing, targetIndex, snapshot, dailyCap)
            } else {
                _uiState.update {
                    it.copy(
                        isExpanded = true,
                        mood = SpriteMood.IDLE,
                        speechText = "",
                        isVerifyingSecurity = false,
                        isStreaming = false,
                        errorMessage = null,
                        dailyWhispers = emptyList(),
                        currentWhisperIndex = 0,
                        maxDailyCount = dailyCap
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
     * 按下「開始分析」按鈕：套用目前選取的分析選項，執行 reCAPTCHA 驗證並向 Gemini 產生深度解析
     * （若當日已達 10 句上限，則依所選選項從今日語錄池輪播）。
     */
    fun analyzeSelectedLens(snapshot: SpriteLedgerSnapshot) {
        triggerNextOrRotate(snapshot = snapshot, preferredLens = _uiState.value.selectedLens)
    }

    /**
     * 向下相容別名：等同套用目前選取選項並開始分析／輪播。
     */
    fun requestNextWhisper(snapshot: SpriteLedgerSnapshot) {
        analyzeSelectedLens(snapshot)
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

    private fun triggerNextOrRotate(
        snapshot: SpriteLedgerSnapshot,
        preferredLens: SpriteInsightLens?
    ) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            val today = todayProvider()
            val langTag = snapshot.language.tag
            val dailyCap = snapshot.effectiveMaxDailyWhispers
            val pool = poolStore.loadPool(dateKey = today, languageTag = langTag)
            val existing = pool.whispers

            // 已達今日上限（預設 10 句，可由遠端 Prompt 檔調整）：直接從今日深度語錄池內輪播
            if (existing.size >= dailyCap) {
                val targetIndex = pickRotationIndex(existing, preferredLens)
                showCachedWhisperAt(existing, targetIndex, snapshot, dailyCap)
                return@launch
            }

            // 未達今日上限：選取下一個深度分析視角向 Gemini 生成全新一段話
            val lenses = SpriteInsightLens.entries
            val chosenLens = preferredLens ?: lenses[existing.size % lenses.size]
            val previousSummary = SpriteLedgerContextBuilder.buildPreviousSpeechSummary(existing)

            val needsSecurityCheck = !securityVerifier.isSessionVerified()
            _uiState.update {
                it.copy(
                    isExpanded = true,
                    activeLens = chosenLens,
                    mood = SpriteMood.THINKING,
                    speechText = "",
                    isVerifyingSecurity = needsSecurityCheck,
                    isStreaming = true,
                    errorMessage = null,
                    dailyWhispers = existing,
                    currentWhisperIndex = existing.size.coerceAtMost(dailyCap - 1),
                    maxDailyCount = dailyCap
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

                // 若選擇「聖經智慧」語氣且尚未帶入黑名單，載入跨日最近 10 則已引用章節，交由 AI 從整本聖經 66 卷自由挑選
                val existingBibleRefs = if (snapshot.voiceStyle == SpriteVoiceStyle.BIBLE_WISDOM) {
                    snapshot.recentBibleRefs.ifEmpty { bibleVerseHistoryStore.loadRecentBibleRefs() }
                } else {
                    emptyList()
                }
                val effectiveSnapshot = if (
                    snapshot.voiceStyle == SpriteVoiceStyle.BIBLE_WISDOM &&
                    snapshot.recentBibleRefs.isEmpty() &&
                    existingBibleRefs.isNotEmpty()
                ) {
                    snapshot.copy(recentBibleRefs = existingBibleRefs)
                } else {
                    snapshot
                }

                val finalText = advisor.streamInsight(
                    snapshot = effectiveSnapshot,
                    lens = chosenLens,
                    previousSpeech = previousSummary,
                    onChunk = { accumulated ->
                        _uiState.update { state ->
                            state.copy(speechText = accumulated)
                        }
                    }
                )

                val cleaned = finalText.trim()
                if (cleaned.isEmpty()) {
                    CrashReporter.log("[DreamSprite] Empty Gemini response for lens=${chosenLens.name}")
                    handleFailure("小精靈剛剛分神沒說完話，再點一次試試看！")
                    return@launch
                }

                val newWhisper = DailySpriteWhisper(
                    lens = chosenLens,
                    text = cleaned
                )
                val updatedList = (existing + newWhisper).take(dailyCap)
                poolStore.savePool(
                    DailySpritePool(
                        dateKey = today,
                        languageTag = langTag,
                        whispers = updatedList
                    )
                )
                // AI 成功回覆後自動擷取本次引用到的聖經章節，滾動寫入跨日黑名單（最多 10 則）
                if (snapshot.voiceStyle == SpriteVoiceStyle.BIBLE_WISDOM) {
                    val extractedRefs = BibleWisdomCatalog.extractBibleReferences(cleaned)
                    if (extractedRefs.isNotEmpty()) {
                        val merged = BibleWisdomCatalog.mergeRecentReferences(
                            existing = existingBibleRefs,
                            newlyExtracted = extractedRefs
                        )
                        bibleVerseHistoryStore.saveRecentBibleRefs(merged)
                    }
                }
                val newIndex = updatedList.lastIndex
                lastShownPoolIndex = newIndex

                _uiState.update { state ->
                    state.copy(
                        isExpanded = true,
                        activeLens = chosenLens,
                        selectedLens = chosenLens,
                        speechText = cleaned,
                        isVerifyingSecurity = false,
                        isStreaming = false,
                        mood = inferMoodAfterReply(snapshot),
                        errorMessage = null,
                        dailyWhispers = updatedList,
                        currentWhisperIndex = newIndex,
                        maxDailyCount = dailyCap
                    )
                }
            } catch (e: AppCheckVerificationException) {
                try {
                    Log.e(TAG, "Pre-AI reCAPTCHA App Check verification failed", e)
                } catch (_: Throwable) {
                }
                val message = when {
                    e.cooldownSeconds > 0L && snapshot.language == AppLanguage.EN ->
                        "reCAPTCHA security verification was rate-limited (${e.detailMessage}). Please wait ~${e.cooldownSeconds}s before retrying."
                    e.cooldownSeconds > 0L ->
                        "呼叫 AI 前的 reCAPTCHA 安全驗證請求過於頻繁（${e.detailMessage}），請稍候約 ${e.cooldownSeconds} 秒後再重試。"
                    snapshot.language == AppLanguage.EN ->
                        "reCAPTCHA security verification failed before calling AI (${e.detailMessage}). Please try again."
                    else ->
                        "呼叫 AI 前的 reCAPTCHA 安全驗證未通過（${e.detailMessage}），請確認網路連線後重試。"
                }
                handleFailure(message)
            } catch (e: TimeoutCancellationException) {
                CrashReporter.recordNonFatal("DreamSpriteTimeout", e)
                try {
                    Log.e(TAG, "Dream Sprite Gemini request timed out after fallback", e)
                } catch (_: Throwable) {
                }
                handleFailure("連線逾時了，小精靈剛剛飛得有點喘，請再試一次！")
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
                handleFailure(e.localizedMessage ?: "AI 連線發生錯誤，請稍後再試。")
            }
        }
    }

    private fun pickRotationIndex(
        whispers: List<DailySpriteWhisper>,
        preferredLens: SpriteInsightLens?
    ): Int {
        if (whispers.isEmpty()) return 0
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
        return (lastShownPoolIndex + 1) % whispers.size
    }

    private fun showCachedWhisperAt(
        whispers: List<DailySpriteWhisper>,
        index: Int,
        snapshot: SpriteLedgerSnapshot,
        dailyCap: Int = snapshot.effectiveMaxDailyWhispers
    ) {
        if (whispers.isEmpty()) return
        val safeIdx = index.coerceIn(0, whispers.lastIndex)
        val whisper = whispers[safeIdx]
        lastShownPoolIndex = safeIdx
        _uiState.update {
            it.copy(
                isExpanded = true,
                activeLens = whisper.lens,
                selectedLens = whisper.lens,
                speechText = whisper.text,
                isVerifyingSecurity = false,
                isStreaming = false,
                mood = inferMoodAfterReply(snapshot),
                errorMessage = null,
                dailyWhispers = whispers,
                currentWhisperIndex = safeIdx,
                maxDailyCount = dailyCap
            )
        }
    }

    private fun handleFailure(errorMsg: String) {
        _uiState.update { state ->
            state.copy(
                isVerifyingSecurity = false,
                isStreaming = false,
                mood = SpriteMood.GENTLE_CARE,
                errorMessage = errorMsg
            )
        }
    }

    private fun inferMoodAfterReply(snapshot: SpriteLedgerSnapshot): SpriteMood {
        val ratio = snapshot.monthlyBurdenRatioPercent
        return when {
            ratio != null && ratio >= 50.0 -> SpriteMood.GENTLE_CARE
            else -> SpriteMood.HAPPY
        }
    }
}
