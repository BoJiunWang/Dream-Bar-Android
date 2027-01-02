package io.github.bojiunwang.dreambar.data.local

import io.github.bojiunwang.dreambar.core.CrashReporter
import io.github.bojiunwang.dreambar.domain.model.DailySpriteSessionSnapshot
import io.github.bojiunwang.dreambar.domain.model.SpriteDailySessionStore

/**
 * 檔案層級：Data Local / 圓夢小精靈本機 Room 對話儲存實作
 * 套用模式：Repository / Adapter Pattern（建構子注入 `ownerScope` 隔離多帳號）
 *
 * 為什麼這樣設計（Why）：
 * 將 `ownerScope` 固定在實例建構子，避免呼叫端漏傳或傳錯帳號鍵；
 * 當日 `dateKey` 不符時自動清理過期紀錄並回傳空快照，確保跨午夜自動重置。
 */
class RoomSpriteDailySessionStore(
    private val dao: SpriteSessionDao,
    private val ownerScope: String
) : SpriteDailySessionStore {

    override suspend fun loadSession(todayDateKey: String): DailySpriteSessionSnapshot {
        return try {
            val entity = dao.loadByOwner(ownerScope) ?: return DailySpriteSessionSnapshot(dateKey = todayDateKey)
            if (entity.dateKey != todayDateKey) {
                dao.deleteExpired(ownerScope, todayDateKey)
                return DailySpriteSessionSnapshot(dateKey = todayDateKey)
            }
            val threads = try {
                SpriteSessionJsonCodec.decodeThreads(entity.threadsJson)
            } catch (e: Exception) {
                CrashReporter.recordNonFatal("sprite_session_decode_failed", e)
                emptyList()
            }
            DailySpriteSessionSnapshot(
                dateKey = entity.dateKey,
                aiCallsUsedToday = entity.aiCallsUsed.coerceAtLeast(0),
                threads = threads
            )
        } catch (e: Exception) {
            CrashReporter.recordNonFatal("sprite_session_load_failed", e)
            DailySpriteSessionSnapshot(dateKey = todayDateKey)
        }
    }

    override suspend fun saveSession(snapshot: DailySpriteSessionSnapshot) {
        try {
            dao.upsert(
                SpriteDailySessionEntity(
                    ownerScope = ownerScope,
                    dateKey = snapshot.dateKey,
                    aiCallsUsed = snapshot.aiCallsUsedToday.coerceAtLeast(0),
                    threadsJson = SpriteSessionJsonCodec.encodeThreads(snapshot.threads),
                    updatedAt = System.currentTimeMillis()
                )
            )
        } catch (e: Exception) {
            CrashReporter.recordNonFatal("sprite_session_save_failed", e)
        }
    }

    override suspend fun purgeExpiredBefore(todayDateKey: String) {
        try {
            dao.deleteExpired(ownerScope, todayDateKey)
        } catch (e: Exception) {
            CrashReporter.recordNonFatal("sprite_session_purge_failed", e)
        }
    }
}
