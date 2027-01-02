package io.github.bojiunwang.dreambar.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

/**
 * 檔案層級：Data Local / 圓夢小精靈單表 Room DAO
 * 套用模式：DAO Pattern（所有操作皆強制帶 `WHERE ownerScope = :ownerScope` 縱深隔離）
 *
 * 為什麼這樣設計（Why）：
 * 以單一 `ownerScope` 主鍵管理當日對話與額度，每次寫入皆為原子 `@Upsert`，
 * 且不包含 `languageTag` 條件，防止透過切換 App 語系重設當日對話額度。
 */
@Dao
interface SpriteSessionDao {
    @Query("SELECT * FROM sprite_daily_sessions WHERE ownerScope = :ownerScope LIMIT 1")
    suspend fun loadByOwner(ownerScope: String): SpriteDailySessionEntity?

    @Upsert
    suspend fun upsert(entity: SpriteDailySessionEntity)

    @Query("DELETE FROM sprite_daily_sessions WHERE ownerScope = :ownerScope AND dateKey < :todayDateKey")
    suspend fun deleteExpired(ownerScope: String, todayDateKey: String)

    @Query("DELETE FROM sprite_daily_sessions WHERE ownerScope = :ownerScope")
    suspend fun clearOwner(ownerScope: String)
}
