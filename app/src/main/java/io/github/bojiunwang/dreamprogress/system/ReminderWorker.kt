package io.github.bojiunwang.dreamprogress.system

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.bojiunwang.dreamprogress.MainActivity
import io.github.bojiunwang.dreamprogress.R
import io.github.bojiunwang.dreamprogress.core.LocaleHelper
import io.github.bojiunwang.dreamprogress.data.local.LedgerDatabase
import io.github.bojiunwang.dreamprogress.data.local.PreferencesRepository
import io.github.bojiunwang.dreamprogress.data.local.toDomain
import kotlinx.coroutines.flow.first
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 檔案層級：System / Android 原生排程通知層
 * 套用模式：Adapter Pattern（封裝 WorkManager 與 NotificationManager）
 * 原生 API：WorkManager PeriodicWorkRequest、NotificationCompat、POST_NOTIFICATIONS 檢查
 *
 * 為什麼這樣設計（Why）：
 * 以 Android 原生 WorkManager 取代 Web Push 後端排程器：
 * 每日對齊當地時區 09:00 執行一次，檢查所有啟用提醒的未繳清分期，
 * 若隔天或當天為銀行扣款日（或帳單日）即派發本機通知，離線狀態同樣準時可靠。
 */
object NotificationHelper {
    const val CHANNEL_ID = "installment_payment_reminders"
    private const val PREFS_DISPATCHED = "dispatched_reminder_keys"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_desc)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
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
            .setColor(0xFF0F5B61.toInt())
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
        } catch (_: SecurityException) {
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
     * 計算距離下一次當地時間 09:00 的延遲毫秒數並註冊每日週期任務。
     */
    fun syncSchedule(context: Context, enabled: Boolean) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }

        NotificationHelper.ensureChannel(context)
        val now = Calendar.getInstance()
        val nextNineAm = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (!after(now)) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val initialDelayMs = (nextNineAm.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)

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
        val prefs = PreferencesRepository(applicationContext).preferencesFlow.first()
        if (!prefs.globalReminderEnabled) return Result.success()

        val dao = LedgerDatabase.getInstance(applicationContext).ledgerDao()
        val items = dao.getAllInstallmentsForReminder()
            .map { it.toDomain() }
            .distinctBy { it.id }
            .filter { !it.isPaidOff && it.reminderEnabled }

        if (items.isEmpty()) return Result.success()

        val bankMap = dao.getAllBankSettingsForReminder()
            .map { it.toDomain() }
            .associateBy { it.bankName.trim() }

        val today = Calendar.getInstance()
        val tomorrow = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }

        val todayDay = today.get(Calendar.DAY_OF_MONTH)
        val todayMax = today.getActualMaximum(Calendar.DAY_OF_MONTH)
        val tomorrowDay = tomorrow.get(Calendar.DAY_OF_MONTH)
        val tomorrowMax = tomorrow.getActualMaximum(Calendar.DAY_OF_MONTH)
        val dateKey = String.format(
            Locale.US,
            "%04d-%02d-%02d",
            today.get(Calendar.YEAR),
            today.get(Calendar.MONTH) + 1,
            todayDay
        )

        val localizedContext = LocaleHelper.wrapContext(applicationContext, prefs.language)
        val fmt = NumberFormat.getNumberInstance(Locale.US)
        items.forEachIndexed { idx, item ->
            val configuredDue = bankMap[item.bankName.trim()]?.paymentDueDay ?: item.billingDay
            val effectiveTodayDue = configuredDue.coerceAtMost(todayMax)
            val effectiveTomorrowDue = configuredDue.coerceAtMost(tomorrowMax)

            val dispatchTag = when {
                todayDay == effectiveTodayDue -> "due_today"
                tomorrowDay == effectiveTomorrowDue -> "due_tomorrow"
                else -> null
            } ?: return@forEachIndexed

            val dedupKey = "${dateKey}_${item.id}_$dispatchTag"
            if (NotificationHelper.wasDispatchedToday(applicationContext, dedupKey)) {
                return@forEachIndexed
            }

            val title = if (dispatchTag == "due_today") {
                localizedContext.getString(R.string.reminder_due_today_title, item.bankName)
            } else {
                localizedContext.getString(R.string.reminder_due_tomorrow_title, item.bankName)
            }
            val body = localizedContext.getString(
                R.string.reminder_due_body,
                item.itemName,
                fmt.format(item.amountPerPeriod),
                item.remainingPeriods
            )

            if (NotificationHelper.sendNotification(localizedContext, 3000 + idx, title, body)) {
                NotificationHelper.markDispatched(applicationContext, dedupKey)
            }
        }
        return Result.success()
    }
}
