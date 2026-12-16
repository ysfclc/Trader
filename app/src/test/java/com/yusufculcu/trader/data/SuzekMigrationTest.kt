package com.yusufculcu.trader.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SuzekMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun migration17To18CreatesSuzekGraphAndPreservesExistingRows() {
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
            MIGRATION_7_8.migrate(db)
            db.execSQL("INSERT INTO organizations (id, canonicalName, websiteUrl, domain, country, city, industry, notes, createdAt, updatedAt) VALUES ('org', 'Acme', NULL, NULL, NULL, NULL, NULL, NULL, 1, 2)")
            MIGRATION_17_18.migrate(db)
            // Existing data preserved.
            assertEquals(1, scalar(db, "SELECT COUNT(*) FROM organizations"))
            // All SUZEK tables exist and start empty.
            val tables = listOf(
                "suzek_entities", "suzek_entity_roles", "suzek_observations", "suzek_claims",
                "suzek_relationships", "suzek_needs", "suzek_capabilities", "suzek_offers",
                "suzek_matches", "suzek_match_decisions", "suzek_opportunities",
                "suzek_introductions", "suzek_deals", "suzek_fee_agreements",
                "suzek_commission_events", "suzek_agent_messages", "suzek_graph_events",
                "suzek_source_instances", "suzek_missing_side_tasks"
            )
            tables.forEach { table ->
                assertEquals(table, 0, scalar(db, "SELECT COUNT(*) FROM $table"))
            }
            // Running the migration again is harmless because tables use IF NOT EXISTS.
            MIGRATION_17_18.migrate(db)
            assertEquals(1, scalar(db, "SELECT COUNT(*) FROM organizations"))
            // Unique idempotency on agent messages.
            db.execSQL("INSERT INTO suzek_agent_messages (id, direction, messageType, operationId, taskId, runId, schemaVersion, actorId, scope, idempotencyKey, payloadJson, payloadHash, evidenceRefsJson, status, createdAt) VALUES ('m1', 'INBOX', 'observation.created', 'op', 'task', 'run', 1, 'zara', 'suzek', 'key-1', '{}', 'hash', '[]', 'PENDING', 1)")
            var duplicateRejected = false
            try {
                db.execSQL("INSERT INTO suzek_agent_messages (id, direction, messageType, operationId, taskId, runId, schemaVersion, actorId, scope, idempotencyKey, payloadJson, payloadHash, evidenceRefsJson, status, createdAt) VALUES ('m2', 'INBOX', 'observation.created', 'op', 'task', 'run', 1, 'zara', 'suzek', 'key-1', '{}', 'hash', '[]', 'PENDING', 2)")
            } catch (_: Exception) {
                duplicateRejected = true
            }
            assertTrue(duplicateRejected)
        } finally {
            helper.close()
        }
    }

    private fun scalar(db: SupportSQLiteDatabase, sql: String): Int {
        db.query(sql).use { cursor ->
            assertTrue(cursor.moveToFirst())
            return cursor.getInt(0)
        }
    }
}
