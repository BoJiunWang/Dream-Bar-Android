package io.github.bojiunwang.dreambar.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.bojiunwang.dreambar.data.local.AndroidPdfStatementReader
import io.github.bojiunwang.dreambar.data.remote.FirebaseAiModelConfigProvider
import io.github.bojiunwang.dreambar.data.remote.FirebaseStatementAiParser
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigProvider
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.PdfOpenResult
import io.github.bojiunwang.dreambar.domain.model.ReviewableStatementItem
import io.github.bojiunwang.dreambar.domain.model.StatementAiParser
import io.github.bojiunwang.dreambar.domain.model.StatementAnalyzeStage
import io.github.bojiunwang.dreambar.domain.model.StatementBankMode
import io.github.bojiunwang.dreambar.domain.model.StatementBankResolution
import io.github.bojiunwang.dreambar.domain.model.StatementImportCommitRequest
import io.github.bojiunwang.dreambar.domain.model.StatementImportErrorReason
import io.github.bojiunwang.dreambar.domain.model.StatementImportException
import io.github.bojiunwang.dreambar.domain.model.StatementImportSessionState
import io.github.bojiunwang.dreambar.domain.model.StatementItemDecision
import io.github.bojiunwang.dreambar.domain.model.StatementMatchInfo
import io.github.bojiunwang.dreambar.domain.model.StatementPdfReader
import io.github.bojiunwang.dreambar.domain.model.StatementSettlementStatus
import io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 檔案層級：Presentation / AI 辨識 PDF 帳單工作流狀態管理 ViewModel
 * 套用模式：MVVM + Unidirectional Data Flow (UDF) + State Pattern + Dependency Inversion
 *
 * 為什麼這樣設計（Why）：
 * 1. 將 PDF 解鎖、頁碼多選、AI 解析與審核微調等高互動多步驟狀態獨立在專屬 ViewModel，
 *    不膨脹既有的 `LedgerViewModel`，並在視窗關閉或 `onCleared()` 時統一釋放暫存 PDF、密碼與頁圖記憶體。
 * 2. 透過建構子介面注入 [StatementPdfReader] 與 [StatementAiParser]，讓整個狀態機轉換與錯誤復原
 *    無須實機即可透過單元測試驗證。
 */
