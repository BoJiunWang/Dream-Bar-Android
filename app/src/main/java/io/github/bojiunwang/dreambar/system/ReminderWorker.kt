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
import io.github.bojiunwang.dreambar.domain.engine.CharityDonationEngine
import io.github.bojiunwang.dreambar.domain.engine.ReminderScheduleEngine
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.ReminderLeadDay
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
 * 檔案層級：System / Android 原生排程通知層（minSdk 36 + java.time）
 * 套用模式：Adapter Pattern（封裝 WorkManager 與 NotificationManager）
 * 原生 API：WorkManager PeriodicWorkRequest、NotificationChannel、java.time.ZonedDateTime
 *
 * 為什麼這樣設計（Why）：
 * 以 minSdk 36 原生 API 搭配不可變 java.time 取代舊版 Calendar 與過時 SDK_INT 判斷；
 * 通知金額使用 `item.currentPeriodAmount` 以精準反映首期餘數或利息差異，並同步支援愛心公益常態扣款提醒。
 */
object NotificationHelper {
    const val CHANNEL_ID = "installment_payment_reminders"
    private const val PREFS_DISPATCHED = "dispatched_reminder_keys"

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

    fun sendTestNotification(context: Context): Boolean {
        return sendNotification(
            context = context,
            notificationId = 9001,
            title = context.getString(R.string.test_notif_title),
            body = context.getString(R.string.test_notif_body)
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
     * 使用 java.time.ZonedDateTime 計算距離下一次當地 09:00 的延遲毫秒數並註冊每日週期任務。
     */
    fun syncSchedule(context: Context, enabled: Boolean) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }

        NotificationHelper.ensureChannel(context)
        val now = ZonedDateTime.now()
        var nextNineAm = now.with(LocalTime.of(9, 0))
        if (!nextNineAm.isAfter(now)) {
            nextNineAm = nextNineAm.plusDays(1)
        }
        val initialDelayMs = Duration.between(now, nextNineAm).toMillis().coerceAtLeast(60_000L)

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

            val bankMap = dao.getAllBankSettingsForReminder()
                .map { it.toDomain() }
                .filter { it.bankName.isNotBlank() }
                .associateBy { it.bankName.trim().lowercase() }

            val today = LocalDate.now()
            val dateKey = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
            val enabledLeadDays = prefs.reminderLeadDays.ifEmpty { ReminderLeadDay.DEFAULT_SET }

            val localizedContext = LocaleHelper.wrapContext(applicationContext, prefs.language)
            val fmt = NumberFormat.getNumberInstance(Locale.US)
            items.forEachIndexed { idx, item ->
                val configuredDue = bankMap[item.bankName.trim().lowercase()]?.paymentDueDay ?: item.billingDay
                // 委派純領域引擎計算跨月／月底收斂後的剩餘天數並比對工具箱多選時機
                val matchedLead = ReminderScheduleEngine.matchLeadDay(
                    today = today,
                    configuredDueDay = configuredDue,
                    enabledLeadDays = enabledLeadDays
                ) ?: return@forEachIndexed

                val dedupKey = "${dateKey}_${item.id}_${matchedLead.dispatchTag}"
                if (NotificationHelper.wasDispatchedToday(applicationContext, dedupKey)) {
                    return@forEachIndexed
                }

                val title = when (matchedLead) {
                    ReminderLeadDay.ON_DUE_DAY ->
                        localizedContext.getString(R.string.reminder_due_today_title, item.bankName)
                    ReminderLeadDay.ONE_DAY_BEFORE ->
                        localizedContext.getString(R.string.reminder_due_tomorrow_title, item.bankName)
                    ReminderLeadDay.THREE_DAYS_BEFORE ->
                        localizedContext.getString(R.string.reminder_due_in_3_days_title, item.bankName)
                }
                val body = localizedContext.getString(
                    R.string.reminder_due_body,
                    item.itemName,
                    fmt.format(item.currentPeriodAmount),
                    item.remainingPeriods
                )

                if (NotificationHelper.sendNotification(localizedContext, 3000 + idx, title, body)) {
                    NotificationHelper.markDispatched(applicationContext, dedupKey)
                }
            }

            // 愛心公益常態定額扣款提醒（共用全域多選提前天數設定）
            charityDonations.forEachIndexed { idx, donation ->
                val (matchedLead, upcomingDate) = CharityDonationEngine.matchReminderLeadDay(
                    donation = donation,
                    today = today,
                    enabledLeadDays = enabledLeadDays
                ) ?: return@forEachIndexed

                val dedupKey = "${dateKey}_charity_${donation.id}_${matchedLead.dispatchTag}"
                if (NotificationHelper.wasDispatchedToday(applicationContext, dedupKey)) {
                    return@forEachIndexed
                }

                val title = when (matchedLead) {
                    ReminderLeadDay.ON_DUE_DAY ->
                        localizedContext.getString(R.string.reminder_charity_due_today_title, donation.organizationName)
                    ReminderLeadDay.ONE_DAY_BEFORE ->
                        localizedContext.getString(R.string.reminder_charity_due_tomorrow_title, donation.organizationName)
                    ReminderLeadDay.THREE_DAYS_BEFORE ->
                        localizedContext.getString(R.string.reminder_charity_due_in_3_days_title, donation.organizationName)
                }
                val channelLabel = donation.bankName.trim().ifBlank {
                    when (donation.paymentMethod) {
                        CharityPaymentMethod.CREDIT_CARD ->
                            localizedContext.getString(R.string.charity_method_credit_card)
                        CharityPaymentMethod.BANK_TRANSFER ->
                            localizedContext.getString(R.string.charity_method_bank_transfer)
                        CharityPaymentMethod.OTHER ->
                            localizedContext.getString(R.string.charity_method_other)
                    }
                }
                val dueAmount = CharityDonationEngine.amountForMonth(
                    donation,
                    java.time.YearMonth.from(upcomingDate)
                )
                val body = localizedContext.getString(
                    R.string.reminder_charity_due_body,
                    donation.organizationName,
                    fmt.format(dueAmount),
                    channelLabel
                )

                if (NotificationHelper.sendNotification(localizedContext, 5000 + idx, title, body)) {
                    NotificationHelper.markDispatched(applicationContext, dedupKey)
                }
            }
            Result.success()
        } catch (e: Exception) {
            CrashReporter.recordNonFatal("PaymentReminderWorker", e)
            Result.retry()
        }
    }
}
