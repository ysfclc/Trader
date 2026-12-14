package com.yusufculcu.trader.rebuild.kernel

import java.security.MessageDigest
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Deterministic kernel for the Trader rebuild.
 *
 * In SUZEK we have Zara, a frontier agent. In Trader we have local AI only,
 * small context, weaker reasoning. So everything Zara carries implicitly
 * becomes explicit structure here: typed claims, scoring, anonymity, copy
 * gate, timing, approvals, queue law, context budgets, capability truth.
 * The model proposes. This kernel validates. Neither the model nor the
 * execution runtime owns security policy (Memo research, 2026-12-11).
 */

enum class Category { TRADE, RECRUITMENT, SERVICES, ASSETS, PARTNERSHIPS, HOUSING, LEARNING, MENTORING, COMMUNITY_HELP, ACTIVITIES, RELATIONSHIPS, OTHER }

val PERSONAL_CATEGORIES = setOf(Category.RELATIONSHIPS, Category.HOUSING, Category.LEARNING, Category.MENTORING, Category.COMMUNITY_HELP, Category.ACTIVITIES)

enum class ClaimKind { STATED, INFERRED_STRUCTURAL, UNKNOWN }
enum class EntityKind { PERSON, COMPANY, ORGANISATION, PLACE, ASSET, OTHER }
enum class Side { LOOKING, OFFERING }

/** Typed claim. Inference is never presented as intent. Provenance required. */
data class TypedClaim(
    val side: Side,
    val category: Category,
    val customLabel: String? = null,
    val title: String,
    val fields: Map<String, String> = emptyMap(),
    val kind: ClaimKind = ClaimKind.STATED,
    val source: String,
    val firstSource: Boolean = false,
    val consentToIntroduce: Boolean = false,
    val explicitIntent: Boolean = false,
) {
    fun validationErrors(): List<String> = buildList {
        if (title.isBlank()) add("title blank")
        if (source.isBlank()) add("provenance source missing")
        if (category == Category.OTHER && customLabel.isNullOrBlank()) add("OTHER needs custom label")
    }
}

/** Personal categories fail closed without both-side explicit intent + consent. */
fun personalMatchAllowed(looking: TypedClaim, offering: TypedClaim): Boolean {
    val personal = looking.category in PERSONAL_CATEGORIES || offering.category in PERSONAL_CATEGORIES
    if (!personal) return true
    return looking.explicitIntent && offering.explicitIntent &&
        looking.consentToIntroduce && offering.consentToIntroduce
}

data class ScoreBreakdown(
    val categoryFit: Int, val fieldFit: Int, val termsFit: Int,
    val evidenceStrength: Int, val firstSourceBonus: Int,
    val confidence: Int, // separate from qualification, never merged into total
    val reasons: List<String>,
) { val total: Int get() = (categoryFit + fieldFit + termsFit + evidenceStrength + firstSourceBonus).coerceIn(0, 100) }

/** Deterministic matcher. Same inputs, same score, visible breakdown. */
object Matcher {
    fun score(looking: TypedClaim, offering: TypedClaim, sharedEvidenceCount: Int = 0): ScoreBreakdown {
        val reasons = mutableListOf<String>()
        val categoryFit = when {
            looking.category != offering.category -> { reasons += "category mismatch"; 0 }
            looking.category == Category.OTHER && looking.customLabel != offering.customLabel -> { reasons += "custom label mismatch"; 5 }
            else -> { reasons += "same category"; 30 }
        }
        val sharedKeys = looking.fields.keys.intersect(offering.fields.keys)
        val matching = sharedKeys.count { looking.fields[it]?.equals(offering.fields[it], true) == true }
        val fieldFit = if (sharedKeys.isEmpty()) { reasons += "no shared typed fields yet"; 0 }
            else (30.0 * matching / sharedKeys.size).toInt().also { reasons += "$matching of ${sharedKeys.size} shared fields match" }
        val termsFit = listOf("quantity", "location", "priceBasis", "timing").count {
            val a = looking.fields[it]; val b = offering.fields[it]
            a != null && b != null && a.equals(b, true)
        } * 5
        if (termsFit > 0) reasons += "terms overlap $termsFit"
        val evidence = (sharedEvidenceCount.coerceIn(0, 4) * 5).also {
            if (it == 0) reasons += "no shared evidence yet"
        }
        val firstSource = if (offering.firstSource || looking.firstSource) { reasons += "first source"; 10 } else 0
        val stated = listOf(looking, offering).count { it.kind == ClaimKind.STATED }
        val confidence = (stated * 30 + sharedEvidenceCount.coerceIn(0, 4) * 10).coerceIn(0, 100)
        if (!personalMatchAllowed(looking, offering)) reasons += "personal category: consent missing, match blocked"
        return ScoreBreakdown(categoryFit, fieldFit, termsFit, evidence, firstSource, confidence, reasons)
    }
    fun matchable(looking: TypedClaim, offering: TypedClaim): Boolean =
        looking.validationErrors().isEmpty() && offering.validationErrors().isEmpty() &&
            looking.category == offering.category && personalMatchAllowed(looking, offering)
}

