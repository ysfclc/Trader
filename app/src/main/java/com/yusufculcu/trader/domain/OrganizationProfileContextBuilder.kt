package com.yusufculcu.trader.domain

import com.yusufculcu.trader.ai.TraderContextFact
import com.yusufculcu.trader.ai.OrganizationProfileContextPacket
import com.yusufculcu.trader.ai.TraderFactStatus
import com.yusufculcu.trader.data.OrganizationClaimEntity
import com.yusufculcu.trader.data.OrganizationClaimExtractionMethod
import com.yusufculcu.trader.data.OrganizationClaimState
import com.yusufculcu.trader.data.OrganizationEntity
import com.yusufculcu.trader.data.OrganizationPersonEntity
import com.yusufculcu.trader.data.OrganizationPersonFactEntity
import com.yusufculcu.trader.data.OrganizationPersonFactExtractionMethod
import com.yusufculcu.trader.data.OrganizationPersonFactState
import com.yusufculcu.trader.data.OrganizationSourceEntity
import com.yusufculcu.trader.data.OrganizationSourceKind
import com.yusufculcu.trader.data.isEvidenceExcerptGrounded
import java.net.URI
import java.util.Locale

/**
 * Creates a deterministic profile context from facts that have explicit human support
 * and still match their immutable same-company source snapshots.
 *
 * Contact routes, freeform contact notes and unreviewed/contradicted/rejected assertions
 * are intentionally excluded. The packet is a user-reviewed handoff, not an outbound action.
 */
object OrganizationProfileContextBuilder {
    fun build(
        organization: OrganizationEntity,
        sources: List<OrganizationSourceEntity>,
        claims: List<OrganizationClaimEntity>,
        people: List<OrganizationPersonEntity>,
        personFacts: List<OrganizationPersonFactEntity>,
    ): OrganizationProfileContextPacket {
        val sourcesById = sources.associateBy { it.id }
        val peopleById = people.associateBy { it.id }
        val supportedClaims = claims
            .filter { isEligibleClaim(it, organization.id, sourcesById) }
            .sortedWith(compareBy<OrganizationClaimEntity>({ it.field.lowercase(Locale.ROOT) }, { it.sourceId }, { it.id }))
        val supportedPersonFacts = personFacts
            .filter { isEligiblePersonFact(it, organization.id, peopleById, sourcesById) }
            .sortedWith(compareBy<OrganizationPersonFactEntity>(
                { peopleById[it.personId]?.fullName.orEmpty().lowercase(Locale.ROOT) },
                { it.field.lowercase(Locale.ROOT) },
                { it.sourceId },
                { it.id }
            ))

        val facts = buildList {
            supportedClaims.forEach { claim ->
                val source = sourcesById.getValue(claim.sourceId)
                add(
                    TraderContextFact(
                        label = "Company · " + claim.field,
                        value = claim.statement,
                        status = TraderFactStatus.SOURCE_SUPPORTED,
                        sourceUri = source.url,
                        capturedAt = source.capturedAt,
                        sourceTitle = source.title,
                        sourceKind = source.sourceKind,
                        evidenceExcerpt = claim.evidenceExcerpt,
                        reviewedAt = claim.reviewedAt,
                        extractionMethod = claim.extractionMethod,
                        extractorId = claim.extractorId,
                        extractorVersion = claim.extractorVersion,
                        extractedAt = claim.extractedAt
                    )
                )
            }
            supportedPersonFacts.forEach { fact ->
                val person = peopleById.getValue(fact.personId)
                val source = sourcesById.getValue(fact.sourceId)
                add(
                    TraderContextFact(
                        label = "Person · " + person.fullName + " · " + fact.field,
                        value = fact.statement,
                        status = TraderFactStatus.SOURCE_SUPPORTED,
                        sourceUri = source.url,
                        capturedAt = source.capturedAt,
                        sourceTitle = source.title,
                        sourceKind = source.sourceKind,
                        evidenceExcerpt = fact.evidenceExcerpt,
                        reviewedAt = fact.reviewedAt,
                        extractionMethod = fact.extractionMethod,
                        extractorId = fact.extractorId,
                        extractorVersion = fact.extractorVersion,
                        extractedAt = fact.extractedAt
                    )
                )
            }
        }

        val unknowns = buildList {
            if (claims.isEmpty()) add("No company profile claims have been recorded.")
            else {
                val includedIds = supportedClaims.map { it.id }.toSet()
                val unreviewed = claims.count { it.reviewState == OrganizationClaimState.UNREVIEWED }
                val contradicted = claims.count { it.reviewState == OrganizationClaimState.CONTRADICTED }
                val rejected = claims.count { it.reviewState == OrganizationClaimState.REJECTED }
                val invalid = claims.count { it.reviewState == OrganizationClaimState.SUPPORTED && it.id !in includedIds }
                if (claims.size > supportedClaims.size) {
                    add("Company claims excluded: " + unreviewed + " unreviewed, " + contradicted + " contradicted, " + rejected + " rejected, " + invalid + " with stale or incomplete provenance.")
                }
            }
            if (personFacts.isEmpty()) add("No person profile facts have been recorded.")
            else {
                val includedIds = supportedPersonFacts.map { it.id }.toSet()
                val unreviewed = personFacts.count { it.reviewState == OrganizationPersonFactState.UNREVIEWED }
                val contradicted = personFacts.count { it.reviewState == OrganizationPersonFactState.CONTRADICTED }
                val rejected = personFacts.count { it.reviewState == OrganizationPersonFactState.REJECTED }
                val invalid = personFacts.count { it.reviewState == OrganizationPersonFactState.SUPPORTED && it.id !in includedIds }
                if (personFacts.size > supportedPersonFacts.size) {
                    add("Person facts excluded: " + unreviewed + " unreviewed, " + contradicted + " contradicted, " + rejected + " rejected, " + invalid + " with stale or incomplete provenance.")
                }
            }
            if (facts.isEmpty()) add("No eligible source-supported company or person profile facts are available.")
            add("Contact email, phone, profile URLs and freeform notes are omitted by default.")
        }

        val scope = buildString {
            appendLine("Company dossier label: " + organization.canonicalName)
            appendLine("The company label and contact names are operator-managed dossier records, not automatic identity matches.")
            append("Only listed SOURCE_SUPPORTED assertions passed same-company source, excerpt, timestamp and human-review checks.")
        }
        return OrganizationProfileContextPacket(
            task = "Prepare a source-grounded profile for " + organization.canonicalName + ". Distinguish supported facts from unknowns; do not infer missing fields.",
            facts = facts,
            sections = linkedMapOf("Dossier scope" to scope),
            unknowns = unknowns
        )
    }

