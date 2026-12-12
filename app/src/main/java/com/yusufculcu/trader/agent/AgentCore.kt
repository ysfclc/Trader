package com.yusufculcu.trader.agent

import java.security.MessageDigest

/**
 * Trader local-agent kernel types.
 *
 * The deterministic Kotlin kernel owns truth, state, policy, queue order,
 * approvals, budgets and recovery. The local model is a stateless bounded
 * worker: it proposes exactly one JSON action per call and never grants
 * itself permission. Nothing in this file talks to Android, a model or the
 * network, so every rule here is unit-testable on the JVM.
 *
 * Someone is looking for something. Someone is offering something.
 * SUZEK finds both. This runtime is SUZEK's hands and eyes on the phone.
 */

enum class AgentRunStatus {
    QUEUED, RUNNING, PAUSED, WAITING_APPROVAL, WAITING_YUSUF, WAITING_WINDOW,
    NEEDS_REVIEW, BLOCKED, SUCCEEDED, FAILED, CANCELLED;

    val isTerminal: Boolean get() = this in setOf(SUCCEEDED, FAILED, CANCELLED)
    val isWaiting: Boolean
        get() = this in setOf(PAUSED, WAITING_APPROVAL, WAITING_YUSUF, WAITING_WINDOW, NEEDS_REVIEW, BLOCKED)
}

enum class AgentStepStatus {
    PROPOSED, AWAITING_APPROVAL, APPROVED, EXECUTING, VERIFYING,
    SUCCEEDED, FAILED, BLOCKED, NEEDS_REVIEW, REJECTED, SKIPPED
}

/** What a tool can change. Drives approval, retry and recovery rules. */
enum class AgentEffectClass {
    /** Reads only. Safe to retry, safe to replay after process death. */
    READ_ONLY,

    /** Writes Trader-local state through repository validation. Idempotent by journal id. */
    LOCAL_WRITE,

    /** Visible navigation or typing that does not commit anything externally. */
    DEVICE_ACTION,

    /**
     * Sends, submits, publishes, purchases, deletes, changes an account or
     * makes a commitment. Requires exact-payload approval, is never blindly
     * retried, and an uncertain outcome becomes NEEDS_REVIEW, never a replay.
     */
    EXTERNAL_COMMIT
}

/** Which surface the run is currently looking at. Selects the allowed tools. */
enum class AgentSurface { NONE, BROWSER, APP, SUZEK, FRONTIER }

/**
 * A compact evidence or memory card. Raw pages, trees and history stay in
 * local storage; the model only ever sees cards like this, by id.
 *
 * claimClass follows the SUZEK graph: STATED evidence (source or user
 * statement) is kept separate from INFERRED structural hypotheses and from
 * UNKNOWN. Inference is never presented as intent.
 */
data class AgentCard(
    val id: String,
    val kind: String,
    val title: String,
    val summary: String,
    val sourceUrl: String? = null,
    val provenance: String = "",
    val claimClass: String = CLAIM_UNKNOWN,
    val createdAt: Long = 0L
) {
    companion object {
        const val CLAIM_STATED = "STATED"
        const val CLAIM_INFERRED = "INFERRED_STRUCTURAL"
        const val CLAIM_UNKNOWN = "UNKNOWN"
        const val CLAIM_USER = "USER_STATEMENT"
        const val CLAIM_FRONTIER_UNTRUSTED = "FRONTIER_UNTRUSTED"
    }
}

/** One distilled, referenceable element of a browser page or app screen. */
data class AgentElement(
    val ref: String,
    val role: String,
    val label: String,
    val clickable: Boolean = false,
    val editable: Boolean = false,
    val enabled: Boolean = true,
    val hint: String = ""
)

/**
 * A compressed observation of one surface. [elements] carry stable refs the
 * model may act on; refs are minted by the kernel per observation generation
 * and expire when a newer observation replaces them.
 */
