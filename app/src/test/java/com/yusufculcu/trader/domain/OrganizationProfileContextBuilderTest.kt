package com.yusufculcu.trader.domain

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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrganizationProfileContextBuilderTest {
    private val organization = OrganizationEntity(
        id = "org-1", canonicalName = "Northstar Precision", websiteUrl = "https://northstar.example/",
        domain = "northstar.example", country = "Poland", city = "Krakow", industry = "Manufacturing",
        notes = "Operator-only private note", createdAt = 1L, updatedAt = 2L
    )
    private val source = OrganizationSourceEntity(
        id = "source-1", organizationId = "org-1", sourceKind = OrganizationSourceKind.MANUAL_REFERENCE,
        title = "Company team page", url = "https://northstar.example/team",
        excerpt = "Northstar manufactures precision components. Ada leads purchasing.",
        capturedAt = 100L
    )
    private val person = OrganizationPersonEntity(
        id = "person-1", organizationId = "org-1", fullName = "Ada Example", role = "Procurement Manager",
        email = "ada@northstar.example", phone = "+48 600 000 000",
        profileUrl = "https://www.linkedin.com/in/ada-example", notes = "Private operator note",
        createdAt = 1L, updatedAt = 2L
    )

    @Test
    fun includesOnlySupportedCurrentSameCompanyFactsWithCompleteProvenance() {
        val supportedClaim = claim("claim-supported", OrganizationClaimState.SUPPORTED)
        val unreviewedClaim = claim(
            "claim-unreviewed", OrganizationClaimState.UNREVIEWED,
            statement = "UNREVIEWED COMPANY ASSERTION", reviewedAt = null
        )
        val staleClaim = claim(
            "claim-stale", OrganizationClaimState.SUPPORTED,
            statement = "STALE COMPANY ASSERTION", sourceCapturedAt = 99L
        )
        val contradictedClaim = claim(
            "claim-contradicted", OrganizationClaimState.CONTRADICTED,
            statement = "CONTRADICTED COMPANY ASSERTION"
        )

        val supportedFact = personFact("fact-supported", OrganizationPersonFactState.SUPPORTED)
        val unreviewedFact = personFact(
            "fact-unreviewed", OrganizationPersonFactState.UNREVIEWED,
            statement = "UNREVIEWED PERSON ASSERTION", reviewedAt = null
        )
        val contradictedFact = personFact(
            "fact-contradicted", OrganizationPersonFactState.CONTRADICTED,
            statement = "CONTRADICTED PERSON ASSERTION"
        )
        val rejectedFact = personFact(
            "fact-rejected", OrganizationPersonFactState.REJECTED,
            statement = "REJECTED PERSON ASSERTION"
        )
        val staleFact = personFact(
            "fact-stale", OrganizationPersonFactState.SUPPORTED,
            statement = "STALE PERSON ASSERTION", sourceCapturedAt = 99L
        )
        val otherSource = source.copy(
            id = "other-source", organizationId = "other-org",
            title = "Other company page", url = "https://other.example/team",
            excerpt = "Cross-company evidence.", capturedAt = 101L
        )
        val otherPerson = person.copy(id = "person-other", organizationId = "other-org", fullName = "Other Person")
        val crossCompanyFact = personFact(
            "fact-cross-company", OrganizationPersonFactState.SUPPORTED,
            personId = otherPerson.id, organizationId = organization.id, sourceId = otherSource.id,
            statement = "CROSS COMPANY ASSERTION", evidenceExcerpt = "Cross-company evidence.", sourceCapturedAt = 101L
        )

        val packet = OrganizationProfileContextBuilder.build(
            organization = organization,
            sources = listOf(source, otherSource),
            claims = listOf(supportedClaim, unreviewedClaim, staleClaim, contradictedClaim),
            people = listOf(person, otherPerson),
            personFacts = listOf(supportedFact, unreviewedFact, contradictedFact, rejectedFact, staleFact, crossCompanyFact)
        )
        val rendered = packet.render()

        assertEquals(2, packet.facts.size)
        assertTrue(rendered.contains("Northstar manufactures precision components."))
        assertTrue(rendered.contains("Ada leads purchasing."))
        assertTrue(rendered.contains("https://northstar.example/team"))
        assertTrue(rendered.contains("Exact source excerpt: Ada leads purchasing."))
        assertTrue(rendered.contains("Human reviewed at: 200"))
        assertTrue(rendered.contains("Extractor: operator-entry · manual-v1"))
        assertTrue(rendered.contains("SOURCE_SUPPORTED"))
        assertTrue(rendered.contains("Company claims excluded: 1 unreviewed, 1 contradicted, 0 rejected, 1 with stale or incomplete provenance."))
        assertTrue(rendered.contains("Person facts excluded: 1 unreviewed, 1 contradicted, 1 rejected, 2 with stale or incomplete provenance."))
        assertFalse(rendered.contains("UNREVIEWED COMPANY ASSERTION"))
        assertFalse(rendered.contains("STALE COMPANY ASSERTION"))
        assertFalse(rendered.contains("CONTRADICTED COMPANY ASSERTION"))
        assertFalse(rendered.contains("UNREVIEWED PERSON ASSERTION"))
        assertFalse(rendered.contains("CONTRADICTED PERSON ASSERTION"))
        assertFalse(rendered.contains("REJECTED PERSON ASSERTION"))
        assertFalse(rendered.contains("STALE PERSON ASSERTION"))
        assertFalse(rendered.contains("CROSS COMPANY ASSERTION"))
        assertFalse(rendered.contains("ada@northstar.example"))
        assertFalse(rendered.contains("+48 600 000 000"))
        assertFalse(rendered.contains("linkedin.com/in/ada-example"))
        assertFalse(rendered.contains("Private operator note"))
        assertFalse(rendered.contains("Operator-only private note"))
    }

    @Test
    fun orderingIsDeterministicAndOnlyEligibleFactsReceiveSourceSupportedStatus() {
        val secondClaim = claim("claim-b", OrganizationClaimState.SUPPORTED, field = "Industry")
        val firstClaim = claim("claim-a", OrganizationClaimState.SUPPORTED, field = "Capabilities")
        val packet = OrganizationProfileContextBuilder.build(
            organization, listOf(source), listOf(secondClaim, firstClaim), listOf(person), emptyList()
        )
        assertEquals(listOf("Company · Capabilities", "Company · Industry"), packet.facts.map { it.label })
        assertTrue(packet.facts.all { it.status.name == "SOURCE_SUPPORTED" })
    }

    private fun claim(
        id: String,
        state: String,
        field: String = "Capabilities",
        statement: String = "Northstar manufactures precision components.",
        sourceId: String = source.id,
        sourceCapturedAt: Long = source.capturedAt,
        evidenceExcerpt: String = "Northstar manufactures precision components.",
        reviewedAt: Long? = 200L
    ) = OrganizationClaimEntity(
        id = id, organizationId = organization.id, sourceId = sourceId, field = field,
        statement = statement, reviewState = state, reviewNote = null, reviewedAt = reviewedAt,
        createdAt = 100L, updatedAt = 200L, evidenceExcerpt = evidenceExcerpt,
        sourceCapturedAt = sourceCapturedAt,
        extractionMethod = OrganizationClaimExtractionMethod.OPERATOR_ENTERED,
        extractorId = OrganizationClaimExtractionMethod.OPERATOR_EXTRACTOR_ID,
        extractorVersion = OrganizationClaimExtractionMethod.OPERATOR_EXTRACTOR_VERSION,
        extractedAt = 150L
    )

    private fun personFact(
        id: String,
        state: String,
        personId: String = person.id,
        organizationId: String = organization.id,
        sourceId: String = source.id,
        statement: String = "Ada leads purchasing.",
        sourceCapturedAt: Long = source.capturedAt,
        evidenceExcerpt: String = "Ada leads purchasing.",
        reviewedAt: Long? = 200L
    ) = OrganizationPersonFactEntity(
        id = id, organizationId = organizationId, personId = personId, sourceId = sourceId,
        field = "Responsibilities", statement = statement, reviewState = state,
        reviewNote = null, reviewedAt = reviewedAt, createdAt = 100L, updatedAt = 200L,
        evidenceExcerpt = evidenceExcerpt, sourceCapturedAt = sourceCapturedAt,
        extractionMethod = OrganizationPersonFactExtractionMethod.OPERATOR_ENTERED,
        extractorId = OrganizationPersonFactExtractionMethod.OPERATOR_EXTRACTOR_ID,
        extractorVersion = OrganizationPersonFactExtractionMethod.OPERATOR_EXTRACTOR_VERSION,
        extractedAt = 150L
    )
}
