package io.github.bojiunwang.dreambar.data.remote

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.core.FirebaseStartupGuard
import io.github.bojiunwang.dreambar.core.OperationType
import io.github.bojiunwang.dreambar.core.handleFirestoreError
import io.github.bojiunwang.dreambar.domain.model.AiInteractionLog
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.RecurringExpenseTemplate
import io.github.bojiunwang.dreambar.domain.model.UserFinancialCoachProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * 檔案層級：Data / Cloud Firestore 遠端資料來源
 * 套用模式：Data Source Pattern
 * 原生 API：Firebase Firestore Enterprise Edition（具名資料庫 ID）
 *
 * 為什麼這樣設計（Why）：
 * 1. 強制透過 R.string.firestore_database_id 初始化具名 Firestore 實例（禁止無參數 getInstance）。
 * 2. 所有讀寫皆透過 requireUserId() 確保已登入 Google 帳號，絕不呼叫匿名登入。
 * 3. 即時監聽使用 ServerTimestampBehavior.ESTIMATE 與兩層 CancellationException 解包，防止 UI 崩潰。
 */
class FirestoreLedgerDataSource(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth: FirebaseAuth?
        get() = FirebaseStartupGuard.safeFirebaseAuth()

    private fun requireUserId(): String {
        val uid = auth?.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    companion object {
        /**
         * 啟動防呆工廠方法：若未配置 `google-services.json` 或 `FirebaseApp` 未就緒時回傳 `null`，
         * 讓上層 `HybridLedgerRepository` 安全降級為純本機 Room 模式。
         */
        fun createOrNull(context: Context): FirestoreLedgerDataSource? {
            val db = FirebaseStartupGuard.safeFirebaseFirestore(context, R.string.firestore_database_id)
                ?: return null
            return FirestoreLedgerDataSource(db)
        }
    }

    private fun sanitizeDocId(rawId: String): String {
        val cleaned = rawId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        return cleaned.take(128).ifBlank { "doc_${System.currentTimeMillis()}" }
    }

    /**
     * 即時觀察已登入使用者的分期清單。僅在有效 UID 登入後呼叫。
     */
    fun observeInstallments(expectedUid: String): Flow<List<InstallmentItem>> = flow {
        val uid = requireUserId()
        require(uid == expectedUid) { "Mismatched authenticated UID" }
        val path = "users/$uid/installments"
        emitAll(
            db.collection("users").document(uid).collection("installments")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreInstallment::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    /**
     * 即時觀察已登入使用者的銀行結帳／扣款日設定。
     */
    fun observeBankSettings(expectedUid: String): Flow<List<BankSetting>> = flow {
        val uid = requireUserId()
        require(uid == expectedUid) { "Mismatched authenticated UID" }
        val path = "users/$uid/bankSettings"
        emitAll(
            db.collection("users").document(uid).collection("bankSettings")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreBankSetting::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    /**
     * 新增或局部更新分期文件（先確認文件存在與否，避免覆寫不可變的 createdAt）。
     */
    suspend fun upsertInstallment(item: InstallmentItem, isNewHint: Boolean = false): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/installments/${item.id}"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(item.id)
            val docRef = db.collection("users").document(uid)
                .collection("installments").document(safeId)
            docPath = docRef.path

            val exists = if (isNewHint) false else docRef.get().await().exists()
            if (exists) {
                docRef.update(item.toFirestoreUpdateMap()).await()
            } else {
                docRef.set(item.toFirestoreCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (isNewHint) OperationType.CREATE else OperationType.WRITE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun deleteInstallment(itemId: String): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/installments/$itemId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(itemId)
            val docRef = db.collection("users").document(uid)
                .collection("installments").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertBankSetting(setting: BankSetting, isNewHint: Boolean = false): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/bankSettings/${setting.id}"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(setting.id)
            val docRef = db.collection("users").document(uid)
                .collection("bankSettings").document(safeId)
            docPath = docRef.path

            val exists = if (isNewHint) false else docRef.get().await().exists()
            if (exists) {
                docRef.update(setting.toFirestoreUpdateMap()).await()
            } else {
                docRef.set(setting.toFirestoreCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (isNewHint) OperationType.CREATE else OperationType.WRITE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun deleteBankSetting(settingId: String): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/bankSettings/$settingId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(settingId)
            val docRef = db.collection("users").document(uid)
                .collection("bankSettings").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /**
     * 即時觀察已登入使用者的築巢房貸清單。僅在有效 UID 登入後呼叫。
     */
    fun observeMortgages(expectedUid: String): Flow<List<MortgageLoan>> = flow {
        val uid = requireUserId()
        require(uid == expectedUid) { "Mismatched authenticated UID" }
        val path = "users/$uid/mortgages"
        emitAll(
            db.collection("users").document(uid).collection("mortgages")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreMortgage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertMortgage(loan: MortgageLoan, isNewHint: Boolean = false): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/mortgages/${loan.id}"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(loan.id)
            val docRef = db.collection("users").document(uid)
                .collection("mortgages").document(safeId)
            docPath = docRef.path

            val exists = if (isNewHint) false else docRef.get().await().exists()
            if (exists) {
                docRef.update(loan.toFirestoreUpdateMap()).await()
            } else {
                docRef.set(loan.toFirestoreCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (isNewHint) OperationType.CREATE else OperationType.WRITE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun deleteMortgage(loanId: String): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/mortgages/$loanId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(loanId)
            val docRef = db.collection("users").document(uid)
                .collection("mortgages").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /**
     * 即時觀察已登入使用者的 AI 互動決策歷程。
     */
    fun observeAiInteractionLogs(expectedUid: String): Flow<List<AiInteractionLog>> = flow {
        val uid = requireUserId()
        require(uid == expectedUid) { "Mismatched authenticated UID" }
        val path = "users/$uid/aiInteractionLogs"
        emitAll(
            db.collection("users").document(uid).collection("aiInteractionLogs")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreAiInteractionLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }.sortedByDescending { it.createdAt }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    /**
     * 即時觀察已登入使用者的 AI 財務陪跑學習畫像。
     */
    fun observeAiCoachProfile(expectedUid: String): Flow<UserFinancialCoachProfile?> = flow {
        val uid = requireUserId()
        require(uid == expectedUid) { "Mismatched authenticated UID" }
        val path = "users/$uid/aiCoachProfile/default"
        emitAll(
            db.collection("users").document(uid).collection("aiCoachProfile").document("default")
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        snapshot.toObject(
                            FirestoreAiCoachProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )?.toDomain()
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertAiInteractionLog(log: AiInteractionLog): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/aiInteractionLogs/${log.id}"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(log.id)
            val docRef = db.collection("users").document(uid)
                .collection("aiInteractionLogs").document(safeId)
            docPath = docRef.path
            docRef.set(log.toFirestoreCreateMap(uid)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertAiCoachProfile(profile: UserFinancialCoachProfile): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/aiCoachProfile/default"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("aiCoachProfile").document("default")
            docPath = docRef.path
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(profile.toFirestoreUpdateMap()).await()
            } else {
                docRef.set(profile.toFirestoreCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    /**
     * 一鍵清除雲端所有 AI 互動學習日誌與蒸餾畫像（對應「重設 AI 學習歷程」功能）。
     */
    suspend fun resetAiLearningData(): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/aiInteractionLogs"
        return try {
            val uid = requireUserId()
            val logsCol = db.collection("users").document(uid).collection("aiInteractionLogs")
            val snapshot = logsCol.get().await()
            for (doc in snapshot.documents) {
                docPath = doc.reference.path
                doc.reference.delete().await()
            }
            val profileDoc = db.collection("users").document(uid)
                .collection("aiCoachProfile").document("default")
            docPath = profileDoc.path
            if (profileDoc.get().await().exists()) {
                profileDoc.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /**
     * 即時觀察已登入使用者的愛心公益捐款清單。僅在有效 UID 登入後呼叫。
     */
    fun observeCharityDonations(expectedUid: String): Flow<List<CharityDonation>> = flow {
        val uid = requireUserId()
        require(uid == expectedUid) { "Mismatched authenticated UID" }
        val path = "users/$uid/charityDonations"
        emitAll(
            db.collection("users").document(uid).collection("charityDonations")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreCharityDonation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertCharityDonation(
        donation: CharityDonation,
        isNewHint: Boolean = false
    ): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/charityDonations/${donation.id}"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(donation.id)
            val docRef = db.collection("users").document(uid)
                .collection("charityDonations").document(safeId)
            docPath = docRef.path

            val exists = if (isNewHint) false else docRef.get().await().exists()
            if (exists) {
                docRef.update(donation.toFirestoreUpdateMap()).await()
            } else {
                docRef.set(donation.toFirestoreCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (isNewHint) OperationType.CREATE else OperationType.WRITE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun deleteCharityDonation(donationId: String): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/charityDonations/$donationId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(donationId)
            val docRef = db.collection("users").document(uid)
                .collection("charityDonations").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /**
     * 即時觀察已登入使用者的多元收入與獎金紀錄。僅在有效 UID 登入後呼叫。
     */
    fun observeIncomeRecords(expectedUid: String): Flow<List<IncomeRecord>> = flow {
        val uid = requireUserId()
        require(uid == expectedUid) { "Mismatched authenticated UID" }
        val path = "users/$uid/incomeRecords"
        emitAll(
            db.collection("users").document(uid).collection("incomeRecords")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreIncomeRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertIncomeRecord(
        record: IncomeRecord,
        isNewHint: Boolean = false
    ): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/incomeRecords/${record.id}"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(record.id)
            val docRef = db.collection("users").document(uid)
                .collection("incomeRecords").document(safeId)
            docPath = docRef.path

            val exists = if (isNewHint) false else docRef.get().await().exists()
            if (exists) {
                docRef.update(record.toFirestoreUpdateMap()).await()
            } else {
                docRef.set(record.toFirestoreCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (isNewHint) OperationType.CREATE else OperationType.WRITE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun deleteIncomeRecord(recordId: String): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/incomeRecords/$recordId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(recordId)
            val docRef = db.collection("users").document(uid)
                .collection("incomeRecords").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /**
     * 即時觀察已登入使用者的一般日常支出紀錄。僅在有效 UID 登入後呼叫。
     */
    fun observeDailyExpenses(expectedUid: String): Flow<List<DailyExpense>> = flow {
        val uid = requireUserId()
        require(uid == expectedUid) { "Mismatched authenticated UID" }
        val path = "users/$uid/dailyExpenses"
        emitAll(
            db.collection("users").document(uid).collection("dailyExpenses")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreDailyExpense::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertDailyExpense(
        expense: DailyExpense,
        isNewHint: Boolean = false
    ): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/dailyExpenses/${expense.id}"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(expense.id)
            val docRef = db.collection("users").document(uid)
                .collection("dailyExpenses").document(safeId)
            docPath = docRef.path

            val exists = if (isNewHint) false else docRef.get().await().exists()
            if (exists) {
                docRef.update(expense.toFirestoreUpdateMap()).await()
            } else {
                docRef.set(expense.toFirestoreCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (isNewHint) OperationType.CREATE else OperationType.WRITE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun deleteDailyExpense(expenseId: String): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/dailyExpenses/$expenseId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(expenseId)
            val docRef = db.collection("users").document(uid)
                .collection("dailyExpenses").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /**
     * 即時觀察已登入使用者的每月固定日常開銷範本。僅在有效 UID 登入後呼叫。
     */
    fun observeRecurringExpenses(expectedUid: String): Flow<List<RecurringExpenseTemplate>> = flow {
        val uid = requireUserId()
        require(uid == expectedUid) { "Mismatched authenticated UID" }
        val path = "users/$uid/recurringExpenses"
        emitAll(
            db.collection("users").document(uid).collection("recurringExpenses")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreRecurringExpenseTemplate::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertRecurringExpense(
        template: RecurringExpenseTemplate,
        isNewHint: Boolean = false
    ): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/recurringExpenses/${template.id}"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(template.id)
            val docRef = db.collection("users").document(uid)
                .collection("recurringExpenses").document(safeId)
            docPath = docRef.path

            val exists = if (isNewHint) false else docRef.get().await().exists()
            if (exists) {
                docRef.update(template.toFirestoreUpdateMap()).await()
            } else {
                docRef.set(template.toFirestoreCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (isNewHint) OperationType.CREATE else OperationType.WRITE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun deleteRecurringExpense(templateId: String): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/recurringExpenses/$templateId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(templateId)
            val docRef = db.collection("users").document(uid)
                .collection("recurringExpenses").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /** 即時觀察已登入使用者的記帳多帳戶主檔清單。 */
    fun observeBookkeepingAccounts(expectedUid: String): Flow<List<io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount>> = flow {
        val uid = requireUserId()
        require(uid == expectedUid) { "Mismatched authenticated UID" }
        val path = "users/$uid/bookkeepingAccounts"
        emitAll(
            db.collection("users").document(uid).collection("bookkeepingAccounts")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreBookkeepingAccount::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertBookkeepingAccount(
        account: io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount,
        isNewHint: Boolean = false
    ): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/bookkeepingAccounts/${account.id}"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(account.id)
            val docRef = db.collection("users").document(uid)
                .collection("bookkeepingAccounts").document(safeId)
            docPath = docRef.path

            val exists = if (isNewHint) false else docRef.get().await().exists()
            if (exists) {
                docRef.update(account.toFirestoreUpdateMap()).await()
            } else {
                docRef.set(account.toFirestoreCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (isNewHint) OperationType.CREATE else OperationType.WRITE,
                docPath
            )
            Result.failure(e)
        }
    }

    /**
     * 僅當雲端尚無同 ID 帳戶文件時才建立（Create-If-Absent），
     * 避免新裝置登入或預設帳戶初始化時將使用者既有餘額與名稱覆寫回預設值。
     */
    suspend fun createBookkeepingAccountIfAbsent(
        account: io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
    ): Result<Boolean> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/bookkeepingAccounts/${account.id}"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(account.id)
            val docRef = db.collection("users").document(uid)
                .collection("bookkeepingAccounts").document(safeId)
            docPath = docRef.path
            if (docRef.get().await().exists()) {
                return Result.success(false)
            }
            docRef.set(account.toFirestoreCreateMap(uid)).await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBookkeepingAccount(accountId: String): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/bookkeepingAccounts/$accountId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(accountId)
            val docRef = db.collection("users").document(uid)
                .collection("bookkeepingAccounts").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /** 即時觀察已登入使用者的帳戶間轉帳紀錄清單。 */
    fun observeAccountTransfers(expectedUid: String): Flow<List<io.github.bojiunwang.dreambar.domain.model.AccountTransfer>> = flow {
        val uid = requireUserId()
        require(uid == expectedUid) { "Mismatched authenticated UID" }
        val path = "users/$uid/accountTransfers"
        emitAll(
            db.collection("users").document(uid).collection("accountTransfers")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreAccountTransfer::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertAccountTransfer(
        transfer: io.github.bojiunwang.dreambar.domain.model.AccountTransfer,
        isNewHint: Boolean = false
    ): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/accountTransfers/${transfer.id}"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(transfer.id)
            val docRef = db.collection("users").document(uid)
                .collection("accountTransfers").document(safeId)
            docPath = docRef.path

            val exists = if (isNewHint) false else docRef.get().await().exists()
            if (exists) {
                docRef.update(transfer.toFirestoreUpdateMap()).await()
            } else {
                docRef.set(transfer.toFirestoreCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (isNewHint) OperationType.CREATE else OperationType.WRITE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun deleteAccountTransfer(transferId: String): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/accountTransfers/$transferId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(transferId)
            val docRef = db.collection("users").document(uid)
                .collection("accountTransfers").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /** 即時觀察已登入使用者的 AI PDF 帳單記憶規則清單。僅在有效 UID 且使用者開啟規則雲端同步時呼叫。 */
    fun observeStatementImportRules(
        expectedUid: String
    ): Flow<List<io.github.bojiunwang.dreambar.domain.model.StatementImportRule>> = flow {
        val uid = requireUserId()
        require(uid == expectedUid) { "Mismatched authenticated UID" }
        val path = "users/$uid/statementImportRules"
        emitAll(
            db.collection("users").document(uid).collection("statementImportRules")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreStatementImportRule::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertStatementImportRule(
        rule: io.github.bojiunwang.dreambar.domain.model.StatementImportRule,
        isNewHint: Boolean = false
    ): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/statementImportRules/${rule.id}"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(rule.id)
            val docRef = db.collection("users").document(uid)
                .collection("statementImportRules").document(safeId)
            docPath = docRef.path

            val exists = if (isNewHint) false else docRef.get().await().exists()
            if (exists) {
                docRef.update(rule.toFirestoreUpdateMap()).await()
            } else {
                docRef.set(rule.toFirestoreCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (isNewHint) OperationType.CREATE else OperationType.WRITE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun deleteStatementImportRule(ruleId: String): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/statementImportRules/$ruleId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(ruleId)
            val docRef = db.collection("users").document(uid)
                .collection("statementImportRules").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /** 批次清除雲端所有 AI 帳單記憶規則（每批上限 400 筆避免超過 Firestore Batch 500 筆限制）。 */
    suspend fun clearStatementImportRules(): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/statementImportRules"
        return try {
            val uid = requireUserId()
            val colRef = db.collection("users").document(uid).collection("statementImportRules")
            docPath = colRef.path
            val snapshot = colRef.get().await()
            snapshot.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}




