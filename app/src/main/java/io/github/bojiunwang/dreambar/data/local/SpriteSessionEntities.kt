package io.github.bojiunwang.dreambar.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.bojiunwang.dreambar.domain.model.RecordAliasEntry
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisScope
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisThread
import io.github.bojiunwang.dreambar.domain.model.SpriteChatMessage
import io.github.bojiunwang.dreambar.domain.model.SpriteChatRole
import io.github.bojiunwang.dreambar.domain.model.SpriteMood
import io.github.bojiunwang.dreambar.domain.model.SpriteScopeMode
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.StructuredSpriteInsight
import io.github.bojiunwang.dreambar.domain.model.TargetRecordType
import org.json.JSONArray
import org.json.JSONObject
import java.time.YearMonth

/**
 * 檔案層級：Data Local / 圓夢小精靈當日多輪對話單表 Room Entity（僅存本機）
 * 套用模式：Aggregate Document Row + Single-Table Local Cache
 *
 * 為什麼這樣設計（Why）：
 * 當日對話預設上限 10 次（Remote Config 最大 50 次）、跨午夜即清空且不同步上雲；
 * 收斂為單表 `sprite_daily_sessions`（以 `ownerScope` 為主鍵）能透過單列 `@Upsert` 原子更新額度、
 * 每串 `aliasLookup` 與訊息內容，並避免多表外鍵與跨表 `ownerScope` 條件漂移。
 */
@Entity(tableName = "sprite_daily_sessions")
data class SpriteDailySessionEntity(
    @PrimaryKey val ownerScope: String,
    val dateKey: String,
    val aiCallsUsed: Int,
    val threadsJson: String,
    val updatedAt: Long
)

/**
 * 負責將 [SpriteAnalysisThread] 清單序列化／反序列化為 `threadsJson`（純 `org.json`，無額外編譯期依賴）。
 */
object SpriteSessionJsonCodec {

    fun encodeThreads(threads: List<SpriteAnalysisThread>): String {
        val arr = JSONArray()
        threads.forEach { thread ->
            arr.put(encodeThread(thread))
        }
        return arr.toString()
    }

