package io.github.bojiunwang.dreambar

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import io.github.bojiunwang.dreambar.data.local.LedgerDatabase
import io.github.bojiunwang.dreambar.data.local.RoomSpriteDailySessionStore
import io.github.bojiunwang.dreambar.domain.model.DailySpriteSessionSnapshot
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
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.YearMonth

/**
 * 測試層級：Robolectric Room Persistence & Migration Test — [LedgerDatabase.MIGRATION_14_15] 與單表隔離驗證。
 */
@RunWith(RobolectricTestRunner::class)
class RoomSpriteDailySessionStoreTest {

    private fun sampleThread(id: String, dateKey: String, languageTag: String): SpriteAnalysisThread =
        SpriteAnalysisThread(
            id = id,
            dateKey = dateKey,
            languageTag = languageTag,
            scope = SpriteAnalysisScope(YearMonth.of(2026, 10), YearMonth.of(2026, 12), "玉山"),
            scopeMode = SpriteScopeMode.SINGLE_BANK,
            scopeLabel = "2026-10–2026-12 · 玉山",
            scopeManifest = "Scope=2026-10..2026-12; Bank=玉山",
            voiceStyle = SpriteVoiceStyle.WARM_HUMOR,
            ledgerFingerprint = "abc123",
            digestSnapshot = "DIGEST_CONTENT",
            aliasLookup = listOf(
                RecordAliasEntry("D1", TargetRecordType.DAILY_EXPENSE, "exp_1", "餐飲", "NT$500")
            ),
            rootInsight = StructuredSpriteInsight(
                headline = "玉山三個月摘要",
                body = "餐飲與分期佔多數。",
                mood = SpriteMood.HAPPY,
                suggestedFollowUps = listOf("幫我拆解餐飲", "看看分期進度")
            ),
            messages = listOf(
                SpriteChatMessage(
                    id = "m1",
                    turnIndex = 1,
                    role = SpriteChatRole.USER,
                    text = "幫我拆解餐飲"
                ),
                SpriteChatMessage(
                    id = "m2",
                    turnIndex = 1,
                    role = SpriteChatRole.MODEL,
                    text = "美食充電共 NT$1,200。",
                    referencedRecordType = TargetRecordType.DAILY_EXPENSE,
                    referencedRecordId = "exp_1",
                    suggestedFollowUps = listOf("怎麼調整比較好？"),
                    isOffTopic = false
                )
            )
        )

    @Test
    fun `MIGRATION_14_15 creates sprite_daily_sessions preserving existing rows`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helperFactory = FrameworkSQLiteOpenHelperFactory()
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(null)
            .callback(object : SupportSQLiteOpenHelper.Callback(14) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS legacy_check (id TEXT PRIMARY KEY NOT NULL)")
                    db.execSQL("INSERT INTO legacy_check VALUES ('keep_me')")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        val db = helperFactory.create(config).writableDatabase
        LedgerDatabase.MIGRATION_14_15.migrate(db)

        db.query("SELECT id FROM legacy_check").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("keep_me", c.getString(0))
        }
        db.execSQL(
            "INSERT INTO sprite_daily_sessions VALUES ('guest', '2026-12-15', 3, '[]', 1000)"
        )
        db.query("SELECT ownerScope, dateKey, aiCallsUsed FROM sprite_daily_sessions WHERE ownerScope='guest'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("guest", c.getString(0))
            assertEquals("2026-12-15", c.getString(1))
            assertEquals(3, c.getInt(2))
        }
        db.close()
    }

    @Test
    fun `ownerScope isolates sessions and language change does not reset quota`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.spriteSessionDao()
            val aliceStore = RoomSpriteDailySessionStore(dao, ownerScope = "alice")
            val bobStore = RoomSpriteDailySessionStore(dao, ownerScope = "bob")

            aliceStore.saveSession(
                DailySpriteSessionSnapshot(
                    dateKey = "2026-12-15",
                    aiCallsUsedToday = 7,
                    threads = listOf(sampleThread("t1", "2026-12-15", "zh-TW"))
                )
            )

            // 不同帳號完全隔離
            val bobLoaded = bobStore.loadSession("2026-12-15")
            assertEquals(0, bobLoaded.aiCallsUsedToday)
            assertTrue(bobLoaded.threads.isEmpty())

            // 同帳號重載（無論目前 App 語系為何）保留額度、aliasLookup 與訊息
            val aliceLoaded = aliceStore.loadSession("2026-12-15")
            assertEquals(7, aliceLoaded.aiCallsUsedToday)
            assertEquals(1, aliceLoaded.threads.size)
            val thread = aliceLoaded.threads.first()
            assertEquals("D1", thread.aliasLookup.first().alias)
            assertEquals("exp_1", thread.aliasLookup.first().realRecordId)
            assertEquals("DIGEST_CONTENT", thread.digestSnapshot)
            assertEquals(listOf("幫我拆解餐飲", "看看分期進度"), thread.rootInsight.suggestedFollowUps)
            assertEquals(2, thread.messages.size)
            assertEquals("exp_1", thread.messages[1].referencedRecordId)

            // 跨午夜自動清理過期 dateKey 並重置額度
            val nextDay = aliceStore.loadSession("2026-12-16")
            assertEquals("2026-12-16", nextDay.dateKey)
            assertEquals(0, nextDay.aiCallsUsedToday)
            assertTrue(nextDay.threads.isEmpty())
        } finally {
            db.close()
        }
    }
}
