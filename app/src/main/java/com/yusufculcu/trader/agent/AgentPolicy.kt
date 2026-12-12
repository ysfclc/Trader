package com.yusufculcu.trader.agent

import java.net.URI
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Trust and policy plane. Deterministic code owns authorization; the model,
 * an independent reviewer and a frontier model can advise but none of them
 * can grant permission. Intelligence is not execution, and neither owns
 * security policy.
 */
object AgentPolicy {

    // ---- Commit classification -------------------------------------------

    private val commitPatterns = listOf(
        Regex("(?i)\\b(send|submit|publish|post|share|pay|buy|purchase|checkout|order|delete|remove|confirm|accept|agree|sign|book|reserve|apply|wyślij|opublikuj|zapłać|kup|usuń|gönder|yayınla|öde|satın al|sil)\\b"),
        Regex("(?i)(place order|complete purchase|confirm payment|send message|post comment)")
    )

    /** True when tapping an element with this label would commit externally. */
    fun labelCommits(label: String): Boolean = commitPatterns.any { it.containsMatchIn(label) }

    private val outreachPatterns = listOf(
        Regex("(?i)\\b(send|message|reply|comment|dm|wyślij|odpowiedz|gönder|cevapla)\\b")
    )

    fun labelIsOutreach(label: String): Boolean = outreachPatterns.any { it.containsMatchIn(label) }

    // ---- Sensitive screens: hard stop, human takeover ---------------------

    private val sensitivePatterns: List<Pair<String, Regex>> = listOf(
        "password" to Regex("(?i)(password|hasło|şifre|parola)"),
        "one-time code" to Regex("(?i)(one[- ]?time (code|password)|verification code|otp|kod weryfikacyjny|doğrulama kodu|2fa|two[- ]?factor)"),
        "payment" to Regex("(?i)(card number|numer karty|kart numarası|cvv|cvc|expiry date|pay now|zapłać teraz|şimdi öde)"),
        "captcha" to Regex("(?i)(captcha|i'?m not a robot|nie jestem robotem|robot değilim|verify you are human)"),
        "security challenge" to Regex("(?i)(security check|kontrola bezpieczeństwa|güvenlik kontrolü|suspicious activity)")
    )

    /**
     * Deterministic detector over a distilled observation. Returns the stop
     * reason or null. On a stop the kernel relinquishes model control first
     * and Yusuf takes over; the run re-observes afterwards and any changed
     * destination or payload needs fresh approval.
     */
    fun sensitiveStop(observation: AgentObservation): String? {
        if (observation.elements.any { it.label == "password field" }) {
            return "password field on screen"
        }
        val haystack = (observation.title + "\n" + observation.textExcerpt.take(4_000) + "\n" +
            observation.elements.joinToString("\n") { it.label })
        for ((reason, pattern) in sensitivePatterns) {
            if (pattern.containsMatchIn(haystack)) return "$reason on screen"
        }
        return null
    }

    // ---- Egress destination policy ----------------------------------------

