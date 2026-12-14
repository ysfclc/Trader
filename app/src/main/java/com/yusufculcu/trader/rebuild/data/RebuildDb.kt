package com.yusufculcu.trader.rebuild.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Rebuild typed data model, native. NEW database file trader_rebuild.db.
 * Old Trader database trader.db is left completely untouched by milestone 0.
 * Import with review report is milestone 1. No fake records are seeded.
 */
@Entity(tableName = "rb_entities")
data class RbEntity(
    @PrimaryKey val id: String, val kind: String, val name: String,
    val aliases: String = "", val channels: String = "", val provenance: String,
    val consentState: String = "unknown", val firstSource: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
)
@Entity(tableName = "rb_looking")
data class RbLooking(
    @PrimaryKey val id: String, val entityId: String, val category: String,
    val customLabel: String? = null, val title: String, val fieldsJson: String = "{}",
    val terms: String = "", val status: String = "open", val provenance: String,
    val explicitIntent: Boolean = false, val consentToIntroduce: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
)
@Entity(tableName = "rb_offering")
data class RbOffering(
    @PrimaryKey val id: String, val entityId: String, val category: String,
    val customLabel: String? = null, val title: String, val fieldsJson: String = "{}",
    val capacity: String = "", val commissionShape: String = "", val status: String = "open",
    val provenance: String, val explicitIntent: Boolean = false,
    val consentToIntroduce: Boolean = false, val firstSource: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
)
@Entity(tableName = "rb_claims")
data class RbClaim(
    @PrimaryKey val id: String, val subjectId: String, val angle: String = "",
    val kind: String, // STATED, INFERRED_STRUCTURAL, UNKNOWN
    val text: String, val source: String, val observedAtMs: Long = System.currentTimeMillis(),
)
@Entity(tableName = "rb_evidence")
data class RbEvidence(
    @PrimaryKey val id: String, val subjectId: String, val kind: String,
    val uriOrText: String, val source: String, val verifiedHow: String = "unverified",
    val capturedAtMs: Long = System.currentTimeMillis(),
)
@Entity(tableName = "rb_matches")
data class RbMatch(
    @PrimaryKey val id: String, val lookingId: String, val offeringId: String,
    val scoreTotal: Int, val scoreBreakdown: String, val confidence: Int,
    val missingSide: String = "", val blockers: String = "", val owner: String = "local",
    val nextAction: String = "", val state: String = "proposed", // proposed pursued rejected disqualified tombstoned
    val createdAtMs: Long = System.currentTimeMillis(),
)
@Entity(tableName = "rb_conversations")
data class RbConversation(
    @PrimaryKey val id: String, val entityId: String, val channel: String,
    val threadRef: String = "", val lastReplyAtMs: Long? = null,
    val repliesCheckedAtMs: Long? = null, val state: String = "open",
)
@Entity(tableName = "rb_deals")
data class RbDeal(
    @PrimaryKey val id: String, val matchId: String, val introductionConsent: Boolean = false,
    val termsAgreed: String = "", val commissionAgreedBeforeIntroduction: String = "",
    val repeatProtection: String = "", val moneyState: String = "none",
)
@Entity(tableName = "rb_runs")
data class RbRun(
    @PrimaryKey val id: String, val goal: String, val state: String = "QUEUED",
    val owner: String = "local", val blocker: String = "", val result: String = "",
    val heartbeatAtMs: Long = System.currentTimeMillis(), val leaseMs: Long = 120_000,
    val attempts: Int = 0, val modelPerStage: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val goalType: String = "GENERAL", val steerNotes: String = "",
    val currentStep: Int = 0, val updatedAtMs: Long = System.currentTimeMillis(),
)
@Entity(tableName = "rb_run_steps")
data class RbRunStep(
    @PrimaryKey val id: String, val runId: String, val stepIndex: Int,
    val kind: String, val title: String, val tool: String = "",
    val state: String = "queued", // queued running waiting_yusuf waiting_approval paused blocked done failed skipped
    val detail: String = "", val manifest: String = "", val stageMode: String = "",
    val modelId: String = "", val outputSchema: String = "",
    val createdAtMs: Long = System.currentTimeMillis(), val updatedAtMs: Long = System.currentTimeMillis(),
)
@Entity(tableName = "rb_proposals")
data class RbProposal(
    @PrimaryKey val id: String, val runId: String, val type: String, // EVIDENCE LOOKING OFFERING
    val title: String, val category: String = "TRADE", val fieldsJson: String = "{}",
    val source: String, val provenance: String, val state: String = "pending", // pending approved rejected quarantined
    val reason: String = "", val createdAtMs: Long = System.currentTimeMillis(),
)
@Entity(tableName = "rb_approvals")
data class RbApproval(
    @PrimaryKey val id: String, val recipient: String, val channel: String, val sender: String,
    val subject: String? = null, val body: String, val payloadHash: String,
    val version: Int = 1, val timingChoice: String = "SCHEDULE_NEXT_WORK_WINDOW",
    val decision: String = "pending", val executionRoute: String = "none",
    val readbackResult: String = "", val createdAtMs: Long = System.currentTimeMillis(),
)
@Entity(tableName = "rb_responsibilities")
data class RbResponsibility(
    @PrimaryKey val id: String, val title: String, val scope: String,
    val cadence: String, val orderIndex: Int, val paused: Boolean = false,
    val nightAllowed: Boolean = false, val quietHours: String = "",
    val lastRunAtMs: Long? = null, val nextRunAtMs: Long? = null, val blocker: String = "",
)