/** Silent anonymity: never explain it, just do not leak the counterparty name. */
object AnonymityGate {
    private val explanationPhrases = listOf(
        "anonymous", "anonymity", "cannot share the name", "can't share the name",
        "name withheld", "identity withheld", "confidential client", "undisclosed client",
    )
    fun violations(draft: String, counterpartyNames: List<String>, commitmentReached: Boolean): List<String> = buildList {
        val lower = draft.lowercase()
        explanationPhrases.filter { it in lower }.forEach { add("explains anonymity: $it") }
        if (!commitmentReached) counterpartyNames.filter { it.isNotBlank() && lower.contains(it.lowercase()) }
            .forEach { add("counterparty name leaked before commitment: $it") }
    }
}

/** Copy gate basics. A rule given once becomes a system gate. */
object CopyGate {
    private val stockPhrases = listOf(
        "excited", "thrilled", "passionate", "proven track record", "ideal candidate",
        "perfect fit", "leverage", "dynamic", "robust", "seamless", "foster",
        "streamline", "delve", "showcase", "utilize", "thank you for considering",
        "happy to talk", "i would be glad", "furthermore", "moreover", "additionally",
        "not only", "dear team", "dear hiring team",
    )
    fun violations(
        draft: String, language: String = "en", englishTranslation: String? = null,
        isFormField: Boolean = false, maxWords: Int = 120,
    ): List<String> = buildList {
        if ("—" in draft || "–" in draft) add("em dash")
        if ("*" in draft) add("asterisk")
        if (draft.lines().any { it.trimStart().startsWith("- ") || it.trimStart().startsWith("•") }) add("bullet list")
        if (draft.lines().any { Regex("^\\s*\\d+[.)]\\s").containsMatchIn(it) }) add("numbered list")
        val lower = draft.lowercase()
        stockPhrases.filter { it in lower }.forEach { add("stock phrase: $it") }
        if (Regex("(?m)^(best regards|kind regards|sincerely|regards),?$").containsMatchIn(lower)) add("signature sign off")
        if (isFormField && Regex("(?i)\\b(hello|hi|dear)\\b").containsMatchIn(draft.take(40))) add("greeting in form field")
        val words = draft.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.size
        if (words > maxWords) add("over word cap: $words > $maxWords")
        if (language != "en" && language != "tr" && englishTranslation.isNullOrBlank())
            add("non English draft needs English translation beside it, not sent")
    }
}

