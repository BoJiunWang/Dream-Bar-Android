package io.github.bojiunwang.dreambar.system

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.bojiunwang.dreambar.MainActivity
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.core.CrashReporter
import io.github.bojiunwang.dreambar.core.LocaleHelper
import io.github.bojiunwang.dreambar.data.local.LedgerDatabase
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.data.local.toDomain
import io.github.bojiunwang.dreambar.domain.engine.ReminderScheduleEngine
import io.github.bojiunwang.dreambar.domain.model.BankReminderGroup
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.ReminderEntryType
import io.github.bojiunwang.dreambar.domain.model.ReminderLeadDay
import io.github.bojiunwang.dreambar.domain.model.ReminderNotificationEntry
import kotlinx.coroutines.flow.first
import java.text.NumberFormat
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 檔案層級：System / Android 原生排程通知層（minSdk 36 + java.time + 同銀行彙整通知）
 * 套用模式：Adapter Pattern（封裝 WorkManager、NotificationManager 與 InboxStyle／BigTextStyle）
 * 原生 API：WorkManager PeriodicWorkRequest、NotificationChannel、NotificationCompat.InboxStyle、java.time.ZonedDateTime
 *
 * 為什麼這樣設計（Why）：
 * 1. 同銀行在同一繳款提醒日若逐筆發送通知，會在系統通知欄產生大量重複卡片；
 *    改為同銀行彙整成單一條通知，以「銀行名稱＋提醒時機」作為標題、將所有到期子項目條列於內文
 *   （單筆採 `BigTextStyle`、多筆採 Android 原生 `InboxStyle` 逐行列舉並附總筆數／合計金額頁尾）。
 * 2. 點擊通知透過 `ReminderNotificationContract` 攜帶該銀行完整提醒清單進入 `MainActivity`，
 *    直接彈出清單 Dialog 供使用者一次檢視與核對。
 */
object NotificationHelper {
    const val CHANNEL_ID = "installment_payment_reminders"
    private const val PREFS_DISPATCHED = "dispatched_reminder_keys"
    private const val MAX_INBOX_VISIBLE_LINES = 5

