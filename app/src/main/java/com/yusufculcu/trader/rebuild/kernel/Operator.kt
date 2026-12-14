package com.yusufculcu.trader.rebuild.kernel

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.security.MessageDigest

/**
 * Pure operator kernel, milestone 2.
 *
 * The kernel owns the loop. The local model only proposes, inside a small
 * compiled context. The verifier checks. Policy (egress, approvals,
 * anonymity, sensitive screens) lives here, outside the model, and fails
 * closed. No silent cloud: frontier escalation is an exact packet Yusuf
 * approves first, and the reply comes back as untrusted evidence.
 * Everything in this file is a pure function or value. No IO, no Android,
 * no clock reads: callers pass time in, so every rule is unit testable.
 */

// ---------------------------------------------------------------- goals

enum class GoalType { HUNT, MATCH, RESEARCH, DRAFT, GENERAL }
enum class StepKind { PLAN, SEARCH, REVIEW_EVIDENCE, FRONTIER_PACKET, PROPOSE_RECORDS, APPROVAL_GATE }

data class StepSpec(
    val kind: StepKind,
    val title: String,
    val tool: String,
    val outputSchema: String,
    val requiresApproval: Boolean,
)

private val DRAFT_WORDS = mapOf(
    "draft" to 3, "write a message" to 2, "write message" to 2, "write an email" to 2,
    "write email" to 2, "reply to" to 2, "message to" to 1, "compose" to 2, "outreach text" to 2,
)
private val MATCH_WORDS = mapOf(
    "match" to 3, "pair" to 2, "who fits" to 2, "fits" to 1, "introduce" to 1,
)
private val RESEARCH_WORDS = mapOf(
    "research" to 3, "investigate" to 2, "compare" to 2, "what is" to 2, "how does" to 2,
    "how do" to 1, "explain" to 2, "analyse" to 2, "analyze" to 2, "check whether" to 2, "prices" to 1,
)
private val HUNT_WORDS = mapOf(
    "hunt" to 3, "find" to 2, "look for" to 2, "looking for" to 2, "search for" to 2,
    "sourcing" to 2, "source" to 1, "suppliers" to 1, "buyers" to 1, "sellers" to 1,
    "lots" to 1, "clients" to 1, "students" to 1, "leads" to 1, "who sells" to 2, "who buys" to 2,
)

/** Deterministic keyword classification. Same goal text, same type, always. */
fun classifyGoal(goal: String): GoalType {
    val text = goal.lowercase()
    if (text.isBlank()) return GoalType.GENERAL
    fun score(words: Map<String, Int>): Int = words.entries.sumOf { (word, weight) ->
        if (Regex("\\b" + Regex.escape(word) + "\\b").containsMatchIn(text)) weight else 0
    }
    val scored = listOf(
        GoalType.DRAFT to score(DRAFT_WORDS),
        GoalType.RESEARCH to score(RESEARCH_WORDS),
        GoalType.MATCH to score(MATCH_WORDS),
        GoalType.HUNT to score(HUNT_WORDS),
    )
    val best = scored.maxByOrNull { it.second } ?: return GoalType.GENERAL
    return if (best.second == 0) GoalType.GENERAL else best.first
}

private fun step(kind: StepKind): StepSpec = when (kind) {
    StepKind.PLAN -> StepSpec(kind, "Plan the run in typed steps", "kernel.plan",
        """{"steps":["string"],"unknowns":["string"]}""", requiresApproval = false)
    StepKind.SEARCH -> StepSpec(kind, "Search public web for evidence", "search.web",
        """{"results":[{"title":"string","url":"string","snippet":"string","source":"string","retrievedAtMs":0}]}""",
        requiresApproval = false)
    StepKind.REVIEW_EVIDENCE -> StepSpec(kind, "Review evidence, label stated, inferred, unknown", "kernel.review",
        """{"cards":["string"],"unknowns":["string"]}""", requiresApproval = false)
    StepKind.FRONTIER_PACKET -> StepSpec(kind, "Build frontier packet, Yusuf approves the exact text first", "frontier.packet",
        """{"packet":"string","packetHash":"string"}""", requiresApproval = true)
    StepKind.PROPOSE_RECORDS -> StepSpec(kind, "Propose records, nothing is created yet", "kernel.propose",
        """{"proposals":[{"type":"EVIDENCE|LOOKING|OFFERING","category":"string","title":"string","source":"string"}]}""",
        requiresApproval = false)
    StepKind.APPROVAL_GATE -> StepSpec(kind, "Yusuf approves exact proposals before any record or send", "yusuf.approval",
        """{"decision":"approve|reject|edit"}""", requiresApproval = true)
}

