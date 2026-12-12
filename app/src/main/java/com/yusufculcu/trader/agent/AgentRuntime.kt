package com.yusufculcu.trader.agent

import java.util.UUID

/**
 * Orchestration plane: the one shared agent loop.
 * Understand, decide one action, validate schema and policy, invoke the real
 * adapter, observe, verify the postcondition, journal, then continue,
 * replan, ask Yusuf or finish. Bounded steps, time, retries, pause and
 * cancellation. Journal writes happen before side effects; a journal failure
 * stops the run rather than letting an unrecorded action proceed.
 *
 * Trader remains the SUZEK intermediary and matching business. This loop
 * exists to find, structure, match, prepare negotiation and move
 * transactions, operating the phone and browser for those outcomes. It is
 * not a generic personal agent and shares no database, persona or roadmap
 * with Memo.
 */

interface AgentJournal {
    suspend fun createRun(run: AgentRunState)
    suspend fun updateRun(run: AgentRunState)
    suspend fun runById(id: String): AgentRunState?
    suspend fun runs(): List<AgentRunState>
    suspend fun appendStep(step: AgentStepRecord)
    suspend fun updateStep(step: AgentStepRecord)
    suspend fun stepsForRun(runId: String): List<AgentStepRecord>
    suspend fun addCards(runId: String, cards: List<AgentCard>, rawContent: Map<String, String> = emptyMap())
    suspend fun cardsForRun(runId: String): List<AgentCard>
    suspend fun saveResponsibility(responsibility: AgentResponsibility)
    suspend fun responsibilities(): List<AgentResponsibility>
}

class ModelMissingException(message: String) : Exception(message)

/** Intelligence plane seam. Implementations never fall back silently. */
interface ModelWorker {
    fun profile(): ModelProfile
    suspend fun propose(systemInstruction: String, prompt: String): String
}

/** Live control flags owned by the operator UI. Takeover relinquishes model control first. */
class RunControl {
    @Volatile var pauseRequested: Boolean = false
    @Volatile var cancelRequested: Boolean = false
    @Volatile var takeoverRequested: Boolean = false
}

/** One-use approval grant, bound to the exact envelope hash Yusuf saw. */
data class ApprovalGrant(val stepId: String, val envelopeHash: String, val urgentOverride: Boolean = false)

