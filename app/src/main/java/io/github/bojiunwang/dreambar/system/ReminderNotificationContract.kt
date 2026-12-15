package io.github.bojiunwang.dreambar.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import io.github.bojiunwang.dreambar.MainActivity
import io.github.bojiunwang.dreambar.domain.model.BankReminderGroup
import io.github.bojiunwang.dreambar.domain.model.ReminderEntryType
import io.github.bojiunwang.dreambar.domain.model.ReminderLeadDay
import io.github.bojiunwang.dreambar.domain.model.ReminderNotificationEntry
import org.json.JSONArray
import org.json.JSONObject

/**
 * 檔案層級：System / 同銀行彙整通知點擊意圖合約（Intent Contract + JSON 序列化）
 * 套用模式：Contract Object + Serializer Pattern
 * 原生 API：Android Intent、Uri、org.json
 *
 * 為什麼這樣設計（Why）：
 * 1. 每間銀行的彙整通知都帶有專屬 `Uri`（`dreambar://reminder/<bank>/<leadDay>`），
 *    避免 Android 系統在多間銀行同時推播時把不同銀行的 `PendingIntent` 視為相同而互相覆蓋 Extras。
 * 2. 將 `BankReminderGroup` 以輕量 JSON 序列化放入 Intent Extra，讓冷啟動與熱啟動（`onNewIntent`）
 *    都能立即彈出清單 Dialog，不受程序重啟或背景狀態遺失影響。
 */
object ReminderNotificationContract {

    const val ACTION_OPEN_REMINDER_CHECKLIST =
        "io.github.bojiunwang.dreambar.ACTION_OPEN_REMINDER_CHECKLIST"
    const val EXTRA_BANK_REMINDER_GROUP_JSON = "extra_bank_reminder_group_json"

    private const val NOTIFICATION_ID_BASE = 30_000
    private const val NOTIFICATION_ID_MASK = 0x7FFF

    /**
     * 依「銀行正規化鍵＋提醒時機」產生穩定且獨立的通知 ID，確保同銀行僅佔用單一通知列位，
     * 不同銀行彼此不覆蓋。
     */
    fun notificationIdFor(group: BankReminderGroup): Int {
        val rawHash = "${group.normalizedBankKey}|${group.leadDay.dispatchTag}".hashCode()
        return NOTIFICATION_ID_BASE + (rawHash and NOTIFICATION_ID_MASK)
    }

    /**
     * 建立點擊通知開啟 `MainActivity` 並自動顯示該銀行提醒清單 Dialog 的 Intent。
     */
    fun createLaunchIntent(context: Context, group: BankReminderGroup): Intent {
        return Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_REMINDER_CHECKLIST
            data = Uri.parse(
                "dreambar://reminder/${Uri.encode(group.normalizedBankKey)}/${group.leadDay.dispatchTag}"
            )
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_BANK_REMINDER_GROUP_JSON, toJson(group))
        }
    }

    /**
     * 從 `MainActivity` 收到的 Intent 解析出彙整提醒群組；若非通知點擊意圖則回傳 `null`。
     */
    fun parseFromIntent(intent: Intent?): BankReminderGroup? {
        if (intent == null) return null
        if (intent.action != ACTION_OPEN_REMINDER_CHECKLIST) return null
        val raw = intent.getStringExtra(EXTRA_BANK_REMINDER_GROUP_JSON) ?: return null
        return fromJson(raw)
    }

    fun toJson(group: BankReminderGroup): String {
        val entriesArr = JSONArray()
        group.entries.forEach { entry ->
            entriesArr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("type", entry.type.name)
                    put("title", entry.title)
                    put("amount", entry.amount)
                    if (entry.remainingPeriods != null) put("remainingPeriods", entry.remainingPeriods)
                    if (entry.totalPeriods != null) put("totalPeriods", entry.totalPeriods)
                    put("dueDateIso", entry.dueDateIso)
                    put("subtitle", entry.subtitle)
                }
            )
        }
        return JSONObject().apply {
            put("bankName", group.bankName)
            put("leadDay", group.leadDay.name)
            put("dueDateIso", group.dueDateIso)
            put("isTestPreview", group.isTestPreview)
            put("entries", entriesArr)
        }.toString()
    }

    fun fromJson(raw: String): BankReminderGroup? {
        if (raw.isBlank()) return null
        return runCatching {
            val obj = JSONObject(raw)
            val bankName = obj.optString("bankName", "").trim()
            if (bankName.isEmpty()) return null
            val leadDay = ReminderLeadDay.entries.firstOrNull {
                it.name == obj.optString("leadDay", "")
            } ?: ReminderLeadDay.ON_DUE_DAY
            val dueDateIso = obj.optString("dueDateIso", "")
            val isTestPreview = obj.optBoolean("isTestPreview", false)
            val arr = obj.optJSONArray("entries") ?: return null
            val entries = buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val id = item.optString("id", "").trim()
                    val title = item.optString("title", "").trim()
                    if (title.isEmpty()) continue
                    val type = ReminderEntryType.entries.firstOrNull {
                        it.name == item.optString("type", "")
                    } ?: ReminderEntryType.INSTALLMENT
                    val amount = item.optLong("amount", 0L).coerceAtLeast(0L)
                    val remaining = if (item.has("remainingPeriods") && !item.isNull("remainingPeriods")) {
                        item.optInt("remainingPeriods")
                    } else {
                        null
                    }
                    val total = if (item.has("totalPeriods") && !item.isNull("totalPeriods")) {
                        item.optInt("totalPeriods")
                    } else {
                        null
                    }
                    add(
                        ReminderNotificationEntry(
                            id = id,
                            type = type,
                            title = title,
                            amount = amount,
                            remainingPeriods = remaining,
                            totalPeriods = total,
                            dueDateIso = item.optString("dueDateIso", dueDateIso),
                            subtitle = item.optString("subtitle", "")
                        )
                    )
                }
            }
            if (entries.isEmpty()) return null
            BankReminderGroup(
                bankName = bankName,
                leadDay = leadDay,
                dueDateIso = dueDateIso,
                entries = entries,
                isTestPreview = isTestPreview
            )
        }.getOrNull()
    }
}
