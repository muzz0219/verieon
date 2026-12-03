package com.mozammil.verieon.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.mozammil.verieon.data.local.LyricsEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Room v8 → v9 migration (lyrics providers + romanization):
 * the `romanized` column is re-added and `attribution` is added,
 * both as plain ADD COLUMN — every existing row must survive
 * with its lyrics, translations and provider intact.
 *
 * The test builds a real v1 database with the shipped migrations
 * (1_2 → 7_8), inserts a v8 lyrics row + a liked-track row,
 * runs MIGRATION_8_9, then opens the file with Room itself — so
 * Room's own schema validation (not just the SQL) proves the
 * migrated schema matches the v9 entity exactly.
 *
 * Renumbered at merge time (1 Dec 2026): the lyrics columns were
 * MIGRATION_6_7 on the lyrics branch, but the merged tree was
 * already at v8 (Echo Connect's 7_8), so they ship as 8_9.
 */
@RunWith(RobolectricTestRunner::class)
class LyricsMigrationTest {

    private val dbName = "migration-test-lyrics.db"
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(dbName)
    }

    private fun openHelper(): SupportSQLiteOpenHelper {
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {}
                override fun onUpgrade(
                    db: androidx.sqlite.db.SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int,
                ) {}
            })
            .build()
        return FrameworkSQLiteOpenHelperFactory().create(config)
    }

    @Test
    fun v8ToV9KeepsEveryRowAndRoomOpensIt() = runBlocking {
        // --- Build a v6 database with the shipped migrations. ---
        val helper = openHelper()
        val db = helper.writableDatabase
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `recent_searches` (" +
                "`query` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, " +
                "PRIMARY KEY(`query`))",
        )
        db.version = 1
        AppDatabase.MIGRATION_1_2.migrate(db); db.version = 2
        AppDatabase.MIGRATION_2_3.migrate(db); db.version = 3
        AppDatabase.MIGRATION_3_4.migrate(db); db.version = 4
        AppDatabase.MIGRATION_4_5.migrate(db); db.version = 5
        AppDatabase.MIGRATION_5_6.migrate(db); db.version = 6
        AppDatabase.MIGRATION_6_7.migrate(db); db.version = 7
        AppDatabase.MIGRATION_7_8.migrate(db); db.version = 8

        // A v8 lyrics row (no romanized/attribution columns yet)
        // plus a liked-track row in another table.
        db.execSQL(
            "INSERT INTO `lyrics` (`videoId`, `syncedLrc`, `plainText`, " +
                "`translatedHi`, `translatedEn`, `provider`, `fetchedAt`) " +
                "VALUES ('vid1', '[00:01.00] First line', NULL, " +
                "'पहली पंक्ति', 'First line', 'lrclib', 1700000000000)",
        )
        db.execSQL(
            "INSERT INTO `liked_tracks` (`videoId`, `title`, `artist`, " +
                "`likedAt`) VALUES ('vid9', 'Liked Song', 'Singer', 1700000000000)",
        )

        // --- Run the migration under test. ---
        AppDatabase.MIGRATION_8_9.migrate(db)
        db.version = 9

        // New columns exist and are NULL; the old row is intact.
        db.query("SELECT `videoId`, `syncedLrc`, `translatedHi`, `translatedEn`, `provider`, `romanized`, `attribution` FROM `lyrics` WHERE `videoId` = 'vid1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("vid1", cursor.getString(0))
            assertEquals("[00:01.00] First line", cursor.getString(1))
            assertEquals("पहली पंक्ति", cursor.getString(2))
            assertEquals("First line", cursor.getString(3))
            assertEquals("lrclib", cursor.getString(4))
            assertTrue(cursor.isNull(5))
            assertTrue(cursor.isNull(6))
            assertEquals(7, cursor.columnCount)
        }
        db.query("SELECT COUNT(*) FROM `liked_tracks`").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getLong(0))
        }
        db.close()
        helper.close()

        // --- Room itself opens the migrated file and validates v9. ---
        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8,
                AppDatabase.MIGRATION_8_9,
                AppDatabase.MIGRATION_9_10,
            )
            .build()
        val row = roomDb.lyricsDao().get("vid1")
        assertEquals("vid1", row?.videoId)
        assertEquals("lrclib", row?.provider)
        assertEquals("First line", row?.translatedEn)
        assertNull(row?.romanized)
        assertNull(row?.attribution)

        // A v9 row round-trips with romanized + attribution set.
        roomDb.lyricsDao().insert(
            LyricsEntity(
                videoId = "vid2",
                syncedLrc = "[00:01.00] Привет",
                plainText = null,
                translatedHi = null,
                translatedEn = null,
                romanized = "Privet",
                provider = "kugou",
                attribution = "Lyrics from Unison · submitted by boidu (unison.betterlyrics.org/song/vid2)",
                fetchedAt = 1700000000001,
            ),
        )
        val row2 = roomDb.lyricsDao().get("vid2")
        assertEquals("Privet", row2?.romanized)
        assertEquals("kugou", row2?.provider)
        assertTrue(row2?.attribution?.contains("boidu") == true)
        roomDb.close()
    }
}
