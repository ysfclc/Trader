package com.yusufculcu.trader.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.yusufculcu.trader.agent.AgentCard
import com.yusufculcu.trader.agent.AgentEffectClass
import com.yusufculcu.trader.agent.AgentJournal
import com.yusufculcu.trader.agent.AgentResponsibility
import com.yusufculcu.trader.agent.AgentRunState
import com.yusufculcu.trader.agent.AgentRunStatus
import com.yusufculcu.trader.agent.AgentStepRecord
import com.yusufculcu.trader.agent.AgentStepStatus
import com.yusufculcu.trader.agent.AgentSurface
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray

/**
 * Durable agent journal, Room v19. One journal for every runtime: browser,
 * Android apps, search, SUZEK graph and frontier. Activity is grouped by run
 * and responsibility; conversation is not the task queue. Raw captured
 * content stays here in local storage, outside the model, paged by card id.
 */

@Entity(
    tableName = "agent_runs",
    indices = [Index(value = ["status"]), Index(value = ["updatedAt"])]
)
data class AgentRunEntity(
    @PrimaryKey val id: String,
    val goal: String,
    val status: String,
    val surface: String,
    val stepCount: Int,
    val maxSteps: Int,
    val modelId: String?,
    val recipientTimeZone: String?,
    val urgent: Boolean,
    val activeConversation: Boolean,
    val finalSummary: String,
    val blocker: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface AgentRunDao {
    @Query("SELECT * FROM agent_runs ORDER BY updatedAt DESC")
    suspend fun getAll(): List<AgentRunEntity>

    @Query("SELECT * FROM agent_runs ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<AgentRunEntity>>

    @Query("SELECT * FROM agent_runs WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AgentRunEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: AgentRunEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<AgentRunEntity>)

    @Update
    suspend fun update(row: AgentRunEntity)

    @Query("DELETE FROM agent_runs")
    suspend fun deleteAll()
}

@Entity(
    tableName = "agent_steps",
    foreignKeys = [ForeignKey(
        entity = AgentRunEntity::class, parentColumns = ["id"],
        childColumns = ["runId"], onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["runId", "stepIndex"]), Index(value = ["status"])]
)
data class AgentStepEntity(
    @PrimaryKey val id: String,
    val runId: String,
    val stepIndex: Int,
    val toolId: String,
    val argsJson: String,
    val why: String,
    val status: String,
    val effectClass: String,
    val approvalHash: String?,
    val approvalPayload: String?,
    val resultSummary: String,
    val observationSummary: String,
    val cardIdsJson: String,
    val modelId: String?,
    val error: String,
    val startedAt: Long,
    val finishedAt: Long?
)

@Dao
interface AgentStepDao {
    @Query("SELECT * FROM agent_steps ORDER BY runId ASC, stepIndex ASC")
    suspend fun getAll(): List<AgentStepEntity>

    @Query("SELECT * FROM agent_steps WHERE runId = :runId ORDER BY stepIndex ASC")
    suspend fun forRun(runId: String): List<AgentStepEntity>

    @Query("SELECT * FROM agent_steps WHERE runId = :runId ORDER BY stepIndex ASC")
    fun observeForRun(runId: String): Flow<List<AgentStepEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: AgentStepEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<AgentStepEntity>)

    @Update
    suspend fun update(row: AgentStepEntity)

    @Query("DELETE FROM agent_steps")
    suspend fun deleteAll()
}

@Entity(
    tableName = "agent_cards",
    foreignKeys = [ForeignKey(
        entity = AgentRunEntity::class, parentColumns = ["id"],
        childColumns = ["runId"], onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["runId"]), Index(value = ["kind"])]
)
data class AgentCardEntity(
    @PrimaryKey val id: String,
    val runId: String,
    val kind: String,
    val title: String,
    val summary: String,
    val sourceUrl: String?,
    val provenance: String,
    val claimClass: String,
    /** Raw captured content, capped. Never sent to the model whole. */
    val rawContent: String,
    val createdAt: Long
)

@Dao
interface AgentCardDao {
    @Query("SELECT * FROM agent_cards ORDER BY createdAt ASC")
    suspend fun getAll(): List<AgentCardEntity>

    @Query("SELECT * FROM agent_cards WHERE runId = :runId ORDER BY createdAt ASC")
    suspend fun forRun(runId: String): List<AgentCardEntity>

    @Query("SELECT * FROM agent_cards WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AgentCardEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(row: AgentCardEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<AgentCardEntity>)

    @Query("DELETE FROM agent_cards")
    suspend fun deleteAll()
}

@Entity(tableName = "agent_responsibilities", indices = [Index(value = ["enabled", "nextDueAt"])])
data class AgentResponsibilityEntity(
    @PrimaryKey val id: String,
    val title: String,
    val goal: String,
    val scope: String,
    val intervalMillis: Long,
    val readOnly: Boolean,
    val maxStepsPerRun: Int,
    val quietStartHour: Int,
    val quietEndHour: Int,
    val cooldownMillis: Long,
    val notifyPolicy: String,
    val enabled: Boolean,
    val lastRunAt: Long?,
    val nextDueAt: Long,
    val createdAt: Long
)

@Dao
interface AgentResponsibilityDao {
    @Query("SELECT * FROM agent_responsibilities ORDER BY createdAt ASC")
    suspend fun getAll(): List<AgentResponsibilityEntity>

    @Query("SELECT * FROM agent_responsibilities ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<AgentResponsibilityEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: AgentResponsibilityEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<AgentResponsibilityEntity>)

    @Query("DELETE FROM agent_responsibilities")
    suspend fun deleteAll()
}

/** Room v18 -> v19: additive agent journal tables only. Existing data untouched. */
val MIGRATION_18_19 = object : Migration(18, 19) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS agent_runs (id TEXT NOT NULL, goal TEXT NOT NULL, status TEXT NOT NULL, " +
                "surface TEXT NOT NULL, stepCount INTEGER NOT NULL, maxSteps INTEGER NOT NULL, modelId TEXT, " +
                "recipientTimeZone TEXT, urgent INTEGER NOT NULL, activeConversation INTEGER NOT NULL, " +
                "finalSummary TEXT NOT NULL, blocker TEXT NOT NULL, createdAt INTEGER NOT NULL, " +
                "updatedAt INTEGER NOT NULL, PRIMARY KEY(id))"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_agent_runs_status ON agent_runs (status)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_agent_runs_updatedAt ON agent_runs (updatedAt)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS agent_steps (id TEXT NOT NULL, runId TEXT NOT NULL, stepIndex INTEGER NOT NULL, " +
                "toolId TEXT NOT NULL, argsJson TEXT NOT NULL, why TEXT NOT NULL, status TEXT NOT NULL, " +
                "effectClass TEXT NOT NULL, approvalHash TEXT, approvalPayload TEXT, resultSummary TEXT NOT NULL, " +
                "observationSummary TEXT NOT NULL, cardIdsJson TEXT NOT NULL, modelId TEXT, error TEXT NOT NULL, " +
                "startedAt INTEGER NOT NULL, finishedAt INTEGER, PRIMARY KEY(id), " +
                "FOREIGN KEY(runId) REFERENCES agent_runs(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_agent_steps_runId_stepIndex ON agent_steps (runId, stepIndex)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_agent_steps_status ON agent_steps (status)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS agent_cards (id TEXT NOT NULL, runId TEXT NOT NULL, kind TEXT NOT NULL, " +
                "title TEXT NOT NULL, summary TEXT NOT NULL, sourceUrl TEXT, provenance TEXT NOT NULL, " +
                "claimClass TEXT NOT NULL, rawContent TEXT NOT NULL, createdAt INTEGER NOT NULL, PRIMARY KEY(id), " +
                "FOREIGN KEY(runId) REFERENCES agent_runs(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_agent_cards_runId ON agent_cards (runId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_agent_cards_kind ON agent_cards (kind)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS agent_responsibilities (id TEXT NOT NULL, title TEXT NOT NULL, goal TEXT NOT NULL, " +
                "scope TEXT NOT NULL, intervalMillis INTEGER NOT NULL, readOnly INTEGER NOT NULL, " +
                "maxStepsPerRun INTEGER NOT NULL, quietStartHour INTEGER NOT NULL, quietEndHour INTEGER NOT NULL, " +
                "cooldownMillis INTEGER NOT NULL, notifyPolicy TEXT NOT NULL, enabled INTEGER NOT NULL, " +
                "lastRunAt INTEGER, nextDueAt INTEGER NOT NULL, createdAt INTEGER NOT NULL, PRIMARY KEY(id))"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_agent_responsibilities_enabled_nextDueAt " +
                "ON agent_responsibilities (enabled, nextDueAt)"
        )
    }
}

class RoomAgentJournal(private val database: TraderDatabase) : AgentJournal {
    override suspend fun createRun(run: AgentRunState) = database.agentRunDao().insert(run.toEntity())
    override suspend fun updateRun(run: AgentRunState) = database.agentRunDao().update(run.toEntity())
    override suspend fun runById(id: String): AgentRunState? = database.agentRunDao().getById(id)?.toState()
    override suspend fun runs(): List<AgentRunState> = database.agentRunDao().getAll().map { it.toState() }
    override suspend fun appendStep(step: AgentStepRecord) = database.agentStepDao().insert(step.toEntity())
    override suspend fun updateStep(step: AgentStepRecord) = database.agentStepDao().update(step.toEntity())
    override suspend fun stepsForRun(runId: String): List<AgentStepRecord> =
        database.agentStepDao().forRun(runId).map { it.toRecord() }

    override suspend fun addCards(runId: String, cards: List<AgentCard>, rawContent: Map<String, String>) {
        cards.forEach { card ->
            database.agentCardDao().insert(
                AgentCardEntity(
                    id = card.id, runId = runId, kind = card.kind, title = card.title,
                    summary = card.summary, sourceUrl = card.sourceUrl, provenance = card.provenance,
                    claimClass = card.claimClass,
                    rawContent = (rawContent[card.id] ?: "").take(MAX_RAW_CARD_CHARS),
                    createdAt = card.createdAt
                )
            )
        }
    }

    override suspend fun cardsForRun(runId: String): List<AgentCard> =
        database.agentCardDao().forRun(runId).map { it.toCard() }

    override suspend fun saveResponsibility(responsibility: AgentResponsibility) =
        database.agentResponsibilityDao().upsert(responsibility.toEntity())

    override suspend fun responsibilities(): List<AgentResponsibility> =
        database.agentResponsibilityDao().getAll().map { it.toDomain() }

    companion object {
        const val MAX_RAW_CARD_CHARS = 20_000
    }
}

fun AgentRunState.toEntity() = AgentRunEntity(
    id, goal, status.name, surface.name, stepCount, maxSteps, modelId, recipientTimeZone,
    urgent, activeConversation, finalSummary, blocker, createdAt, updatedAt
)

fun AgentRunEntity.toState() = AgentRunState(
    id = id, goal = goal,
    status = runCatching { AgentRunStatus.valueOf(status) }.getOrDefault(AgentRunStatus.NEEDS_REVIEW),
    surface = runCatching { AgentSurface.valueOf(surface) }.getOrDefault(AgentSurface.NONE),
    stepCount = stepCount, maxSteps = maxSteps, modelId = modelId,
    recipientTimeZone = recipientTimeZone, urgent = urgent,
    activeConversation = activeConversation, finalSummary = finalSummary,
    blocker = blocker, createdAt = createdAt, updatedAt = updatedAt
)

fun AgentStepRecord.toEntity() = AgentStepEntity(
    id, runId, index, toolId, argsJson, why, status.name, effectClass.name,
    approvalHash, approvalPayload, resultSummary, observationSummary,
    JSONArray(cardIds).toString(), modelId, error, startedAt, finishedAt
)

fun AgentStepEntity.toRecord() = AgentStepRecord(
    id = id, runId = runId, index = stepIndex, toolId = toolId, argsJson = argsJson,
    why = why,
    status = runCatching { AgentStepStatus.valueOf(status) }.getOrDefault(AgentStepStatus.NEEDS_REVIEW),
    effectClass = runCatching { AgentEffectClass.valueOf(effectClass) }
        .getOrDefault(AgentEffectClass.EXTERNAL_COMMIT),
    approvalHash = approvalHash, approvalPayload = approvalPayload,
    resultSummary = resultSummary, observationSummary = observationSummary,
    cardIds = runCatching {
        val array = JSONArray(cardIdsJson)
        List(array.length()) { array.optString(it) }
    }.getOrDefault(emptyList()),
    modelId = modelId, error = error, startedAt = startedAt, finishedAt = finishedAt
)

fun AgentCardEntity.toCard() = AgentCard(
    id = id, kind = kind, title = title, summary = summary, sourceUrl = sourceUrl,
    provenance = provenance, claimClass = claimClass, createdAt = createdAt
)

fun AgentResponsibility.toEntity() = AgentResponsibilityEntity(
    id, title, goal, scope, intervalMillis, readOnly, maxStepsPerRun, quietStartHour,
    quietEndHour, cooldownMillis, notifyPolicy, enabled, lastRunAt, nextDueAt, createdAt
)

fun AgentResponsibilityEntity.toDomain() = AgentResponsibility(
    id = id, title = title, goal = goal, scope = scope, intervalMillis = intervalMillis,
    readOnly = readOnly, maxStepsPerRun = maxStepsPerRun, quietStartHour = quietStartHour,
    quietEndHour = quietEndHour, cooldownMillis = cooldownMillis, notifyPolicy = notifyPolicy,
    enabled = enabled, lastRunAt = lastRunAt, nextDueAt = nextDueAt, createdAt = createdAt
)
