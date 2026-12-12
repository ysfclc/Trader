package com.yusufculcu.trader.agent

import android.content.Context
import com.yusufculcu.trader.data.RoomAgentJournal
import com.yusufculcu.trader.data.SuzekRepository
import com.yusufculcu.trader.data.TraderDatabase
import com.yusufculcu.trader.ai.TraderModelStore
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * App-scoped operator: run ownership lives here, not in a screen, so
 * navigation cannot kill a pending approval. Activity is grouped by run and
 * responsibility with inspect, steer, approve, pause, takeover and stop.
 * Conversation is not the task queue; each goal is a durable run.
 */
class AgentOperatorController(
    private val context: Context,
    database: TraderDatabase,
    suzekRepository: SuzekRepository,
    modelStore: TraderModelStore
) {
    data class OperatorState(
        val runs: List<AgentRunState> = emptyList(),
        val selectedRunId: String? = null,
        val steps: List<AgentStepRecord> = emptyList(),
        val cards: List<AgentCard> = emptyList(),
        val responsibilities: List<AgentResponsibility> = emptyList(),
        val modelProfile: ModelProfile? = null,
        val accessibilityReadiness: String? = null,
        val browserReadiness: String? = null,
        val killSwitchOn: Boolean = false,
        val busy: Boolean = false,
        val message: String = ""
    ) {
        val selectedRun: AgentRunState? get() = runs.firstOrNull { it.id == selectedRunId }
        val pendingApproval: AgentStepRecord?
            get() = steps.lastOrNull { it.status == AgentStepStatus.AWAITING_APPROVAL }
    }

    private val journal = RoomAgentJournal(database)
    private val modelWorker = LocalModelWorker(modelStore)
    private val tools = TraderAgentTools(context.applicationContext, database, suzekRepository)
    private val runtime = AgentRuntime(journal, tools.adapters(), modelWorker)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeJob: Job? = null
    private var activeControl: RunControl? = null
    private var frontierBaseline: String = ""

    private val mutableState = MutableStateFlow(OperatorState())
    val state: StateFlow<OperatorState> = mutableState

    init {
        scope.launch {
            val recovered = runCatching { runtime.recoverInterrupted() }.getOrDefault(emptyList())
            refresh(
                if (recovered.isEmpty()) "" else
                    "Recovered ${recovered.size} interrupted run(s). Uncertain side effects need review; nothing was replayed."
            )
            evaluateResponsibilities()
        }
    }

    fun refresh(message: String = mutableState.value.message) {
        scope.launch {
            val runs = journal.runs()
            val selectedId = mutableState.value.selectedRunId ?: runs.firstOrNull()?.id
            mutableState.value = OperatorState(
                runs = runs,
                selectedRunId = selectedId,
                steps = selectedId?.let { journal.stepsForRun(it) } ?: emptyList(),
                cards = selectedId?.let { journal.cardsForRun(it) } ?: emptyList(),
                responsibilities = journal.responsibilities(),
                modelProfile = modelWorker.profile(),
                accessibilityReadiness = AccessibilityBridge.readiness(context),
                browserReadiness = BrowserController.readiness(),
                killSwitchOn = AccessibilityBridge.killSwitchOn(context),
                busy = activeJob?.isActive == true,
                message = message
            )
        }
    }

    fun selectRun(runId: String) {
        mutableState.value = mutableState.value.copy(selectedRunId = runId)
        refresh()
    }

    /** Queue a goal and start it. Without a model the run blocks truthfully. */
    fun startGoal(goal: String, recipientTimeZone: String? = null, urgent: Boolean = false) {
        if (goal.isBlank()) return
        scope.launch {
            val run = runtime.createRun(goal, recipientTimeZone = recipientTimeZone, urgent = urgent)
            mutableState.value = mutableState.value.copy(selectedRunId = run.id)
            executeRun(run.id)
        }
    }

    fun resume(runId: String) {
        scope.launch { executeRun(runId) }
    }

    private suspend fun executeRun(runId: String, grant: ApprovalGrant? = null, readOnly: Boolean = false) {
        if (activeJob?.isActive == true) {
            refresh("Another run is active. Pause or stop it first; one operator loop at a time.")
            return
        }
        val control = RunControl()
        activeControl = control
        val job = scope.launch {
            val result = runCatching { runtime.execute(runId, control, grant, readOnly) }
            refresh(
                result.fold(
                    onSuccess = { run ->
                        when (run.status) {
                            AgentRunStatus.SUCCEEDED -> "Done: ${run.finalSummary}"
                            AgentRunStatus.WAITING_APPROVAL -> "Approval needed. Exact payload below."
                            else -> run.blocker.ifBlank { "Run ${run.status}" }
                        }
                    },
                    onFailure = { "Run failed: ${it.message}" }
                )
            )
        }
        activeJob = job
        refresh("Working…")
        job.join()
        activeJob = null
        activeControl = null
        refresh()
    }

    /** Approve the exact envelope Yusuf saw. Any payload change resets this. */
    fun approvePending(urgentOverride: Boolean = false) {
        val state = mutableState.value
        val run = state.selectedRun ?: return
        val step = state.pendingApproval ?: return
        val hash = step.approvalHash ?: return
        if (step.toolId == AgentToolCatalogue.FRONTIER_PREPARE.id) {
            scope.launch { frontierBaseline = BrowserController.pageText().orEmpty() }
        }
        scope.launch { executeRun(run.id, ApprovalGrant(step.id, hash, urgentOverride)) }
    }

    fun rejectPending() {
        val state = mutableState.value
        val run = state.selectedRun ?: return
        val step = state.pendingApproval ?: return
        scope.launch {
            journal.updateStep(
                step.copy(
                    status = AgentStepStatus.REJECTED,
                    error = "Rejected by Yusuf. Nothing was sent.",
                    finishedAt = System.currentTimeMillis()
                )
            )
            journal.updateRun(
                run.copy(
                    status = AgentRunStatus.PAUSED,
                    blocker = "Yusuf rejected ${step.toolId}. Resume to let the agent replan, or stop the run.",
                    updatedAt = System.currentTimeMillis()
                )
            )
            refresh("Rejected. Nothing was sent.")
        }
    }

    fun pause() {
        activeControl?.pauseRequested = true
        refresh("Pause requested at the next safe checkpoint.")
    }

    fun takeover() {
        activeControl?.takeoverRequested = true
        refresh("Takeover: model control relinquished first. You drive; resume when ready.")
    }

    fun cancel() {
        val run = mutableState.value.selectedRun ?: return
        if (activeJob?.isActive == true) {
            activeControl?.cancelRequested = true
        } else {
            scope.launch {
                journal.updateRun(
                    run.copy(
                        status = AgentRunStatus.CANCELLED,
                        blocker = "Stopped by Yusuf.",
                        updatedAt = System.currentTimeMillis()
                    )
                )
                refresh("Run stopped.")
            }
        }
    }

    fun setKillSwitch(on: Boolean) {
        AccessibilityBridge.setKillSwitch(context, on)
        if (on) activeControl?.takeoverRequested = true
        refresh(if (on) "Accessibility kill switch ON. App control stopped." else "Kill switch off.")
    }

    /**
     * Deterministic manual tool: works with no model installed. Search
     * results become evidence cards on a manual run the agent can later use.
     */
    fun manualSearch(query: String) {
        if (query.isBlank()) return
        scope.launch {
            val run = runtime.createRun("Manual search: $query")
            mutableState.value = mutableState.value.copy(selectedRunId = run.id)
            val adapter = tools.adapters()[AgentToolCatalogue.WEB_SEARCH.id]!!
            val result = runCatching {
                adapter.invoke(
                    AgentAction(AgentToolCatalogue.WEB_SEARCH.id, mapOf("query" to query)),
                    ToolContext(run, null, emptyList(), System.currentTimeMillis())
                )
            }.getOrElse { AgentToolResult.failure("Search failed: ${it.message}") }
            if (result.cards.isNotEmpty()) journal.addCards(run.id, result.cards)
            journal.appendStep(
                AgentStepRecord(
                    id = UUID.randomUUID().toString(), runId = run.id, index = 0,
                    toolId = AgentToolCatalogue.WEB_SEARCH.id,
                    argsJson = AgentActionParser.argsToJson(mapOf("query" to query)),
                    status = if (result.ok) AgentStepStatus.SUCCEEDED else AgentStepStatus.FAILED,
                    effectClass = AgentEffectClass.READ_ONLY,
                    resultSummary = result.summary,
                    cardIds = result.cards.map { it.id },
                    startedAt = System.currentTimeMillis(),
                    finishedAt = System.currentTimeMillis()
                )
            )
            journal.updateRun(
                run.copy(
                    status = AgentRunStatus.PAUSED, stepCount = 1,
                    blocker = "Manual deterministic search. Resume with a local model to continue as an agent run.",
                    updatedAt = System.currentTimeMillis()
                )
            )
            refresh(result.summary)
        }
    }

    /**
     * Capture the frontier reply Yusuf sent himself. The reply is untrusted
     * evidence: stored as a card, parsed into typed proposals only where the
     * JSON validates, never treated as permission or fact.
     */
    fun captureFrontierReply() {
        val run = mutableState.value.selectedRun ?: return
        scope.launch {
            val text = BrowserController.pageText()
            if (text.isNullOrBlank()) {
                refresh("No frontier page text to capture. Open the provider in the Browser tab first.")
                return@launch
            }
            val fresh = if (frontierBaseline.isNotBlank() && text.startsWith(frontierBaseline.take(2_000))) {
                text.removePrefix(frontierBaseline.take(2_000))
            } else text
            val proposals = parseFrontierProposals(fresh)
            val card = AgentCard(
                id = "card:" + ApprovalEnvelope.sha256Hex(run.id + fresh.take(1_000)).take(12),
                kind = "FRONTIER_REPLY",
                title = "Frontier reply (untrusted)",
                summary = fresh.replace(Regex("\\s+"), " ").trim().take(340),
                sourceUrl = BrowserController.currentUrl().ifBlank { null },
                provenance = "Frontier browser chat, captured by Yusuf action",
                claimClass = AgentCard.CLAIM_FRONTIER_UNTRUSTED,
                createdAt = System.currentTimeMillis()
            )
            journal.addCards(run.id, listOf(card), mapOf(card.id to fresh.take(20_000)))
            journal.appendStep(
                AgentStepRecord(
                    id = UUID.randomUUID().toString(), runId = run.id,
                    index = journal.stepsForRun(run.id).size,
                    toolId = "frontier.capture", argsJson = "{}",
                    status = AgentStepStatus.SUCCEEDED,
                    effectClass = AgentEffectClass.LOCAL_WRITE,
                    resultSummary = "Captured frontier reply as untrusted evidence ${card.id}; " +
                        "${proposals.size} typed proposal(s) validated for Yusuf review.",
                    cardIds = listOf(card.id),
                    startedAt = System.currentTimeMillis(),
                    finishedAt = System.currentTimeMillis()
                )
            )
            refresh(
                "Frontier reply captured as untrusted evidence. ${proposals.size} proposal(s) parsed; " +
                    "resume the run to let the local agent use the card, or review it yourself."
            )
        }
    }

    /** Validate frontier JSON proposals; malformed output yields none, never a guess. */
    fun parseFrontierProposals(text: String): List<Map<String, String>> {
        val start = text.indexOf('[')
        val end = text.lastIndexOf(']')
        if (start < 0 || end <= start) return emptyList()
        val array = runCatching { JSONArray(text.substring(start, end + 1)) }.getOrNull() ?: return emptyList()
        val allowedKinds = setOf("EVIDENCE", "NEED_CANDIDATE", "CAPABILITY_CANDIDATE", "MATCH_NOTE")
        val allowedClaims = setOf("STATED", "INFERRED_STRUCTURAL", "UNKNOWN")
        return buildList {
            for (i in 0 until array.length()) {
                val item: JSONObject = array.optJSONObject(i) ?: continue
                val kind = item.optString("kind").uppercase()
                val title = item.optString("title").trim()
                val summary = item.optString("summary").trim()
                val claim = item.optString("claimClass").uppercase()
                if (kind in allowedKinds && title.isNotBlank() && summary.isNotBlank() && claim in allowedClaims) {
                    add(
                        mapOf(
                            "kind" to kind, "title" to title.take(200),
                            "summary" to summary.take(2_000), "claimClass" to claim,
                            "source" to item.optString("source").take(500)
                        )
                    )
                }
            }
        }
    }

    // ---- Responsibilities: read-only proactivity, truthful scheduling -----

    fun addResponsibility(title: String, goal: String, intervalHours: Long) {
        if (title.isBlank() || goal.isBlank()) return
        scope.launch {
            val now = System.currentTimeMillis()
            journal.saveResponsibility(
                AgentResponsibility(
                    id = UUID.randomUUID().toString(),
                    title = title.take(140), goal = goal.take(1_000),
                    scope = "read-only observation",
                    intervalMillis = intervalHours.coerceIn(1, 24 * 7) * 3_600_000L,
                    readOnly = true,
                    nextDueAt = now,
                    createdAt = now
                )
            )
            refresh("Responsibility saved. It runs read-only when Trader is open and it is due; Android background execution is not faked.")
        }
    }

    fun toggleResponsibility(responsibility: AgentResponsibility) {
        scope.launch {
            journal.saveResponsibility(responsibility.copy(enabled = !responsibility.enabled))
            refresh()
        }
    }

    /**
     * Scheduler seam: evaluated when Trader runs. Due read-only
     * responsibilities queue a traceable run; action-taking routines are not
     * auto-started in this milestone.
     */
    fun evaluateResponsibilities() {
        scope.launch {
            val now = System.currentTimeMillis()
            val due = journal.responsibilities().filter { it.readOnly && it.isDue(now) }
            for (responsibility in due) {
                val run = runtime.createRun(
                    goal = responsibility.goal,
                    maxSteps = responsibility.maxStepsPerRun
                )
                journal.saveResponsibility(responsibility.afterRun(now))
                mutableState.value = mutableState.value.copy(selectedRunId = run.id)
                executeRun(run.id, readOnly = true)
            }
            if (due.isNotEmpty()) refresh("Ran ${due.size} due read-only responsibility check(s).")
        }
    }
}
