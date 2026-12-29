package io.github.bojiunwang.dreambar

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import io.github.bojiunwang.dreambar.data.local.LedgerDatabase
import io.github.bojiunwang.dreambar.data.local.toDomain
import io.github.bojiunwang.dreambar.data.local.toEntity
import io.github.bojiunwang.dreambar.data.repository.HybridLedgerRepository
import io.github.bojiunwang.dreambar.domain.engine.ExportImportCodec
import io.github.bojiunwang.dreambar.domain.engine.StatementLearningEngine
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.ParsedStatementDocument
import io.github.bojiunwang.dreambar.domain.model.ParsedStatementLine
import io.github.bojiunwang.dreambar.domain.model.PdfOpenResult
import io.github.bojiunwang.dreambar.domain.model.RenderedStatementPage
import io.github.bojiunwang.dreambar.domain.model.ReviewableStatementItem
import io.github.bojiunwang.dreambar.domain.model.StatementAiParser
import io.github.bojiunwang.dreambar.domain.model.StatementImportRule
import io.github.bojiunwang.dreambar.domain.model.StatementImportSessionState
import io.github.bojiunwang.dreambar.domain.model.StatementItemDecision
import io.github.bojiunwang.dreambar.domain.model.StatementLineKind
import io.github.bojiunwang.dreambar.domain.model.StatementLinkedRecordType
import io.github.bojiunwang.dreambar.domain.model.StatementMatchInfo
import io.github.bojiunwang.dreambar.domain.model.StatementPdfPagePreview
import io.github.bojiunwang.dreambar.domain.model.StatementPdfReader
import io.github.bojiunwang.dreambar.domain.model.StatementRuleAppliedReason
import io.github.bojiunwang.dreambar.domain.model.StatementSettlementStatus
import io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination
import io.github.bojiunwang.dreambar.ui.viewmodel.StatementImportViewModel
import java.io.File
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / AI 帳單記憶學習引擎、Room v12 無損遷移與自主雲端同步測試
 * 套用模式：Unit Test + Robolectric Room Migration Test + Fake Dependency Injection
 *
 * 為什麼這樣設計（Why）：
 * 1. 端對端驗證跨期同筆分期（第 1 期新建 → 第 2 期自動對位更新絕不重複新建）、同商戶多分期消歧、
 *    重複日常消費不污染略過規則、失效關聯自癒與跨銀行帳戶安全隔離。
 * 2. 透過真實 SQLite v11 → v12 遷移與 `LedgerDatabase` Schema 校驗確保升級零資料遺失。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StatementImportLearningTest {

    private val cathayBank = BankSetting(
        id = "bank-cathay",
        bankName = "國泰世華",
        statementClosingDay = 12,
        paymentDueDay = 27
    )

    @Test
    fun merchantKey_stripsPeriodAndNoiseAcrossMonths() {
        val keyMonth1 = StatementLearningEngine.buildMerchantKey("PChome 24h 購物 (01/12)")
        val keyMonth2 = StatementLearningEngine.buildMerchantKey("PChome 24h 購物 第2/12期")
        assertEquals(keyMonth1, keyMonth2)
        assertTrue(keyMonth1.isNotBlank())
    }

    @Test
    fun month1ToMonth2InstallmentFlow_autoLinksAndUpdatesWithoutDuplicating() {
        val month1Doc = ParsedStatementDocument(
            bankName = "國泰世華",
            statementMonth = "2026-05",
            statementClosingDay = 12,
            paymentDueDay = 27,
            items = listOf(
                ParsedStatementLine(
                    merchantName = "PChome 線上購物 (01/12)",
                    transactionDate = "2026-05-05",
                    amount = 3_000L,
                    kind = StatementLineKind.INSTALLMENT,
                    currentPeriod = 1,
                    totalPeriods = 12,
                    totalInstallmentAmount = 36_000L,
                    suggestedInstallmentCategory = InstallmentCategory.ELECTRONICS.name
                )
            )
        )

        val month1Reconciled = StatementReconciliationEngine.reconcileWithDetails(
            parsed = month1Doc,
            existingBanks = listOf(cathayBank),
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            today = LocalDate.of(2026, 5, 15),
            settlementStatusOverride = StatementSettlementStatus.PENDING_PAYMENT
        )
        // 使用者在第 1 期將品名改為更友善的「MacBook Air M4」
        val renamedMonth1Items = month1Reconciled.items.map {
            it.copy(title = "MacBook Air M4")
        }
        val month1Commit = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = month1Reconciled.bankResolution,
            items = renamedMonth1Items,
            existingBanks = listOf(cathayBank),
            statementMonth = "2026-05",
            settlementStatus = StatementSettlementStatus.PENDING_PAYMENT,
            existingRules = emptyList()
        )

        assertEquals(1, month1Commit.installmentUpserts.size)
        val createdInstallment = month1Commit.installmentUpserts.single().item
        assertEquals("MacBook Air M4", createdInstallment.itemName)
        assertEquals(12, createdInstallment.remainingPeriods)

        assertEquals(1, month1Commit.learnedRulesToUpsert.size)
        val learnedRule = month1Commit.learnedRulesToUpsert.single()
        assertEquals(StatementLinkedRecordType.INSTALLMENT, learnedRule.linkedRecordType)
        assertEquals(createdInstallment.id, learnedRule.linkedRecordId)
        assertEquals("MacBook Air M4", learnedRule.customTitle)
        assertFalse(learnedRule.hasExplicitExistingDecision)

        // 下個月匯入第 2/12 期（商戶名仍為原始 PChome，已與改名後的 MacBook Air M4 不同，全靠記憶規則對位！）
        val month2Doc = ParsedStatementDocument(
            bankName = "國泰世華",
            statementMonth = "2026-06",
            statementClosingDay = 12,
            paymentDueDay = 27,
            items = listOf(
                ParsedStatementLine(
                    merchantName = "PChome 線上購物 第2/12期",
                    transactionDate = "2026-06-05",
                    amount = 3_000L,
                    kind = StatementLineKind.INSTALLMENT,
                    currentPeriod = 2,
                    totalPeriods = 12,
                    totalInstallmentAmount = 36_000L
                )
            )
        )
        val month2Reconciled = StatementReconciliationEngine.reconcileWithDetails(
            parsed = month2Doc,
            existingBanks = listOf(cathayBank),
            existingInstallments = listOf(createdInstallment),
            existingDailyExpenses = emptyList(),
            today = LocalDate.of(2026, 6, 15),
            settlementStatusOverride = StatementSettlementStatus.PENDING_PAYMENT,
            existingRules = listOf(learnedRule)
        )

        val month2Item = month2Reconciled.items.single()
        assertEquals(learnedRule.id, month2Item.appliedRuleId)
        assertEquals(StatementRuleAppliedReason.LINKED_INSTALLMENT, month2Item.appliedRuleReason)
        // 關鍵檢查：第 2 期絕不重複 ADD_NEW，而是自動連動更新既有分期！
        assertEquals(StatementItemDecision.UPDATE_EXISTING, month2Item.decision)
        assertEquals("MacBook Air M4", month2Item.title)
        assertTrue(month2Item.matchInfo is StatementMatchInfo.ExistingInstallment)
        assertEquals(
            createdInstallment.id,
            (month2Item.matchInfo as StatementMatchInfo.ExistingInstallment).existing.id
        )
        assertEquals(11, month2Item.remainingPeriods)
    }

    @Test
    fun multiInstallmentSameMerchant_disambiguatesByPeriodsAndAmount() {
        val inst12 = InstallmentItem(
            id = "inst-pchome-12",
            itemName = "MacBook 分期",
            bankName = "國泰世華",
            category = InstallmentCategory.ELECTRONICS.name,
            totalAmount = 36_000L,
            totalPeriods = 12,
            remainingPeriods = 11,
            amountPerPeriod = 3_000L,
            billingDay = 27,
            purchaseDate = "2026-04-05"
        )
        val inst6 = InstallmentItem(
            id = "inst-pchome-6",
            itemName = "AirPods 分期",
            bankName = "國泰世華",
            category = InstallmentCategory.ELECTRONICS.name,
            totalAmount = 7_200L,
            totalPeriods = 6,
            remainingPeriods = 5,
            amountPerPeriod = 1_200L,
            billingDay = 27,
            purchaseDate = "2026-04-08"
        )
        val rule12 = StatementImportRule(
            id = "rule_pchome_12",
            merchantKey = StatementLearningEngine.buildMerchantKey("PChome 24h (01/12)"),
            sampleMerchantName = "PChome 24h (01/12)",
            bankKey = StatementReconciliationEngine.normalizeBankKey("國泰世華"),
            sourceLineKind = StatementLineKind.INSTALLMENT,
            signatureTotalPeriods = 12,
            signatureAmountPerPeriod = 3_000L,
            targetDestination = StatementTargetDestination.INSTALLMENT,
            preferredDecision = StatementItemDecision.UPDATE_EXISTING,
            customTitle = "MacBook 分期",
            linkedRecordType = StatementLinkedRecordType.INSTALLMENT,
            linkedRecordId = inst12.id
        )
        val rule6 = StatementImportRule(
            id = "rule_pchome_6",
            merchantKey = StatementLearningEngine.buildMerchantKey("PChome 24h (01/06)"),
            sampleMerchantName = "PChome 24h (01/06)",
            bankKey = StatementReconciliationEngine.normalizeBankKey("國泰世華"),
            sourceLineKind = StatementLineKind.INSTALLMENT,
            signatureTotalPeriods = 6,
            signatureAmountPerPeriod = 1_200L,
            targetDestination = StatementTargetDestination.INSTALLMENT,
            preferredDecision = StatementItemDecision.UPDATE_EXISTING,
            customTitle = "AirPods 分期",
            linkedRecordType = StatementLinkedRecordType.INSTALLMENT,
            linkedRecordId = inst6.id
        )

        val doc = ParsedStatementDocument(
            bankName = "國泰世華",
            statementMonth = "2026-06",
            statementClosingDay = 12,
            paymentDueDay = 27,
            items = listOf(
                ParsedStatementLine(
                    merchantName = "PChome 24h (03/12)",
                    transactionDate = "2026-06-05",
                    amount = 3_000L,
                    kind = StatementLineKind.INSTALLMENT,
                    currentPeriod = 3,
                    totalPeriods = 12,
                    totalInstallmentAmount = 36_000L
                ),
                ParsedStatementLine(
                    merchantName = "PChome 24h (03/06)",
                    transactionDate = "2026-06-08",
                    amount = 1_200L,
                    kind = StatementLineKind.INSTALLMENT,
                    currentPeriod = 3,
                    totalPeriods = 6,
                    totalInstallmentAmount = 7_200L
                )
            )
        )
        val reconciled = StatementReconciliationEngine.reconcileWithDetails(
            parsed = doc,
            existingBanks = listOf(cathayBank),
            existingInstallments = listOf(inst12, inst6),
            existingDailyExpenses = emptyList(),
            today = LocalDate.of(2026, 6, 15),
            settlementStatusOverride = StatementSettlementStatus.PENDING_PAYMENT,
            existingRules = listOf(rule12, rule6)
        )

        assertEquals(2, reconciled.items.size)
        val first = reconciled.items[0]
        val second = reconciled.items[1]
        assertEquals(rule12.id, first.appliedRuleId)
        assertEquals("MacBook 分期", first.title)
        assertEquals(inst12.id, (first.matchInfo as StatementMatchInfo.ExistingInstallment).existing.id)

        assertEquals(rule6.id, second.appliedRuleId)
        assertEquals("AirPods 分期", second.title)
        assertEquals(inst6.id, (second.matchInfo as StatementMatchInfo.ExistingInstallment).existing.id)
        assertNotEquals(rule12.id, rule6.id)
    }

    @Test
    fun duplicateDailyExpenseSkip_doesNotPoisonSkipLearning_whileExplicitNewSkipDoes() {
        val existingCoffee = DailyExpense(
            id = "daily-starbucks",
            title = "STARBUCKS",
            amount = 165L,
            category = DailyExpenseCategory.FOOD.name,
            expenseDate = "2026-05-10",
            bankName = "國泰世華"
        )
        val duplicateItem = ReviewableStatementItem(
            id = "stmt_0",
            title = "STARBUCKS",
            rawMerchantName = "STARBUCKS",
            amount = 165L,
            transactionDate = "2026-05-10",
            originalKind = StatementLineKind.SINGLE,
            targetDestination = StatementTargetDestination.DAILY_EXPENSE,
            currentPeriod = 1,
            totalPeriods = 1,
            remainingPeriods = 1,
            totalInstallmentAmount = 165L,
            dailyCategory = DailyExpenseCategory.FOOD.name,
            installmentCategory = InstallmentCategory.OTHER.name,
            notes = "",
            matchInfo = StatementMatchInfo.ExistingDailyExpense(existingCoffee),
            decision = StatementItemDecision.SKIP
        )
        val explicitNewSkipItem = ReviewableStatementItem(
            id = "stmt_1",
            title = "自動扣繳卡費",
            rawMerchantName = "自動扣繳卡費",
            amount = 12_000L,
            transactionDate = "2026-05-11",
            originalKind = StatementLineKind.SINGLE,
            targetDestination = StatementTargetDestination.DAILY_EXPENSE,
            currentPeriod = 1,
            totalPeriods = 1,
            remainingPeriods = 1,
            totalInstallmentAmount = 12_000L,
            dailyCategory = DailyExpenseCategory.OTHER.name,
            installmentCategory = InstallmentCategory.OTHER.name,
            notes = "",
            matchInfo = StatementMatchInfo.NewItem,
            decision = StatementItemDecision.SKIP
        )

        val extracted = StatementLearningEngine.extractLearnedRules(
            items = listOf(duplicateItem, explicitNewSkipItem),
            effectiveBankName = "國泰世華",
            createdInstallmentIdsByDraftId = emptyMap(),
            createdCharityIdsByDraftId = emptyMap(),
            createdMortgageIdsByDraftId = emptyMap(),
            existingRules = emptyList()
        )

        assertEquals(1, extracted.size)
        assertEquals("自動扣繳卡費", extracted.single().sampleMerchantName)
        assertEquals(StatementItemDecision.SKIP, extracted.single().preferredDecision)
    }

    @Test
    fun staleLinkedInstallment_andCrossBankAccount_degradeSafely() {
        val esunBank = BankSetting(id = "bank-esun", bankName = "玉山銀行", statementClosingDay = 10, paymentDueDay = 25)
        val cathayCard = BookkeepingAccount(
            id = "acct-cathay-card",
            name = "國泰世華信用卡",
            type = BookkeepingAccountType.CREDIT_CARD
        )
        val staleInstallmentRule = StatementImportRule(
            id = "rule_stale",
            merchantKey = StatementLearningEngine.buildMerchantKey("Apple Store (01/12)"),
            sampleMerchantName = "Apple Store (01/12)",
            bankKey = StatementReconciliationEngine.normalizeBankKey("國泰世華"),
            sourceLineKind = StatementLineKind.INSTALLMENT,
            signatureTotalPeriods = 12,
            signatureAmountPerPeriod = 2_500L,
            targetDestination = StatementTargetDestination.INSTALLMENT,
            preferredDecision = StatementItemDecision.UPDATE_EXISTING,
            customTitle = "iPhone 17 Pro",
            installmentCategory = InstallmentCategory.ELECTRONICS.name,
            linkedRecordType = StatementLinkedRecordType.INSTALLMENT,
            linkedRecordId = "deleted-inst-id"
        )
        val crossBankDailyRule = StatementImportRule(
            id = "rule_netflix",
            merchantKey = StatementLearningEngine.buildMerchantKey("NETFLIX.COM"),
            sampleMerchantName = "NETFLIX.COM",
            bankKey = StatementReconciliationEngine.normalizeBankKey("國泰世華"),
            sourceLineKind = StatementLineKind.SINGLE,
            targetDestination = StatementTargetDestination.DAILY_EXPENSE,
            preferredDecision = StatementItemDecision.ADD_NEW,
            customTitle = "Netflix 家庭方案",
            dailyCategory = DailyExpenseCategory.ENTERTAINMENT.name,
            preferredAccountId = cathayCard.id
        )

        val esunDoc = ParsedStatementDocument(
            bankName = "玉山銀行",
            statementMonth = "2026-06",
            statementClosingDay = 10,
            paymentDueDay = 25,
            items = listOf(
                ParsedStatementLine(
                    merchantName = "Apple Store (04/12)",
                    transactionDate = "2026-06-03",
                    amount = 2_500L,
                    kind = StatementLineKind.INSTALLMENT,
                    currentPeriod = 4,
                    totalPeriods = 12,
                    totalInstallmentAmount = 30_000L
                ),
                ParsedStatementLine(
                    merchantName = "NETFLIX.COM",
                    transactionDate = "2026-06-06",
                    amount = 390L,
                    kind = StatementLineKind.SINGLE
                )
            )
        )

        val reconciled = StatementReconciliationEngine.reconcileWithDetails(
            parsed = esunDoc,
            existingBanks = listOf(cathayBank, esunBank),
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            existingAccounts = listOf(cathayCard),
            today = LocalDate.of(2026, 6, 15),
            existingRules = listOf(staleInstallmentRule, crossBankDailyRule)
        )

        val appleItem = reconciled.items[0]
        assertEquals(StatementItemDecision.ADD_NEW, appleItem.decision)
        assertEquals("iPhone 17 Pro", appleItem.title)
        assertEquals(StatementRuleAppliedReason.LEARNED_PREFERENCES, appleItem.appliedRuleReason)

        val netflixItem = reconciled.items[1]
        assertEquals("Netflix 家庭方案", netflixItem.title)
        assertEquals(DailyExpenseCategory.ENTERTAINMENT.name, netflixItem.dailyCategory)
        // 跨銀行不可套用國泰信用卡帳戶 ID
        assertNull(netflixItem.accountIdOverride)
    }

    @Test
    fun roomMigration11To12_andStatementRuleDao_andJsonBackupRoundTrip() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_11_12_${System.nanoTime()}.db"
        val dbFile: File = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // 1. 先以原始 SQLite 建立精簡 v11 資料庫並執行 MIGRATION_11_12
        val rawHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(11) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        // 僅需確保 MIGRATION_11_12 能在 v11 資料庫上無錯建立 statement_import_rules
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val rawDb = rawHelper.writableDatabase
        LedgerDatabase.MIGRATION_11_12.migrate(rawDb)
        val cursor = rawDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='statement_import_rules'")
        assertTrue("MIGRATION_11_12 應建立 statement_import_rules 資料表", cursor.moveToFirst())
        cursor.close()
        rawHelper.close()
        SQLiteDatabase.deleteDatabase(dbFile)

        // 2. 使用真實 Room in-memory v12 資料庫驗證 DAO 與 (id, ownerScope) 複合主鍵隔離
        val roomDb = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = roomDb.ledgerDao()
            val rule = StatementImportRule(
                id = "rule_same_deterministic_id",
                merchantKey = "netflix",
                sampleMerchantName = "NETFLIX.COM",
                bankKey = "esun",
                targetDestination = StatementTargetDestination.DAILY_EXPENSE,
                preferredDecision = StatementItemDecision.ADD_NEW,
                customTitle = "Netflix 家庭",
                dailyCategory = DailyExpenseCategory.ENTERTAINMENT.name,
                tags = listOf("訂閱"),
                hitCount = 2
            )
            dao.upsertStatementImportRule(rule.toEntity("guest"))
            dao.upsertStatementImportRule(rule.copy(customTitle = "Netflix 雲端帳號").toEntity("uid-1"))

            val guestRules = dao.getStatementImportRulesOnce("guest").map { it.toDomain() }
            val userRules = dao.getStatementImportRulesOnce("uid-1").map { it.toDomain() }
            assertEquals(1, guestRules.size)
            assertEquals("Netflix 家庭", guestRules.single().customTitle)
            assertEquals(1, userRules.size)
            assertEquals("Netflix 雲端帳號", userRules.single().customTitle)

            // 3. 驗證 HybridLedgerRepository 雙軌雲端同步閘門關閉時仍安全落盤本機
            val ledgerSyncFlag = AtomicBoolean(false)
            val rulesSyncFlag = AtomicBoolean(false)
            val repo = HybridLedgerRepository(
                dao = dao,
                remote = null,
                isLedgerCloudSyncEnabled = { ledgerSyncFlag.get() },
                isStatementRulesCloudSyncEnabled = { rulesSyncFlag.get() }
            )
            val upsertRes = repo.upsertStatementImportRules("uid-1", listOf(rule.copy(id = "rule_local_only")))
            assertTrue(upsertRes.isSuccess)
            val observed = repo.observeLocalStatementImportRules("uid-1").first()
            assertEquals(2, observed.size)

            // 4. 驗證 JSON 備份還原完整保留 statementImportRules
            val json = ExportImportCodec.toJsonBackup(
                items = emptyList(),
                bankSettings = emptyList(),
                statementImportRules = observed
            )
            val parsed = ExportImportCodec.parseJsonBackup(json).getOrThrow()
            assertEquals(2, parsed.statementImportRules.size)
            assertTrue(parsed.statementImportRules.any { it.id == "rule_local_only" })
        } finally {
            roomDb.close()
        }
    }

    @Test
    fun statementImportViewModel_forgetRuleForItem_restoresAiDefaultAndSetsSuppressLearning() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val learnedRule = StatementImportRule(
            id = "rule_starbucks",
            merchantKey = StatementLearningEngine.buildMerchantKey("STARBUCKS TAIWAN"),
            sampleMerchantName = "STARBUCKS TAIWAN",
            bankKey = StatementReconciliationEngine.normalizeBankKey("國泰世華"),
            sourceLineKind = StatementLineKind.SINGLE,
            targetDestination = StatementTargetDestination.DAILY_EXPENSE,
            preferredDecision = StatementItemDecision.ADD_NEW,
            customTitle = "星巴克早餐",
            dailyCategory = DailyExpenseCategory.FOOD.name,
            tags = listOf("咖啡")
        )
        val fakeReader = object : StatementPdfReader {
            override suspend fun loadDocumentFromUri(uri: android.net.Uri): PdfOpenResult =
                PdfOpenResult.Opened(
                    fileName = "202606_cathay.pdf",
                    pageCount = 1,
                    thumbnails = listOf(StatementPdfPagePreview(0, 100, 140, null))
                )

            override suspend fun unlockWithPassword(password: String): PdfOpenResult =
                PdfOpenResult.PasswordRequired("202606_cathay.pdf", wrongPasswordAttempt = true)

            override suspend fun renderPagesForAi(pageIndices: List<Int>): List<RenderedStatementPage> {
                val bmp = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888)
                return listOf(RenderedStatementPage(0, bmp, extractedTextHint = ""))
            }

            override fun clearSession() = Unit
        }
        val fakeParser = object : StatementAiParser {
            override suspend fun parseStatementPages(
                pages: List<RenderedStatementPage>,
                knownBanks: List<String>,
                customDailyCategories: List<String>,
                customInstallmentCategories: List<String>,
                isEnglish: Boolean
            ): ParsedStatementDocument = ParsedStatementDocument(
                bankName = "國泰世華",
                statementMonth = "2026-06",
                statementClosingDay = 12,
                paymentDueDay = 27,
                items = listOf(
                    ParsedStatementLine(
                        merchantName = "STARBUCKS TAIWAN",
                        transactionDate = "2026-06-10",
                        amount = 155L,
                        kind = StatementLineKind.SINGLE,
                        suggestedDailyCategory = DailyExpenseCategory.OTHER.name
                    )
                )
            )
        }

        val vm = StatementImportViewModel(
            application = app,
            pdfReader = fakeReader,
            aiParser = fakeParser
        )
        vm.openPdfUri(android.net.Uri.parse("content://test/statement.pdf"))
        // 等候協程進入 PageSelection
        var attempts = 0
        while (vm.sessionState.value !is StatementImportSessionState.PageSelection && attempts++ < 50) {
            kotlinx.coroutines.delay(20)
        }
        assertTrue(vm.sessionState.value is StatementImportSessionState.PageSelection)

        vm.analyzeSelectedPages(
            existingBanks = listOf(cathayBank),
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            customDailyCategories = emptyList(),
            customInstallmentCategories = emptyList(),
            isEnglish = false,
            existingRules = listOf(learnedRule)
        )
        attempts = 0
        while (vm.sessionState.value !is StatementImportSessionState.ReviewReady && attempts++ < 50) {
            kotlinx.coroutines.delay(20)
        }
        val ready = vm.sessionState.value as StatementImportSessionState.ReviewReady
        val item = ready.items.single()
        assertEquals(learnedRule.id, item.appliedRuleId)
        assertEquals("星巴克早餐", item.title)

        // 點擊「忘記此記憶」應回傳 ruleId、還原原始商戶名並開啟 suppressLearning
        val forgottenId = vm.forgetRuleForItem(item.id)
        assertEquals(learnedRule.id, forgottenId)
        val afterForget = (vm.sessionState.value as StatementImportSessionState.ReviewReady).items.single()
        assertNull(afterForget.appliedRuleId)
        assertEquals("STARBUCKS TAIWAN", afterForget.title)
        assertTrue(afterForget.suppressLearning)

        // 若使用者忘記後又手動改名，應解除 suppressLearning 以學習新偏好
        vm.updateReviewItem(item.id) { it.copy(title = "星巴克下午茶") }
        val afterEdit = (vm.sessionState.value as StatementImportSessionState.ReviewReady).items.single()
        assertFalse(afterEdit.suppressLearning)
        assertEquals("星巴克下午茶", afterEdit.title)
        assertNotNull(
            vm.prepareCommitRequest(
                existingBanks = listOf(cathayBank),
                existingRules = emptyList()
            )?.learnedRulesToUpsert?.singleOrNull()?.also {
                assertEquals("星巴克下午茶", it.customTitle)
            }
        )
    }

    @Test
    fun ledgerViewModel_catchUpFailure_blocksRemoteObserverFromOverwritingLocalData() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsRepo = io.github.bojiunwang.dreambar.data.local.PreferencesRepository(context)
        prefsRepo.setCloudSyncEnabled(true)
        prefsRepo.setStatementRulesCloudSyncEnabled(false)

        val remoteInstallmentsObserved = AtomicBoolean(false)
        val fakeRepo = object : io.github.bojiunwang.dreambar.data.repository.LedgerRepository {
            override fun observeLocalInstallments(uid: String?) = kotlinx.coroutines.flow.flowOf(emptyList<InstallmentItem>())
            override fun observeLocalBankSettings(uid: String?) = kotlinx.coroutines.flow.flowOf(emptyList<BankSetting>())
            override fun observeLocalMortgages(uid: String?) = kotlinx.coroutines.flow.flowOf(emptyList<io.github.bojiunwang.dreambar.domain.model.MortgageLoan>())
            override fun observeLocalCharityDonations(uid: String?) = kotlinx.coroutines.flow.flowOf(emptyList<io.github.bojiunwang.dreambar.domain.model.CharityDonation>())
            override fun observeLocalIncomeRecords(uid: String?) = kotlinx.coroutines.flow.flowOf(emptyList<io.github.bojiunwang.dreambar.domain.model.IncomeRecord>())
            override fun observeLocalDailyExpenses(uid: String?) = kotlinx.coroutines.flow.flowOf(emptyList<DailyExpense>())
            override fun observeLocalRecurringExpenses(uid: String?) = kotlinx.coroutines.flow.flowOf(emptyList<io.github.bojiunwang.dreambar.domain.model.RecurringExpenseTemplate>())
            override fun observeLocalBookkeepingAccounts(uid: String?) = kotlinx.coroutines.flow.flowOf(emptyList<BookkeepingAccount>())
            override fun observeLocalAccountTransfers(uid: String?) = kotlinx.coroutines.flow.flowOf(emptyList<io.github.bojiunwang.dreambar.domain.model.AccountTransfer>())
            override fun observeLocalAiInteractionLogs(uid: String?) = kotlinx.coroutines.flow.flowOf(emptyList<io.github.bojiunwang.dreambar.domain.model.AiInteractionLog>())
            override fun observeLocalAiCoachProfile(uid: String?) = kotlinx.coroutines.flow.flowOf(io.github.bojiunwang.dreambar.domain.model.UserFinancialCoachProfile())
            override fun observeLocalStatementImportRules(uid: String?) = kotlinx.coroutines.flow.flowOf(emptyList<StatementImportRule>())

            override fun observeRemoteInstallmentsAndCache(uid: String) = kotlinx.coroutines.flow.flow<List<InstallmentItem>> {
                remoteInstallmentsObserved.set(true)
                emit(emptyList())
            }
            override fun observeRemoteBankSettingsAndCache(uid: String) = kotlinx.coroutines.flow.emptyFlow<List<BankSetting>>()
            override fun observeRemoteMortgagesAndCache(uid: String) = kotlinx.coroutines.flow.emptyFlow<List<io.github.bojiunwang.dreambar.domain.model.MortgageLoan>>()
            override fun observeRemoteCharityDonationsAndCache(uid: String) = kotlinx.coroutines.flow.emptyFlow<List<io.github.bojiunwang.dreambar.domain.model.CharityDonation>>()
            override fun observeRemoteIncomeRecordsAndCache(uid: String) = kotlinx.coroutines.flow.emptyFlow<List<io.github.bojiunwang.dreambar.domain.model.IncomeRecord>>()
            override fun observeRemoteDailyExpensesAndCache(uid: String) = kotlinx.coroutines.flow.emptyFlow<List<DailyExpense>>()
            override fun observeRemoteRecurringExpensesAndCache(uid: String) = kotlinx.coroutines.flow.emptyFlow<List<io.github.bojiunwang.dreambar.domain.model.RecurringExpenseTemplate>>()
            override fun observeRemoteBookkeepingAccountsAndCache(uid: String) = kotlinx.coroutines.flow.emptyFlow<List<BookkeepingAccount>>()
            override fun observeRemoteAccountTransfersAndCache(uid: String) = kotlinx.coroutines.flow.emptyFlow<List<io.github.bojiunwang.dreambar.domain.model.AccountTransfer>>()
            override fun observeRemoteAiInteractionLogsAndCache(uid: String) = kotlinx.coroutines.flow.emptyFlow<List<io.github.bojiunwang.dreambar.domain.model.AiInteractionLog>>()
            override fun observeRemoteAiCoachProfileAndCache(uid: String) = kotlinx.coroutines.flow.emptyFlow<io.github.bojiunwang.dreambar.domain.model.UserFinancialCoachProfile?>()
            override fun observeRemoteStatementImportRulesAndCache(uid: String) = kotlinx.coroutines.flow.emptyFlow<List<StatementImportRule>>()

            override suspend fun getGuestInstallmentCount() = 0
            override suspend fun upsertInstallment(uid: String?, item: InstallmentItem, isNew: Boolean) = Result.success(Unit)
            override suspend fun upsertInstallments(uid: String?, items: List<InstallmentItem>) = Result.success(Unit)
            override suspend fun deleteInstallment(uid: String?, itemId: String) = Result.success(Unit)
            override suspend fun upsertBankSetting(uid: String?, setting: BankSetting, isNew: Boolean) = Result.success(Unit)
            override suspend fun deleteBankSetting(uid: String?, settingId: String) = Result.success(Unit)
            override suspend fun upsertMortgage(uid: String?, loan: io.github.bojiunwang.dreambar.domain.model.MortgageLoan, isNew: Boolean) = Result.success(Unit)
            override suspend fun upsertMortgages(uid: String?, loans: List<io.github.bojiunwang.dreambar.domain.model.MortgageLoan>) = Result.success(Unit)
            override suspend fun deleteMortgage(uid: String?, loanId: String) = Result.success(Unit)
            override suspend fun upsertCharityDonation(uid: String?, donation: io.github.bojiunwang.dreambar.domain.model.CharityDonation, isNew: Boolean) = Result.success(Unit)
            override suspend fun upsertCharityDonations(uid: String?, donations: List<io.github.bojiunwang.dreambar.domain.model.CharityDonation>) = Result.success(Unit)
            override suspend fun deleteCharityDonation(uid: String?, donationId: String) = Result.success(Unit)
            override suspend fun upsertIncomeRecord(uid: String?, record: io.github.bojiunwang.dreambar.domain.model.IncomeRecord, isNew: Boolean) = Result.success(Unit)
            override suspend fun upsertIncomeRecords(uid: String?, records: List<io.github.bojiunwang.dreambar.domain.model.IncomeRecord>) = Result.success(Unit)
            override suspend fun deleteIncomeRecord(uid: String?, recordId: String) = Result.success(Unit)
            override suspend fun upsertDailyExpense(uid: String?, expense: DailyExpense, isNew: Boolean) = Result.success(Unit)
            override suspend fun upsertDailyExpenses(uid: String?, expenses: List<DailyExpense>) = Result.success(Unit)
            override suspend fun deleteDailyExpense(uid: String?, expenseId: String) = Result.success(Unit)
            override suspend fun upsertRecurringExpense(uid: String?, template: io.github.bojiunwang.dreambar.domain.model.RecurringExpenseTemplate, isNew: Boolean) = Result.success(Unit)
            override suspend fun upsertRecurringExpenses(uid: String?, templates: List<io.github.bojiunwang.dreambar.domain.model.RecurringExpenseTemplate>) = Result.success(Unit)
            override suspend fun deleteRecurringExpense(uid: String?, templateId: String) = Result.success(Unit)
            override suspend fun upsertBookkeepingAccount(uid: String?, account: BookkeepingAccount, isNew: Boolean) = Result.success(Unit)
            override suspend fun upsertBookkeepingAccounts(uid: String?, accounts: List<BookkeepingAccount>) = Result.success(Unit)
            override suspend fun seedDefaultBookkeepingAccountsIfCloudEmpty(uid: String, defaults: List<BookkeepingAccount>) = Result.success(Unit)
            override suspend fun deleteBookkeepingAccount(uid: String?, accountId: String) = Result.success(Unit)
            override suspend fun upsertAccountTransfer(uid: String?, transfer: io.github.bojiunwang.dreambar.domain.model.AccountTransfer, isNew: Boolean) = Result.success(Unit)
            override suspend fun upsertAccountTransfers(uid: String?, transfers: List<io.github.bojiunwang.dreambar.domain.model.AccountTransfer>) = Result.success(Unit)
            override suspend fun deleteAccountTransfer(uid: String?, transferId: String) = Result.success(Unit)
            override suspend fun upsertStatementImportRule(uid: String?, rule: StatementImportRule, isNew: Boolean) = Result.success(Unit)
            override suspend fun upsertStatementImportRules(uid: String?, rules: List<StatementImportRule>) = Result.success(Unit)
            override suspend fun deleteStatementImportRule(uid: String?, ruleId: String) = Result.success(Unit)
            override suspend fun clearAllStatementImportRules(uid: String?) = Result.success(Unit)
            override suspend fun getAiInteractionLogsOnce(uid: String?) = emptyList<io.github.bojiunwang.dreambar.domain.model.AiInteractionLog>()
            override suspend fun getAiCoachProfileOnce(uid: String?) = io.github.bojiunwang.dreambar.domain.model.UserFinancialCoachProfile()
            override suspend fun recordAiInteraction(uid: String?, log: io.github.bojiunwang.dreambar.domain.model.AiInteractionLog, updatedProfile: io.github.bojiunwang.dreambar.domain.model.UserFinancialCoachProfile) = Result.success(Unit)
            override suspend fun resetAiLearning(uid: String?) = Result.success(Unit)
            override suspend fun migrateGuestDataToCloud(uid: String) = Result.success(0)
            override suspend fun syncLocalLedgerToCloud(uid: String): Result<Int> =
                Result.failure(IllegalStateException("Simulated offline catch-up failure"))
            override suspend fun syncLocalStatementRulesToCloud(uid: String) = Result.success(0)
        }

        val vm = io.github.bojiunwang.dreambar.ui.viewmodel.LedgerViewModel(
            currentUid = "uid-offline",
            repository = fakeRepo,
            preferencesRepository = prefsRepo
        )
        try {
            kotlinx.coroutines.delay(200)
            assertFalse(
                "補傳失敗時不得啟動 observeRemoteInstallmentsAndCache 覆寫本機資料",
                remoteInstallmentsObserved.get()
            )
            assertFalse(vm.uiState.value.isSyncingToCloud)
        } finally {
            vm.stopCloudSyncForSignOut()
            prefsRepo.setCloudSyncEnabled(false)
        }
    }
}
