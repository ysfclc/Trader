package com.yusufculcu.trader.domain

import java.security.MessageDigest
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/**
 * SUZEK universal domain vocabulary and deterministic rules.
 *
 * Someone is looking for something. Someone is offering something. SUZEK finds both.
 * Trade, recruitment, services, assets and partnerships share this one model.
 * Unknown is never a pass. Value ranks investigation, it never overrides evidence.
 */

object SuzekDomainKind {
    const val TRADE = "TRADE"
    const val RECRUITMENT = "RECRUITMENT"
    const val SERVICES = "SERVICES"
    const val ASSETS = "ASSETS"
    const val PARTNERSHIPS = "PARTNERSHIPS"
    val ALL = setOf(TRADE, RECRUITMENT, SERVICES, ASSETS, PARTNERSHIPS)
}

object SuzekEntityType {
    const val PERSON = "PERSON"
    const val COMPANY = "COMPANY"
    const val PRODUCT = "PRODUCT"
    const val SERVICE = "SERVICE"
    const val ASSET = "ASSET"
    const val PLACE = "PLACE"
    const val OTHER = "OTHER"
    val ALL = setOf(PERSON, COMPANY, PRODUCT, SERVICE, ASSET, PLACE, OTHER)
}

object SuzekClaimClass {
    const val SOURCE_STATEMENT = "SOURCE_STATEMENT"
    const val USER_STATEMENT = "USER_STATEMENT"
    const val DETERMINISTIC_DERIVATION = "DETERMINISTIC_DERIVATION"
    const val MODEL_SUGGESTION = "MODEL_SUGGESTION"
    const val HUMAN_CONFIRMED = "HUMAN_CONFIRMED"
    const val INDEPENDENTLY_VERIFIED = "INDEPENDENTLY_VERIFIED"
    const val CONTRADICTED = "CONTRADICTED"
    const val UNKNOWN = "UNKNOWN"
    const val EXPIRED = "EXPIRED"
    val ALL = setOf(
        SOURCE_STATEMENT, USER_STATEMENT, DETERMINISTIC_DERIVATION, MODEL_SUGGESTION,
        HUMAN_CONFIRMED, INDEPENDENTLY_VERIFIED, CONTRADICTED, UNKNOWN, EXPIRED
    )
}

object SuzekVerificationState {
    const val UNREVIEWED = "UNREVIEWED"
    const val SOURCE_SUPPORTED = "SOURCE_SUPPORTED"
    const val HUMAN_CONFIRMED = "HUMAN_CONFIRMED"
    const val INDEPENDENTLY_VERIFIED = "INDEPENDENTLY_VERIFIED"
    const val CONTRADICTED = "CONTRADICTED"
    const val REJECTED = "REJECTED"
    const val UNKNOWN = "UNKNOWN"
    const val EXPIRED = "EXPIRED"
    val ALL = setOf(
        UNREVIEWED, SOURCE_SUPPORTED, HUMAN_CONFIRMED, INDEPENDENTLY_VERIFIED,
        CONTRADICTED, REJECTED, UNKNOWN, EXPIRED
    )
}

object SuzekConsentState {
    const val UNKNOWN = "UNKNOWN"
    const val NOT_ASKED = "NOT_ASKED"
    const val ASKED = "ASKED"
    const val GRANTED = "GRANTED"
    const val REFUSED = "REFUSED"
    const val WITHDRAWN = "WITHDRAWN"
    const val NOT_REQUIRED = "NOT_REQUIRED"
    val ALL = setOf(UNKNOWN, NOT_ASKED, ASKED, GRANTED, REFUSED, WITHDRAWN, NOT_REQUIRED)
}

object SuzekMatchState {
    const val CANDIDATE = "CANDIDATE"
    const val NEEDS_INFORMATION = "NEEDS_INFORMATION"
    const val REVIEWABLE = "REVIEWABLE"
    const val QUALIFIED = "QUALIFIED"
    const val REJECTED = "REJECTED"
    const val STALE = "STALE"
    const val EXPIRED = "EXPIRED"
    val ALL = setOf(CANDIDATE, NEEDS_INFORMATION, REVIEWABLE, QUALIFIED, REJECTED, STALE, EXPIRED)
}