class AgentRuntime(
    private val journal: AgentJournal,
    private val adapters: Map<String, AgentToolAdapter>,
    private val model: ModelWorker,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idGen: () -> String = { UUID.randomUUID().toString() },
    private val withheldNames: suspend (AgentRunState) -> Map<String, String> = { emptyMap() }
) {
    companion object {
        const val MAX_CONSECUTIVE_INVALID = 2
        const val DEFAULT_DEADLINE_MILLIS = 15 * 60_000L
    }

    suspend fun createRun(
        goal: String,
        maxSteps: Int = AgentRunState.DEFAULT_MAX_STEPS,
        recipientTimeZone: String? = null,
        urgent: Boolean = false,
        activeConversation: Boolean = false
    ): AgentRunState {
        val now = clock()
        val run = AgentRunState(
            id = idGen(),
            goal = goal.trim().take(2_000),
            status = AgentRunStatus.QUEUED,
            maxSteps = maxSteps.coerceIn(1, AgentRunState.HARD_MAX_STEPS),
            modelId = model.profile().takeIf { it.installed }?.modelId,
            recipientTimeZone = recipientTimeZone,
            urgent = urgent,
            activeConversation = activeConversation,
            createdAt = now,
            updatedAt = now
        )
        journal.createRun(run)
        return run
    }

    /**
     * Run until a waiting or terminal state. Resuming after approval,
     * pause or Yusuf input calls this again; the journaled pending step is
     * executed exactly as approved, never re-proposed by the model.
     */
    suspend fun execute(
        runId: String,
        control: RunControl = RunControl(),
        grant: ApprovalGrant? = null,
        readOnly: Boolean = false,
        deadlineMillis: Long = DEFAULT_DEADLINE_MILLIS
    ): AgentRunState {
        var run = journal.runById(runId) ?: error("Unknown run $runId")
        if (run.status.isTerminal) return run
        val profile = model.profile()
        if (!profile.installed) {
            run = run.copy(
                status = AgentRunStatus.BLOCKED,
                blocker = "No verified local model installed. Install one in Model Hub; " +
                    "deterministic tools and the manual queue still work. No cloud fallback was used.",
                updatedAt = clock()
            )
            journal.updateRun(run)
            return run
        }
        val startedAt = clock()
        var consecutiveInvalid = 0
        var observation: AgentObservation? = null
        var pendingPayload: String = ""
        var pendingGrant = grant

        run = run.copy(status = AgentRunStatus.RUNNING, blocker = "", updatedAt = clock())
        journal.updateRun(run)

        while (true) {
            if (control.cancelRequested) return finishRun(run, AgentRunStatus.CANCELLED, "Cancelled by Yusuf.")
            if (control.takeoverRequested) {
                return finishRun(run, AgentRunStatus.WAITING_YUSUF, "Yusuf took over. Model control relinquished.")
            }
            if (control.pauseRequested) return finishRun(run, AgentRunStatus.PAUSED, "Paused by Yusuf.")
            if (clock() - startedAt > deadlineMillis) {
                return finishRun(run, AgentRunStatus.PAUSED, "Time budget reached. Resume to continue.")
            }
            if (run.stepCount >= run.maxSteps) {
                return finishRun(run, AgentRunStatus.WAITING_YUSUF, "Step budget (${run.maxSteps}) reached.")
            }

            val steps = journal.stepsForRun(run.id)
            val pending = steps.lastOrNull {
                it.status in setOf(AgentStepStatus.AWAITING_APPROVAL, AgentStepStatus.APPROVED)
            }
            val action: AgentAction
            val stepRecord: AgentStepRecord
            if (pending != null) {
                // Resume the exact journaled action. Approval must match.
                action = AgentAction(pending.toolId, AgentActionParser.argsFromJson(pending.argsJson), pending.why)
                if (pendingGrant == null || pendingGrant.stepId != pending.id) {
                    return finishRun(run, AgentRunStatus.WAITING_APPROVAL, "Waiting for Yusuf approval of the exact payload.")
                }
                if (pending.approvalHash != pendingGrant.envelopeHash) {
                    val review = pending.copy(
                        status = AgentStepStatus.NEEDS_REVIEW,
                        error = "Approval hash mismatch: payload or target changed after approval.",
                        finishedAt = clock()
                    )
                    journal.updateStep(review)
                    return finishRun(run, AgentRunStatus.NEEDS_REVIEW, review.error)
                }
                stepRecord = pending.copy(status = AgentStepStatus.APPROVED)
                journal.updateStep(stepRecord)
            } else {
                // Ask the bounded worker for exactly one action.
                val cards = journal.cardsForRun(run.id).takeLast(12)
                val allowed = AgentToolCatalogue.allowedFor(run.surface, readOnly)
                val history = steps.takeLast(6).map { step ->
                    "${step.toolId} ${step.status}: ${step.resultSummary.ifBlank { step.error }}".take(200)
                }
                var compiled = compile(run, cards, observation, allowed, history, profile, null)
                var raw = try {
                    model.propose(compiled.systemInstruction, compiled.prompt)
                } catch (missing: ModelMissingException) {
                    return finishRun(run, AgentRunStatus.BLOCKED, missing.message ?: "Local model missing.")
                } catch (failure: Exception) {
                    return finishRun(run, AgentRunStatus.PAUSED, "Local model failed: ${failure.message}. No fallback used.")
                }
                var parsed = AgentActionParser.parse(raw, allowed)
                if (parsed is AgentActionParser.Result.Invalid) {
                    // One bounded repair attempt with the exact rejection reason.
                    compiled = compile(run, cards, observation, allowed, history, profile, parsed.reason)
                    raw = runCatching { model.propose(compiled.systemInstruction, compiled.prompt) }
                        .getOrElse { return finishRun(run, AgentRunStatus.PAUSED, "Local model repair failed: ${it.message}") }
                    parsed = AgentActionParser.parse(raw, allowed)
                }
                if (parsed is AgentActionParser.Result.Invalid) {
                    consecutiveInvalid++
                    val failed = AgentStepRecord(
                        id = idGen(), runId = run.id, index = run.stepCount,
                        toolId = "model.invalid", argsJson = "{}",
                        status = AgentStepStatus.FAILED,
                        resultSummary = "Rejected model output: ${parsed.reason}",
                        error = parsed.reason, modelId = profile.modelId,
                        startedAt = clock(), finishedAt = clock()
                    )
                    journal.appendStep(failed)
                    run = run.copy(stepCount = run.stepCount + 1, updatedAt = clock())
                    journal.updateRun(run)
                    if (consecutiveInvalid >= MAX_CONSECUTIVE_INVALID) {
                        return finishRun(
                            run, AgentRunStatus.WAITING_YUSUF,
                            "Local model produced invalid actions twice (${parsed.reason}). Yusuf decides: retry, escalate or stop."
                        )
                    }
                    continue
                }
                consecutiveInvalid = 0
                action = (parsed as AgentActionParser.Result.Valid).action
                val elementLabel = observation?.element(action.arg("ref"))?.label
                val storedArgs = if (elementLabel != null) {
                    action.args + ("_label" to elementLabel)
                } else action.args
                stepRecord = AgentStepRecord(
                    id = idGen(), runId = run.id, index = run.stepCount,
                    toolId = action.toolId,
                    argsJson = AgentActionParser.argsToJson(storedArgs),
                    why = action.why, status = AgentStepStatus.PROPOSED,
                    effectClass = effectiveEffect(action, observation),
                    modelId = profile.modelId, startedAt = clock()
                )
                journal.appendStep(stepRecord)
                run = run.copy(stepCount = run.stepCount + 1, updatedAt = clock())
                journal.updateRun(run)
            }

            // Kernel-handled terminal actions.
            when (action.toolId) {
                AgentToolCatalogue.FINISH.id -> {
                    val cited = action.arg("cardIds").split(",").map { it.trim() }.filter { it.isNotBlank() }
                    val known = journal.cardsForRun(run.id).map { it.id }.toSet()
                    val unknown = cited.filter { it !in known }
                    val summary = AgentPolicy.redactSecrets(action.arg("summary"))
                    journal.updateStep(
                        stepRecord.copy(
                            status = if (unknown.isEmpty()) AgentStepStatus.SUCCEEDED else AgentStepStatus.NEEDS_REVIEW,
                            resultSummary = summary, cardIds = cited, finishedAt = clock(),
                            error = if (unknown.isEmpty()) "" else "Cited unknown card ids: ${unknown.joinToString()}"
                        )
                    )
                    return if (unknown.isEmpty()) {
                        finishRun(run.copy(finalSummary = summary), AgentRunStatus.SUCCEEDED, "")
                    } else {
                        finishRun(run, AgentRunStatus.NEEDS_REVIEW, "Finish cited evidence that does not exist.")
                    }
                }
                AgentToolCatalogue.ASK_YUSUF.id -> {
                    journal.updateStep(
                        stepRecord.copy(
                            status = AgentStepStatus.SUCCEEDED,
                            resultSummary = action.arg("question"), finishedAt = clock()
                        )
                    )
                    return finishRun(run, AgentRunStatus.WAITING_YUSUF, action.arg("question"))
                }
            }

            // Policy gate: sensitive screen, ref validity, approval, timing.
            val computedEffect = effectiveEffect(action, observation)
            val effect = if (stepRecord.effectClass.ordinal > computedEffect.ordinal) {
                stepRecord.effectClass
            } else computedEffect
            val sensitive = observation?.let { AgentPolicy.sensitiveStop(it) }
            if (sensitive != null && effect != AgentEffectClass.READ_ONLY) {
                journal.updateStep(
                    stepRecord.copy(
                        status = AgentStepStatus.BLOCKED,
                        error = "Stopped: $sensitive. Yusuf takes over this screen.",
                        finishedAt = clock()
                    )
                )
                return finishRun(run, AgentRunStatus.WAITING_YUSUF, "Stopped: $sensitive. Yusuf takes over, then resume.")
            }
            val refError = validateRef(action, observation)
            if (refError != null) {
                journal.updateStep(
                    stepRecord.copy(status = AgentStepStatus.FAILED, error = refError, finishedAt = clock())
                )
                observation = null
                continue
            }

            if (effect == AgentEffectClass.EXTERNAL_COMMIT || action.toolId == AgentToolCatalogue.FRONTIER_PREPARE.id) {
                // On resume the journaled envelope is authoritative: the grant
                // was bound to the exact payload Yusuf saw, which may include
                // text filled in an earlier process. Never recompute it from
                // lost in-memory state.
                val grantedForStep = pendingGrant != null && pendingGrant.stepId == stepRecord.id &&
                    stepRecord.approvalHash != null && pendingGrant.envelopeHash == stepRecord.approvalHash
                val envelope = if (grantedForStep) null else
                    approvalEnvelope(run, action, observation, pendingPayload)
                val alreadyApproved = grantedForStep ||
                    (pendingGrant != null && pendingGrant.stepId == stepRecord.id &&
                        envelope != null && pendingGrant.envelopeHash == envelope.hash)
                if (!alreadyApproved) {
                    val required = envelope!!
                    journal.updateStep(
                        stepRecord.copy(
                            status = AgentStepStatus.AWAITING_APPROVAL,
                            effectClass = effect,
                            approvalHash = required.hash,
                            approvalPayload = required.displayText()
                        )
                    )
                    return finishRun(
                        run, AgentRunStatus.WAITING_APPROVAL,
                        "Exact payload approval needed: ${required.toolId} to ${required.target}"
                    )
                }
                // Timing gate applies at execution, after approval.
                val label = observation?.element(action.arg("ref"))?.label ?: action.arg("_label")
                if (effect == AgentEffectClass.EXTERNAL_COMMIT && AgentPolicy.labelIsOutreach(label)) {
                    val timing = AgentPolicy.outreachTiming(
                        nowMillis = clock(),
                        recipientTimeZone = run.recipientTimeZone,
                        urgent = run.urgent || (pendingGrant?.urgentOverride == true),
                        activeConversation = run.activeConversation
                    )
                    if (!timing.allowed) {
                        journal.updateStep(
                            stepRecord.copy(
                                status = AgentStepStatus.BLOCKED,
                                error = timing.reason, finishedAt = clock()
                            )
                        )
                        return finishRun(run, AgentRunStatus.WAITING_WINDOW, timing.reason)
                    }
                }
                pendingGrant = null // one-use grant consumed
            }

            // Invoke the real adapter. Journal EXECUTING before the side effect.
            val adapter = adapters[action.toolId]
            if (adapter == null) {
                journal.updateStep(
                    stepRecord.copy(
                        status = AgentStepStatus.BLOCKED,
                        error = "No runtime adapter for ${action.toolId}. Capability fails closed.",
                        finishedAt = clock()
                    )
                )
                return finishRun(run, AgentRunStatus.BLOCKED, "Tool ${action.toolId} has no runtime adapter.")
            }
            val readiness = adapter.readiness()
            if (readiness != null) {
                journal.updateStep(
                    stepRecord.copy(status = AgentStepStatus.BLOCKED, error = readiness, finishedAt = clock())
                )
                return finishRun(run, AgentRunStatus.BLOCKED, readiness)
            }
            journal.updateStep(stepRecord.copy(status = AgentStepStatus.EXECUTING, effectClass = effect))
            val cardsBefore = journal.cardsForRun(run.id)
            var result = invokeSafely(adapter, action, ToolContext(run, observation, cardsBefore, clock()))
            if (!result.ok && !result.uncertain && effect == AgentEffectClass.READ_ONLY) {
                result = invokeSafely(adapter, action, ToolContext(run, observation, cardsBefore, clock()))
            }
            if (action.toolId in setOf(AgentToolCatalogue.BROWSER_FILL.id, AgentToolCatalogue.APP_SET_TEXT.id) && result.ok) {
                pendingPayload = action.arg("text")
            }
            if (result.cards.isNotEmpty()) journal.addCards(run.id, result.cards)
            result.observation?.let { newObservation ->
                val stop = AgentPolicy.sensitiveStop(newObservation)
                observation = newObservation.copy(sensitiveStop = stop)
                result.surface?.let { run = run.copy(surface = it) }
            }
            result.surface?.let { run = run.copy(surface = it) }

            val stepStatus = when {
                result.ok && effect != AgentEffectClass.READ_ONLY && result.verifiedBy == null ->
                    AgentStepStatus.NEEDS_REVIEW
                result.ok -> AgentStepStatus.SUCCEEDED
                result.uncertain -> AgentStepStatus.NEEDS_REVIEW
                result.blocker != null -> AgentStepStatus.BLOCKED
                else -> AgentStepStatus.FAILED
            }
            journal.updateStep(
                stepRecord.copy(
                    status = stepStatus, effectClass = effect,
                    resultSummary = AgentPolicy.redactSecrets(result.summary).take(600),
                    observationSummary = result.observation?.let {
                        ContextCompiler.diffSummary(null, it)
                    } ?: "",
                    cardIds = result.cards.map { it.id },
                    error = if (result.ok) "" else result.summary.take(400),
                    finishedAt = clock()
                )
            )
            journal.updateRun(run.copy(updatedAt = clock()))
            when (stepStatus) {
                AgentStepStatus.NEEDS_REVIEW -> return finishRun(
                    run, AgentRunStatus.NEEDS_REVIEW,
                    if (result.uncertain) {
                        "Uncertain side effect from ${action.toolId}. Not retried. Yusuf reviews what actually happened."
                    } else {
                        "${action.toolId} reported success without postcondition verification."
                    }
                )
                AgentStepStatus.BLOCKED -> return finishRun(
                    run, AgentRunStatus.BLOCKED, result.blocker ?: result.summary
                )
                else -> Unit // continue loop; failures replan within budget
            }
            val stopNow = observation?.sensitiveStop
            if (stopNow != null) {
                return finishRun(run, AgentRunStatus.WAITING_YUSUF, "Stopped: $stopNow. Yusuf takes over, then resume.")
            }
            if (action.toolId == AgentToolCatalogue.FRONTIER_PREPARE.id && result.ok) {
                return finishRun(
                    run, AgentRunStatus.WAITING_YUSUF,
                    "Frontier packet pasted and verified in the browser. Yusuf reviews and sends it there, " +
                        "then captures the reply from the operator panel. Nothing was auto-sent."
                )
            }
        }
    }

    private suspend fun invokeSafely(
        adapter: AgentToolAdapter, action: AgentAction, context: ToolContext
    ): AgentToolResult = try {
        adapter.invoke(action, context)
    } catch (failure: Exception) {
        val uncertain = adapter.spec.effectClass == AgentEffectClass.EXTERNAL_COMMIT ||
            action.toolId in setOf(AgentToolCatalogue.BROWSER_CLICK.id, AgentToolCatalogue.APP_CLICK.id)
        AgentToolResult.failure(
            "${action.toolId} failed: ${failure.message ?: failure.javaClass.simpleName}",
            uncertain = uncertain
        )
    }

    private fun compile(
        run: AgentRunState,
        cards: List<AgentCard>,
        observation: AgentObservation?,
        allowed: List<AgentToolSpec>,
        history: List<String>,
        profile: ModelProfile,
        repairNote: String?
    ): CompiledContext = ContextCompiler.compile(
        goal = run.goal,
        runSummary = "run ${run.id.take(8)} step ${run.stepCount}/${run.maxSteps} surface ${run.surface}" +
            (if (run.blocker.isNotBlank()) " blocker: ${run.blocker}" else ""),
        cards = cards,
        observation = observation,
        tools = allowed,
        recentSteps = history,
        repairNote = repairNote,
        budget = ModelProfile.budgetFor(profile.maxOutputTokens)
    )

    /** Clicks upgrade to EXTERNAL_COMMIT when the element label commits. */
    fun effectiveEffect(action: AgentAction, observation: AgentObservation?): AgentEffectClass {
        val spec = AgentToolCatalogue.byId(action.toolId) ?: return AgentEffectClass.EXTERNAL_COMMIT
        if (action.toolId in setOf(AgentToolCatalogue.BROWSER_CLICK.id, AgentToolCatalogue.APP_CLICK.id)) {
            val label = observation?.element(action.arg("ref"))?.label
                ?: action.arg("_label")
            if (AgentPolicy.labelCommits(label)) return AgentEffectClass.EXTERNAL_COMMIT
        }
        return spec.effectClass
    }

    private fun validateRef(action: AgentAction, observation: AgentObservation?): String? {
        val refTools = setOf(
            AgentToolCatalogue.BROWSER_CLICK.id, AgentToolCatalogue.BROWSER_FILL.id,
            AgentToolCatalogue.APP_CLICK.id, AgentToolCatalogue.APP_SET_TEXT.id
        )
        if (action.toolId !in refTools) return null
        // On approval resume there is no in-memory observation. The adapter
        // re-resolves the ref live and verifies the journaled label before acting.
        if (observation == null) return null
        val ref = action.arg("ref")
        val element = observation.element(ref)
            ?: return "Ref '$ref' is not in the current observation. Re-observe; refs expire."
        if (!element.enabled) return "Element '$ref' (${element.label}) is disabled."
        if (action.toolId in setOf(AgentToolCatalogue.BROWSER_FILL.id, AgentToolCatalogue.APP_SET_TEXT.id) &&
            !element.editable
        ) return "Element '$ref' (${element.label}) is not editable."
        return null
    }

    suspend fun approvalEnvelope(
        run: AgentRunState,
        action: AgentAction,
        observation: AgentObservation?,
        pendingPayload: String
    ): ApprovalEnvelope {
        val withheld = withheldNames(run)
        return when (action.toolId) {
            AgentToolCatalogue.FRONTIER_PREPARE.id -> {
                val packet = buildFrontierPacket(run, action.arg("question"), action.arg("provider"))
                ApprovalEnvelope(
                    toolId = action.toolId,
                    target = "frontier:${packet.providerId}",
                    payload = packet.render(),
                    risk = "Exact packet will be pasted into ${packet.providerId} in the Trader browser. " +
                        "Sending stays a separate Yusuf action."
                )
            }
            else -> {
                val element = observation?.element(action.arg("ref"))
                val payload = AgentPolicy.withholdNames(
                    AgentPolicy.redactSecrets(pendingPayload.ifBlank { element?.label ?: action.arg("text") }),
                    withheld
                )
                ApprovalEnvelope(
                    toolId = action.toolId,
                    target = (observation?.location ?: "unknown") + " :: " +
                        (element?.label ?: action.arg("_label").ifBlank { action.arg("ref") }),
                    payload = payload,
                    risk = "External commit. Exact payload and target above; any change resets approval."
                )
            }
        }
    }

    suspend fun buildFrontierPacket(run: AgentRunState, question: String, providerId: String = ""): FrontierPacket =
        FrontierPacketBuilder.build(run.goal, question, providerId, journal.cardsForRun(run.id), withheldNames(run))

    private suspend fun finishRun(run: AgentRunState, status: AgentRunStatus, blocker: String): AgentRunState {
        val updated = run.copy(status = status, blocker = blocker.take(600), updatedAt = clock())
        journal.updateRun(updated)
        return updated
    }

    /**
     * Process-death recovery. Uncertain external side effects become
     * NEEDS_REVIEW and are never replayed; everything else pauses for Yusuf
     * to resume explicitly. Approvals awaiting Yusuf stay awaiting; no grant
     * survives process death.
     */
    suspend fun recoverInterrupted(): List<AgentRunState> {
        val recovered = mutableListOf<AgentRunState>()
        for (run in journal.runs().filter { it.status == AgentRunStatus.RUNNING }) {
            val steps = journal.stepsForRun(run.id)
            val executing = steps.lastOrNull {
                it.status in setOf(AgentStepStatus.EXECUTING, AgentStepStatus.VERIFYING)
            }
            val updated = when {
                executing != null && executing.effectClass == AgentEffectClass.EXTERNAL_COMMIT -> {
                    journal.updateStep(
                        executing.copy(
                            status = AgentStepStatus.NEEDS_REVIEW,
                            error = "Process died during external commit. Outcome uncertain; not replayed.",
                            finishedAt = clock()
                        )
                    )
                    run.copy(
                        status = AgentRunStatus.NEEDS_REVIEW,
                        blocker = "Interrupted during ${executing.toolId}. Yusuf reviews what actually happened.",
                        updatedAt = clock()
                    )
                }
                executing != null -> {
                    journal.updateStep(
                        executing.copy(
                            status = AgentStepStatus.FAILED,
                            error = "Interrupted by process death before completion.",
                            finishedAt = clock()
                        )
                    )
                    run.copy(
                        status = AgentRunStatus.PAUSED,
                        blocker = "Recovered after process death. Resume explicitly.",
                        updatedAt = clock()
                    )
                }
                else -> run.copy(
                    status = AgentRunStatus.PAUSED,
                    blocker = "Recovered after process death. Resume explicitly.",
                    updatedAt = clock()
                )
            }
            journal.updateRun(updated)
            recovered += updated
        }
        return recovered
    }
}
