package io.github.bojiunwang.dreambar.ui.viewmodel

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bojiunwang.dreambar.core.AppCheckVerificationException
import io.github.bojiunwang.dreambar.core.hasValidSessionAppCheck
import io.github.bojiunwang.dreambar.core.invalidateSessionAppCheck
import io.github.bojiunwang.dreambar.core.verifyAppCheckBeforeAiCall
import io.github.bojiunwang.dreambar.data.remote.FirebaseDreamSpriteAdvisor
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.DailySpritePool
import io.github.bojiunwang.dreambar.domain.model.DailySpriteWhisper
import io.github.bojiunwang.dreambar.domain.model.DreamSpriteAdvisor
import io.github.bojiunwang.dreambar.domain.model.MAX_DAILY_SPRITE_WHISPERS
import io.github.bojiunwang.dreambar.domain.model.SpriteDailyPoolStore
import io.github.bojiunwang.dreambar.domain.model.SpriteInsightLens
import io.github.bojiunwang.dreambar.domain.model.SpriteLedgerSnapshot
import io.github.bojiunwang.dreambar.domain.model.SpriteMood
import io.github.bojiunwang.dreambar.domain.model.SpriteSecurityVerifier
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
}

class DreamSpriteViewModel(
    private val advisor: DreamSpriteAdvisor = FirebaseDreamSpriteAdvisor(),
    private val poolStore: SpriteDailyPoolStore = InMemorySpriteDailyPoolStore(),
    private val securityVerifier: SpriteSecurityVerifier = FirebaseRecaptchaAppCheckVerifier(),
    private val todayProvider: () -> String = { LocalDate.now().toString() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(DreamSpriteUiState())
    val uiState: StateFlow<DreamSpriteUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null
    private var lastShownPoolIndex: Int = -1

    /**
     * 點擊懸浮城堡小精靈：
     * - 泡泡已開啟 → 收合回待命。
     * - 泡泡關閉 → 載入今日語錄池：
     *   - 若今日未滿 10 句 → 輪換新角度向 Gemini 生成一段全新深度解析並存入今日池。
     *   - 若今日已滿 10 句 → 零等待直接輪播下一句今日深度語錄！
     */
    fun onSpriteTapped(snapshot: SpriteLedgerSnapshot) {
        if (_uiState.value.isExpanded) {
            closeBubble()
            return
        }
        triggerNextOrRotate(snapshot = snapshot, preferredLens = null)
    }

    /**
     * 在泡泡框內點選特定深度維度：
     * - 未滿 10 句 → 以該維度向 Gemini 生成新一段深度解析。
     * - 已滿 10 句 → 優先跳轉到今日池中對應維度的語錄（若有多句則在該維度內輪播）。
     */
    fun selectLens(lens: SpriteInsightLens, snapshot: SpriteLedgerSnapshot) {
        triggerNextOrRotate(snapshot = snapshot, preferredLens = lens)
    }

    /**
     * 在泡泡框內點「再聽一段 ✨ / 下一句輪播 ✨」。
     */
    fun requestNextWhisper(snapshot: SpriteLedgerSnapshot) {
        triggerNextOrRotate(snapshot = snapshot, preferredLens = null)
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
     * 錯誤重試：重新以當前視角向 Gemini 請求深度分析。
     */
    fun retryCurrentInsight(snapshot: SpriteLedgerSnapshot) {
        triggerNextOrRotate(snapshot = snapshot, preferredLens = _uiState.value.activeLens)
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
            val previousSummary = existing
                .takeLast(3)
                .joinToString(" / ") { it.text.take(60) }
                .takeIf { it.isNotBlank() }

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

                val finalText = advisor.streamInsight(
                    snapshot = snapshot,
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
                val newIndex = updatedList.lastIndex
                lastShownPoolIndex = newIndex

                _uiState.update { state ->
                    state.copy(
                        isExpanded = true,
                        activeLens = chosenLens,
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
                runCatching { Log.e(TAG, "Pre-AI reCAPTCHA App Check verification failed", e) }
                val message = if (snapshot.language == AppLanguage.EN) {
                    "reCAPTCHA security verification failed before calling AI (${e.detailMessage}). Please try again."
                } else {
                    "呼叫 AI 前的 reCAPTCHA 安全驗證未通過（${e.detailMessage}），請確認網路連線後重試。"
                }
                handleFailure(message)
            } catch (e: TimeoutCancellationException) {
                runCatching { Log.e(TAG, "Dream Sprite Gemini request timed out after fallback", e) }
                handleFailure("連線逾時了，小精靈剛剛飛得有點喘，請再試一次！")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msgLower = e.message.orEmpty().lowercase()
                if ("app check" in msgLower || "403" in msgLower) {
                    securityVerifier.invalidateSession()
                }
                runCatching { Log.e(TAG, "Dream Sprite Gemini inference failed", e) }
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
                speechText = whisper.text,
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