/** Universal opportunity pipeline. Stage changes are append only events, never silent edits. */
object SuzekPipelineStage {
    const val SIGNAL_CAPTURED = "SIGNAL_CAPTURED"
    const val QUALIFIED = "QUALIFIED"
    const val MATCHED = "MATCHED"
    const val REVIEWABLE = "REVIEWABLE"
    const val APPROVED_TO_APPROACH = "APPROVED_TO_APPROACH"
    const val INTRODUCED = "INTRODUCED"
    const val IN_CONVERSATION = "IN_CONVERSATION"
    const val TERMS = "TERMS"
    const val DEAL_AGREED = "DEAL_AGREED"
    const val DELIVERED_OR_STARTED = "DELIVERED_OR_STARTED"
    const val COMMISSION_DUE = "COMMISSION_DUE"
    const val COMMISSION_PAID = "COMMISSION_PAID"
    const val LOST = "LOST"
    const val STALE = "STALE"

    val ORDER = listOf(
        SIGNAL_CAPTURED, QUALIFIED, MATCHED, REVIEWABLE, APPROVED_TO_APPROACH,
        INTRODUCED, IN_CONVERSATION, TERMS, DEAL_AGREED, DELIVERED_OR_STARTED,
        COMMISSION_DUE, COMMISSION_PAID
    )
    val ALL = (ORDER + listOf(LOST, STALE)).toSet()

    fun label(stage: String): String = when (stage) {
        SIGNAL_CAPTURED -> "Signal captured"
        QUALIFIED -> "Qualified"
        MATCHED -> "Matched"
        REVIEWABLE -> "Reviewable"
        APPROVED_TO_APPROACH -> "Approved to approach"
        INTRODUCED -> "Introduced"
        IN_CONVERSATION -> "In conversation"
        TERMS -> "Terms"
        DEAL_AGREED -> "Deal agreed"
        DELIVERED_OR_STARTED -> "Delivered or started"
        COMMISSION_DUE -> "Commission due"
        COMMISSION_PAID -> "Commission paid"
        LOST -> "Lost"
        STALE -> "Stale"
        else -> stage
    }

    /** Forward movement, or Lost and Stale from anywhere with a reason. Reopening from Lost or Stale needs a reason too. */
    fun canTransition(from: String, to: String, reason: String?): Boolean {
        if (from !in ALL || to !in ALL) return false
        if (from == to) return true
        if (to == LOST || to == STALE) return !reason.isNullOrBlank()
        if (from == LOST || from == STALE) return !reason.isNullOrBlank()
        return ORDER.indexOf(to) > ORDER.indexOf(from)
    }
}

object SuzekIntroductionStatus {
    const val DRAFT = "DRAFT"
    const val AWAITING_APPROVAL = "AWAITING_APPROVAL"
    const val APPROVED = "APPROVED"
    const val HANDED_OFF = "HANDED_OFF"
    const val CONFIRMED_SENT = "CONFIRMED_SENT"
    const val AMBIGUOUS = "AMBIGUOUS"
    const val REPLIED = "REPLIED"
    const val DECLINED = "DECLINED"
    const val EXPIRED = "EXPIRED"
    val ALL = setOf(DRAFT, AWAITING_APPROVAL, APPROVED, HANDED_OFF, CONFIRMED_SENT, AMBIGUOUS, REPLIED, DECLINED, EXPIRED)
    /** Supported channels are user handoffs. SUZEK never simulates a send. */
    val SUPPORTED_CHANNELS = setOf("SHARE_SHEET", "MAILTO", "TEL", "BROWSER", "MUSE_ZARA")
}

object SuzekDealStage {
    const val OPEN = "OPEN"
    const val TERMS = "TERMS"
    const val AGREED = "AGREED"
    const val DELIVERED_OR_STARTED = "DELIVERED_OR_STARTED"
    const val COMPLETED = "COMPLETED"
    const val LOST = "LOST"
    const val CANCELLED = "CANCELLED"
    val ALL = setOf(OPEN, TERMS, AGREED, DELIVERED_OR_STARTED, COMPLETED, LOST, CANCELLED)
}

object SuzekFeeBasis {
    const val FIXED = "FIXED"
    const val PERCENTAGE = "PERCENTAGE"
    val ALL = setOf(FIXED, PERCENTAGE)
}

object SuzekFeeTrigger {
    const val QUALIFIED_INTRODUCTION = "QUALIFIED_INTRODUCTION"
    const val SIGNED_CONTRACT = "SIGNED_CONTRACT"
    const val HIRE_START = "HIRE_START"
    const val CUSTOMER_PAYMENT = "CUSTOMER_PAYMENT"
    const val DELIVERY = "DELIVERY"
    const val REPEAT_ORDER = "REPEAT_ORDER"
    const val MILESTONE = "MILESTONE"
    val ALL = setOf(QUALIFIED_INTRODUCTION, SIGNED_CONTRACT, HIRE_START, CUSTOMER_PAYMENT, DELIVERY, REPEAT_ORDER, MILESTONE)
}

