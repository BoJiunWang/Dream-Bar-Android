package io.github.bojiunwang.dreambar

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.github.bojiunwang.dreambar.core.LocaleHelper
import io.github.bojiunwang.dreambar.domain.engine.ReminderScheduleEngine
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.BankReminderGroup
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.ReminderEntryType
import io.github.bojiunwang.dreambar.domain.model.ReminderLeadDay
import io.github.bojiunwang.dreambar.domain.model.ReminderNotificationEntry
import io.github.bojiunwang.dreambar.system.NotificationHelper
import io.github.bojiunwang.dreambar.system.ReminderNotificationContract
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
import java.time.LocalDate

/**
 * 檔案層級：Test / 同銀行彙整通知引擎、Intent 序列化合約與雙語文案格式化回歸測試
 * 套用模式：AAA（Arrange-Act-Assert）+ Robolectric JVM 測試（支援 org.json 與 Android Resources）
 * 原生 API：org.json.JSONObject、android.content.Intent、android.net.Uri、LocaleHelper
 *
 * 為什麼這樣設計（Why）：
 * 1. 驗證同銀行於同一提醒日的多筆分期（例如兆豐銀行 5 筆）會嚴格彙整為 1 筆 [BankReminderGroup]，
 *    依金額降冪排序並正確合計總額，同時不同銀行各自獨立成群組。
 * 2. 驗證銀行綁定的常態愛心扣款會自然併入同銀行群組，而未指定銀行的公益捐款歸入公益獨立群組。
 * 3. 驗證 [ReminderNotificationContract] 的 JSON／Intent 往返解析與不同銀行獨立 Uri／通知 ID，
 *    以及 [NotificationHelper.formatBankReminderNotification] 在繁中與英文下皆以銀行為標題、
 *    將子項目條列至內文且超過 5 筆時正確顯示折疊提示與合計頁尾。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BankReminderGroupingTest {

    private fun sampleInstallment(
        id: String,
        name: String,
        bank: String,
        amount: Long,
        remaining: Int = 6,
        total: Int = 12,
        billingDay: Int = 18,
        reminderEnabled: Boolean = true
    ): InstallmentItem = InstallmentItem(
        id = id,
        itemName = name,
        bankName = bank,
        totalAmount = amount * total,
        totalPeriods = total,
        remainingPeriods = remaining,
        amountPerPeriod = amount,
        billingDay = billingDay,
        purchaseDate = "2026-01-01",
        category = "APPLIANCES",
        reminderEnabled = reminderEnabled
    )

    @Test
    fun groupDueRemindersByBank_consolidatesSameBankIntoSingleGroupSortedByAmountDesc() {
        val today = LocalDate.of(2026, 12, 15) // 繳款日 18 日 -> 命中 3 天後提醒
        val installments = listOf(
            sampleInstallment("i1", "威特家電", "兆豐銀行", 2_636L, remaining = 6),
            sampleInstallment("i2", "祥建家電", "兆豐銀行", 5_227L, remaining = 3),
            sampleInstallment("i3", "HOLA", "兆豐銀行", 550L, remaining = 10),
            sampleInstallment("i4", "國都汽車", " 兆豐銀行 ", 1_388L, remaining = 10),
            sampleInstallment("i5", "Google AI", "兆豐銀行", 295L, remaining = 10),
            sampleInstallment("i6", "旅宿機票", "玉山銀行", 3_000L, remaining = 4),
            sampleInstallment("i7", "已繳清項目", "兆豐銀行", 9_999L, remaining = 0),
            sampleInstallment("i8", "關閉提醒項目", "兆豐銀行", 8_888L, remaining = 2, reminderEnabled = false)
        )
        val bankSettings = listOf(
            BankSetting("b1", "兆豐銀行", statementClosingDay = 3, paymentDueDay = 18),
            BankSetting("b2", "玉山銀行", statementClosingDay = 3, paymentDueDay = 18)
        )

        val groups = ReminderScheduleEngine.groupDueRemindersByBank(
            installments = installments,
            bankSettings = bankSettings,
            charityDonations = emptyList(),
            today = today,
            enabledLeadDays = ReminderLeadDay.entries.toSet(),
            unspecifiedBankLabel = "未指定銀行",
            charityFallbackGroupLabel = "愛心公益"
        )

        assertEquals("應僅產生兆豐與玉山兩個銀行群組", 2, groups.size)

        // 依合計金額由高到低：兆豐 (10,096) 在玉山 (3,000) 之前
        val megaGroup = groups[0]
        assertEquals("兆豐銀行", megaGroup.bankName)
        assertEquals(ReminderLeadDay.THREE_DAYS_BEFORE, megaGroup.leadDay)
        assertEquals("2026-12-18", megaGroup.dueDateIso)
        assertEquals(5, megaGroup.entryCount)
        assertEquals(2_636L + 5_227L + 550L + 1_388L + 295L, megaGroup.totalAmount)
        assertEquals(
            listOf("祥建家電", "威特家電", "國都汽車", "HOLA", "Google AI"),
            megaGroup.entries.map { it.title }
        )

        val esunGroup = groups[1]
        assertEquals("玉山銀行", esunGroup.bankName)
        assertEquals(1, esunGroup.entryCount)
        assertEquals(3_000L, esunGroup.totalAmount)
    }

    @Test
    fun groupDueRemindersByBank_mergesBankMatchedCharityAndSeparatesBanklessCharity() {
        val today = LocalDate.of(2026, 12, 15)
        val installments = listOf(
            sampleInstallment("i1", "家電計畫", "兆豐銀行", 2_000L, billingDay = 18)
        )
        val donations = listOf(
            CharityDonation(
                id = "c1",
                organizationName = "家扶基金會",
                kind = CharityDonationKind.RECURRING,
                frequency = CharityDonationFrequency.MONTHLY,
                amount = 1_000L,
                startDate = "2026-01-18",
                deductionDay = 18,
                paymentMethod = CharityPaymentMethod.CREDIT_CARD,
                bankName = "兆豐銀行",
                reminderEnabled = true
            ),
            CharityDonation(
                id = "c2",
                organizationName = "世界展望會",
                kind = CharityDonationKind.RECURRING,
                frequency = CharityDonationFrequency.MONTHLY,
                amount = 700L,
                startDate = "2026-01-18",
                deductionDay = 18,
                paymentMethod = CharityPaymentMethod.BANK_TRANSFER,
                bankName = "",
                reminderEnabled = true
            )
        )

        val groups = ReminderScheduleEngine.groupDueRemindersByBank(
            installments = installments,
            bankSettings = listOf(BankSetting("b1", "兆豐銀行", 3, 18)),
            charityDonations = donations,
            today = today,
            enabledLeadDays = setOf(ReminderLeadDay.THREE_DAYS_BEFORE),
            unspecifiedBankLabel = "未指定銀行",
            charityFallbackGroupLabel = "愛心公益"
        )

        assertEquals(2, groups.size)

        val megaGroup = groups.first { it.bankName == "兆豐銀行" }
        assertEquals(2, megaGroup.entryCount)
        assertEquals(3_000L, megaGroup.totalAmount)
        assertTrue(megaGroup.entries.any { it.type == ReminderEntryType.INSTALLMENT && it.id == "i1" })
        assertTrue(megaGroup.entries.any { it.type == ReminderEntryType.CHARITY_DONATION && it.id == "c1" })

        val charityGroup = groups.first { it.bankName == "愛心公益" }
        assertEquals(1, charityGroup.entryCount)
        assertEquals(700L, charityGroup.totalAmount)
        assertFalse(charityGroup.hasInstallments)
    }

    @Test
    fun groupDueRemindersByBank_respectsAlreadyDispatchedDedupKeys() {
        val today = LocalDate.of(2026, 12, 15)
        val dateKey = "2026-12-15"
        val dispatched = setOf(
            ReminderScheduleEngine.entryDedupKey(
                dateKey,
                ReminderEntryType.INSTALLMENT,
                "i1",
                ReminderLeadDay.THREE_DAYS_BEFORE
            ),
            ReminderScheduleEngine.entryDedupKey(
                dateKey,
                ReminderEntryType.INSTALLMENT,
                "i3",
                ReminderLeadDay.THREE_DAYS_BEFORE
            )
        )
        val installments = listOf(
            sampleInstallment("i1", "已發送項目", "兆豐銀行", 2_000L, billingDay = 18),
            sampleInstallment("i2", "尚未發送項目", "兆豐銀行", 1_500L, billingDay = 18),
            sampleInstallment("i3", "全數已發送銀行", "台新銀行", 3_000L, billingDay = 18)
        )

        val groups = ReminderScheduleEngine.groupDueRemindersByBank(
            installments = installments,
            bankSettings = emptyList(),
            charityDonations = emptyList(),
            today = today,
            enabledLeadDays = setOf(ReminderLeadDay.THREE_DAYS_BEFORE),
            unspecifiedBankLabel = "未指定銀行",
            charityFallbackGroupLabel = "愛心公益",
            alreadyDispatchedPredicate = { it in dispatched }
        )

        assertEquals("已全數發送的台新銀行不應再產出空群組", 1, groups.size)
        assertEquals("兆豐銀行", groups[0].bankName)
        assertEquals(listOf("i2"), groups[0].entries.map { it.id })
    }

    @Test
    fun reminderNotificationContract_roundTripsJsonAndIntentWithDistinctIdsAndUris() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val megaGroup = BankReminderGroup(
            bankName = "兆豐銀行",
            leadDay = ReminderLeadDay.THREE_DAYS_BEFORE,
            dueDateIso = "2026-12-18",
            entries = listOf(
                ReminderNotificationEntry(
                    id = "i1",
                    type = ReminderEntryType.INSTALLMENT,
                    title = "威特家電",
                    amount = 2_636L,
                    remainingPeriods = 6,
                    totalPeriods = 12,
                    dueDateIso = "2026-12-18",
                    subtitle = "APPLIANCES"
                ),
                ReminderNotificationEntry(
                    id = "c1",
                    type = ReminderEntryType.CHARITY_DONATION,
                    title = "家扶基金會",
                    amount = 1_000L,
                    remainingPeriods = null,
                    totalPeriods = null,
                    dueDateIso = "2026-12-18",
                    subtitle = "兆豐銀行"
                )
            ),
            isTestPreview = true
        )
        val esunGroup = megaGroup.copy(bankName = "玉山銀行")

        val megaIntent = ReminderNotificationContract.createLaunchIntent(context, megaGroup)
        val esunIntent = ReminderNotificationContract.createLaunchIntent(context, esunGroup)

        assertNotEquals(
            "不同銀行的通知 ID 應彼此獨立",
            ReminderNotificationContract.notificationIdFor(megaGroup),
            ReminderNotificationContract.notificationIdFor(esunGroup)
        )
        assertNotEquals(
            "不同銀行的 Intent data Uri 應彼此獨立，防止 PendingIntent 互相覆蓋",
            megaIntent.data,
            esunIntent.data
        )

        val parsed = ReminderNotificationContract.parseFromIntent(megaIntent)
        assertNotNull(parsed)
        assertEquals(megaGroup, parsed)

        // 非提醒清單 Action 的一般啟動 Intent 應回傳 null
        assertNull(ReminderNotificationContract.parseFromIntent(Intent(Intent.ACTION_MAIN)))
        assertNull(ReminderNotificationContract.fromJson("{invalid-json"))
    }

    @Test
    fun formatBankReminderNotification_usesBankAsTitleListsSubItemsAndHandlesOverflowInBothLocales() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val zhContext = LocaleHelper.wrapContext(baseContext, AppLanguage.ZH_TW)
        val enContext = LocaleHelper.wrapContext(baseContext, AppLanguage.EN)

        val sixEntries = (1..6).map { idx ->
            ReminderNotificationEntry(
                id = "i$idx",
                type = ReminderEntryType.INSTALLMENT,
                title = "Item $idx",
                amount = idx * 1_000L,
                remainingPeriods = idx + 1,
                totalPeriods = 12,
                dueDateIso = "2026-12-18"
            )
        }
        val group = BankReminderGroup(
            bankName = "兆豐銀行",
            leadDay = ReminderLeadDay.THREE_DAYS_BEFORE,
            dueDateIso = "2026-12-18",
            entries = sixEntries
        )

        val zhFormatted = NotificationHelper.formatBankReminderNotification(zhContext, group)
        assertTrue("繁中標題應以銀行名稱開頭", zhFormatted.title.startsWith("兆豐銀行"))
        assertEquals("超過 5 筆時應為 5 筆子項目 + 1 行剩餘筆數提示", 6, zhFormatted.inboxLines.size)
        assertTrue("子項目應出現在內文", zhFormatted.inboxLines[0].contains("Item 1"))
        assertTrue("第 6 行應顯示還有 1 筆", zhFormatted.inboxLines[5].contains("1"))
        assertTrue("頁尾應包含總筆數與總金額", zhFormatted.summaryFooter.contains("6") && zhFormatted.summaryFooter.contains("21,000"))

        val enFormatted = NotificationHelper.formatBankReminderNotification(enContext, group.copy(bankName = "Mega Bank"))
        assertTrue("英文標題應以銀行名稱開頭", enFormatted.title.startsWith("Mega Bank"))
        assertEquals(6, enFormatted.inboxLines.size)
        assertTrue("英文第 6 行應顯示 +1 more", enFormatted.inboxLines[5].contains("1"))
        assertTrue("英文頁尾應包含總金額", enFormatted.summaryFooter.contains("21,000"))
    }

    @Test
    fun buildTestPreviewGroup_picksLargestActiveBankOrFallsBackWhenEmpty() {
        val today = LocalDate.of(2026, 12, 15)
        val installments = listOf(
            sampleInstallment("i1", "冰箱", "兆豐銀行", 2_000L),
            sampleInstallment("i2", "洗衣機", "兆豐銀行", 3_000L),
            sampleInstallment("i3", "筆電", "玉山銀行", 4_000L)
        )

        val realPreview = ReminderScheduleEngine.buildTestPreviewGroup(
            installments = installments,
            bankSettings = listOf(BankSetting("b1", "兆豐銀行", 3, 18)),
            isEnglish = false,
            today = today
        )
        assertEquals("應優先挑選進行中筆數最多的兆豐銀行", "兆豐銀行", realPreview.bankName)
        assertEquals(2, realPreview.entryCount)
        assertTrue(realPreview.isTestPreview)

        val fallbackEn = ReminderScheduleEngine.buildTestPreviewGroup(
            installments = emptyList(),
            bankSettings = emptyList(),
            isEnglish = true,
            today = today
        )
        assertEquals("Sample Bank", fallbackEn.bankName)
        assertEquals(2, fallbackEn.entryCount)
        assertTrue(fallbackEn.isTestPreview)
    }
}