class StatementImportViewModel(
    application: Application,
    private val pdfReader: StatementPdfReader = AndroidPdfStatementReader(application.applicationContext),
    private val aiParser: StatementAiParser = FirebaseStatementAiParser(),
    private val modelConfigProvider: AiModelConfigProvider = FirebaseAiModelConfigProvider.shared
) : AndroidViewModel(application) {

    private val _sessionState = MutableStateFlow<StatementImportSessionState>(StatementImportSessionState.Idle)
    val sessionState: StateFlow<StatementImportSessionState> = _sessionState.asStateFlow()

    /** 快取最近一次成功開啟的頁碼清單，支援從審核頁或錯誤頁直接退回重選頁碼而不必重輸密碼。 */
    private var cachedPageSelection: StatementImportSessionState.PageSelection? = null
    private var activeJob: Job? = null

    /**
     * 啟動一份新的 PDF 帳單匯入（來自帳本頁 SAF 選檔或外部 App 分享 Intent）。
     */
    fun openPdfUri(uri: Uri) {
        activeJob?.cancel()
        cachedPageSelection = null
        _sessionState.value = StatementImportSessionState.LoadingDocument()

        activeJob = viewModelScope.launch {
            try {
                handlePdfOpenResult(pdfReader.loadDocumentFromUri(uri))
            } catch (e: CancellationException) {
                throw e
            } catch (e: StatementImportException) {
                _sessionState.value = StatementImportSessionState.Error(
                    fileName = null,
                    reason = e.reason,
                    detail = e.cause?.localizedMessage,
                    canReturnToPageSelection = false
                )
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected error while loading PDF", e)
                _sessionState.value = StatementImportSessionState.Error(
                    fileName = null,
                    reason = StatementImportErrorReason.CANNOT_READ_FILE,
                    detail = e.localizedMessage,
                    canReturnToPageSelection = false
                )
            }
        }
    }

    /**
     * 使用者輸入加密 PDF 密碼後嘗試解鎖。密碼僅存於 `pdfReader` 當次記憶體，關閉即清零。
     */
    fun submitPassword(password: String) {
        val current = _sessionState.value as? StatementImportSessionState.PasswordRequired ?: return
        if (current.isUnlocking || password.isBlank()) return
        activeJob?.cancel()
        _sessionState.value = current.copy(isUnlocking = true, isWrongPassword = false)

        activeJob = viewModelScope.launch {
            try {
                handlePdfOpenResult(pdfReader.unlockWithPassword(password))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected error while unlocking PDF", e)
                _sessionState.value = StatementImportSessionState.Error(
                    fileName = current.fileName,
                    reason = StatementImportErrorReason.UNLOCK_FAILED,
                    detail = e.localizedMessage,
                    canReturnToPageSelection = false
                )
            }
        }
    }

    private fun handlePdfOpenResult(result: PdfOpenResult) {
        when (result) {
            is PdfOpenResult.Opened -> {
                val defaultSelected = (0 until result.pageCount)
                    .take(StatementReconciliationEngine.MAX_SELECTABLE_PAGES)
                    .toSet()
                val pageState = StatementImportSessionState.PageSelection(
                    fileName = result.fileName,
                    pageCount = result.pageCount,
                    thumbnails = result.thumbnails,
                    selectedPages = defaultSelected
                )
                cachedPageSelection = pageState
                _sessionState.value = pageState
            }

            is PdfOpenResult.PasswordRequired -> {
                _sessionState.value = StatementImportSessionState.PasswordRequired(
                    fileName = result.fileName,
                    isWrongPassword = result.wrongPasswordAttempt,
                    isUnlocking = false
                )
            }

            is PdfOpenResult.Failed -> {
                _sessionState.value = StatementImportSessionState.Error(
                    fileName = null,
                    reason = result.reason,
                    detail = result.detail,
                    canReturnToPageSelection = false
                )
            }
        }
    }

    /** 單擊頁碼縮圖進行複選／取消選取（上限 MAX_SELECTABLE_PAGES 頁以兼顧品質與 20MB 荷載）。 */
    fun togglePageSelection(pageIndex: Int) {
        val current = _sessionState.value as? StatementImportSessionState.PageSelection ?: return
        if (pageIndex !in 0 until current.pageCount) return
        val next = current.selectedPages.toMutableSet()
        if (pageIndex in next) {
            next.remove(pageIndex)
        } else if (next.size < StatementReconciliationEngine.MAX_SELECTABLE_PAGES) {
            next.add(pageIndex)
        }
        val updated = current.copy(selectedPages = next)
        cachedPageSelection = updated
        _sessionState.value = updated
    }

    /** 一鍵全選（超過 8 頁時自動選取前 8 頁）或清空已選頁碼。 */
    fun toggleSelectAllPages() {
        val current = _sessionState.value as? StatementImportSessionState.PageSelection ?: return
        val maxSelectable = minOf(current.pageCount, StatementReconciliationEngine.MAX_SELECTABLE_PAGES)
        val next = if (current.selectedPages.size >= maxSelectable) {
            emptySet()
        } else {
            (0 until maxSelectable).toSet()
        }
        val updated = current.copy(selectedPages = next)
        cachedPageSelection = updated
        _sessionState.value = updated
    }

    /**
     * 將使用者勾選的頁碼算繪為高解析影像並呼叫 Firebase AI Logic 解析，完成後於本機執行銀行與重複項目比對。
     */
    fun analyzeSelectedPages(
        existingBanks: List<BankSetting>,
        existingInstallments: List<InstallmentItem>,
        existingDailyExpenses: List<DailyExpense>,
        customDailyCategories: List<String>,
        customInstallmentCategories: List<String>,
        isEnglish: Boolean,
        existingAccounts: List<BookkeepingAccount> = emptyList()
    ) {
        val pageState = (_sessionState.value as? StatementImportSessionState.PageSelection)
            ?: cachedPageSelection
            ?: return
        val sortedPages = pageState.selectedPages.sorted()
        if (sortedPages.isEmpty()) return

        // 遠端緊急開關已暫停帳單 AI 解析時，於算繪高解析頁圖前即刻中止，避免浪費裝置算力與等待時間
        if (!modelConfigProvider.currentConfig().statementParserAiEnabled) {
            cachedPageSelection = pageState
            _sessionState.value = StatementImportSessionState.Error(
                fileName = pageState.fileName,
                reason = StatementImportErrorReason.AI_TEMPORARILY_PAUSED,
                canReturnToPageSelection = true
            )
            return
        }

        activeJob?.cancel()
        cachedPageSelection = pageState
        _sessionState.value = StatementImportSessionState.Analyzing(
            fileName = pageState.fileName,
            selectedPages = pageState.selectedPages,
            stage = StatementAnalyzeStage.RENDERING_PAGES
        )

        activeJob = viewModelScope.launch {
            var renderedPages: List<io.github.bojiunwang.dreambar.domain.model.RenderedStatementPage> = emptyList()
            try {
                renderedPages = pdfReader.renderPagesForAi(sortedPages)
                if (renderedPages.isEmpty()) {
                    _sessionState.value = StatementImportSessionState.Error(
                        fileName = pageState.fileName,
                        reason = StatementImportErrorReason.RENDER_FAILED,
                        canReturnToPageSelection = true
                    )
                    return@launch
                }

                _sessionState.value = StatementImportSessionState.Analyzing(
                    fileName = pageState.fileName,
                    selectedPages = pageState.selectedPages,
                    stage = StatementAnalyzeStage.CALLING_AI
                )

                val parsed = aiParser.parseStatementPages(
                    pages = renderedPages,
                    knownBanks = existingBanks.map { it.bankName },
                    customDailyCategories = customDailyCategories,
                    customInstallmentCategories = customInstallmentCategories,
                    isEnglish = isEnglish
                )

                _sessionState.value = StatementImportSessionState.Analyzing(
                    fileName = pageState.fileName,
                    selectedPages = pageState.selectedPages,
                    stage = StatementAnalyzeStage.RECONCILING_LEDGER
                )

                if (parsed.items.isEmpty()) {
                    _sessionState.value = StatementImportSessionState.Error(
                        fileName = pageState.fileName,
                        reason = StatementImportErrorReason.NO_TRANSACTIONS_FOUND,
                        isEmptyResult = true,
                        canReturnToPageSelection = true
                    )
                    return@launch
                }

                val reconciled = StatementReconciliationEngine.reconcileWithDetails(
                    parsed = parsed,
                    existingBanks = existingBanks,
                    existingInstallments = existingInstallments,
                    existingDailyExpenses = existingDailyExpenses,
                    existingAccounts = existingAccounts,
                    isEnglish = isEnglish
                )

                _sessionState.value = StatementImportSessionState.ReviewReady(
                    fileName = pageState.fileName,
                    statementMonth = parsed.statementMonth,
                    bankResolution = reconciled.bankResolution,
                    items = reconciled.items,
                    warnings = parsed.warnings,
                    settlementStatus = reconciled.settlementStatus,
                    inferredDueDateIso = reconciled.inferredDueDate?.toString(),
                    isSettlementStatusManual = false
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Statement AI analysis timed out", e)
                _sessionState.value = StatementImportSessionState.Error(
                    fileName = pageState.fileName,
                    reason = StatementImportErrorReason.AI_TIMEOUT,
                    canReturnToPageSelection = true
                )
            } catch (e: StatementImportException) {
                Log.e(TAG, "Statement AI analysis hit typed error: ${e.reason}", e)
                _sessionState.value = StatementImportSessionState.Error(
                    fileName = pageState.fileName,
                    reason = e.reason,
                    detail = e.cause?.localizedMessage,
                    canReturnToPageSelection = true
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Statement AI analysis failed", e)
                _sessionState.value = StatementImportSessionState.Error(
                    fileName = pageState.fileName,
                    reason = StatementImportErrorReason.AI_FAILED,
                    detail = e.localizedMessage,
                    canReturnToPageSelection = true
                )
            } finally {
                // 釋放高解析頁圖 Bitmap 記憶體，避免連續辨識多份帳單造成 OOM
                renderedPages.forEach { page ->
                    try {
                        if (!page.bitmap.isRecycled) page.bitmap.recycle()
                    } catch (_: Throwable) {
                        // 忽略重複回收例外
                    }
                }
            }
        }
    }

    /** 取消進行中的 AI 解析或從審核／錯誤狀態返回頁碼多選畫面。 */
    fun returnToPageSelection() {
        activeJob?.cancel()
        val cached = cachedPageSelection
        if (cached != null) {
            _sessionState.value = cached
        } else {
            dismissSession()
        }
    }

    /**
     * 使用者在核對頁手動切換「本期未扣／本期已扣」狀態時，一鍵重算所有分期的剩餘期數與比對建議期數。
     */
    fun updateSettlementStatus(status: StatementSettlementStatus) {
        val current = _sessionState.value as? StatementImportSessionState.ReviewReady ?: return
        if (current.settlementStatus == status && current.isSettlementStatusManual) return
        val recalculatedItems = StatementReconciliationEngine.recalculateForSettlementStatus(
            currentItems = current.items,
            settlementStatus = status
        )
        _sessionState.value = current.copy(
            settlementStatus = status,
            isSettlementStatusManual = true,
            items = recalculatedItems
        )
    }

    /** 更新審核畫面中的銀行配對／新銀行／記帳信用卡帳戶設定，並於銀行變更時自動重配對對應信用卡帳戶與重複明細。 */
    fun updateBankResolution(
        transform: (StatementBankResolution) -> StatementBankResolution,
        existingInstallments: List<InstallmentItem>,
        existingDailyExpenses: List<DailyExpense>,
        existingAccounts: List<BookkeepingAccount> = emptyList(),
        isEnglish: Boolean = false
    ) {
        val current = _sessionState.value as? StatementImportSessionState.ReviewReady ?: return
        val rawUpdatedBank = transform(current.bankResolution)
        val bankChanged = !rawUpdatedBank.effectiveBankName.equals(
            current.bankResolution.effectiveBankName,
            ignoreCase = true
        )
        val updatedBank = if (bankChanged) {
            StatementReconciliationEngine.applyAccountBindingForBank(
                resolution = rawUpdatedBank,
                existingAccounts = existingAccounts,
                isEnglish = isEnglish
            )
        } else {
            rawUpdatedBank
        }
        val updatedDueDate = StatementReconciliationEngine.resolveStatementDueDate(
            statementMonth = current.statementMonth,
            closingDay = updatedBank.statementClosingDay,
            paymentDueDay = updatedBank.paymentDueDay
        )
        val nextSettlementStatus = if (current.isSettlementStatusManual) {
            current.settlementStatus
        } else {
            StatementReconciliationEngine.inferSettlementStatus(updatedDueDate)
        }
        val recalculatedItems = if (nextSettlementStatus != current.settlementStatus) {
            StatementReconciliationEngine.recalculateForSettlementStatus(
                currentItems = current.items,
                settlementStatus = nextSettlementStatus
            )
        } else {
            current.items
        }
        val updatedItems = if (bankChanged) {
            StatementReconciliationEngine.reReconcileForBankChange(
                currentItems = recalculatedItems,
                newBankName = updatedBank.effectiveBankName,
                existingInstallments = existingInstallments,
                existingDailyExpenses = existingDailyExpenses,
                settlementStatus = nextSettlementStatus
            )
        } else {
            recalculatedItems
        }
        _sessionState.value = current.copy(
            bankResolution = updatedBank,
            settlementStatus = nextSettlementStatus,
            inferredDueDateIso = updatedDueDate?.toString(),
            items = updatedItems
        )
    }

    /** 更新審核清單中單一項目的處置狀態、歸類目標或編輯欄位。 */
    fun updateReviewItem(
        itemId: String,
        transform: (ReviewableStatementItem) -> ReviewableStatementItem
    ) {
        val current = _sessionState.value as? StatementImportSessionState.ReviewReady ?: return
        val nextItems = current.items.map { item ->
            if (item.id == itemId) transform(item) else item
        }
        _sessionState.value = current.copy(items = nextItems)
    }

    /** 快速切換單筆項目的歸屬目標（日常小帳 ↔ 圓夢分期），並依目前帳單扣款狀態初始化合理剩餘期數。 */
    fun switchItemDestination(itemId: String, destination: StatementTargetDestination) {
        val current = _sessionState.value as? StatementImportSessionState.ReviewReady ?: return
        val activeStatus = current.settlementStatus
        updateReviewItem(itemId) { item ->
            if (item.targetDestination == destination) return@updateReviewItem item
            val nextTotalPeriods = if (destination == StatementTargetDestination.INSTALLMENT) {
                item.totalPeriods.coerceAtLeast(1)
            } else {
                1
            }
            val nextCurrentPeriod = item.currentPeriod.coerceIn(1, nextTotalPeriods)
            val nextRemaining = if (destination == StatementTargetDestination.INSTALLMENT) {
                StatementReconciliationEngine.calculateRemainingPeriods(
                    currentPeriod = nextCurrentPeriod,
                    totalPeriods = nextTotalPeriods,
                    settlementStatus = activeStatus
                )
            } else {
                1
            }
            val nextTotalAmount = if (destination == StatementTargetDestination.INSTALLMENT) {
                if (nextTotalPeriods == 1) item.amount else (item.amount * nextTotalPeriods.toLong())
            } else {
                item.amount
            }
            // 若原本因配對既有項目而選 UPDATE_EXISTING，改轉目標帳本後應改為 ADD_NEW 以免類型錯配
            val nextDecision = if (
                item.decision == StatementItemDecision.UPDATE_EXISTING &&
                ((destination == StatementTargetDestination.INSTALLMENT && item.matchInfo is StatementMatchInfo.ExistingDailyExpense) ||
                    (destination == StatementTargetDestination.DAILY_EXPENSE && item.matchInfo is StatementMatchInfo.ExistingInstallment))
            ) {
                StatementItemDecision.ADD_NEW
            } else {
                item.decision
            }
            item.copy(
                targetDestination = destination,
                totalPeriods = nextTotalPeriods,
                currentPeriod = nextCurrentPeriod,
                remainingPeriods = nextRemaining,
                totalInstallmentAmount = nextTotalAmount,
                decision = nextDecision
            )
        }
    }

    /** 產生最終批次寫入請求並轉入 Importing 狀態，交由 LedgerViewModel 完成資料庫與雲端寫入。 */
    fun prepareCommitRequest(
        existingBanks: List<BankSetting>,
        existingAccounts: List<BookkeepingAccount> = emptyList(),
        isEnglish: Boolean = false
    ): StatementImportCommitRequest? {
        val current = _sessionState.value as? StatementImportSessionState.ReviewReady ?: return null
        val request = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = current.bankResolution,
            items = current.items,
            existingBanks = existingBanks,
            statementMonth = current.statementMonth,
            settlementStatus = current.settlementStatus,
            existingAccounts = existingAccounts,
            isEnglish = isEnglish
        )
        if (request.totalActionCount <= 0) return null
        _sessionState.value = StatementImportSessionState.Importing(fileName = current.fileName)
        return request
    }

    /** 關閉整個匯入精靈並徹底清除暫存 PDF 與密碼；縮圖 Bitmap 不手動 recycle，交由 Android 15+ NativeAllocationRegistry 於退出動畫解除引用後安全回收，避免 Canvas 繪製已回收影像閃退。 */
    fun dismissSession() {
        activeJob?.cancel()
        activeJob = null
        cachedPageSelection = null
        pdfReader.clearSession()
        _sessionState.value = StatementImportSessionState.Idle
    }

    override fun onCleared() {
        dismissSession()
        super.onCleared()
    }

    class Factory(
        private val application: Application
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(StatementImportViewModel::class.java)) {
                return StatementImportViewModel(application) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }

    companion object {
        private const val TAG = "StatementImportVM"
    }
}