    fun ensureChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_desc)
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

    private const val FALLBACK_ACCENT_COLOR = 0xFF141D2B.toInt()

    /**
     * 解析通知小圖示的強調色：
     * 優先讀取對齊 Material You 系統動態主題色的 `R.color.splash_icon_primary`
     *（依深淺模式自動對應 `system_primary_light` / `system_primary_dark`），
     * 確保通知列圖示與桌面主題圖示、啟動畫面圖示維持一致的系統主題色彩。
     */
    internal fun resolveNotificationAccentColor(context: Context): Int = try {
        ContextCompat.getColor(context, R.color.splash_icon_primary)
    } catch (_: Throwable) {
        FALLBACK_ACCENT_COLOR
    }

    /**
     * 將 [BankReminderGroup] 格式化為通知標題、收合摘要與展開條列內容，便於發送與單元測試驗證。
     */
    internal data class FormattedBankNotification(
        val title: String,
        val collapsedText: String,
        val inboxLines: List<String>,
        val summaryFooter: String
    )

    internal fun formatBankReminderNotification(
        context: Context,
        group: BankReminderGroup
    ): FormattedBankNotification {
        val fmt = NumberFormat.getNumberInstance(Locale.US)
        val title = when (group.leadDay) {
            ReminderLeadDay.ON_DUE_DAY ->
                context.getString(R.string.reminder_bank_group_title_today, group.bankName)
            ReminderLeadDay.ONE_DAY_BEFORE ->
                context.getString(R.string.reminder_bank_group_title_tomorrow, group.bankName)
            ReminderLeadDay.THREE_DAYS_BEFORE ->
                context.getString(R.string.reminder_bank_group_title_in_3_days, group.bankName)
        }

        val entryLines = group.entries.map { entry -> formatEntryLine(context, entry, fmt) }
        val inboxLines = if (entryLines.size <= MAX_INBOX_VISIBLE_LINES) {
            entryLines
        } else {
            val remainingCount = entryLines.size - MAX_INBOX_VISIBLE_LINES
            entryLines.take(MAX_INBOX_VISIBLE_LINES) +
                context.getString(R.string.reminder_bank_group_more_line, remainingCount)
        }

        val summaryFooter = context.getString(
            R.string.reminder_bank_group_summary_footer,
            group.entryCount,
            fmt.format(group.totalAmount)
        )

        val collapsedText = if (group.entries.size == 1) {
            val only = group.entries.first()
            when (only.type) {
                ReminderEntryType.INSTALLMENT -> context.getString(
                    R.string.reminder_due_body,
                    only.title,
                    fmt.format(only.amount),
                    only.remainingPeriods ?: 0
                )
                ReminderEntryType.CHARITY_DONATION -> context.getString(
                    R.string.reminder_charity_due_body,
                    only.title,
                    fmt.format(only.amount),
                    only.subtitle.ifBlank { group.bankName }
                )
            }
        } else {
            val joiner = context.getString(R.string.reminder_item_joiner)
            val previewNames = buildString {
                append(group.entries.take(2).joinToString(joiner) { it.title })
                if (group.entries.size > 2) {
                    append(context.getString(R.string.reminder_item_etc_suffix))
                }
            }
            context.getString(
                R.string.reminder_bank_group_collapsed_multi,
                group.entryCount,
                fmt.format(group.totalAmount),
                previewNames
            )
        }

        return FormattedBankNotification(
            title = title,
            collapsedText = collapsedText,
            inboxLines = inboxLines,
            summaryFooter = summaryFooter
        )
    }

    private fun formatEntryLine(
        context: Context,
        entry: ReminderNotificationEntry,
        fmt: NumberFormat
    ): String = when (entry.type) {
        ReminderEntryType.INSTALLMENT -> context.getString(
            R.string.reminder_bank_group_item_line_installment,
            entry.title,
            fmt.format(entry.amount),
            entry.remainingPeriods ?: 0
        )
        ReminderEntryType.CHARITY_DONATION -> context.getString(
            R.string.reminder_bank_group_item_line_charity,
            entry.title,
            fmt.format(entry.amount)
        )
    }

    /**
     * 發送「同銀行單條彙整通知」：
     * - 標題為銀行名稱與提醒時機
     * - 子項目條列於內文（多筆使用原生 `InboxStyle`，單筆使用 `BigTextStyle`）
     * - 點擊後攜帶完整 `BankReminderGroup` 進入 `MainActivity` 並以 Dialog 呈現清單
     */
    fun sendBankReminderGroupNotification(
        context: Context,
        group: BankReminderGroup,
        notificationId: Int = ReminderNotificationContract.notificationIdFor(group)
    ): Boolean {
        if (group.entries.isEmpty()) return false
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val formatted = formatBankReminderNotification(context, group)
        val launchIntent = ReminderNotificationContract.createLaunchIntent(context, group)
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_ledger)
            .setColor(resolveNotificationAccentColor(context))
            .setContentTitle(formatted.title)
            .setContentText(formatted.collapsedText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        if (group.entries.size == 1) {
            builder.setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(formatted.title)
                    .bigText(formatted.collapsedText)
            )
        } else {
            val inboxStyle = NotificationCompat.InboxStyle()
                .setBigContentTitle(formatted.title)
                .setSummaryText(formatted.summaryFooter)
            formatted.inboxLines.forEach { line -> inboxStyle.addLine(line) }
            builder.setStyle(inboxStyle)
        }

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        } catch (e: SecurityException) {
            CrashReporter.recordNonFatal("ReminderNotificationSecurity", e)
            false
        }
    }

    fun sendNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_ledger)
            .setColor(resolveNotificationAccentColor(context))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        } catch (e: SecurityException) {
            CrashReporter.recordNonFatal("ReminderNotificationSecurity", e)
            false
        }
    }

    /**
     * 發送測試通知：若傳入 [previewGroup] 則以同銀行彙整樣式發送，點擊可直接預覽 App 內清單 Dialog；
     * 未傳入時亦會發送一筆雙語範例彙整通知供即時體驗。
     */
    fun sendTestNotification(
        context: Context,
        previewGroup: BankReminderGroup? = null
    ): Boolean {
        val group = previewGroup ?: ReminderScheduleEngine.buildTestPreviewGroup(
            installments = emptyList(),
            bankSettings = emptyList(),
            isEnglish = context.resources.configuration.locales[0]?.language == "en"
        )
        return sendBankReminderGroupNotification(
            context = context,
            group = group,
            notificationId = 9001
        )
    }

    internal fun wasDispatchedToday(context: Context, key: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_DISPATCHED, Context.MODE_PRIVATE)
        return prefs.getBoolean(key, false)
    }

    internal fun markDispatched(context: Context, key: String) {
        val prefs = context.getSharedPreferences(PREFS_DISPATCHED, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(key, true).apply()
    }
}