object SuzekCommissionState {
    const val EXPECTED = "EXPECTED"
    const val EARNED = "EARNED"
    const val INVOICED = "INVOICED"
    const val RECEIVED = "RECEIVED"
    const val REVERSED = "REVERSED"
    val ALL = setOf(EXPECTED, EARNED, INVOICED, RECEIVED, REVERSED)
}

object SuzekSourceStatus {
    const val AVAILABLE = "AVAILABLE"
    const val EXPERIMENTAL = "EXPERIMENTAL"
    const val AUTH_REQUIRED = "AUTH_REQUIRED"
    const val USER_AUTHORIZATION_REQUIRED = "USER_AUTHORIZATION_REQUIRED"
    const val BROWSER_ASSISTED = "BROWSER_ASSISTED"
    const val RATE_LIMITED = "RATE_LIMITED"
    const val BLOCKED_BY_POLICY = "BLOCKED_BY_POLICY"
    const val TEMPORARILY_UNAVAILABLE = "TEMPORARILY_UNAVAILABLE"
    const val NOT_IMPLEMENTED = "NOT_IMPLEMENTED"
    val ALL = setOf(
        AVAILABLE, EXPERIMENTAL, AUTH_REQUIRED, USER_AUTHORIZATION_REQUIRED, BROWSER_ASSISTED,
        RATE_LIMITED, BLOCKED_BY_POLICY, TEMPORARILY_UNAVAILABLE, NOT_IMPLEMENTED
    )
}

object SuzekAgentMessageType {
    val ALL = setOf(
        "task.created", "task.context_requested", "action.proposed", "approval.requested",
        "action.started", "action.progress", "observation.created", "claim.extracted",
        "entity.proposed", "match.proposed", "action.succeeded", "action.failed",
        "action.ambiguous", "approval.granted", "approval.denied", "decision.recorded",
        "deal.event_recorded", "commission.event_recorded"
    )
    const val SCHEMA_VERSION = 1
}

object SuzekHash {
    fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    /** Approval binds recipient, channel, exact payload, scope and expiry. Editing any of them invalidates it. */
    fun approvalPayloadHash(recipient: String, channel: String, payload: String, scope: String): String =
        sha256(listOf(recipient.trim(), channel.trim(), payload, scope.trim()).joinToString("\n"))
}

/**
 * Value score for ranking. Hunt big first, always, while evidence gates stay separate.
 * Deterministic log scale on minor units. Unknown value scores zero and says so through its basis.
 */
object SuzekValue {
    fun scoreForMinorUnits(amountMinorUnits: Long?): Double {
        if (amountMinorUnits == null || amountMinorUnits <= 0) return 0.0
        val major = amountMinorUnits / 100.0
        // 100 major units scores about 20, 10k about 50, 1M about 80, 100M about 100.
        return min(100.0, max(0.0, (log10(major + 1.0) / 8.0) * 100.0))
    }

    fun scoreForRange(lowMinorUnits: Long?, highMinorUnits: Long?): Double {
        val values = listOfNotNull(lowMinorUnits, highMinorUnits).filter { it > 0 }
        if (values.isEmpty()) return 0.0
        return scoreForMinorUnits(values.sum() / values.size)
    }
}

enum class SuzekCriterionKind { VALUE_IN, NUMERIC_AT_LEAST, NUMERIC_AT_MOST }
enum class SuzekCriterionResult { SATISFIED, FAILED, UNKNOWN }

data class SuzekCriterion(
    val key: String,
    val label: String,
    val mandatory: Boolean,
    val expectedValues: Set<String>,
    val kind: SuzekCriterionKind = SuzekCriterionKind.VALUE_IN,
    val evidenceRefs: List<String> = emptyList()
)

data class SuzekCriterionOutcome(
    val criterion: SuzekCriterion,
    val result: SuzekCriterionResult,
    val actualValues: Set<String>,
    val explanation: String,
    val evidenceRefs: List<String>
)

data class SuzekMatchEvaluation(
    val state: String,
    val outcomes: List<SuzekCriterionOutcome>,
    val scoreComponents: Map<String, Double>,
    val totalScore: Double,
    val valueScore: Double,
    val sharingBlocked: Boolean,
    val sharingBlockReason: String?,
    val nextAction: String,
    val ruleSetVersion: String
) {
    val satisfied: List<SuzekCriterionOutcome> get() = outcomes.filter { it.result == SuzekCriterionResult.SATISFIED }
    val failed: List<SuzekCriterionOutcome> get() = outcomes.filter { it.result == SuzekCriterionResult.FAILED }
    val unknown: List<SuzekCriterionOutcome> get() = outcomes.filter { it.result == SuzekCriterionResult.UNKNOWN }
}