/** Ordered plan for a goal. Frontier and approval steps always need Yusuf. */
fun planFor(goal: String, type: GoalType = classifyGoal(goal)): List<StepSpec> {
    val kinds = when (type) {
        GoalType.HUNT -> listOf(StepKind.PLAN, StepKind.SEARCH, StepKind.REVIEW_EVIDENCE,
            StepKind.FRONTIER_PACKET, StepKind.PROPOSE_RECORDS, StepKind.APPROVAL_GATE)
        GoalType.MATCH -> listOf(StepKind.PLAN, StepKind.REVIEW_EVIDENCE,
            StepKind.PROPOSE_RECORDS, StepKind.APPROVAL_GATE)
        GoalType.RESEARCH -> listOf(StepKind.PLAN, StepKind.SEARCH, StepKind.REVIEW_EVIDENCE,
            StepKind.FRONTIER_PACKET, StepKind.PROPOSE_RECORDS, StepKind.APPROVAL_GATE)
        GoalType.DRAFT -> listOf(StepKind.PLAN, StepKind.REVIEW_EVIDENCE,
            StepKind.FRONTIER_PACKET, StepKind.APPROVAL_GATE)
        GoalType.GENERAL -> listOf(StepKind.PLAN, StepKind.REVIEW_EVIDENCE, StepKind.APPROVAL_GATE)
    }
    return kinds.map { step(it) }
}

/**
 * Nedim plastic preset, first proof workflow. Criteria are what Yusuf
 * stated. Everything else stays unknown until a seller states it.
 */
object NedimPlasticPreset {
    val goal: String = "Find plastic lots: baled scrap into Poland, computer and TV housing scrap, " +
        "PE and ABS scrap, virgin PE, nylon PA and crystal ABS in sealed 25 kg bags on ships or in ports " +
        "in Europe, Moplen PP, Eltex pipe grade. Photo and video of actual stock first, " +
        "ex location or any port price with validity."
    val criteria: Map<String, String> = mapOf(
        "polymers" to PlasticTemplate.polymers.joinToString(", "),
        "forms" to PlasticTemplate.forms.joinToString(", "),
        "priceBasis" to "ex location or any port price first, with validity",
        "evidence" to "photo and video of actual stock first",
    )
    val standingUnknowns: List<String> = listOf(
        "quantity per lot unknown until seller states it",
        "price unknown until quoted with validity",
        "photo and video of actual stock not yet received",
        "Moplen grade spelling to confirm per lot",
    )

    /** Unknowns for one candidate lot. Missing fields are named, never filled in. */
    fun unknownsFor(fields: Map<String, String>, evidenceKinds: List<String> = emptyList()): List<String> = buildList {
        PlasticTemplate.missingFields(fields).forEach { add("$it unknown") }
        if (evidenceKinds.none { it.contains("photo", true) }) add("photo of actual stock unknown")
        if (evidenceKinds.none { it.contains("video", true) }) add("video of actual stock unknown")
    }
}

// ---------------------------------------------------------------- lifecycle

enum class OperatorRunState {
    QUEUED, RUNNING, WAITING_APPROVAL, WAITING_YUSUF, PAUSED, BLOCKED, DONE, FAILED, STOPPED
}

data class SteerInstruction(
    val text: String,
    val recordedAtMs: Long,
    val appliedAtStep: Int? = null,
)

data class OperatorRun(
    val id: String,
    val goal: String,
    val type: GoalType,
    val state: OperatorRunState = OperatorRunState.QUEUED,
    val stepIndex: Int = 0,
    val steerInstructions: List<SteerInstruction> = emptyList(),
    val history: List<String> = emptyList(),
    val blockedReason: String? = null,
    val attempt: Int = 1,
) {
    val isTerminal: Boolean get() = state == OperatorRunState.DONE || state == OperatorRunState.STOPPED
    fun pendingSteer(): List<SteerInstruction> = steerInstructions.filter { it.appliedAtStep == null }
}

data class OperatorResult(val run: OperatorRun?, val error: String?) {
    val ok: Boolean get() = error == null && run != null
    companion object {
        fun ok(run: OperatorRun) = OperatorResult(run, null)
        fun rejected(error: String) = OperatorResult(null, error)
    }
}

/** Run lifecycle. Kernel owns transitions, model never moves state. */
object OperatorLifecycle {
    private val allowed: Map<OperatorRunState, Set<OperatorRunState>> = mapOf(
        OperatorRunState.QUEUED to setOf(OperatorRunState.RUNNING, OperatorRunState.PAUSED,
            OperatorRunState.BLOCKED, OperatorRunState.STOPPED),
        OperatorRunState.RUNNING to setOf(OperatorRunState.WAITING_APPROVAL, OperatorRunState.WAITING_YUSUF,
            OperatorRunState.PAUSED, OperatorRunState.BLOCKED, OperatorRunState.DONE,
            OperatorRunState.FAILED, OperatorRunState.STOPPED),
        OperatorRunState.WAITING_APPROVAL to setOf(OperatorRunState.RUNNING, OperatorRunState.WAITING_YUSUF,
            OperatorRunState.PAUSED, OperatorRunState.BLOCKED, OperatorRunState.STOPPED),
        OperatorRunState.WAITING_YUSUF to setOf(OperatorRunState.RUNNING, OperatorRunState.QUEUED,
            OperatorRunState.PAUSED, OperatorRunState.BLOCKED, OperatorRunState.STOPPED),
        OperatorRunState.PAUSED to setOf(OperatorRunState.QUEUED, OperatorRunState.RUNNING,
            OperatorRunState.BLOCKED, OperatorRunState.STOPPED),
        OperatorRunState.BLOCKED to setOf(OperatorRunState.QUEUED, OperatorRunState.WAITING_YUSUF,
            OperatorRunState.PAUSED, OperatorRunState.FAILED, OperatorRunState.STOPPED),
        OperatorRunState.FAILED to setOf(OperatorRunState.QUEUED, OperatorRunState.STOPPED),
        OperatorRunState.DONE to emptySet(),
        OperatorRunState.STOPPED to emptySet(),
    )

