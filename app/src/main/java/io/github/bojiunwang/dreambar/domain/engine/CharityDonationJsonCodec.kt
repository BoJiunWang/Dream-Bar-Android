package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.CharityAmountChange
import io.github.bojiunwang.dreambar.domain.model.CharityPauseInterval
import org.json.JSONArray
import org.json.JSONObject

/**
 * 檔案層級：Domain / 愛心公益歷史區間 JSON 編解碼器
 * 套用模式：Codec / Serializer Pattern（比照 MortgageJsonCodec，純 org.json 零額外依賴）
 *
 * 為什麼這樣設計（Why）：
 * Room SQLite 與 Cloud Firestore 共用同一套標準化的 `amountHistoryJson` 與 `pauseIntervalsJson`
 * 序列化格式，確保本機快取、雲端同步與 JSON 備份還原 100% 一致，且容錯忽略損毀單筆節點。
 */
object CharityDonationJsonCodec {

    fun encodeAmountHistory(items: List<CharityAmountChange>): String {
        val array = JSONArray()
        items.sortedBy { it.effectiveYearMonth }.forEach { change ->
            val ym = change.effectiveYearMonth.trim().take(7)
            if (ym.length == 7 && change.amount > 0L) {
                array.put(
                    JSONObject().apply {
                        put("effectiveYearMonth", ym)
                        put("amount", change.amount.coerceAtLeast(1L))
                        put("note", change.note.trim().take(120))
                    }
                )
            }
        }
        return array.toString()
    }

    fun decodeAmountHistory(raw: String?): List<CharityAmountChange> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val ym = obj.optString("effectiveYearMonth", "").trim().take(7)
                    val amount = obj.optLong("amount", 0L)
                    if (ym.length == 7 && amount > 0L) {
                        add(
                            CharityAmountChange(
                                effectiveYearMonth = ym,
                                amount = amount,
                                note = obj.optString("note", "").trim().take(120)
                            )
                        )
                    }
                }
            }.sortedBy { it.effectiveYearMonth }
        }.getOrDefault(emptyList())
    }

    fun encodePauseIntervals(items: List<CharityPauseInterval>): String {
        val array = JSONArray()
        items.sortedBy { it.pausedFrom }.forEach { interval ->
            val from = interval.pausedFrom.trim().take(10)
            val to = interval.resumedAt.trim().take(10)
            if (from.length == 10 && to.length == 10 && to > from) {
                array.put(
                    JSONObject().apply {
                        put("pausedFrom", from)
                        put("resumedAt", to)
                    }
                )
            }
        }
        return array.toString()
    }

    fun decodePauseIntervals(raw: String?): List<CharityPauseInterval> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val from = obj.optString("pausedFrom", "").trim().take(10)
                    val to = obj.optString("resumedAt", "").trim().take(10)
                    if (from.length == 10 && to.length == 10 && to > from) {
                        add(CharityPauseInterval(pausedFrom = from, resumedAt = to))
                    }
                }
            }.sortedBy { it.pausedFrom }
        }.getOrDefault(emptyList())
    }

    /**
     * 將自訂扣款月份清單（例如 `[1, 8, 12]`）正規化（過濾 1..12、去重、遞增排序）後序列化為 JSON 陣列字串。
     */
    fun encodeCustomMonths(months: List<Int>): String {
        val array = JSONArray()
        months.filter { it in 1..12 }.distinct().sorted().forEach { month ->
            array.put(month)
        }
        return array.toString()
    }

    /**
     * 將 JSON 陣列字串還原為正規化後的自訂扣款月份清單（容錯忽略非法數值與損毀資料）。
     */
    fun decodeCustomMonths(raw: String?): List<Int> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val m = array.optInt(i, -1)
                    if (m in 1..12) add(m)
                }
            }.distinct().sorted()
        }.getOrDefault(emptyList())
    }
}