    /**
     * Browser and search egress: public HTTPS only. Private-network and
     * credential-bearing URLs fail closed; a missing capability never falls
     * back to a less safe runtime.
     */
    fun egressAllowed(url: String): Boolean {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        if (uri.scheme?.lowercase() != "https") return false
        if (uri.rawUserInfo != null) return false
        val host = uri.host?.lowercase() ?: return false
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) return false
        if (isPrivateIp(host)) return false
        return host.contains('.')
    }

    private fun isPrivateIp(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4 || parts.any { it.toIntOrNull() == null }) return false
        val a = parts[0].toInt(); val b = parts[1].toInt()
        return a == 10 || a == 127 || a == 0 ||
            (a == 172 && b in 16..31) || (a == 192 && b == 168) ||
            (a == 169 && b == 254)
    }

    // ---- Package safety for app control -----------------------------------

    /** Packages the agent must never drive: system security surfaces. */
    private val blockedPackages = setOf(
        "com.android.settings",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller"
    )

    fun packageAllowed(packageName: String, ownPackage: String): Boolean =
        packageName.isNotBlank() && packageName != ownPackage && packageName !in blockedPackages

    // ---- Outreach timing gate ---------------------------------------------
    // Recipient-local Monday to Friday 09:00 to 17:00, staggered by the
    // queue. Approval is not immediate-send permission outside the window.
    // Exceptions: Yusuf explicit urgent, or an already active conversation.

    data class TimingDecision(val allowed: Boolean, val reason: String, val nextWindowStartMillis: Long? = null)

    fun outreachTiming(
        nowMillis: Long,
        recipientTimeZone: String?,
        urgent: Boolean,
        activeConversation: Boolean,
        fallbackZone: ZoneId = ZoneId.systemDefault()
    ): TimingDecision {
        if (urgent) return TimingDecision(true, "Yusuf marked urgent")
        if (activeConversation) return TimingDecision(true, "already active conversation")
        val zone = recipientTimeZone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: fallbackZone
        val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zone)
        val inWindow = now.dayOfWeek !in setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) &&
            now.hour in 9..16
        if (inWindow) return TimingDecision(true, "inside recipient window $zone")
        var candidate = now.withHour(9).withMinute(0).withSecond(0).withNano(0)
        if (!candidate.isAfter(now)) candidate = candidate.plusDays(1)
        while (candidate.dayOfWeek in setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)) {
            candidate = candidate.plusDays(1)
        }
        return TimingDecision(
            allowed = false,
            reason = "outside recipient Mon-Fri 09:00-17:00 ($zone); snoozed to next window",
            nextWindowStartMillis = candidate.toInstant().toEpochMilli()
        )
    }

    // ---- Redaction and silent anonymity -----------------------------------

    private val secretPatterns = listOf(
        Regex("(?i)(password|hasło|şifre|otp|token|api[_ -]?key|secret)\\s*[:=]\\s*\\S+"),
        Regex("\\b\\d{13,19}\\b"), // card-like numbers
        Regex("(?i)bearer\\s+[A-Za-z0-9._-]+")
    )

    /** Raw secrets never enter model context, journals shown externally, or packets. */
    fun redactSecrets(text: String): String {
        var out = text
        for (pattern in secretPatterns) out = pattern.replace(out, "[redacted]")
        return out
    }

    /**
     * Withhold counterparty identity until commitment. The name is replaced
     * by a role label; nothing in the output explains that anything was
     * withheld. Internal labels stay internal.
     */
    fun withholdNames(text: String, withheld: Map<String, String>): String {
        var out = text
        for ((name, roleLabel) in withheld) {
            if (name.isBlank()) continue
            out = out.replace(name, roleLabel, ignoreCase = true)
        }
        return out
    }
}

/**
 * Frontier escalation packet. Built by the kernel, previewed and approved by
 * Yusuf with the exact provider before anything is pasted or submitted.
 * Contains provenance and unknowns; withheld counterparty identity is absent,
 * with no explanation of its absence. The frontier reply returns as
 * untrusted evidence and can advise, never grant permission.
 */
data class FrontierPacket(
    val providerId: String,
    val goal: String,
    val knownFacts: List<String>,
    val unknowns: List<String>,
    val question: String,
    val requiredOutputSchema: String
) {
    fun render(): String = buildString {
        append("TASK\n").append(goal).append("\n\n")
        append("KNOWN FACTS (with provenance)\n")
        if (knownFacts.isEmpty()) append("- none established yet\n")
        knownFacts.forEach { append("- ").append(it).append('\n') }
        append("\nUNKNOWNS\n")
        if (unknowns.isEmpty()) append("- none recorded\n")
        unknowns.forEach { append("- ").append(it).append('\n') }
        append("\nQUESTION\n").append(question).append("\n\n")
        append("ANSWER FORMAT\n").append(requiredOutputSchema).append('\n')
        append("Label every claim STATED, INFERRED_STRUCTURAL or UNKNOWN. ")
        append("Do not invent names, prices, terms or intent.")
    }

    val hash: String get() = ApprovalEnvelope.sha256Hex(providerId + "\n" + render())
}

object FrontierProviders {
    data class Provider(val id: String, val label: String, val url: String, val host: String)

    /** Configurable common frontier chat sites. Login/submission is device-tested only. */
    val all: List<Provider> = listOf(
        Provider("chatgpt", "ChatGPT", "https://chatgpt.com/", "chatgpt.com"),
        Provider("claude", "Claude", "https://claude.ai/new", "claude.ai"),
        Provider("gemini", "Gemini", "https://gemini.google.com/app", "gemini.google.com"),
        Provider("grok", "Grok", "https://grok.com/", "grok.com")
    )

    fun byId(id: String): Provider? = all.firstOrNull { it.id == id }
}