@Entity(tableName = "rb_import_reviews")
data class RbImportReview(
    @PrimaryKey val id: String, val batchId: String, val kind: String, // review, quarantined, left_behind, duplicate
    val sourceRef: String, val reason: String, val payload: String = "",
    val state: String = "open", val createdAtMs: Long = System.currentTimeMillis(),
)
@Entity(tableName = "rb_import_batches")
data class RbImportBatch(
    @PrimaryKey val id: String, val packageId: String, val sourceLabel: String,
    val reportJson: String, val committedAtMs: Long = System.currentTimeMillis(),
)

@Dao interface RbDao {
    @Query("SELECT * FROM rb_entities ORDER BY createdAtMs DESC") fun entities(): Flow<List<RbEntity>>
    @Query("SELECT * FROM rb_looking ORDER BY createdAtMs DESC") fun looking(): Flow<List<RbLooking>>
    @Query("SELECT * FROM rb_offering ORDER BY createdAtMs DESC") fun offering(): Flow<List<RbOffering>>
    @Query("SELECT * FROM rb_matches ORDER BY scoreTotal DESC") fun matches(): Flow<List<RbMatch>>
    @Query("SELECT * FROM rb_conversations ORDER BY lastReplyAtMs DESC") fun conversations(): Flow<List<RbConversation>>
    @Query("SELECT * FROM rb_runs ORDER BY createdAtMs DESC") fun runs(): Flow<List<RbRun>>
    @Query("SELECT * FROM rb_approvals WHERE decision='pending' ORDER BY createdAtMs DESC") fun pendingApprovals(): Flow<List<RbApproval>>
    @Query("SELECT * FROM rb_responsibilities ORDER BY orderIndex ASC") fun responsibilities(): Flow<List<RbResponsibility>>
    @Query("SELECT COUNT(*) FROM rb_entities") fun entityCount(): Flow<Int>
    @Query("SELECT * FROM rb_claims ORDER BY observedAtMs DESC") fun claims(): Flow<List<RbClaim>>
    @Query("SELECT * FROM rb_evidence ORDER BY capturedAtMs DESC") fun evidence(): Flow<List<RbEvidence>>
    @Query("SELECT * FROM rb_deals") fun deals(): Flow<List<RbDeal>>
    @Query("SELECT * FROM rb_approvals ORDER BY createdAtMs DESC") fun approvals(): Flow<List<RbApproval>>
    @Query("SELECT * FROM rb_import_reviews ORDER BY createdAtMs DESC") fun importReviews(): Flow<List<RbImportReview>>
    @Query("SELECT * FROM rb_import_batches ORDER BY committedAtMs DESC") fun importBatches(): Flow<List<RbImportBatch>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertEntityIgnore(e: RbEntity): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertLookingIgnore(l: RbLooking): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertOfferingIgnore(o: RbOffering): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertClaimIgnore(c: RbClaim): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertEvidenceIgnore(e: RbEvidence): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertMatchIgnore(m: RbMatch): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertConversationIgnore(c: RbConversation): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertApprovalIgnore(a: RbApproval): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertDealIgnore(d: RbDeal): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertReviewIgnore(r: RbImportReview): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertBatchIgnore(b: RbImportBatch): Long
    @Query("SELECT COUNT(*) FROM rb_entities") suspend fun entityTotal(): Int
    @Query("SELECT COUNT(*) FROM rb_looking") suspend fun lookingTotal(): Int
    @Query("SELECT COUNT(*) FROM rb_offering") suspend fun offeringTotal(): Int
    @Query("SELECT COUNT(*) FROM rb_matches") suspend fun matchTotal(): Int
    @Query("SELECT id FROM rb_entities") suspend fun entityIds(): List<String>
    @Query("SELECT name FROM rb_entities") suspend fun entityNames(): List<String>
    @Query("SELECT id FROM rb_looking") suspend fun lookingIds(): List<String>
    @Query("SELECT id FROM rb_offering") suspend fun offeringIds(): List<String>
    @Query("SELECT id FROM rb_matches") suspend fun matchIds(): List<String>
    @Insert suspend fun insertRun(run: RbRun)
    @Insert suspend fun insertEntity(e: RbEntity)
    @Insert suspend fun insertLooking(l: RbLooking)
    @Insert suspend fun insertOffering(o: RbOffering)
    @Insert suspend fun insertMatch(m: RbMatch)
    @Update suspend fun updateMatch(m: RbMatch)
    @Update suspend fun updateRun(r: RbRun)
    @Query("SELECT * FROM rb_runs WHERE id=:id") suspend fun runById(id: String): RbRun?
    @Query("SELECT * FROM rb_run_steps ORDER BY runId, stepIndex ASC") fun runSteps(): Flow<List<RbRunStep>>
    @Query("SELECT * FROM rb_run_steps WHERE runId=:runId ORDER BY stepIndex ASC") suspend fun stepsForRun(runId: String): List<RbRunStep>
    @Query("SELECT * FROM rb_proposals ORDER BY createdAtMs DESC") fun proposals(): Flow<List<RbProposal>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertStepIgnore(s: RbRunStep): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertProposalIgnore(p: RbProposal): Long
    @Update suspend fun updateStep(s: RbRunStep)
    @Update suspend fun updateProposal(p: RbProposal)
    @Query("SELECT * FROM rb_evidence WHERE subjectId=:subjectId ORDER BY capturedAtMs DESC") suspend fun evidenceFor(subjectId: String): List<RbEvidence>
}