    fun canTransition(from: OperatorRunState, to: OperatorRunState): Boolean =
        to in (allowed[from] ?: emptySet())

    fun transition(run: OperatorRun, to: OperatorRunState, reason: String? = null, nowMs: Long): OperatorResult {
        if (!canTransition(run.state, to))
            return OperatorResult.rejected("transition ${run.state} to $to not allowed")
        if (to == OperatorRunState.BLOCKED && reason.isNullOrBlank())
            return OperatorResult.rejected("blocked needs the exact reason")
        return OperatorResult.ok(run.copy(
            state = to,
            blockedReason = if (to == OperatorRunState.BLOCKED) reason else null,
            history = run.history + "$nowMs ${run.state}->$to" + (reason?.let { " ($it)" } ?: ""),
        ))
    }

    fun pause(run: OperatorRun, nowMs: Long): OperatorResult = when (run.state) {
        OperatorRunState.QUEUED, OperatorRunState.RUNNING,
        OperatorRunState.WAITING_APPROVAL, OperatorRunState.WAITING_YUSUF ->
            transition(run, OperatorRunState.PAUSED, nowMs = nowMs)
        else -> OperatorResult.rejected("cannot pause a ${run.state} run")
    }

    /** Resume goes back to QUEUED. The kernel re-claims it, nothing resumes mid side effect. */
    fun resume(run: OperatorRun, nowMs: Long): OperatorResult =
        if (run.state == OperatorRunState.PAUSED) transition(run, OperatorRunState.QUEUED, nowMs = nowMs)
        else OperatorResult.rejected("only a paused run resumes, this run is ${run.state}")

    fun stop(run: OperatorRun, nowMs: Long): OperatorResult =
        if (run.isTerminal) OperatorResult.rejected("run already ${run.state}")
        else transition(run, OperatorRunState.STOPPED, nowMs = nowMs)

    /**
     * Steer is recorded now and applied at the next step, never mid step.
     * A finished run cannot be steered, start a new run instead.
     */
    fun steer(run: OperatorRun, text: String, nowMs: Long): OperatorResult {
        if (text.isBlank()) return OperatorResult.rejected("steer text blank")
        if (run.isTerminal || run.state == OperatorRunState.FAILED)
            return OperatorResult.rejected("cannot steer a ${run.state} run")
        return OperatorResult.ok(run.copy(
            steerInstructions = run.steerInstructions + SteerInstruction(text.trim(), nowMs),
            history = run.history + "$nowMs steer recorded, applies next step: ${text.trim()}",
        ))
    }

    /** Advance one step. Pending steer instructions are marked applied at the new step. */
    fun advanceStep(run: OperatorRun, nowMs: Long): OperatorResult {
        if (run.state != OperatorRunState.RUNNING)
            return OperatorResult.rejected("only a running run advances, this run is ${run.state}")
        val next = run.stepIndex + 1
        return OperatorResult.ok(run.copy(
            stepIndex = next,
            steerInstructions = run.steerInstructions.map {
                if (it.appliedAtStep == null) it.copy(appliedAtStep = next) else it
            },
            history = run.history + "$nowMs advanced to step $next",
        ))
    }

    /**
     * Lease recovery, reusing RunRecovery. Silence past the lease requeues
     * with attempt history. An uncertain side effect blocks with the exact
     * reason instead of blindly replaying.
     */
    fun recover(run: OperatorRun, lease: RunLease, nowMs: Long): OperatorResult {
        if (run.state != OperatorRunState.RUNNING)
            return OperatorResult.rejected("only a running run recovers, this run is ${run.state}")
        return when (RunRecovery.recoveryAction(lease, nowMs)) {
            "leave running" -> OperatorResult.rejected("lease still live, leave running")
            else -> if (lease.sideEffectUncertain) {
                transition(run, OperatorRunState.BLOCKED,
                    reason = "side effect uncertain after silence, check live state before any retry",
                    nowMs = nowMs)
            } else {
                OperatorResult.ok(run.copy(
                    state = OperatorRunState.QUEUED,
                    attempt = run.attempt + 1,
                    history = run.history + "$nowMs recovered after stale lease, requeued attempt ${run.attempt + 1}",
                ))
            }
        }
    }
}

// ---------------------------------------------------------------- egress

/**
 * Egress policy, outside the model. Search may only reach the allowlisted
 * DuckDuckGo hosts over https. Evidence result URLs may be any public https
 * host, never private, loopback or link local space, never with userinfo.
 * IP literals are checked by range here, no DNS is consulted, so a name
 * that resolves privately is still the network layer's job to refuse.
 */