/**
 * Deterministic explainable matcher shared by every domain.
 * Mandatory unknown blocks qualification. Mandatory failure rejects.
 * The engine never returns QUALIFIED on its own. A reviewer promotes a reviewable match.
 * Recruitment sharing needs candidate consent before any profile moves.
 */
object SuzekMatcher {
    const val RULE_SET_VERSION = "suzek-matcher-1"

    fun evaluate(
        domain: String,
        criteria: List<SuzekCriterion>,
        capabilityAttributes: Map<String, Set<String>>,
        capabilityAttributeEvidence: Map<String, List<String>> = emptyMap(),
        capabilityConsentState: String = SuzekConsentState.UNKNOWN,
        needExpiresAt: Long? = null,
        capabilityFreshnessAt: Long? = null,
        now: Long = System.currentTimeMillis(),
        staleAfterMs: Long = 90L * 24 * 60 * 60 * 1000,
        valueScore: Double = 0.0
    ): SuzekMatchEvaluation {
        require(domain in SuzekDomainKind.ALL) { "Unknown SUZEK domain: $domain" }
        require(criteria.isNotEmpty()) { "A match needs at least one criterion." }

        val outcomes = criteria.map { criterion ->
            val actual = capabilityAttributes[criterion.key].orEmpty()
                .map { normalize(it) }.filter { it.isNotBlank() }.toSet()
            val expected = criterion.expectedValues.map { normalize(it) }.filter { it.isNotBlank() }.toSet()
            val evidence = (criterion.evidenceRefs + capabilityAttributeEvidence[criterion.key].orEmpty()).distinct()
            val result: SuzekCriterionResult
            val explanation: String
            when {
                expected.isEmpty() -> {
                    result = SuzekCriterionResult.UNKNOWN
                    explanation = "The need does not state ${criterion.label.lowercase()} yet."
                }
                actual.isEmpty() -> {
                    result = SuzekCriterionResult.UNKNOWN
                    explanation = "No evidence yet for ${criterion.label.lowercase()} on the offering side."
                }
                criterion.kind == SuzekCriterionKind.VALUE_IN -> {
                    if (actual.intersect(expected).isNotEmpty()) {
                        result = SuzekCriterionResult.SATISFIED
                        explanation = "${criterion.label} matches the stated need."
                    } else {
                        result = SuzekCriterionResult.FAILED
                        explanation = "${criterion.label} does not match. Need states ${expected.joinToString()}, offer states ${actual.joinToString()}."
                    }
                }
                else -> {
                    val expectedNumber = expected.firstNotNullOfOrNull { it.toDoubleOrNull() }
                    val actualNumber = actual.firstNotNullOfOrNull { it.toDoubleOrNull() }
                    when {
                        expectedNumber == null || actualNumber == null -> {
                            result = SuzekCriterionResult.UNKNOWN
                            explanation = "${criterion.label} cannot be compared as a number yet."
                        }
                        criterion.kind == SuzekCriterionKind.NUMERIC_AT_LEAST && actualNumber >= expectedNumber -> {
                            result = SuzekCriterionResult.SATISFIED
                            explanation = "${criterion.label} meets the stated minimum."
                        }
                        criterion.kind == SuzekCriterionKind.NUMERIC_AT_MOST && actualNumber <= expectedNumber -> {
                            result = SuzekCriterionResult.SATISFIED
                            explanation = "${criterion.label} is within the stated maximum."
                        }
                        else -> {
                            result = SuzekCriterionResult.FAILED
                            explanation = "${criterion.label} conflicts with the stated need."
                        }
                    }
                }
            }
            SuzekCriterionOutcome(criterion, result, actual, explanation, evidence)
        }

        val mandatory = outcomes.filter { it.criterion.mandatory }
        val optional = outcomes.filter { !it.criterion.mandatory }
        fun coverage(list: List<SuzekCriterionOutcome>): Double =
            if (list.isEmpty()) 100.0
            else list.count { it.result == SuzekCriterionResult.SATISFIED }.toDouble() / list.size * 100.0

        val mandatoryCoverage = coverage(mandatory)
        val optionalCoverage = coverage(optional)
        val evidenceCoverage = if (outcomes.isEmpty()) 0.0
            else outcomes.count { it.evidenceRefs.isNotEmpty() }.toDouble() / outcomes.size * 100.0
        val total = mandatoryCoverage * 0.7 + optionalCoverage * 0.3

        val sharingBlocked = domain == SuzekDomainKind.RECRUITMENT &&
            capabilityConsentState != SuzekConsentState.GRANTED &&
            capabilityConsentState != SuzekConsentState.NOT_REQUIRED
        val sharingBlockReason = if (sharingBlocked)
            "Candidate consent is required before sharing this profile with an employer." else null

        val expired = needExpiresAt != null && needExpiresAt < now
        val stale = capabilityFreshnessAt != null && now - capabilityFreshnessAt > staleAfterMs

        val state = when {
            expired -> SuzekMatchState.EXPIRED
            mandatory.any { it.result == SuzekCriterionResult.FAILED } -> SuzekMatchState.REJECTED
            mandatory.any { it.result == SuzekCriterionResult.UNKNOWN } -> SuzekMatchState.NEEDS_INFORMATION
            stale -> SuzekMatchState.STALE
            sharingBlocked -> SuzekMatchState.NEEDS_INFORMATION
            else -> SuzekMatchState.REVIEWABLE
        }

        val nextAction = when (state) {
            SuzekMatchState.EXPIRED -> "Confirm whether this need is still open."
            SuzekMatchState.REJECTED -> "Do not approach. A mandatory criterion conflicts."
            SuzekMatchState.STALE -> "Refresh the offering side evidence before approaching anyone."
            SuzekMatchState.NEEDS_INFORMATION -> {
                val missing = outcomes.firstOrNull {
                    it.criterion.mandatory && it.result == SuzekCriterionResult.UNKNOWN
                }
                when {
                    sharingBlocked && missing == null -> "Ask the candidate for permission to share their profile."
                    missing != null -> "Find evidence for ${missing.criterion.label.lowercase()}."
                    else -> "Collect the missing mandatory information."
                }
            }
            else -> "Review the evidence and decide whether to qualify this match."
        }

        return SuzekMatchEvaluation(
            state = state,
            outcomes = outcomes,
            scoreComponents = mapOf(
                "mandatoryCoverage" to mandatoryCoverage,
                "optionalCoverage" to optionalCoverage,
                "evidenceCoverage" to evidenceCoverage,
                "valueScore" to valueScore
            ),
            totalScore = total,
            valueScore = valueScore,
            sharingBlocked = sharingBlocked,
            sharingBlockReason = sharingBlockReason,
            nextAction = nextAction,
            ruleSetVersion = RULE_SET_VERSION
        )
    }