object ReminderScheduler {
    private const val UNIQUE_WORK_NAME = "daily_installment_0900_reminder"

    /**
     * 計算距離下一次指定當地時間（`hour:minute`）的延遲毫秒數；
     * 若今日該時間已過，自動排至明日同一時間，並維持至少 60 秒安全下限避免立即重複觸發。
     */
    internal fun computeNextTriggerDelayMs(
        now: ZonedDateTime,
        hour: Int,
        minute: Int
    ): Long {
        val targetTime = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        var nextTrigger = now.with(targetTime)
        if (!nextTrigger.isAfter(now)) {
            nextTrigger = nextTrigger.plusDays(1)
        }
        return Duration.between(now, nextTrigger).toMillis().coerceAtLeast(60_000L)
    }

    /**
     * 使用 java.time.ZonedDateTime 計算距離下一次指定當地提醒時間的延遲毫秒數並註冊每日週期任務。
     */
    fun syncSchedule(
        context: Context,
        enabled: Boolean,
        hour: Int = 9,
        minute: Int = 0
    ) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }

        NotificationHelper.ensureChannel(context)
        val initialDelayMs = computeNextTriggerDelayMs(ZonedDateTime.now(), hour, minute)

        val request = PeriodicWorkRequestBuilder<PaymentReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}

class PaymentReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val prefs = PreferencesRepository(applicationContext).preferencesFlow.first()
            if (!prefs.globalReminderEnabled) return Result.success()

            val dao = LedgerDatabase.getInstance(applicationContext).ledgerDao()
            val items = dao.getAllInstallmentsForReminder()
                .map { it.toDomain() }
                .distinctBy { it.id }
                .filter { !it.isPaidOff && it.reminderEnabled }

            val charityDonations = dao.getAllCharityDonationsForReminder()
                .map { it.toDomain() }
                .distinctBy { it.id }
                .filter { it.isActiveRecurring && it.reminderEnabled }

            if (items.isEmpty() && charityDonations.isEmpty()) return Result.success()

            val bankSettings = dao.getAllBankSettingsForReminder()
                .map { it.toDomain() }

            val today = LocalDate.now()
            val dateKey = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
            val enabledLeadDays = prefs.reminderLeadDays.ifEmpty { ReminderLeadDay.DEFAULT_SET }
            val localizedContext = LocaleHelper.wrapContext(applicationContext, prefs.language)

            // 依「銀行名稱＋提醒時機」將當日所有命中的分期與愛心扣款彙整為逐銀行單條通知
            val groupedReminders = ReminderScheduleEngine.groupDueRemindersByBank(
                installments = items,
                bankSettings = bankSettings,
                charityDonations = charityDonations,
                today = today,
                enabledLeadDays = enabledLeadDays,
                unspecifiedBankLabel = localizedContext.getString(R.string.reminder_bank_unspecified),
                charityFallbackGroupLabel = localizedContext.getString(R.string.reminder_charity_fallback_group),
                charityChannelLabelProvider = { donation ->
                    donation.bankName.trim().ifBlank {
                        when (donation.paymentMethod) {
                            CharityPaymentMethod.CREDIT_CARD ->
                                localizedContext.getString(R.string.charity_method_credit_card)
                            CharityPaymentMethod.BANK_TRANSFER ->
                                localizedContext.getString(R.string.charity_method_bank_transfer)
                            CharityPaymentMethod.OTHER ->
                                localizedContext.getString(R.string.charity_method_other)
                        }
                    }
                },
                alreadyDispatchedPredicate = { dedupKey ->
                    NotificationHelper.wasDispatchedToday(applicationContext, dedupKey)
                }
            )

            groupedReminders.forEach { group ->
                val sent = NotificationHelper.sendBankReminderGroupNotification(
                    context = localizedContext,
                    group = group
                )
                if (sent) {
                    group.entries.forEach { entry ->
                        val dedupKey = ReminderScheduleEngine.entryDedupKey(
                            dateKey = dateKey,
                            type = entry.type,
                            entryId = entry.id,
                            leadDay = group.leadDay
                        )
                        NotificationHelper.markDispatched(applicationContext, dedupKey)
                    }
                }
            }
            Result.success()
        } catch (e: Exception) {
            CrashReporter.recordNonFatal("PaymentReminderWorker", e)
            Result.retry()
        }
    }
}