    fun decodeThreads(rawJson: String): List<SpriteAnalysisThread> {
        if (rawJson.isBlank()) return emptyList()
        val arr = JSONArray(rawJson)
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                decodeThread(obj)?.let { add(it) }
            }
        }
    }

    private fun encodeThread(thread: SpriteAnalysisThread): JSONObject = JSONObject().apply {
        put("id", thread.id)
        put("dateKey", thread.dateKey)
        put("languageTag", thread.languageTag)
        put("startYearMonth", thread.scope.startYearMonth.toString())
        put("endYearMonth", thread.scope.endYearMonth.toString())
        if (!thread.scope.canonicalBankName.isNullOrBlank()) {
            put("canonicalBankName", thread.scope.canonicalBankName)
        }
        put("scopeMode", thread.scopeMode.name)
        put("scopeLabel", thread.scopeLabel)
        put("scopeManifest", thread.scopeManifest)
        put("voiceStyle", thread.voiceStyle.name)
        put("ledgerFingerprint", thread.ledgerFingerprint)
        put("digestSnapshot", thread.digestSnapshot)
        put("aliasLookup", JSONArray().apply {
            thread.aliasLookup.forEach { entry ->
                put(
                    JSONObject().apply {
                        put("alias", entry.alias)
                        put("recordType", entry.recordType.name)
                        put("realRecordId", entry.realRecordId)
                        put("displayName", entry.displayName)
                        put("subtitle", entry.subtitle)
                    }
                )
            }
        })
        put("rootInsight", thread.rootInsight.toJsonObject())
        put("messages", JSONArray().apply {
            thread.messages.forEach { msg ->
                put(
                    JSONObject().apply {
                        put("id", msg.id)
                        put("turnIndex", msg.turnIndex)
                        put("role", msg.role.name)
                        put("text", msg.text)
                        put("mood", msg.mood.name)
                        put("referencedRecordType", msg.referencedRecordType.name)
                        if (!msg.referencedRecordId.isNullOrBlank()) put("referencedRecordId", msg.referencedRecordId)
                        if (!msg.referencedCtaLabel.isNullOrBlank()) put("referencedCtaLabel", msg.referencedCtaLabel)
                        put("suggestedFollowUps", JSONArray().apply { msg.suggestedFollowUps.forEach { put(it) } })
                        put("isOffTopic", msg.isOffTopic)
                        put("createdAt", msg.createdAt)
                    }
                )
            }
        })
        put("createdAt", thread.createdAt)
        put("updatedAt", thread.updatedAt)
    }

    private fun decodeThread(obj: JSONObject): SpriteAnalysisThread? {
        val id = obj.optString("id", "").trim()
        val dateKey = obj.optString("dateKey", "").trim()
        if (id.isEmpty() || dateKey.isEmpty()) return null

        val startYm = runCatching { YearMonth.parse(obj.optString("startYearMonth", "")) }.getOrNull() ?: return null
        val endYm = runCatching { YearMonth.parse(obj.optString("endYearMonth", "")) }.getOrNull() ?: return null
        val bankName = obj.optString("canonicalBankName", "").trim().ifEmpty { null }
        val scope = SpriteAnalysisScope(startYm, endYm, bankName)
        val scopeMode = SpriteScopeMode.entries.firstOrNull {
            it.name == obj.optString("scopeMode", "")
        } ?: SpriteScopeMode.DEFAULT_CURRENT_MONTH
        val voiceStyle = SpriteVoiceStyle.entries.firstOrNull {
            it.name == obj.optString("voiceStyle", "")
        } ?: SpriteVoiceStyle.WARM_HUMOR

        val aliasArr = obj.optJSONArray("aliasLookup")
        val aliases = buildList {
            if (aliasArr != null) {
                for (i in 0 until aliasArr.length()) {
                    val aObj = aliasArr.optJSONObject(i) ?: continue
                    val alias = aObj.optString("alias", "").trim()
                    val realId = aObj.optString("realRecordId", "").trim()
                    if (alias.isEmpty() || realId.isEmpty()) continue
                    val type = TargetRecordType.entries.firstOrNull {
                        it.name == aObj.optString("recordType", TargetRecordType.NONE.name)
                    } ?: TargetRecordType.NONE
                    add(
                        RecordAliasEntry(
                            alias = alias,
                            recordType = type,
                            realRecordId = realId,
                            displayName = aObj.optString("displayName", ""),
                            subtitle = aObj.optString("subtitle", "")
                        )
                    )
                }
            }
        }

        val rootObj = obj.optJSONObject("rootInsight") ?: return null
        val rootInsight = StructuredSpriteInsight.fromJsonObject(rootObj, bundle = null) ?: return null

        val msgArr = obj.optJSONArray("messages")
        val messages = buildList {
            if (msgArr != null) {
                for (i in 0 until msgArr.length()) {
                    val mObj = msgArr.optJSONObject(i) ?: continue
                    val msgId = mObj.optString("id", "").trim()
                    val text = mObj.optString("text", "")
                    if (msgId.isEmpty() || text.isEmpty()) continue
                    val role = SpriteChatRole.entries.firstOrNull {
                        it.name == mObj.optString("role", SpriteChatRole.MODEL.name)
                    } ?: SpriteChatRole.MODEL
                    val mood = SpriteMood.entries.firstOrNull {
                        it.name == mObj.optString("mood", SpriteMood.HAPPY.name)
                    } ?: SpriteMood.HAPPY
                    val refType = TargetRecordType.entries.firstOrNull {
                        it.name == mObj.optString("referencedRecordType", TargetRecordType.NONE.name)
                    } ?: TargetRecordType.NONE
                    val followArr = mObj.optJSONArray("suggestedFollowUps")
                    val followUps = buildList {
                        if (followArr != null) {
                            for (j in 0 until followArr.length()) {
                                val s = followArr.optString(j, "").trim()
                                if (s.isNotEmpty()) add(s)
                            }
                        }
                    }
                    add(
                        SpriteChatMessage(
                            id = msgId,
                            turnIndex = mObj.optInt("turnIndex", 0),
                            role = role,
                            text = text,
                            mood = mood,
                            referencedRecordType = refType,
                            referencedRecordId = mObj.optString("referencedRecordId", "").trim().ifEmpty { null },
                            referencedCtaLabel = mObj.optString("referencedCtaLabel", "").trim().ifEmpty { null },
                            suggestedFollowUps = followUps,
                            isOffTopic = mObj.optBoolean("isOffTopic", false),
                            createdAt = mObj.optLong("createdAt", 0L)
                        )
                    )
                }
            }
        }

        return SpriteAnalysisThread(
            id = id,
            dateKey = dateKey,
            languageTag = obj.optString("languageTag", "zh-TW"),
            scope = scope,
            scopeMode = scopeMode,
            scopeLabel = obj.optString("scopeLabel", ""),
            scopeManifest = obj.optString("scopeManifest", ""),
            voiceStyle = voiceStyle,
            ledgerFingerprint = obj.optString("ledgerFingerprint", ""),
            digestSnapshot = obj.optString("digestSnapshot", ""),
            aliasLookup = aliases,
            rootInsight = rootInsight,
            messages = messages,
            createdAt = obj.optLong("createdAt", 0L),
            updatedAt = obj.optLong("updatedAt", 0L)
        )
    }
}