    private fun normalize(value: String): String =
        value.trim().lowercase().replace(Regex("\\s+"), " ")
}

/** Typed domain criteria builders. Attributes stay structured fields, not free text. */
object SuzekDomainCriteria {
    fun trade(
        category: String?, material: String?, country: String?,
        maxLeadTimeDays: String?, evidenceRefs: List<String> = emptyList()
    ): List<SuzekCriterion> = listOfNotNull(
        category?.let { SuzekCriterion("category", "Category", true, setOf(it), evidenceRefs = evidenceRefs) },
        material?.let { SuzekCriterion("material", "Material", true, setOf(it), evidenceRefs = evidenceRefs) },
        country?.let { SuzekCriterion("country", "Country", false, setOf(it), evidenceRefs = evidenceRefs) },
        maxLeadTimeDays?.let {
            SuzekCriterion("leadTimeDays", "Lead time days", false, setOf(it),
                SuzekCriterionKind.NUMERIC_AT_MOST, evidenceRefs)
        }
    )

    fun recruitment(
        skills: Set<String>, location: String?, language: String?,
        availability: String?, evidenceRefs: List<String> = emptyList()
    ): List<SuzekCriterion> = buildList {
        if (skills.isNotEmpty()) add(SuzekCriterion("skills", "Skills", true, skills, evidenceRefs = evidenceRefs))
        location?.let { add(SuzekCriterion("location", "Location", true, setOf(it), evidenceRefs = evidenceRefs)) }
        language?.let { add(SuzekCriterion("language", "Language", true, setOf(it), evidenceRefs = evidenceRefs)) }
        availability?.let { add(SuzekCriterion("availability", "Availability", false, setOf(it), evidenceRefs = evidenceRefs)) }
    }

