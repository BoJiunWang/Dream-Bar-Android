package io.github.bojiunwang.dreambar

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.bojiunwang.dreambar.data.local.LedgerDatabase
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.data.local.RoomSpriteDailySessionStore
import io.github.bojiunwang.dreambar.domain.model.DailySpriteSessionSnapshot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 測試層級：Robolectric Persistence Test — 遺留 `SPRITE_DAILY_POOL_JSON` 一次性清理與新單表持久化驗證。
 */
@RunWith(RobolectricTestRunner::class)
class DreamSpriteDailyPoolPersistenceTest {

    @Test
    fun `clearLegacySpriteDailyPool runs cleanly and RoomSpriteDailySessionStore persists quota`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferencesRepository(context)
        prefs.clearLegacySpriteDailyPool()

        val db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val store = RoomSpriteDailySessionStore(db.spriteSessionDao(), ownerScope = "guest")
            store.saveSession(DailySpriteSessionSnapshot(dateKey = "2026-12-15", aiCallsUsedToday = 4))
            val loaded = store.loadSession("2026-12-15")
            assertEquals(4, loaded.aiCallsUsedToday)
            assertEquals("2026-12-15", loaded.dateKey)
        } finally {
            db.close()
        }
    }
}