object EgressPolicy {
    val SEARCH_HOSTS: Set<String> = setOf("html.duckduckgo.com", "lite.duckduckgo.com")

    fun validateSearchUrl(url: String): List<String> = buildList {
        addAll(commonUrlErrors(url))
        val uri = runCatching { URI(url.trim()) }.getOrNull()
        val host = uri?.host?.lowercase()
        if (host != null && host !in SEARCH_HOSTS) add("search host not allowlisted: $host")
        if (uri != null && uri.port != -1 && uri.port != 443) add("search port must be 443")
    }

    fun validateResultUrl(url: String): List<String> = commonUrlErrors(url)

    fun isAllowedSearchUrl(url: String): Boolean = validateSearchUrl(url).isEmpty()
    fun isAllowedResultUrl(url: String): Boolean = validateResultUrl(url).isEmpty()

    private fun commonUrlErrors(url: String): List<String> = buildList {
        val uri = runCatching { URI(url.trim()) }.getOrNull()
        if (uri == null) { add("url does not parse"); return@buildList }
        if (uri.scheme?.lowercase() != "https") add("url must be https")
        if (uri.rawUserInfo != null) add("url must not carry userinfo")
        val rawHost = uri.host
        if (rawHost.isNullOrBlank()) { add("url host missing"); return@buildList }
        val host = rawHost.lowercase().removeSurrounding("[", "]")
        when {
            host == "localhost" || host.endsWith(".localhost") -> add("localhost blocked")
            host.endsWith(".local") || host.endsWith(".internal") || host.endsWith(".home.arpa") ->
                add("private hostname blocked: $host")
            isIpv6Literal(host) -> ipv6Error(host)?.let { add(it) }
            isNumericHostForm(host) -> ipv4Error(host)?.let { add(it) }
            else -> {
                val labels = host.split(".")
                if (labels.size < 2 || labels.any { it.isBlank() || !it.matches(Regex("[a-z0-9-]+")) } ||
                    labels.last().all { it.isDigit() }) add("hostname not a public name: $host")
            }
        }
    }

    private fun isIpv6Literal(host: String): Boolean = ":" in host

    private fun ipv6Error(host: String): String? {
        val h = host.substringBefore("%") // zone id never makes it public
        if (h == "::" || h == "::1") return "ipv6 loopback or unspecified blocked"
        val first = h.split(":").firstOrNull { it.isNotEmpty() }?.toIntOrNull(16) ?: return "ipv6 host does not parse"
        if (first in 0xfe80..0xfebf) return "ipv6 link local blocked"
        if (first in 0xfc00..0xfdff) return "ipv6 unique local blocked"
        if (first in 0xff00..0xffff) return "ipv6 multicast blocked"
        // IPv4 mapped or compatible tail, e.g. ::ffff:127.0.0.1
        val tail = h.substringAfterLast(":")
        if ("." in tail) return ipv4Error(tail)?.let { "ipv6 embedded $it" }
        return null
    }

    /** Dotted quads, plus integer, hex and octal tricks that parsers may accept. */
    private fun isNumericHostForm(host: String): Boolean =
        host.all { it.isDigit() } || host.startsWith("0x") ||
            host.split(".").all { part -> part.isNotEmpty() && part.all { it.isDigit() } }

    private fun ipv4Error(host: String): String? {
        val parts = host.split(".")
        if (parts.size != 4) return "numeric host form blocked: $host"
        val octets = parts.map { part ->
            if (part.length > 1 && part.startsWith("0")) return "ipv4 leading zero form blocked: $host"
            part.toIntOrNull()?.takeIf { it in 0..255 } ?: return "ipv4 octet out of range: $host"
        }
        val (a, b) = octets[0] to octets[1]
        return when {
            a == 0 -> "ipv4 this-network blocked"
            a == 10 -> "ipv4 private blocked"
            a == 127 -> "ipv4 loopback blocked"
            a == 169 && b == 254 -> "ipv4 link local blocked"
            a == 172 && b in 16..31 -> "ipv4 private blocked"
            a == 192 && b == 168 -> "ipv4 private blocked"
            a == 100 && b in 64..127 -> "ipv4 carrier grade nat blocked"
            a == 192 && b == 0 -> "ipv4 special registry blocked"
            a == 198 && b in 18..19 -> "ipv4 benchmarking blocked"
            a in 224..239 -> "ipv4 multicast blocked"
            a >= 240 -> "ipv4 reserved blocked"
            else -> null
        }
    }
}

// ---------------------------------------------------------------- evidence

