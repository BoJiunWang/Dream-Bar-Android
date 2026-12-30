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
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigProvider
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.ParsedStatementDocument
import io.github.bojiunwang.dreambar.domain.model.PdfOpenResult
import io.github.bojiunwang.dreambar.domain.model.ReviewableStatementItem
import io.github.bojiunwang.dreambar.domain.model.StatementAiParser
import io.github.bojiunwang.dreambar.domain.model.StatementAnalyzeStage
import io.github.bojiunwang.dreambar.domain.model.StatementBankMode
import io.github.bojiunwang.dreambar.domain.model.StatementBankResolution
import io.github.bojiunwang.dreambar.domain.model.StatementImportCommitRequest
import io.github.bojiunwang.dreambar.domain.model.StatementImportErrorReason
import io.github.bojiunwang.dreambar.domain.model.StatementImportException
import io.github.bojiunwang.dreambar.domain.model.StatementImportRule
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
    /** 快取當次 AI 解析原始結果與帳本快照，供手動切換四向歸屬或「忘記記憶」時即時無延遲還原。 */
    private var cachedParsedDocument: ParsedStatementDocument? = null
    private var cachedExistingBanks: List<BankSetting> = emptyList()
    private var cachedExistingInstallments: List<InstallmentItem> = emptyList()
    private var cachedExistingDailyExpenses: List<DailyExpense> = emptyList()
    private var cachedExistingAccounts: List<BookkeepingAccount> = emptyList()
    private var cachedExistingCharities: List<CharityDonation> = emptyList()
    private var cachedExistingMortgages: List<MortgageLoan> = emptyList()
    private var cachedExistingRules: List<StatementImportRule> = emptyList()
    private var cachedIsEnglish: Boolean = false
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
        existingAccounts: List<BookkeepingAccount> = emptyList(),
        existingCharities: List<CharityDonation> = emptyList(),
        existingMortgages: List<MortgageLoan> = emptyList(),
        existingRules: List<StatementImportRule> = emptyList()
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
        cachedExistingBanks = existingBanks
        cachedExistingInstallments = existingInstallments
        cachedExistingDailyExpenses = existingDailyExpenses
        cachedExistingAccounts = existingAccounts
        cachedExistingCharities = existingCharities
        cachedExistingMortgages = existingMortgages
        cachedExistingRules = existingRules
        cachedIsEnglish = isEnglish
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
                cachedParsedDocument = parsed

                _sessionState.value = StatementImportSessionState.Analyzing(
                    fileName = pageState.fileName,
                    selectedPages = pageState.selectedPages,
                    stage = StatementAnalyzeStage.RECONCILING_LEDGER
                )

                val reconciled = StatementReconciliationEngine.reconcileWithDetails(
                    parsed = parsed,
                    existingBanks = existingBanks,
                    existingInstallments = existingInstallments,
                    existingDailyExpenses = existingDailyExpenses,
                    existingAccounts = existingAccounts,
                    isEnglish = isEnglish,
                    existingCharities = existingCharities,
                    existingMortgages = existingMortgages,
                    existingRules = existingRules
                )

                if (reconciled.items.isEmpty()) {
                    _sessionState.value = StatementImportSessionState.Error(
                        fileName = pageState.fileName,
                        reason = StatementImportErrorReason.NO_TRANSACTIONS_FOUND,
                        isEmptyResult = true,
                        canReturnToPageSelection = true
                    )
                    return@launch
                }

                _sessionState.value = StatementImportSessionState.ReviewReady(
                    fileName = pageState.fileName,
                    statementMonth = parsed.statementMonth,
                    bankResolution = reconciled.bankResolution,
                    items = reconciled.items,
                    warnings = parsed.warnings,
                    settlementStatus = reconciled.settlementStatus,
                    inferredDueDateIso = reconciled.inferredDueDate?.toString(),
                    isSettlementStatusManual = false,
                    billingCycle = reconciled.billingCycle,
                    isBillingCycleManual = false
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
     * 使用者在核對頁手動調整「整批歸屬帳單期別」時，統一鎖定此期別並同步重算預計繳款日與自動扣款狀態。
     */
    fun updateBillingCycle(cycle: String) {
        val current = _sessionState.value as? StatementImportSessionState.ReviewReady ?: return
        val normalized = io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator
            .normalizeBillingCycle(cycle) ?: return
        val updatedDueDate = StatementReconciliationEngine.resolveStatementDueDate(
            statementMonth = normalized,
            closingDay = current.bankResolution.statementClosingDay,
            paymentDueDay = current.bankResolution.paymentDueDay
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
        _sessionState.value = current.copy(
            billingCycle = normalized,
            isBillingCycleManual = true,
            settlementStatus = nextSettlementStatus,
            inferredDueDateIso = updatedDueDate?.toString(),
            items = recalculatedItems
        )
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

    /** 更新審核畫面中的銀行配對／新銀行／記帳信用卡帳戶設定，並於銀行變更時自動重配對對應信用卡帳戶、學習規則與重複明細。 */
    fun updateBankResolution(
        transform: (StatementBankResolution) -> StatementBankResolution,
        existingInstallments: List<InstallmentItem>,
        existingDailyExpenses: List<DailyExpense>,
        existingAccounts: List<BookkeepingAccount> = emptyList(),
        isEnglish: Boolean = false,
        existingCharities: List<CharityDonation> = emptyList(),
        existingMortgages: List<MortgageLoan> = emptyList(),
        existingRules: List<StatementImportRule> = emptyList()
    ) {
        val current = _sessionState.value as? StatementImportSessionState.ReviewReady ?: return
        val resolvedRules = existingRules.ifEmpty { cachedExistingRules }
        if (existingRules.isNotEmpty()) cachedExistingRules = existingRules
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
        val cardDates = current.items
            .filter { it.targetDestination != StatementTargetDestination.MORTGAGE }
            .map { it.transactionDate }
        val nextBillingCycle = if (current.isBillingCycleManual) {
            current.billingCycle
        } else {
            StatementReconciliationEngine.resolveStatementBillingCycle(
                statementMonth = current.statementMonth,
                closingDay = updatedBank.statementClosingDay,
                paymentDueDay = updatedBank.paymentDueDay,
                transactionDates = cardDates
            )
        }
        val effectiveCycleForDue = if (current.isBillingCycleManual || !current.statementMonth.isNullOrBlank()) {
            nextBillingCycle
        } else {
            null
        }
        val updatedDueDate = StatementReconciliationEngine.resolveStatementDueDate(
            statementMonth = effectiveCycleForDue,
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
                settlementStatus = nextSettlementStatus,
                existingCharities = existingCharities,
                existingMortgages = existingMortgages,
                existingAccounts = existingAccounts,
                existingRules = resolvedRules
            )
        } else {
            recalculatedItems
        }
        _sessionState.value = current.copy(
            bankResolution = updatedBank,
            settlementStatus = nextSettlementStatus,
            inferredDueDateIso = updatedDueDate?.toString(),
            billingCycle = nextBillingCycle,
            items = updatedItems
        )
    }

    /**
     * 審核畫面「銀行信用卡關聯」卡片中點選特定信用卡時的雙向連動：
     * 1. 保留使用者選取的信用卡（支援同銀行擁有多張信用卡時自由切換，不會被自動重設回預設卡）；
     * 2. 若所選信用卡歸屬於另一家銀行，自動同步切換發卡銀行、結帳日／繳款日，並重算帳單到期日與對帳狀態。
     */
    fun selectCreditCardAccount(
        selectedCard: BookkeepingAccount,
        existingBanks: List<BankSetting>,
        existingAccounts: List<BookkeepingAccount>,
        existingInstallments: List<InstallmentItem>,
        existingDailyExpenses: List<DailyExpense>,
        isEnglish: Boolean = false,
        existingCharities: List<CharityDonation> = emptyList(),
        existingMortgages: List<MortgageLoan> = emptyList(),
        existingRules: List<StatementImportRule> = emptyList()
    ) {
        val current = _sessionState.value as? StatementImportSessionState.ReviewReady ?: return
        val resolvedRules = existingRules.ifEmpty { cachedExistingRules }
        if (existingRules.isNotEmpty()) cachedExistingRules = existingRules

        val updatedBank = StatementReconciliationEngine.applyCreditCardSelection(
            resolution = current.bankResolution,
            selectedCard = selectedCard,
            existingBanks = existingBanks,
            isEnglish = isEnglish
        )
        val bankChanged = !updatedBank.effectiveBankName.equals(
            current.bankResolution.effectiveBankName,
            ignoreCase = true
        )
        val cardDates = current.items
            .filter { it.targetDestination != StatementTargetDestination.MORTGAGE }
            .map { it.transactionDate }
        val nextBillingCycle = if (current.isBillingCycleManual) {
            current.billingCycle
        } else {
            StatementReconciliationEngine.resolveStatementBillingCycle(
                statementMonth = current.statementMonth,
                closingDay = updatedBank.statementClosingDay,
                paymentDueDay = updatedBank.paymentDueDay,
                transactionDates = cardDates
            )
        }
        val effectiveCycleForDue = if (current.isBillingCycleManual || !current.statementMonth.isNullOrBlank()) {
            nextBillingCycle
        } else {
            null
        }
        val updatedDueDate = StatementReconciliationEngine.resolveStatementDueDate(
            statementMonth = effectiveCycleForDue,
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
                settlementStatus = nextSettlementStatus,
                existingCharities = existingCharities,
                existingMortgages = existingMortgages,
                existingAccounts = existingAccounts,
                existingRules = resolvedRules
            )
        } else {
            recalculatedItems
        }
        _sessionState.value = current.copy(
            bankResolution = updatedBank,
            settlementStatus = nextSettlementStatus,
            inferredDueDateIso = updatedDueDate?.toString(),
            billingCycle = nextBillingCycle,
            items = updatedItems
        )
    }

    /** 更新審核清單中單一項目的處置狀態、歸類目標或編輯欄位；若使用者手動覆寫，取消「暫不學習」旗標讓新偏好能被記住。 */
    fun updateReviewItem(
        itemId: String,
        transform: (ReviewableStatementItem) -> ReviewableStatementItem
    ) {
        val current = _sessionState.value as? StatementImportSessionState.ReviewReady ?: return
        val nextItems = current.items.map { item ->
            if (item.id == itemId) {
                val updated = transform(item)
                if (updated != item && updated.suppressLearning && item.suppressLearning) {
                    updated.copy(suppressLearning = false)
                } else {
                    updated
                }
            } else {
                item
            }
        }
        _sessionState.value = current.copy(items = nextItems)
    }

    /**
     * 審核頁單筆「忘記此記憶」操作：
     * 1. 回傳欲刪除的 [StatementImportRule.id]，供外部同步從 Room／雲端移除；
     * 2. 即時將該筆明細還原為未套用歷史記憶的原始 AI 判斷結果，並標記 `suppressLearning = true`，
     *    確保使用者此次直接匯入時不會立刻又學回同一條剛遺忘的規則（除非再手動修改）。
     */
    fun forgetRuleForItem(itemId: String): String? {
        val current = _sessionState.value as? StatementImportSessionState.ReviewReady ?: return null
        val target = current.items.firstOrNull { it.id == itemId } ?: return null
        val ruleId = target.appliedRuleId ?: return null
        cachedExistingRules = cachedExistingRules.filterNot { it.id == ruleId }

        val parsedDoc = cachedParsedDocument
        val itemIndex = itemId.removePrefix("stmt_").substringBefore('_').toIntOrNull()
        val parsedLine = parsedDoc?.items?.let { lines ->
            when {
                itemIndex != null && itemIndex in lines.indices -> lines[itemIndex]
                else -> lines.firstOrNull {
                    it.merchantName == target.rawMerchantName && it.amount == target.amount
                }
            }
        }

        val restored = StatementReconciliationEngine.reconcileSingleItemWithoutRules(
            item = target,
            originalLine = parsedLine,
            bankResolution = current.bankResolution,
            statementMonth = current.statementMonth,
            existingBanks = cachedExistingBanks,
            existingInstallments = cachedExistingInstallments,
            existingDailyExpenses = cachedExistingDailyExpenses,
            existingAccounts = cachedExistingAccounts,
            existingCharities = cachedExistingCharities,
            existingMortgages = cachedExistingMortgages,
            settlementStatus = current.settlementStatus
        )

        val nextItems = current.items.map { if (it.id == itemId) restored else it }
        _sessionState.value = current.copy(items = nextItems)
        return ruleId
    }

    /**
     * 快速切換單筆項目的歸屬目標（日常小帳／圓夢分期／愛心公益／築巢房貸），
     * 並依新目標自動補齊期數、愛心扣款日或既有房貸／愛心比對結果，防止跨類型狀態錯配。
     */
    fun switchItemDestination(
        itemId: String,
        destination: StatementTargetDestination,
        existingCharities: List<CharityDonation> = emptyList(),
        existingMortgages: List<MortgageLoan> = emptyList()
    ) {
        val current = _sessionState.value as? StatementImportSessionState.ReviewReady ?: return
        val resolvedCharities = existingCharities.ifEmpty { cachedExistingCharities }
        val resolvedMortgages = existingMortgages.ifEmpty { cachedExistingMortgages }
        val activeStatus = current.settlementStatus
        val targetBankName = current.bankResolution.effectiveBankName
        val defaultDueDay = current.bankResolution.effectivePaymentDueDay
        updateReviewItem(itemId) { item ->
            if (item.targetDestination == destination) return@updateReviewItem item
            // 負數折抵／現金回饋／刷退僅能歸屬於日常小帳，避免誤切換到只接受正數的分期／公益／房貸
            if (item.isRebateOrRefund && destination != StatementTargetDestination.DAILY_EXPENSE) {
                return@updateReviewItem item
            }
            val txDay = DailyExpenseEngine.parseLocalDate(item.transactionDate)?.dayOfMonth ?: defaultDueDay
            when (destination) {
                StatementTargetDestination.INSTALLMENT -> {
                    val nextTotalPeriods = item.totalPeriods.coerceAtLeast(1)
                    val nextCurrentPeriod = item.currentPeriod.coerceIn(1, nextTotalPeriods)
                    val nextRemaining = StatementReconciliationEngine.calculateRemainingPeriods(
                        currentPeriod = nextCurrentPeriod,
                        totalPeriods = nextTotalPeriods,
                        settlementStatus = activeStatus
                    )
                    val nextTotalAmount = if (nextTotalPeriods == 1) {
                        item.amount
                    } else {
                        item.amount * nextTotalPeriods.toLong()
                    }
                    val nextDecision = if (
                        item.decision == StatementItemDecision.UPDATE_EXISTING &&
                        item.matchInfo !is StatementMatchInfo.ExistingInstallment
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

                StatementTargetDestination.DAILY_EXPENSE -> {
                    val nextDecision = if (
                        item.decision == StatementItemDecision.UPDATE_EXISTING &&
                        item.matchInfo !is StatementMatchInfo.ExistingDailyExpense
                    ) {
                        StatementItemDecision.ADD_NEW
                    } else {
                        item.decision
                    }
                    item.copy(
                        targetDestination = destination,
                        totalPeriods = 1,
                        currentPeriod = 1,
                        remainingPeriods = 1,
                        totalInstallmentAmount = item.amount,
                        decision = nextDecision
                    )
                }

                StatementTargetDestination.CHARITY -> {
                    val matchedCharity = (item.matchInfo as? StatementMatchInfo.ExistingCharity)
                        ?: StatementReconciliationEngine.matchExistingCharity(
                            merchantName = item.title,
                            amount = item.amount,
                            normalizedDate = item.transactionDate,
                            targetBankName = targetBankName,
                            existingCharities = resolvedCharities
                        )
                    val nextMatch = matchedCharity ?: item.matchInfo.takeIf { it is StatementMatchInfo.NewItem }
                        ?: StatementMatchInfo.NewItem
                    val nextDecision = when {
                        matchedCharity != null && matchedCharity.amountChanged -> StatementItemDecision.UPDATE_EXISTING
                        item.decision == StatementItemDecision.UPDATE_EXISTING && matchedCharity == null ->
                            StatementItemDecision.ADD_NEW
                        else -> item.decision
                    }
                    item.copy(
                        targetDestination = destination,
                        matchInfo = nextMatch,
                        decision = nextDecision,
                        charityKind = matchedCharity?.existing?.kind ?: item.charityKind,
                        charityFrequency = matchedCharity?.existing?.frequency ?: item.charityFrequency,
                        charityPaymentMethod = matchedCharity?.existing?.paymentMethod ?: item.charityPaymentMethod,
                        charityDeductionDay = (matchedCharity?.existing?.deductionDay ?: defaultDueDay).coerceIn(1, 31)
                    )
                }

                StatementTargetDestination.MORTGAGE -> {
                    val matchedMortgage = (item.matchInfo as? StatementMatchInfo.ExistingMortgage)
                        ?: StatementReconciliationEngine.matchExistingMortgage(
                            merchantName = item.title,
                            amount = item.amount,
                            normalizedDate = item.transactionDate,
                            targetBankName = targetBankName,
                            explicitPeriod = item.mortgagePeriod.takeIf { it > 1 },
                            existingMortgages = resolvedMortgages
                        )
                    val fallbackLoan = resolvedMortgages.firstOrNull()
                    val selectedLoan = matchedMortgage?.existing ?: fallbackLoan
                    val selectedPeriod = matchedMortgage?.matchedPeriod ?: selectedLoan?.let { loan ->
                        val summary = MortgageAmortizationEngine.calculateSchedule(loan)
                        val ym = DailyExpenseEngine.parseLocalDate(item.transactionDate)
                            ?.let { "${it.year}-${it.monthValue.toString().padStart(2, '0')}" }
                        StatementReconciliationEngine.resolveMortgagePeriod(
                            loan = loan,
                            summary = summary,
                            explicitPeriod = null,
                            targetYearMonth = ym
                        )
                    } ?: item.mortgagePeriod.coerceIn(1, MortgageAmortizationEngine.MAX_MONTHS)
                    val nextMatch = matchedMortgage ?: if (selectedLoan != null) {
                        val summary = MortgageAmortizationEngine.calculateSchedule(selectedLoan)
                        val formulaPayment = summary.schedule.firstOrNull { it.period == selectedPeriod }?.scheduledPayment
                            ?: summary.upcomingPeriodPayment
                        val alreadySame = selectedLoan.paymentOverrides.any {
                            it.period == selectedPeriod && it.actualTotalPayment == item.amount
                        }
                        StatementMatchInfo.ExistingMortgage(
                            existing = selectedLoan,
                            matchedPeriod = selectedPeriod,
                            formulaPayment = formulaPayment,
                            alreadyRecordedSamePayment = alreadySame
                        )
                    } else {
                        StatementMatchInfo.NewItem
                    }
                    val nextDecision = when {
                        item.decision == StatementItemDecision.SKIP -> StatementItemDecision.SKIP
                        selectedLoan != null -> StatementItemDecision.UPDATE_EXISTING
                        else -> StatementItemDecision.ADD_NEW
                    }
                    item.copy(
                        targetDestination = destination,
                        matchInfo = nextMatch,
                        decision = nextDecision,
                        mortgageTargetLoanId = selectedLoan?.id,
                        mortgagePeriod = selectedPeriod,
                        mortgageNewPaymentDay = (selectedLoan?.paymentDay ?: txDay).coerceIn(1, 31)
                    )
                }
            }
        }
    }

    /** 產生最終四合一批次寫入請求（含本次學習到的記憶規則）並轉入 Importing 狀態，交由 LedgerViewModel 完成資料庫與雲端寫入。 */
    fun prepareCommitRequest(
        existingBanks: List<BankSetting>,
        existingAccounts: List<BookkeepingAccount> = emptyList(),
        isEnglish: Boolean = false,
        existingCharities: List<CharityDonation> = emptyList(),
        existingMortgages: List<MortgageLoan> = emptyList(),
        existingRules: List<StatementImportRule> = emptyList()
    ): StatementImportCommitRequest? {
        val current = _sessionState.value as? StatementImportSessionState.ReviewReady ?: return null
        val request = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = current.bankResolution,
            items = current.items,
            existingBanks = existingBanks,
            statementMonth = current.statementMonth,
            settlementStatus = current.settlementStatus,
            existingAccounts = existingAccounts,
            isEnglish = isEnglish,
            existingCharities = existingCharities.ifEmpty { cachedExistingCharities },
            existingMortgages = existingMortgages.ifEmpty { cachedExistingMortgages },
            existingRules = existingRules.ifEmpty { cachedExistingRules },
            billingCycleOverride = current.billingCycle
        )
        if (request.totalActionCount <= 0 && request.learnedRulesToUpsert.isEmpty()) return null
        _sessionState.value = StatementImportSessionState.Importing(fileName = current.fileName)
        return request
    }

    /** 關閉整個匯入精靈並徹底清除暫存 PDF 與密碼；縮圖 Bitmap 不手動 recycle，交由 Android 15+ NativeAllocationRegistry 於退出動畫解除引用後安全回收，避免 Canvas 繪製已回收影像閃退。 */
    fun dismissSession() {
        activeJob?.cancel()
        activeJob = null
        cachedPageSelection = null
        cachedParsedDocument = null
        cachedExistingBanks = emptyList()
        cachedExistingInstallments = emptyList()
        cachedExistingDailyExpenses = emptyList()
        cachedExistingAccounts = emptyList()
        cachedExistingCharities = emptyList()
        cachedExistingMortgages = emptyList()
        cachedExistingRules = emptyList()
        cachedIsEnglish = false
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