    fun services(
        problemCategory: String?, proofKind: String?, country: String?,
        evidenceRefs: List<String> = emptyList()
    ): List<SuzekCriterion> = listOfNotNull(
        problemCategory?.let { SuzekCriterion("problemCategory", "Problem category", true, setOf(it), evidenceRefs = evidenceRefs) },
        proofKind?.let { SuzekCriterion("proofKind", "Proof", false, setOf(it), evidenceRefs = evidenceRefs) },
        country?.let { SuzekCriterion("country", "Country", false, setOf(it), evidenceRefs = evidenceRefs) }
    )

    fun assets(
        assetCategory: String?, condition: String?, country: String?,
        evidenceRefs: List<String> = emptyList()
    ): List<SuzekCriterion> = listOfNotNull(
        assetCategory?.let { SuzekCriterion("assetCategory", "Asset category", true, setOf(it), evidenceRefs = evidenceRefs) },
        condition?.let { SuzekCriterion("condition", "Condition", false, setOf(it), evidenceRefs = evidenceRefs) },
        country?.let { SuzekCriterion("country", "Country", false, setOf(it), evidenceRefs = evidenceRefs) }
    )

    fun partnerships(
        geography: String?, channel: String?, segment: String?,
        evidenceRefs: List<String> = emptyList()
    ): List<SuzekCriterion> = listOfNotNull(
        geography?.let { SuzekCriterion("geography", "Geography", true, setOf(it), evidenceRefs = evidenceRefs) },
        channel?.let { SuzekCriterion("channel", "Channel", false, setOf(it), evidenceRefs = evidenceRefs) },
        segment?.let { SuzekCriterion("segment", "Customer segment", false, setOf(it), evidenceRefs = evidenceRefs) }
    )
}

data class SuzekFeeTerms(
    val basis: String,
    val amountMinorUnits: Long?,
    val percentageBasisPoints: Int?,
    val currency: String,
    val calculationBase: String,
    val triggerType: String,
    val capMinorUnits: Long? = null,
    val floorMinorUnits: Long? = null,
    val acceptanceState: String = "NOT_ACCEPTED",
    val acceptanceEvidence: String? = null
)

/**
 * Commission arithmetic. A rate is never invented. Earned needs an accepted
 * agreement, matching trigger and trigger evidence. Scenarios stay labelled estimates.
 */
object SuzekCommissionRules {
    fun calculate(terms: SuzekFeeTerms, baseAmountMinorUnits: Long?): Long {
        val raw = when (terms.basis) {
            SuzekFeeBasis.FIXED -> terms.amountMinorUnits
                ?: throw IllegalArgumentException("A fixed fee agreement needs an amount.")
            SuzekFeeBasis.PERCENTAGE -> {
                val bps = terms.percentageBasisPoints
                    ?: throw IllegalArgumentException("A percentage fee agreement needs a rate.")
                val base = baseAmountMinorUnits
                    ?: throw IllegalArgumentException("A percentage fee needs the calculation base amount.")
                require(bps in 0..100_000) { "Percentage basis points are out of range." }
                require(base >= 0) { "Calculation base cannot be negative." }
                base * bps / 10_000
            }
            else -> throw IllegalArgumentException("Unknown fee basis: ${terms.basis}")
        }
        var amount = raw
        terms.floorMinorUnits?.let { amount = max(amount, it) }
        terms.capMinorUnits?.let { amount = min(amount, it) }
        return amount
    }

    fun earnedBlocker(terms: SuzekFeeTerms, triggerType: String, triggerEvidence: String?): String? = when {
        terms.acceptanceState != "ACCEPTED" -> "The fee agreement is not accepted yet."
        terms.acceptanceEvidence.isNullOrBlank() -> "The fee agreement has no acceptance evidence."
        triggerType != terms.triggerType -> "This trigger does not match the fee agreement trigger."
        triggerEvidence.isNullOrBlank() -> "Earned commission needs trigger evidence."
        else -> null
    }
}

data class SuzekSourceDeclaration(
    val sourceKey: String,
    val displayName: String,
    val family: String,
    val adapterId: String?,
    val status: String,
    val accessBasis: String
)

/**
 * Truthful source registry seed. A listed family is a strategy target, not a
 * connector claim. Only DuckDuckGo search and RSS or Atom feeds run in the app today.
 * The SUZEK Facebook Page is a channel door, renamed from ODDO, review pending.
 */