/** One evidence card. Provenance is the source, and it is required. */
data class EvidenceCard(
    val title: String,
    val url: String,
    val snippet: String,
    val source: String,
    val retrievedAtMs: Long,
    val kind: ClaimKind = ClaimKind.STATED,
) {
    fun validationErrors(): List<String> = buildList {
        if (title.isBlank()) add("title blank")
        if (title.length > TITLE_BUDGET) add("title over budget: ${title.length} > $TITLE_BUDGET")
        if (snippet.isBlank()) add("snippet missing")
        if (snippet.length > SNIPPET_BUDGET) add("snippet over budget: ${snippet.length} > $SNIPPET_BUDGET")
        if (source.isBlank()) add("provenance source missing")
        if (retrievedAtMs <= 0) add("retrievedAt missing")
        addAll(EgressPolicy.validateResultUrl(url).map { "url: $it" })
    }

    fun isValid(): Boolean = validationErrors().isEmpty()

    /** One distilled line for the small context. Labelled, sourced, bounded. */
    fun distilled(maxChars: Int = 400): String =
        "[$kind] ${title.trim()} | $source | $url | ${snippet.replace(Regex("\\s+"), " ").trim()}"
            .take(maxChars)

    companion object {
        const val TITLE_BUDGET = 300
        const val SNIPPET_BUDGET = 600
    }
}

/** Map one search result into a card. Caller passes fields, kernel validates. */
fun searchResultToEvidenceCard(
    title: String, url: String, snippet: String, source: String, retrievedAtMs: Long,
): EvidenceCard = EvidenceCard(title.trim(), url.trim(), snippet.trim().take(EvidenceCard.SNIPPET_BUDGET),
    source.trim(), retrievedAtMs)

enum class ProposalType { EVIDENCE, LOOKING, OFFERING }

/**
 * A proposed record. The model, a search result or a frontier reply may
 * propose. Only Yusuf approval turns a proposal into a record.
 */
data class EvidenceProposal(
    val type: ProposalType,
    val category: Category?,
    val customLabel: String? = null,
    val title: String,
    val source: String,
    val fields: Map<String, String> = emptyMap(),
    val evidence: EvidenceCard? = null,
    val explicitIntent: Boolean = false,
    val consentToIntroduce: Boolean = false,
    val requiresYusufApproval: Boolean = true,
    val approvedByYusuf: Boolean = false,
    val untrustedOrigin: Boolean = false,
) {
    fun validationErrors(): List<String> = buildList {
        if (category == null) add("category required")
        if (category == Category.OTHER && customLabel.isNullOrBlank()) add("OTHER needs custom label")
        if (title.isBlank()) add("title blank")
        if (source.isBlank()) add("provenance source missing")
        if (!requiresYusufApproval) add("proposals always require Yusuf approval before record creation")
        if (type == ProposalType.EVIDENCE) {
            if (evidence == null) add("evidence proposal needs an evidence card")
            else addAll(evidence.validationErrors().map { "evidence: $it" })
        }
        // Personal categories fail closed on a single proposal too: no
        // explicit intent and consent, no record, whatever the model said.
        if (category != null && category in PERSONAL_CATEGORIES &&
            !(explicitIntent && consentToIntroduce))
            add("personal category: explicit intent and consent required, blocked")
    }

    fun isValid(): Boolean = validationErrors().isEmpty()

    /** Record creation gate. Valid is not enough, Yusuf must have approved. */
    fun canCreateRecord(): Boolean = isValid() && approvedByYusuf

    fun approve(): EvidenceProposal = copy(approvedByYusuf = true)

    /** Typed claim for the matcher. Evidence proposals are not claims. */
    fun toTypedClaim(): TypedClaim? {
        val cat = category ?: return null
        val side = when (type) {
            ProposalType.LOOKING -> Side.LOOKING
            ProposalType.OFFERING -> Side.OFFERING
            ProposalType.EVIDENCE -> return null
        }
        return TypedClaim(side, cat, customLabel, title, fields, ClaimKind.STATED, source,
            consentToIntroduce = consentToIntroduce, explicitIntent = explicitIntent)
    }
}

/** Pair gate for personal categories, reusing the kernel rule. */
fun personalProposalPairAllowed(looking: EvidenceProposal, offering: EvidenceProposal): Boolean {
    val a = looking.toTypedClaim() ?: return false
    val b = offering.toTypedClaim() ?: return false
    return personalMatchAllowed(a, b)
}

// ---------------------------------------------------------------- frontier

data class LabelledFact(val text: String, val kind: ClaimKind, val source: String)

/**
 * Exact frontier packet. Yusuf approves this exact text for this exact
 * provider before anything leaves the device. Any edit resets approval,
 * same rule as ApprovalEnvelope. Counterparty names are replaced before
 * the packet exists, and the packet never explains why.
 */