/** Exact approval envelope. Any change resets approval. Sent history immutable. */
data class ApprovalEnvelope(
    val recipient: String, val channel: String, val sender: String,
    val subject: String? = null, val body: String, val links: List<String> = emptyList(),
    val attachments: List<String> = emptyList(), val timingChoice: String,
    val version: Int = 1, val approvedHash: String? = null,
) {
    fun payloadHash(): String {
        val canonical = listOf(recipient, channel, sender, subject ?: "", body,
            links.joinToString(","), attachments.joinToString(","), timingChoice, version.toString())
            .joinToString("\u0001")
        return MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
    fun approve(): ApprovalEnvelope = copy(approvedHash = payloadHash())
    fun isApprovedAndUnchanged(): Boolean = approvedHash != null && approvedHash == payloadHash()
    fun edited(newBody: String): ApprovalEnvelope =
        copy(body = newBody, version = version + 1, approvedHash = null)
}

enum class ContactKind { DIRECT_PERSON, COMMENT, POST, REEL, STORY, PUBLISH_OWN, JOB_APPLICATION, RESEARCH, DRAFTING, REPLY_CHECK }
enum class TimingChoice { SEND_NOW_ANYWAY, SCHEDULE_NEXT_WORK_WINDOW, EXCEPTION_FOR_PERSON }

/**
 * Outreach timing scope, corrected 2026-12-12: recipient local Mon-Fri
 * 09:00-17:00 applies ONLY to direct outbound contact with a person.
 * Never comments, posts, publishing own content, job applications, research.
 */
object TimingGate {
    fun gated(kind: ContactKind): Boolean = kind == ContactKind.DIRECT_PERSON
    fun inWorkWindow(now: Instant, recipientZone: ZoneId): Boolean {
        val local = ZonedDateTime.ofInstant(now, recipientZone)
        return local.dayOfWeek !in setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) && local.hour in 9..16
    }
    fun nextWorkWindow(now: Instant, recipientZone: ZoneId): Instant {
        var candidate = ZonedDateTime.ofInstant(now, recipientZone)
            .withHour(9).withMinute(0).withSecond(0).withNano(0)
        if (!candidate.toInstant().isAfter(now)) candidate = candidate.plusDays(1)
        while (candidate.dayOfWeek in setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)) candidate = candidate.plusDays(1)
        return candidate.toInstant()
    }
    /** Returns null if may go now, else the scheduled instant. Choice is Yusuf's at approval. */
    fun resolve(kind: ContactKind, choice: TimingChoice, now: Instant, recipientZone: ZoneId): Instant? = when {
        !gated(kind) -> null
        inWorkWindow(now, recipientZone) -> null
        choice == TimingChoice.SEND_NOW_ANYWAY || choice == TimingChoice.EXCEPTION_FOR_PERSON -> null
        else -> nextWorkWindow(now, recipientZone)
    }
}

/** Duplicate and double-touch guard. Kernel check, not model memory. */
object DuplicateGuard {
    fun key(entityId: String, channel: String, purpose: String): String =
        listOf(entityId, channel, purpose).joinToString("|") { it.trim().lowercase() }
    fun alreadyTouched(historyKeys: Set<String>, entityId: String, channel: String, purpose: String): Boolean =
        key(entityId, channel, purpose) in historyKeys
}

enum class QueueOwner { YUSUF, ZARA_LOCAL, BLOCKED_ZARA, GRANTED_QUEUED }
data class QueueItem(val id: String, val title: String, val owner: QueueOwner, val decided: Boolean = false, val duplicateOf: String? = null)

/** Needs-you queue law: only what truly needs Yusuf now. Decided items leave at once. */
object NeedsYouQueue {
    fun forYusuf(items: List<QueueItem>): List<QueueItem> =
        items.filter { it.owner == QueueOwner.YUSUF && !it.decided && it.duplicateOf == null }
    fun collapsedCounts(items: List<QueueItem>): Map<QueueOwner, Int> =
        items.filter { !it.decided }.groupingBy { it.owner }.eachCount()
}

/** Small-context manifest compiler. Hard budgets. Inspectable. No transcript dumps. */
data class ContextManifest(
    val goalSlice: String, val stateSummary: String, val evidenceCards: List<String>,
    val allowedTools: List<String>, val outputSchema: String, val charBudget: Int,
) {
    val totalChars: Int get() = goalSlice.length + stateSummary.length +
        evidenceCards.sumOf { it.length } + allowedTools.sumOf { it.length } + outputSchema.length
    fun withinBudget(): Boolean = totalChars <= charBudget
    fun render(): String = buildString {
        appendLine("GOAL: $goalSlice"); appendLine("STATE: $stateSummary")
        evidenceCards.forEachIndexed { i, c -> appendLine("EVIDENCE ${i + 1}: $c") }
        appendLine("TOOLS: ${allowedTools.joinToString(", ")}")
        appendLine("OUTPUT: $outputSchema"); appendLine("BUDGET: $totalChars/$charBudget chars")
    }
}
object ContextCompiler {
    fun compile(goal: String, state: String, evidence: List<String>, tools: List<String>,
                schema: String, charBudget: Int = 6000, maxCards: Int = 5): ContextManifest {
        val cards = evidence.take(maxCards).map { it.take(800) }
        var manifest = ContextManifest(goal.take(500), state.take(1000), cards, tools.take(8), schema.take(500), charBudget)
        while (!manifest.withinBudget() && manifest.evidenceCards.isNotEmpty()) {
            manifest = manifest.copy(evidenceCards = manifest.evidenceCards.dropLast(1))
        }
        return manifest
    }
}