    private fun isEligibleClaim(
        claim: OrganizationClaimEntity,
        organizationId: String,
        sourcesById: Map<String, OrganizationSourceEntity>
    ): Boolean {
        val source = sourcesById[claim.sourceId] ?: return false
        return claim.organizationId == organizationId &&
            claim.reviewState == OrganizationClaimState.SUPPORTED &&
            claim.reviewedAt != null && claim.reviewedAt >= 0L &&
            claim.field.isNotBlank() && claim.field.length <= 80 &&
            claim.statement.isNotBlank() && claim.statement.length <= 2_000 &&
            claim.evidenceExcerpt.isNotBlank() && claim.evidenceExcerpt.length <= 2_000 &&
            isEvidenceExcerptGrounded(claim.evidenceExcerpt, source.excerpt) &&
            claim.sourceCapturedAt == source.capturedAt &&
            claim.extractionMethod in OrganizationClaimExtractionMethod.ALL &&
            claim.extractorId.isNotBlank() && claim.extractorId.length <= 120 &&
            claim.extractorVersion.isNotBlank() && claim.extractorVersion.length <= 80 &&
            claim.extractedAt >= 0L && claim.createdAt >= 0L && claim.updatedAt >= claim.createdAt &&
            isEligibleSource(source, organizationId)
    }

    private fun isEligiblePersonFact(
        fact: OrganizationPersonFactEntity,
        organizationId: String,
        peopleById: Map<String, OrganizationPersonEntity>,
        sourcesById: Map<String, OrganizationSourceEntity>
    ): Boolean {
        val person = peopleById[fact.personId] ?: return false
        val source = sourcesById[fact.sourceId] ?: return false
        return fact.organizationId == organizationId &&
            person.organizationId == organizationId &&
            person.fullName.isNotBlank() && person.fullName.length <= 160 &&
            fact.reviewState == OrganizationPersonFactState.SUPPORTED &&
            fact.reviewedAt != null && fact.reviewedAt >= 0L &&
            fact.field.isNotBlank() && fact.field.length <= 80 &&
            fact.statement.isNotBlank() && fact.statement.length <= 2_000 &&
            fact.evidenceExcerpt.isNotBlank() && fact.evidenceExcerpt.length <= 2_000 &&
            isEvidenceExcerptGrounded(fact.evidenceExcerpt, source.excerpt) &&
            fact.sourceCapturedAt == source.capturedAt &&
            fact.extractionMethod in OrganizationPersonFactExtractionMethod.ALL &&
            fact.extractorId.isNotBlank() && fact.extractorId.length <= 120 &&
            fact.extractorVersion.isNotBlank() && fact.extractorVersion.length <= 80 &&
            fact.extractedAt >= 0L && fact.createdAt >= 0L && fact.updatedAt >= fact.createdAt &&
            isEligibleSource(source, organizationId)
    }

    private fun isEligibleSource(source: OrganizationSourceEntity, organizationId: String): Boolean {
        val uri = runCatching { URI(source.url) }.getOrNull() ?: return false
        return source.organizationId == organizationId &&
            source.sourceKind in OrganizationSourceKind.ALL &&
            source.title.isNotBlank() && source.title.length <= 300 &&
            source.excerpt.isNotBlank() && source.excerpt.length <= 8_000 &&
            source.capturedAt >= 0L &&
            uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && uri.userInfo == null
    }
}