data class FrontierPacket(
    val goal: String,
    val facts: List<LabelledFact>,
    val unknowns: List<String>,
    val question: String,
    val outputSchema: String,
    val provider: String,
    val version: Int = 1,
    val approvedHash: String? = null,
) {
    /** The exact text that would be sent. Provider is approval metadata, not sent text. */
    fun render(): String = buildString {
        appendLine("GOAL: $goal")
        appendLine("FACTS:")
        facts.forEach { appendLine("[${it.kind} source: ${it.source}] ${it.text}") }
        appendLine("UNKNOWNS:")
        unknowns.forEach { appendLine(it) }
        appendLine("QUESTION: $question")
        appendLine("Reply with one JSON object only, exactly this shape:")
        append(outputSchema)
    }

    fun approvalView(): String = "Provider: $provider\nPacket hash: ${packetHash()}\n\n${render()}"

    fun packetHash(): String {
        val canonical = listOf(provider, version.toString(), render()).joinToString("\u0001")
        return MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    fun validationErrors(counterpartyNames: List<String> = emptyList()): List<String> = buildList {
        if (goal.isBlank()) add("goal blank")
        if (question.isBlank()) add("exact question blank")
        if (outputSchema.isBlank()) add("output schema blank")
        if (provider.isBlank()) add("provider blank")
        facts.filter { it.source.isBlank() }.forEach { add("fact provenance source missing: ${it.text.take(40)}") }
        addAll(AnonymityGate.violations(render(), counterpartyNames, commitmentReached = false))
    }

    fun approve(): FrontierPacket = copy(approvedHash = packetHash())
    fun isApprovedAndUnchanged(): Boolean = approvedHash != null && approvedHash == packetHash()

    fun edited(
        goal: String = this.goal, question: String = this.question,
        unknowns: List<String> = this.unknowns, provider: String = this.provider,
    ): FrontierPacket = copy(goal = goal, question = question, unknowns = unknowns,
        provider = provider, version = version + 1, approvedHash = null)
}

object FrontierPackets {
    const val DEFAULT_OUTPUT_SCHEMA: String =
        """{"summary":"string","proposals":[{"type":"EVIDENCE|LOOKING|OFFERING","category":"TRADE|RECRUITMENT|SERVICES|ASSETS|PARTNERSHIPS|HOUSING|LEARNING|MENTORING|COMMUNITY_HELP|ACTIVITIES|RELATIONSHIPS|OTHER","customLabel":"string or omit","title":"string","source":"string","fields":{}}],"unknowns":["string"]}"""

    private val GENERIC_NAME_TOKENS = setOf(
        "ltd", "llc", "gmbh", "company", "group", "holding", "international",
        "trade", "trading", "industries", "plastic", "plastics", "recycling",
    )

    /**
     * Replace counterparty names with a plain role label. Full name first,
     * then distinctive tokens, case insensitive. Nothing in the result
     * explains the replacement. Pass name variants the UI knows about.
     */
    fun redact(text: String, counterpartyNames: List<String>, replacement: String = "the other party"): String {
        var result = text
        val names = counterpartyNames.map { it.trim() }.filter { it.isNotBlank() }
            .sortedByDescending { it.length }
        for (name in names) {
            result = result.replace(Regex(Regex.escape(name), RegexOption.IGNORE_CASE), replacement)
        }
        for (name in names) {
            name.split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { it.length >= 4 && it.lowercase() !in GENERIC_NAME_TOKENS }
                .forEach { token ->
                    result = result.replace(
                        Regex("\\b" + Regex.escape(token) + "\\b", RegexOption.IGNORE_CASE), replacement)
                }
        }
        return result
    }

    fun build(
        goal: String,
        facts: List<LabelledFact>,
        unknowns: List<String>,
        question: String,
        provider: String,
        outputSchema: String = DEFAULT_OUTPUT_SCHEMA,
        counterpartyNames: List<String> = emptyList(),
    ): FrontierPacket = FrontierPacket(
        goal = redact(goal, counterpartyNames),
        facts = facts.map { it.copy(text = redact(it.text, counterpartyNames),
            source = redact(it.source, counterpartyNames)) },
        unknowns = unknowns.map { redact(it, counterpartyNames) },
        question = redact(question, counterpartyNames),
        outputSchema = outputSchema,
        provider = provider,
    )
}

data class FrontierReply(
    val summary: String,
    val proposals: List<EvidenceProposal>,
    val unknowns: List<String>,
    val errors: List<String>,
) {
    val valid: Boolean get() = errors.isEmpty()
}

/**
 * Validate a frontier reply as untrusted evidence. It must be one JSON
 * object with exactly summary, proposals, unknowns. Every proposal comes
 * back untrusted and still needing Yusuf approval, whatever the reply
 * claims about itself.
 */
fun validateFrontierReply(text: String): FrontierReply {
    val errors = StructuredOutputValidator.validateJsonObject(
        text, listOf("summary", "proposals", "unknowns")).toMutableList()
    val root = runCatching { JSONObject(text.trim()) }.getOrNull()
    if (root == null) {
        if (errors.isEmpty()) errors += "reply is not a JSON object"
        return FrontierReply("", emptyList(), emptyList(), errors)
    }
    val allowedKeys = setOf("summary", "proposals", "unknowns")
    root.keys().forEach { key -> if (key !in allowedKeys) errors += "unexpected key $key" }

    val summary = root.opt("summary") as? String
    if (summary.isNullOrBlank()) errors += "summary must be a non blank string"

    val unknowns = mutableListOf<String>()
    when (val raw = root.opt("unknowns")) {
        is JSONArray -> for (i in 0 until raw.length()) {
            val item = raw.opt(i) as? String
            if (item.isNullOrBlank()) errors += "unknowns[$i] must be a non blank string" else unknowns += item
        }
        null -> Unit // missing key already reported
        else -> errors += "unknowns must be an array"
    }

    val proposals = mutableListOf<EvidenceProposal>()
    when (val raw = root.opt("proposals")) {
        is JSONArray -> for (i in 0 until raw.length()) {
            val obj = raw.opt(i) as? JSONObject
            if (obj == null) { errors += "proposals[$i] must be an object"; continue }
            val type = (obj.opt("type") as? String)?.uppercase()
                ?.let { runCatching { ProposalType.valueOf(it) }.getOrNull() }
            if (type == null) errors += "proposals[$i].type invalid"
            val category = (obj.opt("category") as? String)?.uppercase()
                ?.let { runCatching { Category.valueOf(it) }.getOrNull() }
            if (category == null) errors += "proposals[$i].category invalid"
            val fields = mutableMapOf<String, String>()
            when (val rawFields = obj.opt("fields")) {
                is JSONObject -> rawFields.keys().forEach { key ->
                    val value = rawFields.opt(key) as? String
                    if (value == null) errors += "proposals[$i].fields.$key must be a string"
                    else fields[key] = value
                }
                null -> Unit
                else -> errors += "proposals[$i].fields must be an object"
            }
            val proposal = EvidenceProposal(
                type = type ?: ProposalType.EVIDENCE,
                category = category,
                customLabel = obj.opt("customLabel") as? String,
                title = (obj.opt("title") as? String).orEmpty(),
                source = (obj.opt("source") as? String).orEmpty(),
                fields = fields,
                // Evidence cards come from search, never from a reply's word.
                evidence = null,
                explicitIntent = false,
                consentToIntroduce = false,
                requiresYusufApproval = true,
                approvedByYusuf = false,
                untrustedOrigin = true,
            )
            // An EVIDENCE proposal from a reply has no card yet, that is
            // expected: Yusuf attaches real evidence before it can be a record.
            proposal.validationErrors()
                .filterNot { proposal.type == ProposalType.EVIDENCE && it.contains("evidence card") }
                .forEach { errors += "proposals[$i]: $it" }
            proposals += proposal
        }
        null -> Unit
        else -> errors += "proposals must be an array"
    }
    return FrontierReply(summary.orEmpty(), proposals, unknowns, errors)
}

// ---------------------------------------------------------------- sensitive screens

/**
 * Sensitive screen detector. Password, code, payment, captcha or card
 * surfaces stop the run and hand over to Yusuf. The operator never types
 * credentials, one time codes or payment details.
 */
object SensitiveScreen {
    private val patterns: List<Pair<String, Regex>> = listOf(
        "password" to Regex("(?i)\\b(password|passwd|passcode)\\b"),
        "one time code" to Regex("(?i)\\b(otp|one[- ]time (code|password)|verification code|2fa|two[- ]factor|authenticator code)\\b"),
        "payment" to Regex("(?i)\\b(payment|pay now|checkout|billing details)\\b"),
        "card" to Regex("(?i)\\b(credit card|debit card|card number|cvv|cvc|iban|bank account)\\b"),
        "captcha" to Regex("(?i)\\b(captcha|are you human|verify you are human|i am not a robot)\\b"),
        "sign in" to Regex("(?i)\\b(sign in|log in|login)\\b"),
    )
    private val urlPaths = listOf("/login", "/signin", "/sign-in", "/checkout", "/payment", "/captcha", "/otp")

    /** Reasons, each naming the signal and where it was seen. Empty means clear. */
    fun screen(url: String = "", title: String = "", text: String = ""): List<String> = buildList {
        val lowerUrl = url.lowercase()
        urlPaths.filter { it in lowerUrl }.forEach { add("sensitive url path $it") }
        for ((label, regex) in patterns) {
            if (regex.containsMatchIn(url)) add("$label in url")
            if (regex.containsMatchIn(title)) add("$label in title")
            if (regex.containsMatchIn(text)) add("$label in page text")
        }
    }

    fun stopReason(url: String = "", title: String = "", text: String = ""): String? {
        val hits = screen(url, title, text)
        if (hits.isEmpty()) return null
        return "Sensitive screen, stop and hand to Yusuf: ${hits.joinToString(", ")}. " +
            "Do not enter credentials, codes or payment details."
    }
}

// ---------------------------------------------------------------- stage labelling

enum class StageMode { LOCAL_MODEL, DETERMINISTIC_FALLBACK, BLOCKED }

data class StageDecision(
    val job: ModelJob,
    val mode: StageMode,
    val label: String,
    val reason: String,
)

/**
 * Honest stage labelling. A stage is called local model only when a
 * verified local model is actually available. Otherwise it is a named
 * deterministic fallback, or blocked. Drafting has no honest deterministic
 * fallback, so it blocks instead of faking copy.
 */
fun decideStage(job: ModelJob, verifiedLocalAvailable: Boolean): StageDecision {
    if (verifiedLocalAvailable) return StageDecision(job, StageMode.LOCAL_MODEL,
        "Local model", "verified local model available on this device")
    val fallback = when (job) {
        ModelJob.CLASSIFY -> "keyword classification in kernel"
        ModelJob.EXTRACT -> "typed field extraction rules in kernel"
        ModelJob.SUMMARISE_EVIDENCE -> "distilled evidence cards, no model summary"
        ModelJob.SCORE_ASSIST -> "deterministic matcher breakdown"
        ModelJob.PLAN_NEXT_STEP -> "deterministic plan from goal type"
        ModelJob.EVENT_FILTER -> "keyword and rule filter in kernel"
        ModelJob.DRAFT -> null
    }
    return if (fallback != null) StageDecision(job, StageMode.DETERMINISTIC_FALLBACK,
        "Deterministic fallback", "no verified local model, using $fallback")
    else StageDecision(job, StageMode.BLOCKED,
        "Blocked", "no verified local model and no honest deterministic fallback for $job. " +
            "Frontier packet with Yusuf exact approval is the separate route, never silent.")
}

enum class StructuredNextAction { ACCEPT, REPAIR_ONCE, FAIL_HONESTLY }

data class StructuredOutcome(
    val valid: Boolean,
    val text: String?,
    val attempts: Int,
    val repairUsed: Boolean,
    val errors: List<String>,
)

/**
 * Structured output retry, pure. Validate, one repair attempt at most,
 * then fail honestly with the errors. No loop, no pretending.
 */
object StructuredRetry {
    const val MAX_REPAIR_ATTEMPTS = 1

    fun nextAction(errors: List<String>, repairAttemptsUsed: Int): StructuredNextAction = when {
        errors.isEmpty() -> StructuredNextAction.ACCEPT
        repairAttemptsUsed < MAX_REPAIR_ATTEMPTS -> StructuredNextAction.REPAIR_ONCE
        else -> StructuredNextAction.FAIL_HONESTLY
    }

    fun evaluate(
        firstText: String,
        requiredKeys: List<String>,
        repair: ((List<String>) -> String?)? = null,
    ): StructuredOutcome {
        val firstErrors = StructuredOutputValidator.validateJsonObject(firstText, requiredKeys)
        if (firstErrors.isEmpty())
            return StructuredOutcome(true, firstText, attempts = 1, repairUsed = false, errors = emptyList())
        if (repair == null)
            return StructuredOutcome(false, null, attempts = 1, repairUsed = false, errors = firstErrors)
        val repaired = repair(firstErrors)
            ?: return StructuredOutcome(false, null, attempts = 2, repairUsed = true,
                errors = firstErrors + "repair produced nothing")
        val repairErrors = StructuredOutputValidator.validateJsonObject(repaired, requiredKeys)
        return if (repairErrors.isEmpty())
            StructuredOutcome(true, repaired, attempts = 2, repairUsed = true, errors = emptyList())
        else
            StructuredOutcome(false, null, attempts = 2, repairUsed = true, errors = repairErrors)
    }
}

// ---------------------------------------------------------------- context

/** Distill one observation for the small context. Whitespace collapsed, bounded. */
fun distillObservation(text: String, maxChars: Int = 300): String =
    text.replace(Regex("\\s+"), " ").trim().take(maxChars)

/**
 * Context manifest for one step, built with ContextCompiler. Goal slice,
 * run state, pending steer, distilled evidence and observations, the one
 * allowed tool for this step, and the step output schema. Guaranteed
 * within budget: cards drop first, then summaries shrink.
 */
fun contextManifestForStep(
    goal: String,
    run: OperatorRun,
    step: StepSpec,
    evidence: List<EvidenceCard> = emptyList(),
    observations: List<String> = emptyList(),
    charBudget: Int = 6000,
): ContextManifest {
    val state = buildString {
        append("run ${run.id} state ${run.state} step ${run.stepIndex} ${step.kind} ${step.title}")
        run.blockedReason?.let { append(" blocked: $it") }
        run.pendingSteer().forEach { append(" steer: ${distillObservation(it.text, 160)}") }
    }
    val cards = evidence.map { it.distilled() } +
        observations.map { "[OBS] ${distillObservation(it)}" }
    var manifest = ContextCompiler.compile(
        goal = goal, state = state, evidence = cards,
        tools = listOf(step.tool), schema = step.outputSchema, charBudget = charBudget,
    )
    // ContextCompiler drops cards to fit. If the fixed parts alone still
    // bust a tight budget, shrink them in a fixed order, schema last.
    while (!manifest.withinBudget()) {
        manifest = when {
            manifest.evidenceCards.isNotEmpty() ->
                manifest.copy(evidenceCards = manifest.evidenceCards.dropLast(1))
            manifest.stateSummary.length > 80 ->
                manifest.copy(stateSummary = manifest.stateSummary.take(manifest.stateSummary.length / 2))
            manifest.goalSlice.length > 80 ->
                manifest.copy(goalSlice = manifest.goalSlice.take(manifest.goalSlice.length / 2))
            manifest.outputSchema.length > 40 ->
                manifest.copy(outputSchema = manifest.outputSchema.take(manifest.outputSchema.length / 2))
            manifest.stateSummary.isNotEmpty() -> manifest.copy(stateSummary = "")
            manifest.goalSlice.isNotEmpty() -> manifest.copy(goalSlice = "")
            manifest.outputSchema.isNotEmpty() -> manifest.copy(outputSchema = "")
            else -> break
        }
    }
    check(manifest.withinBudget()) { "context manifest over budget ${manifest.totalChars}/${manifest.charBudget}" }
    return manifest
}
