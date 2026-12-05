package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.AiDocumentRepository
import com.example.domain.model.DocumentAnalysisResult
import com.example.domain.model.DocumentChatMessage
import com.example.domain.model.ExtractedInstallmentDraft
import com.example.domain.model.InstallmentItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 檔案層級：UI / AI 帳單解析與多輪問答狀態管理層
 * 套用模式：State Pattern (Sealed AnalysisUiState) + MVVM
 *
 * 為什麼這樣設計（Why）：
 * 以密封介面明確表達閒置、解析中、成功（含草稿編輯與多輪對話）、錯誤等狀態，
 * 絕不吞沒例外或回傳假資料，真實呈現 Firebase AI Logic 串流進度與錯誤回饋。
 */
sealed interface AnalysisUiState {
    data object Idle : AnalysisUiState
    data class Loading(val fileName: String) : AnalysisUiState
    data class Success(
        val result: DocumentAnalysisResult,
        val messages: List<DocumentChatMessage> = emptyList(),
        val isSendingMessage: Boolean = false,
        val chatError: String? = null
    ) : AnalysisUiState
    data class Error(val message: String, val fileName: String? = null) : AnalysisUiState
}

class AiAnalyzerViewModel(
    private val aiRepository: AiDocumentRepository = AiDocumentRepository()
) : ViewModel() {

    companion object {
        private const val TAG = "AiAnalyzerVM"
    }

    private val _uiState = MutableStateFlow<AnalysisUiState>(AnalysisUiState.Idle)
    val uiState: StateFlow<AnalysisUiState> = _uiState.asStateFlow()

    private var currentPayload: AiDocumentRepository.UploadedDocumentPayload? = null
    private var lastPreferEnglish: Boolean = false

    fun analyzeFile(
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        preferEnglish: Boolean
    ) {
        if (bytes.size > AiDocumentRepository.MAX_FILE_SIZE_BYTES) {
            _uiState.value = AnalysisUiState.Error(
                message = if (preferEnglish) {
                    "File exceeds 20 MB inline limit."
                } else {
                    "檔案超過 20 MB 上限，請壓縮後重試。"
                },
                fileName = fileName
            )
            return
        }

        val payload = aiRepository.preparePayload(fileName, mimeType, bytes)
        currentPayload = payload
        lastPreferEnglish = preferEnglish
        runAnalysis(payload, preferEnglish)
    }

    fun retryAnalysis() {
        val payload = currentPayload ?: return
        runAnalysis(payload, lastPreferEnglish)
    }

    fun clearDocument() {
        currentPayload = null
        _uiState.value = AnalysisUiState.Idle
    }

    private fun runAnalysis(
        payload: AiDocumentRepository.UploadedDocumentPayload,
        preferEnglish: Boolean
    ) {
        viewModelScope.launch {
            _uiState.value = AnalysisUiState.Loading(payload.fileName)
            try {
                val result = aiRepository.analyzeDocument(payload, preferEnglish)
                _uiState.value = AnalysisUiState.Success(result = result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Document analysis timed out", e)
                _uiState.value = AnalysisUiState.Error(
                    message = if (preferEnglish) {
                        "Analysis timed out. Please try again."
                    } else {
                        "AI 解析逾時，請稍後點擊重試。"
                    },
                    fileName = payload.fileName
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Document analysis failed", e)
                _uiState.value = AnalysisUiState.Error(
                    message = e.localizedMessage ?: "Failed to analyze document.",
                    fileName = payload.fileName
                )
            }
        }
    }

    fun toggleDraftSelection(draftId: String) {
        updateDraft(draftId) { it.copy(selected = !it.selected) }
    }

    fun adjustDraftRemaining(draftId: String, delta: Int) {
        updateDraft(draftId) { draft ->
            val next = (draft.remainingPeriods + delta).coerceIn(0, draft.totalPeriods)
            draft.copy(remainingPeriods = next)
        }
    }

    fun updateDraftPeriods(draftId: String, totalPeriods: Int, remainingPeriods: Int) {
        updateDraft(draftId) { draft ->
            val safeTotal = totalPeriods.coerceIn(1, 360)
            val safeRemaining = remainingPeriods.coerceIn(0, safeTotal)
            val perPeriod = if (safeTotal > 0) ((draft.totalAmount + safeTotal / 2) / safeTotal) else draft.amountPerPeriod
            draft.copy(
                totalPeriods = safeTotal,
                remainingPeriods = safeRemaining,
                amountPerPeriod = perPeriod.coerceAtLeast(1L)
            )
        }
    }

    private fun updateDraft(
        draftId: String,
        transform: (ExtractedInstallmentDraft) -> ExtractedInstallmentDraft
    ) {
        _uiState.update { state ->
            if (state !is AnalysisUiState.Success) return@update state
            val updatedList = state.result.extractedInstallments.map { draft ->
                if (draft.draftId == draftId) transform(draft) else draft
            }
            state.copy(result = state.result.copy(extractedInstallments = updatedList))
        }
    }

    fun buildSelectedInstallmentsForImport(): List<InstallmentItem> {
        val state = _uiState.value as? AnalysisUiState.Success ?: return emptyList()
        val now = System.currentTimeMillis()
        return state.result.extractedInstallments
            .filter { it.selected }
            .map { draft ->
                InstallmentItem(
                    id = "inst_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    itemName = draft.itemName,
                    bankName = draft.bankName,
                    totalAmount = draft.totalAmount,
                    totalPeriods = draft.totalPeriods,
                    remainingPeriods = draft.remainingPeriods,
                    amountPerPeriod = draft.amountPerPeriod,
                    billingDay = draft.billingDay,
                    purchaseDate = draft.purchaseDate,
                    category = draft.category,
                    notes = draft.notes,
                    reminderEnabled = true,
                    createdAt = now,
                    updatedAt = now
                )
            }
    }

    fun askQuestion(question: String, preferEnglish: Boolean) {
        val trimmed = question.trim()
        val payload = currentPayload ?: return
        val currentState = _uiState.value as? AnalysisUiState.Success ?: return
        if (trimmed.isEmpty() || currentState.isSendingMessage) return

        val historyBefore = currentState.messages.filter { !it.isStreaming }
        val userMsg = DocumentChatMessage(
            id = "u_${UUID.randomUUID().toString().take(8)}",
            isUser = true,
            text = trimmed
        )
        val aiMsgId = "a_${UUID.randomUUID().toString().take(8)}"
        val placeholderAi = DocumentChatMessage(
            id = aiMsgId,
            isUser = false,
            text = "",
            isStreaming = true
        )

        _uiState.value = currentState.copy(
            messages = historyBefore + userMsg + placeholderAi,
            isSendingMessage = true,
            chatError = null
        )

        viewModelScope.launch {
            try {
                val finalReply = aiRepository.askDocumentQuestionStream(
                    payload = payload,
                    history = historyBefore,
                    question = trimmed,
                    preferEnglish = preferEnglish,
                    onChunk = { accumulated ->
                        _uiState.update { st ->
                            if (st !is AnalysisUiState.Success) return@update st
                            st.copy(
                                messages = st.messages.map { m ->
                                    if (m.id == aiMsgId) m.copy(text = accumulated, isStreaming = true) else m
                                }
                            )
                        }
                    }
                )
                _uiState.update { st ->
                    if (st !is AnalysisUiState.Success) return@update st
                    st.copy(
                        messages = st.messages.map { m ->
                            if (m.id == aiMsgId) m.copy(text = finalReply, isStreaming = false) else m
                        },
                        isSendingMessage = false
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat timed out", e)
                failChatMessage(aiMsgId, if (preferEnglish) "Reply timed out. Please try again." else "問答逾時，請稍後重試。")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat failed", e)
                failChatMessage(aiMsgId, e.localizedMessage ?: "Failed to answer question.")
            }
        }
    }

    private fun failChatMessage(aiMsgId: String, errorMsg: String) {
        _uiState.update { st ->
            if (st !is AnalysisUiState.Success) return@update st
            st.copy(
                messages = st.messages.filterNot { it.id == aiMsgId },
                isSendingMessage = false,
                chatError = errorMsg
            )
        }
    }
}