object SuzekSourceRegistry {
    val DECLARATIONS = listOf(
        SuzekSourceDeclaration(
            "duckduckgo-public-search", "DuckDuckGo public search", "WEB_SEARCH",
            "duckduckgo_html", SuzekSourceStatus.AVAILABLE,
            "Bounded one shot public search in the app. Snippets are unreviewed evidence."
        ),
        SuzekSourceDeclaration(
            "rss-atom-feeds", "RSS and Atom feeds", "FEEDS",
            "rss_atom", SuzekSourceStatus.AVAILABLE,
            "User configured public HTTPS feeds, manual refresh, bounded fetch."
        ),
        SuzekSourceDeclaration(
            "browser-capture", "Visible browser capture", "BROWSER",
            null, SuzekSourceStatus.BROWSER_ASSISTED,
            "User triggered capture of visible page text after review. No access control bypass."
        ),
        SuzekSourceDeclaration(
            "suzek-facebook-page", "SUZEK Facebook Page", "SOCIAL_PAGE",
            null, SuzekSourceStatus.USER_AUTHORIZATION_REQUIRED,
            "Managed Page channel, renamed from ODDO with Facebook review pending. Publishing is approval gated. Intake and engagement door, not the system."
        ),
        SuzekSourceDeclaration(
            "facebook-groups", "Facebook groups", "COMMUNITY",
            null, SuzekSourceStatus.USER_AUTHORIZATION_REQUIRED,
            "Only where Yusuf is a legitimate member, anonymous participation where the group supports it, never under his personal name in groups."
        ),
        SuzekSourceDeclaration(
            "linkedin", "LinkedIn", "SOCIAL",
            null, SuzekSourceStatus.AUTH_REQUIRED,
            "No connector in the app. Zara in Muse may use authorized access with approval gates."
        ),
        SuzekSourceDeclaration(
            "instagram", "Instagram", "SOCIAL",
            null, SuzekSourceStatus.AUTH_REQUIRED,
            "No connector in the app. Authorized access only."
        ),
        SuzekSourceDeclaration(
            "threads", "Threads", "SOCIAL",
            null, SuzekSourceStatus.NOT_IMPLEMENTED,
            "No connector implemented."
        ),
        SuzekSourceDeclaration(
            "tiktok", "TikTok", "SOCIAL",
            null, SuzekSourceStatus.NOT_IMPLEMENTED,
            "No connector implemented."
        ),
        SuzekSourceDeclaration(
            "x", "X", "SOCIAL",
            null, SuzekSourceStatus.NOT_IMPLEMENTED,
            "No connector implemented."
        ),
        SuzekSourceDeclaration(
            "reddit", "Reddit", "COMMUNITY",
            null, SuzekSourceStatus.AUTH_REQUIRED,
            "Needs registered OAuth adapter and deletion reconciliation before use."
        ),
        SuzekSourceDeclaration(
            "job-boards", "Job boards and employer career feeds", "JOBS",
            null, SuzekSourceStatus.NOT_IMPLEMENTED,
            "No job board connector implemented yet. Public feeds can be added as RSS where offered."
        ),
        SuzekSourceDeclaration(
            "marketplaces", "Marketplaces", "MARKETPLACE",
            null, SuzekSourceStatus.NOT_IMPLEMENTED,
            "No marketplace connector implemented."
        ),
        SuzekSourceDeclaration(
            "company-pages", "Company pages and catalogues", "COMPANY",
            null, SuzekSourceStatus.BROWSER_ASSISTED,
            "Public pages through search, feeds or visible browser capture."
        ),
        SuzekSourceDeclaration(
            "procurement", "Procurement and tenders", "PROCUREMENT",
            null, SuzekSourceStatus.NOT_IMPLEMENTED,
            "No procurement connector implemented. Public notices can arrive through feeds or capture."
        ),
        SuzekSourceDeclaration(
            "directories", "Directories and registers", "DIRECTORY",
            null, SuzekSourceStatus.NOT_IMPLEMENTED,
            "No directory connector implemented. A listing is never proof of intent."
        ),
        SuzekSourceDeclaration(
            "user-provided", "User provided material", "USER",
            null, SuzekSourceStatus.AVAILABLE,
            "Shared text, links, files and manual notes supplied by Yusuf."
        ),
        SuzekSourceDeclaration(
            "muse-zara", "Zara in Muse", "AGENT",
            null, SuzekSourceStatus.USER_AUTHORIZATION_REQUIRED,
            "Primary operating surface. Zara creates tasks, observations, claims, matches and drafts. Yusuf approves. Zara executes through real connectors and browser. Receipts and replies write back as events."
        )
    )
}

/**
 * First source first. Middlemen are skipped unless really necessary, with the
 * reason recorded. Unknown stays unknown until evidence classifies it.
 */