@Database(
    entities = [RbEntity::class, RbLooking::class, RbOffering::class, RbClaim::class,
        RbEvidence::class, RbMatch::class, RbConversation::class, RbDeal::class,
        RbRun::class, RbApproval::class, RbResponsibility::class,
        RbImportReview::class, RbImportBatch::class, RbRunStep::class, RbProposal::class],
    version = 3, exportSchema = false,
)
abstract class RebuildDatabase : RoomDatabase() { abstract fun dao(): RbDao }

object RebuildDb {
    const val FILE_NAME = "trader_rebuild.db" // old trader.db untouched
    val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS rb_import_reviews (id TEXT NOT NULL PRIMARY KEY, batchId TEXT NOT NULL, kind TEXT NOT NULL, sourceRef TEXT NOT NULL, reason TEXT NOT NULL, payload TEXT NOT NULL, state TEXT NOT NULL, createdAtMs INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS rb_import_batches (id TEXT NOT NULL PRIMARY KEY, packageId TEXT NOT NULL, sourceLabel TEXT NOT NULL, reportJson TEXT NOT NULL, committedAtMs INTEGER NOT NULL)")
        }
    }
    val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE rb_runs ADD COLUMN goalType TEXT NOT NULL DEFAULT 'GENERAL'")
            db.execSQL("ALTER TABLE rb_runs ADD COLUMN steerNotes TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE rb_runs ADD COLUMN currentStep INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE rb_runs ADD COLUMN updatedAtMs INTEGER NOT NULL DEFAULT 0")
            db.execSQL("CREATE TABLE IF NOT EXISTS rb_run_steps (id TEXT NOT NULL PRIMARY KEY, runId TEXT NOT NULL, stepIndex INTEGER NOT NULL, kind TEXT NOT NULL, title TEXT NOT NULL, tool TEXT NOT NULL, state TEXT NOT NULL, detail TEXT NOT NULL, manifest TEXT NOT NULL, stageMode TEXT NOT NULL, modelId TEXT NOT NULL, outputSchema TEXT NOT NULL, createdAtMs INTEGER NOT NULL, updatedAtMs INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS rb_proposals (id TEXT NOT NULL PRIMARY KEY, runId TEXT NOT NULL, type TEXT NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, fieldsJson TEXT NOT NULL, source TEXT NOT NULL, provenance TEXT NOT NULL, state TEXT NOT NULL, reason TEXT NOT NULL, createdAtMs INTEGER NOT NULL)")
        }
    }
}