/** Capability registry: readiness truth, fail closed. No fake labels. */
data class Capability(
    val id: String, val title: String, val ready: Boolean, val blocker: String? = null,
    val sideEffect: String, val postcondition: String,
)
object CapabilityRegistry {
    val all: List<Capability> = listOf(
        Capability("graph.read", "Read matching graph", true, null, "none", "records returned with provenance"),
        Capability("run.create", "Create durable run", true, null, "local write", "run row exists after reload"),
        Capability("export.rows", "Export rows readable on phone", true, null, "local read", "rows shown before share"),
        Capability("browser.view", "Trader browser view", true, null, "network read", "page visible to Yusuf"),
        Capability("import.review", "Import with review report", true, null, "local write after Yusuf confirms", "postcondition counts match report, re-import deduped"),
        Capability("match.cards", "Match cards and trace", true, null, "local write on Yusuf decision", "state survives reload"),
        Capability("model.local", "Local model inference", false,
            "No verified model file on this device yet. Run the model self test in More.",
            "local compute", "structured output validated"),
        Capability("search.web", "Web search adapter", true, null,
            "network read, DuckDuckGo HTML allowlist only, egress policy in kernel",
            "evidence cards with source, URL and retrieval time; phone proof still open"),
        Capability("frontier.packet", "Frontier packet escalation", true, null,
            "Yusuf approves exact packet, opens browser chat himself, no auto-submit",
            "reply stored as untrusted evidence and validated"),
        Capability("run.operator", "Operator run journal", true, null,
            "local write, search read, browser visible",
            "steps persisted, steer pause stop recorded, recovery on restart"),
        Capability("apps.control", "Android app control", false,
            "Sideload build has no accessibility declaration, by design, so Play Protect lets it install. Operator build by ADB at milestone 5.",
            "app actions", "observed state matches intended state"),
        Capability("send.external", "External send", false,
            "Trader sends nothing in milestone 2. SUZEK and Social pause not lifted; exact approval always required regardless.",
            "external send", "sent record immutable, no duplicate"),
    )
    fun require(id: String): Capability {
        val cap = all.firstOrNull { it.id == id } ?: error("unknown capability $id")
        check(cap.ready) { "capability $id not ready: ${cap.blocker}" }
        return cap
    }
}

/** Run journal lease recovery. Silence past lease recovers, uncertain side effects never blindly replay. */
enum class RunState { QUEUED, RUNNING, WAITING_YUSUF, BLOCKED, DONE, FAILED, RECOVERED }
data class RunLease(val runId: String, val heartbeatAtMs: Long, val leaseMs: Long, val sideEffectUncertain: Boolean = false)
object RunRecovery {
    fun isStale(lease: RunLease, nowMs: Long): Boolean = nowMs - lease.heartbeatAtMs > lease.leaseMs
    fun recoveryAction(lease: RunLease, nowMs: Long): String = when {
        !isStale(lease, nowMs) -> "leave running"
        lease.sideEffectUncertain -> "block with exact reason, check live state before any retry"
        else -> "requeue with attempt history"
    }
}

/** Independent postcondition verification. Done means checked, not claimed. */
fun interface PostconditionVerifier { fun verify(expected: String, observed: String?): Boolean }
object ExactPostcondition : PostconditionVerifier {
    override fun verify(expected: String, observed: String?): Boolean =
        observed != null && expected.trim() == observed.trim()
}

/** Nedim plastic typed template. Template only, no fake records seeded. */
object PlasticTemplate {
    val requiredFields = listOf("polymer", "form", "quantity", "location", "priceBasis")
    val evidenceRequired = listOf("photo of actual stock", "video of actual stock")
    val polymers = listOf("PE", "ABS", "PP Moplen", "PA nylon", "crystal ABS", "Eltex pipe grade", "other stated")
    val forms = listOf("baled scrap", "computer housing scrap", "TV housing scrap", "virgin sealed 25 kg bags", "other stated")
    fun missingFields(fields: Map<String, String>): List<String> =
        requiredFields.filter { fields[it].isNullOrBlank() }
    fun readyForMatch(fields: Map<String, String>, evidenceKinds: List<String>): Boolean =
        missingFields(fields).isEmpty() && evidenceKinds.any { it.contains("photo", true) }
}

/** Multi-angle company intelligence labels. Stated vs inferred vs unknown. */
val COMPANY_ANGLES = listOf("outputs", "inputs", "packaging", "machinery", "services", "capacity",
    "distribution", "hiring", "assets", "partnerships", "logistics", "testing", "recycling", "byproducts")
