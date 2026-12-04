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
    fun migration17To18CreatesNeutralCaptureTableWithoutDomainForeignKeys() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(17) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val db = helper.writableDatabase
            db.setForeignKeyConstraintsEnabled(true)
            MIGRATION_17_18.migrate(db)

            val columns = mutableSetOf<String>()
            db.query("PRAGMA table_info(captures)").use { cursor ->
                while (cursor.moveToNext()) columns += cursor.getString(cursor.getColumnIndexOrThrow("name"))
            }
            assertTrue(columns.containsAll(setOf(
                "id", "captureMethod", "title", "content", "sourceUri", "sourceLabel",
                "capturedAt", "sourceTimestamp", "contentHash", "dedupeKey", "triageStatus",
                "suggestedType", "suggestionReason", "suggestionConfidence", "confirmedType",
                "promotedEntityType", "promotedEntityId", "reviewedAt", "updatedAt"
            )))

            db.query("PRAGMA foreign_key_list(captures)").use { cursor ->
                assertFalse("Neutral captures must not be owned by a specific domain entity.", cursor.moveToFirst())
            }

            val indexes = mutableSetOf<String>()
            db.query("PRAGMA index_list(captures)").use { cursor ->
                while (cursor.moveToNext()) indexes += cursor.getString(cursor.getColumnIndexOrThrow("name"))
            }
            assertTrue(indexes.containsAll(setOf(
                "index_captures_capturedAt",
                "index_captures_triageStatus",
                "index_captures_contentHash",
                "index_captures_dedupeKey"
            )))

            db.execSQL("""INSERT INTO captures (
                id, captureMethod, title, content, sourceUri, sourceLabel, capturedAt, sourceTimestamp,
                contentHash, dedupeKey, triageStatus, suggestedType, suggestionReason, suggestionConfidence,
                confirmedType, promotedEntityType, promotedEntityId, reviewedAt, updatedAt
            ) VALUES (
                'capture-1', 'SHARED_TEXT', 'A product page', 'A product is mentioned but not classified.',
                'https://example.test/product', 'Android share', 10, NULL,
                'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
                'bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb',
                'UNREVIEWED', NULL, NULL, NULL, NULL, NULL, NULL, NULL, 10
            )""")
            assertEquals(1, scalar(db, "SELECT COUNT(*) FROM captures"))
            assertEquals("UNREVIEWED", textScalar(db, "SELECT triageStatus FROM captures WHERE id = 'capture-1'"))
            assertEquals(0, scalar(db, "SELECT COUNT(*) FROM captures WHERE confirmedType IS NOT NULL"))

            var duplicateRejected = false
            try {
                db.execSQL("""INSERT INTO captures (
                    id, captureMethod, title, content, capturedAt, contentHash, dedupeKey, triageStatus, updatedAt
                ) VALUES (
                    'capture-2', 'MANUAL_NOTE', 'Duplicate', 'Duplicate content', 11,
                    'cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc',
                    'bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb',
                    'UNREVIEWED', 11
                )""")
            } catch (_: Exception) {
                duplicateRejected = true
            }
            assertTrue("The deduplication key must be unique.", duplicateRejected)
        } finally {
            helper.close()
        }
    }

    private fun scalar(db: SupportSQLiteDatabase, sql: String): Int =
        db.query(sql).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }

    private fun textScalar(db: SupportSQLiteDatabase, sql: String): String? =
        db.query(sql).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
}


    @Test
    fun migration18To19AddsExplicitUnclassifiedStateAndPreservesExistingRows() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(18) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val db = helper.writableDatabase
            db.execSQL("""CREATE TABLE captures (
                id TEXT NOT NULL PRIMARY KEY, captureMethod TEXT NOT NULL, title TEXT NOT NULL,
                content TEXT NOT NULL, sourceUri TEXT, sourceLabel TEXT, capturedAt INTEGER NOT NULL,
                sourceTimestamp INTEGER, contentHash TEXT NOT NULL, dedupeKey TEXT NOT NULL,
                triageStatus TEXT NOT NULL, suggestedType TEXT, suggestionReason TEXT,
                suggestionConfidence REAL, confirmedType TEXT, promotedEntityType TEXT,
                promotedEntityId TEXT, reviewedAt INTEGER, updatedAt INTEGER NOT NULL
            )""")
            db.execSQL("""INSERT INTO captures (
                id, captureMethod, title, content, capturedAt, contentHash, dedupeKey, triageStatus, updatedAt
            ) VALUES (
                'legacy-capture', 'MANUAL_NOTE', 'Existing note', 'Preserve this content', 10,
                'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
                'bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb',
                'UNREVIEWED', 10
            )""")

            MIGRATION_18_19.migrate(db)

            assertEquals("UNCLASSIFIED", textScalar(db, "SELECT classificationState FROM captures WHERE id = 'legacy-capture'"))
            val indexes = mutableSetOf<String>()
            db.query("PRAGMA index_list(captures)").use { cursor ->
                while (cursor.moveToNext()) indexes += cursor.getString(cursor.getColumnIndexOrThrow("name"))
            }
            assertTrue(indexes.contains("index_captures_classificationState"))
        } finally {
            helper.close()
        }
    }