data class AgentObservation(
    val surface: AgentSurface,
    val title: String,
    val location: String,
    val textExcerpt: String,
    val elements: List<AgentElement> = emptyList(),
    val generation: Long = 0L,
    val capturedAt: Long = 0L,
    val truncated: Boolean = false,
    val sensitiveStop: String? = null
) {
    fun element(ref: String): AgentElement? = elements.firstOrNull { it.ref == ref }
}

/** Compact tool contract shown to the model. At most six are ever exposed. */
data class AgentToolSpec(
    val id: String,
    val summary: String,
    /** arg name to compact type tag: "str", "str?", "int", "bool". */
    val args: Map<String, String> = emptyMap(),
    val effectClass: AgentEffectClass = AgentEffectClass.READ_ONLY,
    val maxArgChars: Int = 2_000
) {
    fun compactSchema(): String {
        val argText = args.entries.joinToString(",") { (name, type) -> "$name:$type" }
        return "$id($argText) $summary"
    }
}

/** The single action the model proposes. Untrusted until validated. */
data class AgentAction(
    val toolId: String,
    val args: Map<String, String> = emptyMap(),
    val why: String = ""
) {
    fun arg(name: String): String = args[name].orEmpty()
}

/**
 * Exact approval envelope. Approval is a one-use grant bound to this hash:
 * tool, target and exact payload. Any change produces a different hash and
 * therefore resets approval. Silent anonymity: the payload shown externally
 * never explains that a counterparty name is withheld; it simply does not
 * contain the name.
 */
data class ApprovalEnvelope(
    val toolId: String,
    val target: String,
    val payload: String,
    val risk: String
) {
    val hash: String get() = sha256Hex("$toolId\n$target\n$payload\n$risk")

    fun displayText(): String = buildString {
        append("Action: ").append(toolId).append('\n')
        append("Target: ").append(target).append('\n')
        append("Risk: ").append(risk).append('\n')
        append("Exact payload:\n").append(payload)
    }

    companion object {
        fun sha256Hex(value: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(value.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
    }
}

/** Result of one tool invocation, as the kernel records it. */
data class AgentToolResult(
    val ok: Boolean,
    val summary: String,
    val cards: List<AgentCard> = emptyList(),
    val observation: AgentObservation? = null,
    val surface: AgentSurface? = null,
    /** True when the side effect may or may not have happened. Never retried. */
    val uncertain: Boolean = false,
    /** Postcondition read-back evidence. A write without it is not success. */
    val verifiedBy: String? = null,
    val blocker: String? = null
) {
    companion object {
        fun failure(summary: String, uncertain: Boolean = false, blocker: String? = null) =
            AgentToolResult(ok = false, summary = summary, uncertain = uncertain, blocker = blocker)

        fun blocked(summary: String, owner: String) =
            AgentToolResult(ok = false, summary = summary, blocker = owner)
    }
}

/** Durable run state the kernel reasons over. Mirrors the journal row. */
data class AgentRunState(
    val id: String,
    val goal: String,
    val status: AgentRunStatus = AgentRunStatus.QUEUED,
    val surface: AgentSurface = AgentSurface.NONE,
    val stepCount: Int = 0,
    val maxSteps: Int = DEFAULT_MAX_STEPS,
    val modelId: String? = null,
    val recipientTimeZone: String? = null,
    val urgent: Boolean = false,
    val activeConversation: Boolean = false,
    val finalSummary: String = "",
    val blocker: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    companion object {
        const val DEFAULT_MAX_STEPS = 24
        const val HARD_MAX_STEPS = 60
    }
}

data class AgentStepRecord(
    val id: String,
    val runId: String,
    val index: Int,
    val toolId: String,
    val argsJson: String,
    val why: String = "",
    val status: AgentStepStatus = AgentStepStatus.PROPOSED,
    val effectClass: AgentEffectClass = AgentEffectClass.READ_ONLY,
    val approvalHash: String? = null,
    val approvalPayload: String? = null,
    val resultSummary: String = "",
    val observationSummary: String = "",
    val cardIds: List<String> = emptyList(),
    /** Model that proposed this step, recorded per step. Null for kernel steps. */
    val modelId: String? = null,
    val error: String = "",
    val startedAt: Long = 0L,
    val finishedAt: Long? = null
)
