package com.yusufculcu.trader.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.yusufculcu.trader.agent.AgentCard
import com.yusufculcu.trader.agent.AgentEffectClass
import com.yusufculcu.trader.agent.AgentRunState
import com.yusufculcu.trader.agent.AgentRunStatus
import com.yusufculcu.trader.agent.AgentStepRecord
import com.yusufculcu.trader.agent.AgentStepStatus
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AgentJournalMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun migration18To19CreatesAgentJournalAndPreservesExistingRows() {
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
            db.setForeignKeyConstraintsEnabled(true)
            db.execSQL("CREATE TABLE marker (id TEXT PRIMARY KEY, value TEXT)")
            db.execSQL("INSERT INTO marker VALUES ('keep', 'existing data')")
            MIGRATION_18_19.migrate(db)
            assertEquals(1, scalar(db, "SELECT COUNT(*) FROM marker"))
            listOf("agent_runs", "agent_steps", "agent_cards", "agent_responsibilities").forEach { table ->
                assertEquals(table, 0, scalar(db, "SELECT COUNT(*) FROM $table"))
            }
            // Idempotent: IF NOT EXISTS everywhere.
            MIGRATION_18_19.migrate(db)
            assertEquals(1, scalar(db, "SELECT COUNT(*) FROM marker"))
            // Foreign keys hold: a step without its run is rejected.
            var rejected = false
            try {
                db.execSQL(
                    "INSERT INTO agent_steps (id, runId, stepIndex, toolId, argsJson, why, status, effectClass, " +
                        "resultSummary, observationSummary, cardIdsJson, error, startedAt) VALUES " +
                        "('s1', 'missing-run', 0, 'web.search', '{}', '', 'PROPOSED', 'READ_ONLY', '', '', '[]', '', 1)"
                )
            } catch (_: Exception) {
                rejected = true
            }
            assertTrue(rejected)
        } finally {
            helper.close()
        }
    }

    @Test
    fun journalRoundTripsAndBackupSnapshotV15PreservesAgentRows() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val journal = RoomAgentJournal(database)
            val run = AgentRunState(
                id = "run-1", goal = "Find heel producers",
                status = AgentRunStatus.WAITING_APPROVAL, stepCount = 2,
                modelId = "qwen3-0.6b", createdAt = 10, updatedAt = 20
            )
            journal.createRun(run)
            journal.appendStep(
                AgentStepRecord(
                    id = "step-1", runId = "run-1", index = 0, toolId = "app.click",
                    argsJson = """{"ref":"e1","_label":"Send"}""",
                    status = AgentStepStatus.AWAITING_APPROVAL,
                    effectClass = AgentEffectClass.EXTERNAL_COMMIT,
                    approvalHash = "a".repeat(64),
                    approvalPayload = "Exact payload:\nHello",
                    modelId = "qwen3-0.6b", startedAt = 11
                )
            )
            journal.addCards(
                "run-1",
                listOf(
                    AgentCard(
                        "card:1", "SEARCH_RESULT", "Producer", "States capacity.",
                        "https://example.com", "search", AgentCard.CLAIM_STATED, 12
                    )
                ),
                mapOf("card:1" to "raw page text kept outside the model")
            )
            assertEquals(run, journal.runById("run-1"))
            assertEquals("a".repeat(64), journal.stepsForRun("run-1").first().approvalHash)
            assertEquals("card:1", journal.cardsForRun("run-1").first().id)
            assertEquals(
                "raw page text kept outside the model",
                database.agentCardDao().getById("card:1")!!.rawContent
            )

            // Encrypted backup round-trip at snapshot v15 / schema 19.
            val backup = TraderBackupManager(database)
            val output = ByteArrayOutputStream()
            backup.exportEncrypted(output, "correct horse battery".toCharArray())
            val restored = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                TraderBackupManager(restored).restoreEncrypted(
                    ByteArrayInputStream(output.toByteArray()),
                    "correct horse battery".toCharArray()
                )
                val restoredJournal = RoomAgentJournal(restored)
                assertEquals(run, restoredJournal.runById("run-1"))
                assertEquals(1, restoredJournal.stepsForRun("run-1").size)
                assertEquals(1, restoredJournal.cardsForRun("run-1").size)
            } finally {
                restored.close()
            }
        } finally {
            database.close()
        }
    }

    @Test
    fun oldSnapshotWithoutAgentArraysStillDecodes() {
        val database = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            // Minimal schema-18 / format-14 snapshot: agent arrays absent.
            val root = JSONObject()
                .put("formatVersion", 14)
                .put("databaseSchemaVersion", 18)
            listOf(
                "problems", "planSteps", "activityEvents", "evidence", "opportunities",
                "workflowRuns", "workflowSteps", "workflowEvents", "discoverySources",
                "proofAssets", "discoveryStrategies", "discoveryRuns", "sourceRuns",
                "discoveryDocuments", "organizations", "organizationSources",
                "organizationClaims", "organizationPeople", "organizationPersonAliases",
                "organizationPersonIdentityDecisions", "buyerRequirements",
                "buyerRequirementItems", "buyerRequirementEvidence", "supplierOffers",
                "supplierOfferItems", "supplierOfferEvidence", "sourcingReviews",
                "businessActivityEvents", "products", "productEvidence", "fitAssessments",
                "fitAssessmentEvidence", "fitAssessmentOverrides", "suzekEntities",
                "suzekEntityRoles", "suzekObservations", "suzekClaims", "suzekRelationships",
                "suzekNeeds", "suzekCapabilities", "suzekOffers", "suzekMatches",
                "suzekMatchDecisions", "suzekOpportunities", "suzekIntroductions",
                "suzekDeals", "suzekFeeAgreements", "suzekCommissionEvents",
                "suzekAgentMessages", "suzekGraphEvents", "suzekSourceInstances",
                "suzekMissingSideTasks"
            ).forEach { root.put(it, org.json.JSONArray()) }
            val snapshot = TraderBackupManager(database).decodeSnapshot(root.toString())
            assertTrue(snapshot.agentRuns.isEmpty())
            assertTrue(snapshot.agentSteps.isEmpty())
            assertTrue(snapshot.agentCards.isEmpty())
            assertTrue(snapshot.agentResponsibilities.isEmpty())
        } finally {
            database.close()
        }
    }

    private fun scalar(db: SupportSQLiteDatabase, sql: String): Int {
        db.query(sql).use { cursor ->
            assertTrue(cursor.moveToFirst())
            return cursor.getInt(0)
        }
    }
}