/**
 * Durable responsibility: proactive read-only observation is separated from
 * action-taking routines. A responsibility declares scope, trigger, budget,
 * quiet hours, cooldown and notification policy. Android cannot guarantee
 * always-on background work, so scheduling is a seam: due responsibilities
 * are evaluated when Trader runs and queue a traceable read-only run.
 * Nothing here claims background execution Android cannot deliver.
 */
data class AgentResponsibility(
    val id: String,
    val title: String,
    val goal: String,
    val scope: String,
    val intervalMillis: Long,
    val readOnly: Boolean = true,
    val maxStepsPerRun: Int = 8,
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 7,
    val cooldownMillis: Long = 3_600_000L,
    val notifyPolicy: String = "ONLY_FINDINGS",
    val enabled: Boolean = true,
    val lastRunAt: Long? = null,
    val nextDueAt: Long = 0L,
    val createdAt: Long = 0L
) {
    fun isDue(nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (!enabled || nowMillis < nextDueAt) return false
        if (lastRunAt != null && nowMillis - lastRunAt < cooldownMillis) return false
        val hour = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zone).hour
        val quiet = if (quietStartHour <= quietEndHour) {
            hour in quietStartHour until quietEndHour
        } else {
            hour >= quietStartHour || hour < quietEndHour
        }
        return !quiet
    }

    fun afterRun(nowMillis: Long): AgentResponsibility =
        copy(lastRunAt = nowMillis, nextDueAt = nowMillis + intervalMillis)
}

/**
 * Truthful model capability profile for the Model Manager. Routing is
 * capability- and resource-based, never keyword-based, and never silently
 * falls back to a remote model. Structured-output reliability is measured
 * from journal outcomes, not assumed from the model name.
 */
data class ModelProfile(
    val modelId: String,
    val installed: Boolean,
    val contextBudgetChars: Int,
    val maxOutputTokens: Int,
    val structuredAttempts: Int = 0,
    val structuredValid: Int = 0,
    val lastLatencyMillis: Long? = null,
    val lastFailure: String? = null,
    val readiness: String
) {
    val structuredReliability: Double?
        get() = if (structuredAttempts == 0) null else structuredValid.toDouble() / structuredAttempts

    companion object {
        /** Packet budget by model class: smaller model, smaller packet. */
        fun budgetFor(maxOutputTokens: Int): ContextBudget = when {
            maxOutputTokens <= 700 -> ContextBudget(maxChars = 6_000)
            maxOutputTokens <= 1_200 -> ContextBudget(
                maxChars = 9_000, maxObservationChars = 3_400, maxCards = 6, maxElements = 32
            )
            else -> ContextBudget(
                maxChars = 12_000, maxObservationChars = 4_600, maxCards = 8, maxElements = 40
            )
        }
    }
}

/** Shared deterministic packet construction: approval preview and execution render identically. */
object FrontierPacketBuilder {
    fun build(
        goal: String,
        question: String,
        providerId: String,
        cards: List<AgentCard>,
        withheld: Map<String, String>
    ): FrontierPacket {
        fun clean(text: String) = AgentPolicy.withholdNames(AgentPolicy.redactSecrets(text), withheld)
        val facts = cards.filter { it.claimClass != AgentCard.CLAIM_UNKNOWN }.take(10).map { card ->
            clean("[${card.id}] ${card.claimClass} ${card.title}: ${card.summary}" +
                (card.sourceUrl?.let { " (source: $it)" } ?: " (provenance: ${card.provenance})"))
        }
        val unknowns = cards.filter { it.claimClass == AgentCard.CLAIM_UNKNOWN }.take(8)
            .map { clean(it.title + ": " + it.summary) }
            .ifEmpty { listOf("Commercial terms, identity commitment and intent are not established.") }
        return FrontierPacket(
            providerId = FrontierProviders.byId(providerId)?.id ?: "chatgpt",
            goal = clean(goal),
            knownFacts = facts,
            unknowns = unknowns,
            question = clean(question),
            requiredOutputSchema = "JSON list of proposals: " +
                "[{\"kind\":\"EVIDENCE|NEED_CANDIDATE|CAPABILITY_CANDIDATE|MATCH_NOTE\"," +
                "\"title\":\"...\",\"summary\":\"...\",\"claimClass\":\"STATED|INFERRED_STRUCTURAL|UNKNOWN\"," +
                "\"source\":\"...\"}] plus a short plain-language note."
        )
    }
}