object SuzekSourcePosition {
    const val FIRST_SOURCE = "FIRST_SOURCE"
    const val MIDDLEMAN = "MIDDLEMAN"
    const val UNKNOWN = "UNKNOWN"
    val ALL = setOf(FIRST_SOURCE, MIDDLEMAN, UNKNOWN)

    val FIRST_SOURCE_KINDS = setOf(
        "MANUFACTURER", "PRODUCER", "RECYCLER", "ACTUAL_BUYER",
        "EMPLOYER", "CANDIDATE", "OWNER", "SERVICE_PROVIDER"
    )
    val MIDDLEMAN_KINDS = setOf(
        "DISTRIBUTOR", "TRADER", "BROKER", "AGENT", "MARKETPLACE", "RESELLER"
    )

    fun classify(kind: String?): String = when (kind?.trim()?.uppercase()) {
        in FIRST_SOURCE_KINDS -> FIRST_SOURCE
        in MIDDLEMAN_KINDS -> MIDDLEMAN
        else -> UNKNOWN
    }

    /** Ranking tier. First source top, unknown middle, middleman last. */
    fun rankTier(position: String): Int = when (position) {
        FIRST_SOURCE -> 0
        UNKNOWN -> 1
        MIDDLEMAN -> 2
        else -> 1
    }

    fun label(position: String): String = when (position) {
        FIRST_SOURCE -> "First source"
        MIDDLEMAN -> "Middleman"
        else -> "Source position unknown"
    }
}

data class SuzekQualificationComponent(
    val key: String,
    val label: String,
    val score: Double?,
    val basis: String
)

data class SuzekQualification(
    val total: Double,
    val components: List<SuzekQualificationComponent>,
    val band: String
) {
    fun component(key: String): SuzekQualificationComponent? =
        components.firstOrNull { it.key == key }
}

/**
 * Proper scoring, 0 to 100, every component visible with its basis.
 * Unknown components score nothing and say unknown. The total ranks
 * investigation and approach order. It never overrides evidence, consent
 * or approval gates. 70 and above approach, 50 to 69 probe only,
 * under 50 skip or watch.
 */
object SuzekQualificationRules {
    val WEIGHTS = linkedMapOf(
        "intent" to 15.0,
        "firstSource" to 15.0,
        "value" to 15.0,
        "abilityToPay" to 10.0,
        "footprint" to 10.0,
        "reachability" to 10.0,
        "fit" to 10.0,
        "freshness" to 5.0,
        "evidenceQuality" to 10.0
    )
    val LABELS = mapOf(
        "intent" to "Intent",
        "firstSource" to "First source",
        "value" to "Value",
        "abilityToPay" to "Ability to pay",
        "footprint" to "Footprint",
        "reachability" to "Reachability",
        "fit" to "Fit",
        "freshness" to "Freshness",
        "evidenceQuality" to "Evidence quality"
    )

    fun score(
        intent: Double?, sourcePosition: String, valueScore: Double?,
        abilityToPay: Double?, footprint: Double?, reachability: Double?,
        fit: Double?, freshness: Double?, evidenceQuality: Double?
    ): SuzekQualification {
        val firstSourceScore = when (sourcePosition) {
            SuzekSourcePosition.FIRST_SOURCE -> 100.0
            SuzekSourcePosition.MIDDLEMAN -> 10.0
            else -> null
        }
        val raw = linkedMapOf<String, Double?>(
            "intent" to intent,
            "firstSource" to firstSourceScore,
            "value" to valueScore,
            "abilityToPay" to abilityToPay,
            "footprint" to footprint,
            "reachability" to reachability,
            "fit" to fit,
            "freshness" to freshness,
            "evidenceQuality" to evidenceQuality
        )
        val components = WEIGHTS.map { (key, weight) ->
            val value = raw[key]?.let { min(100.0, max(0.0, it)) }
            SuzekQualificationComponent(
                key = key,
                label = LABELS[key] ?: key,
                score = value,
                basis = if (value == null) "Unknown. No evidence yet."
                    else "Scored ${value.toInt()} of 100, weight ${weight.toInt()}."
            )
        }
        val total = components.sumOf { component ->
            (component.score ?: 0.0) * (WEIGHTS[component.key] ?: 0.0) / 100.0
        }
        val band = when {
            total >= 70.0 -> "APPROACH"
            total >= 50.0 -> "PROBE_ONLY"
            else -> "SKIP_OR_WATCH"
        }
        return SuzekQualification(total, components, band)
    }
}
