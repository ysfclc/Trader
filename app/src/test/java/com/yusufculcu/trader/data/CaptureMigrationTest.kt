package com.yusufculcu.trader.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CaptureMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun migration19To20CreatesNeutralCaptureTableForProfileSchema19() {
        val helper = helperForVersion(19)
        try {
            val db = helper.writableDatabase
            db.setForeignKeyConstraintsEnabled(true)

            MIGRATION_19_20.migrate(db)

            val columns = columns(db, "captures")
            assertTrue(columns.containsAll(setOf(
                "id", "captureMethod", "title", "content", "sourceUri", "sourceLabel",
                "capturedAt", "sourceTimestamp", "contentHash", "dedupeKey", "triageStatus",
                "classificationState", "suggestedType", "suggestionReason", "suggestionConfidence",
                "confirmedType", "promotedEntityType", "promotedEntityId", "reviewedAt", "updatedAt"
            )))
            assertTrue(tableExists(db, "organization_person_facts"))

            db.query("PRAGMA foreign_key_list(captures)").use { cursor ->
                assertFalse("Neutral captures must not be owned by a specific domain entity.", cursor.moveToFirst())
            }

            val indexes = indexes(db, "captures")
            assertTrue(indexes.containsAll(setOf(
                "index_captures_capturedAt",
                "index_captures_triageStatus",
                "index_captures_classificationState",
                "index_captures_contentHash",
                "index_captures_dedupeKey"
            )))
        } finally {
            helper.close()
        }
    }

    @Test
    fun migration19To20PreservesCaptureSchema19RowsAndAddsMissingPersonFacts() {
        val helper = helperForVersion(19)
        try {
            val db = helper.writableDatabase
            db.execSQL("""CREATE TABLE captures (
                id TEXT NOT NULL PRIMARY KEY,
                captureMethod TEXT NOT NULL,
                title TEXT NOT NULL,
                content TEXT NOT NULL,
                sourceUri TEXT,
                sourceLabel TEXT,
                capturedAt INTEGER NOT NULL,
                sourceTimestamp INTEGER,
                contentHash TEXT NOT NULL,
                dedupeKey TEXT NOT NULL,
                triageStatus TEXT NOT NULL,
                classificationState TEXT NOT NULL DEFAULT 'UNCLASSIFIED',
                suggestedType TEXT,
                suggestionReason TEXT,
                suggestionConfidence REAL,
                confirmedType TEXT,
                promotedEntityType TEXT,
                promotedEntityId TEXT,
                reviewedAt INTEGER,
                updatedAt INTEGER NOT NULL
            )""")
            db.execSQL("""INSERT INTO captures (
                id, captureMethod, title, content, sourceUri, capturedAt, contentHash,
                dedupeKey, triageStatus, classificationState, updatedAt
            ) VALUES (
                'legacy-capture', 'MANUAL_NOTE', 'Existing note', 'Preserve this content',
                'https://example.test/note', 10,
                'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
                'bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb',
                'UNREVIEWED', 'UNCLASSIFIED', 10
            )""")

            MIGRATION_19_20.migrate(db)

            assertEquals(1, scalar(db, "SELECT COUNT(*) FROM captures"))
            assertEquals("Preserve this content", textScalar(db, "SELECT content FROM captures WHERE id = 'legacy-capture'"))
            assertEquals("UNCLASSIFIED", textScalar(db, "SELECT classificationState FROM captures WHERE id = 'legacy-capture'"))
            assertTrue(tableExists(db, "organization_person_facts"))
            assertTrue(indexes(db, "captures").contains("index_captures_dedupeKey"))
        } finally {
            helper.close()
        }
    }

    private fun helperForVersion(version: Int) =
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

    private fun columns(db: SupportSQLiteDatabase, table: String): Set<String> =
        buildSet {
            db.query("PRAGMA table_info($table)").use { cursor ->
                while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("name")))
            }
        }

    private fun indexes(db: SupportSQLiteDatabase, table: String): Set<String> =
        buildSet {
            db.query("PRAGMA index_list($table)").use { cursor ->
                while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("name")))
            }
        }

    private fun tableExists(db: SupportSQLiteDatabase, table: String): Boolean =
        db.query("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?", arrayOf(table)).use { it.moveToFirst() }

    private fun scalar(db: SupportSQLiteDatabase, sql: String): Int =
        db.query(sql).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }

    private fun textScalar(db: SupportSQLiteDatabase, sql: String): String? =
        db.query(sql).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
}
