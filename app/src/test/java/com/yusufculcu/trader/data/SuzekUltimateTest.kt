package com.yusufculcu.trader.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yusufculcu.trader.domain.SuzekClaimClass
import com.yusufculcu.trader.domain.SuzekCommissionState
import com.yusufculcu.trader.domain.SuzekConsentState
import com.yusufculcu.trader.domain.SuzekCriterion
import com.yusufculcu.trader.domain.SuzekCriterionKind
import com.yusufculcu.trader.domain.SuzekDomainKind
import com.yusufculcu.trader.domain.SuzekEntityType
import com.yusufculcu.trader.domain.SuzekFeeBasis
import com.yusufculcu.trader.domain.SuzekFeeTrigger
import com.yusufculcu.trader.domain.SuzekIntroductionStatus
import com.yusufculcu.trader.domain.SuzekMatchState
import com.yusufculcu.trader.domain.SuzekPipelineStage
import com.yusufculcu.trader.domain.SuzekSourcePosition
import com.yusufculcu.trader.domain.SuzekVerificationState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * The SUZEK ultimate test. Someone is looking for something. Someone is
 * offering something. SUZEK finds both, introduces them with permission,
 * follows the deal and traces commission back to the original evidence.
 * Trade and recruitment run on the same foundation.
 */
@RunWith(RobolectricTestRunner::class)
class SuzekUltimateTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: TraderDatabase
    private var now = 1_700_000_000_000L
    private var counter = 0
    private lateinit var repo: SuzekRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = SuzekRepository(db, clock = { now }, idGen = { "id-${counter++}" })
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun tradeBuyerSupplierToCommissionTracesBackToOriginalEvidence() = runBlocking {
        repo.ensureSourceRegistry()
        // Discover the buyer and the supplier from original evidence.
        val buyerObservation = repo.recordObservation(
            SuzekObservationDraft(
                sourceInstanceId = "facebook-groups",
                externalItemId = "post-buyer-1",
                title = "Looking for recycled PP granules monthly",
                rawContent = "We need 20 tonnes of recycled polypropylene granules every month in Poland.",
                url = "https://example.invalid/groups/post-buyer-1",
                authorLabel = "Buyer operations lead",
                accessBasis = "Group Yusuf is a member of. Anonymous participation only."
            )
        )
        val supplierObservation = repo.recordObservation(
            SuzekObservationDraft(
                sourceInstanceId = "company-pages",
                externalItemId = "supplier-page-1",
                title = "Recycled PP granules producer",
                rawContent = "We produce recycled polypropylene granules in Poland, 100 tonnes monthly capacity.",
                url = "https://example.invalid/supplier",
                accessBasis = "Public company page."
            )
        )
        val buyer = repo.createEntity(
            SuzekEntityDraft(
                entityType = SuzekEntityType.COMPANY,
                displayName = "Actual Buyer Plastics",
                country = "Poland",
                contactRoute = "ops@buyer.example",
                contactPermission = SuzekConsentState.GRANTED,
                sourcePosition = SuzekSourcePosition.FIRST_SOURCE,
                evidenceRefs = listOf(buyerObservation.id)
            )
        )
        val supplier = repo.createEntity(
            SuzekEntityDraft(
                entityType = SuzekEntityType.COMPANY,
                displayName = "First Source Recycler",
                country = "Poland",
                sourcePosition = SuzekSourcePosition.FIRST_SOURCE,
                evidenceRefs = listOf(supplierObservation.id)
            )
        )
        repo.addRole(buyer.id, "BUYER", evidenceRefs = listOf(buyerObservation.id))
        repo.addRole(supplier.id, "SUPPLIER", evidenceRefs = listOf(supplierObservation.id))
        val buyerClaim = repo.addClaim(
            SuzekClaimDraft(
                subjectEntityId = buyer.id,
                predicate = "monthlyNeedTonnes",
                rawValue = "20",
                observationId = buyerObservation.id,
                claimClass = SuzekClaimClass.SOURCE_STATEMENT,
                verificationStatus = SuzekVerificationState.SOURCE_SUPPORTED
            )
        )
        repo.addClaim(
            SuzekClaimDraft(
                subjectEntityId = supplier.id,
                predicate = "monthlyCapacityTonnes",
                rawValue = "100",
                observationId = supplierObservation.id,
                claimClass = SuzekClaimClass.SOURCE_STATEMENT,
                verificationStatus = SuzekVerificationState.SOURCE_SUPPORTED
            )
        )
        // Correction keeps history.
        val corrected = repo.correctClaim(buyerClaim.id, "25", "Buyer confirmed 25 tonnes in writing.")
        assertEquals(buyerClaim.id, corrected.supersedesClaimId)

        val need = repo.createNeed(
            SuzekNeedDraft(
                ownerEntityId = buyer.id,
                domain = SuzekDomainKind.TRADE,
                title = "Recycled PP granules monthly",
                originalWording = "We need recycled polypropylene granules every month.",
                criteria = listOf(
                    SuzekCriterion("category", "Category", true, setOf("recycled pp granules")),
                    SuzekCriterion("material", "Material", true, setOf("polypropylene")),
                    SuzekCriterion("country", "Country", false, setOf("Poland")),
                    SuzekCriterion("leadTimeDays", "Lead time days", false, setOf("14"), SuzekCriterionKind.NUMERIC_AT_MOST)
                ),
                quantityText = "25 tonnes monthly",
                budgetMinorUnits = 5_000_000,
                currency = "PLN",
                estimatedValueLowMinorUnits = 4_000_000,
                estimatedValueHighMinorUnits = 6_000_000,
                estimateBasis = "Buyer stated monthly budget range. Estimate.",
                category = "recycled pp granules",
                country = "Poland",
                consentState = SuzekConsentState.GRANTED,
                sourceObservationId = buyerObservation.id
            )
        )
        val capability = repo.createCapability(
            SuzekCapabilityDraft(
                providerEntityId = supplier.id,
                domain = SuzekDomainKind.TRADE,
                title = "Recycled PP granules production",
                attributes = mapOf(
                    "category" to listOf("recycled pp granules"),
                    "material" to listOf("polypropylene"),
                    "country" to listOf("Poland"),
                    "leadTimeDays" to listOf("7")
                ),
                capacityText = "100 tonnes monthly",
                country = "Poland",
                proofRefs = listOf(supplierObservation.id),
                consentState = SuzekConsentState.GRANTED,
                sourceObservationId = supplierObservation.id
            )
        )

        // Justified match. The engine proposes, the reviewer qualifies.
        val match = repo.evaluateMatch(need.id, capability.id)
        assertEquals(SuzekMatchState.REVIEWABLE, match.state)
        assertTrue(match.criteriaJson.contains("SATISFIED"))
        val qualified = repo.decideMatch(match.id, "QUALIFIED", "Evidence supports every mandatory criterion.", "Yusuf")
        assertEquals(SuzekMatchState.QUALIFIED, qualified.state)

        val opportunity = repo.createOpportunity(match.id)
        assertEquals(SuzekPipelineStage.MATCHED, opportunity.stage)
        repo.advanceOpportunityStage(opportunity.id, SuzekPipelineStage.REVIEWABLE, "Match qualified by Yusuf.")
        repo.advanceOpportunityStage(opportunity.id, SuzekPipelineStage.APPROVED_TO_APPROACH, "Both sides gave permission.")

        val introduction = repo.createIntroduction(
            SuzekIntroductionDraft(
                opportunityId = opportunity.id,
                channel = "MAILTO",
                consentBasis = "Buyer and supplier both agreed to an introduction.",
                approvedScope = "Names, need summary and capacity summary only.",
                draftText = "Introducing Actual Buyer Plastics and First Source Recycler for recycled PP granules.",
                evidenceRefs = listOf(buyerObservation.id, supplierObservation.id)
            )
        )
        val approved = repo.approveIntroduction(
            introduction.id, "ops@buyer.example", "Yusuf", now + 86_400_000
        )
        assertEquals(SuzekIntroductionStatus.APPROVED, approved.status)
        assertTrue(repo.verifyIntroductionApproval(introduction.id, "ops@buyer.example", introduction.draftText))
        assertFalse(repo.verifyIntroductionApproval(introduction.id, "ops@buyer.example", "Edited payload."))
        assertFalse(repo.verifyIntroductionApproval(introduction.id, "other@buyer.example", introduction.draftText))
        repo.updateIntroductionStatus(introduction.id, SuzekIntroductionStatus.HANDED_OFF)
        // A handoff is not a send. Confirmed sent needs receipt evidence.
        try {
            repo.updateIntroductionStatus(introduction.id, SuzekIntroductionStatus.CONFIRMED_SENT)
            fail("Confirmed sent without receipt evidence must fail.")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("receipt"))
        }
        repo.updateIntroductionStatus(
            introduction.id, SuzekIntroductionStatus.CONFIRMED_SENT,
            receiptEvidence = "Sent mail copy saved by Yusuf."
        )
        repo.advanceOpportunityStage(opportunity.id, SuzekPipelineStage.INTRODUCED, "Introduction confirmed sent.")
        repo.advanceOpportunityStage(opportunity.id, SuzekPipelineStage.IN_CONVERSATION, "Both sides replied.")
        repo.advanceOpportunityStage(opportunity.id, SuzekPipelineStage.TERMS, "Quote requested.")

        val deal = repo.createDeal(
            SuzekDealDraft(
                opportunityId = opportunity.id,
                introductionId = introduction.id,
                title = "Recycled PP granules supply",
                currency = "PLN",
                valueMinorUnits = 5_000_000,
                valueBasis = "Agreed first order value.",
                stage = "AGREED",
                evidenceRefs = listOf(buyerObservation.id)
            )
        )
        repo.advanceOpportunityStage(opportunity.id, SuzekPipelineStage.DEAL_AGREED, "Order agreed.")

        val agreement = repo.createFeeAgreement(
            SuzekFeeAgreementDraft(
                payerEntityId = supplier.id,
                payeeLabel = "Yusuf",
                basis = SuzekFeeBasis.PERCENTAGE,
                percentageBasisPoints = 500,
                currency = "PLN",
                calculationBase = "Paid order value",
                triggerType = SuzekFeeTrigger.CUSTOMER_PAYMENT,
                opportunityId = opportunity.id,
                dealId = deal.id,
                protectionUntil = now + 365L * 86_400_000,
                dueTerms = "14 days after customer payment"
            )
        )
        // No earned commission before acceptance.
        try {
            repo.recordCommission(
                SuzekCommissionDraft(
                    feeAgreementId = agreement.id, dealId = deal.id,
                    state = SuzekCommissionState.EARNED,
                    triggerType = SuzekFeeTrigger.CUSTOMER_PAYMENT,
                    triggerEvidence = "Payment receipt.",
                    baseAmountMinorUnits = 5_000_000,
                    idempotencyKey = "commission-earned-early"
                )
            )
            fail("Earned before acceptance must fail.")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("not accepted"))
        }
        repo.acceptFeeAgreement(agreement.id, "Signed fee agreement saved.")
        val expected = repo.recordCommission(
            SuzekCommissionDraft(
                feeAgreementId = agreement.id, dealId = deal.id,
                state = SuzekCommissionState.EXPECTED,
                triggerType = SuzekFeeTrigger.CUSTOMER_PAYMENT,
                baseAmountMinorUnits = 5_000_000,
                idempotencyKey = "commission-expected-1"
            )
        )
        assertEquals(250_000L, expected.amountMinorUnits)
        val earned = repo.recordCommission(
            SuzekCommissionDraft(
                feeAgreementId = agreement.id, dealId = deal.id,
                state = SuzekCommissionState.EARNED,
                triggerType = SuzekFeeTrigger.CUSTOMER_PAYMENT,
                triggerEvidence = "Customer payment receipt saved.",
                baseAmountMinorUnits = 5_000_000,
                idempotencyKey = "commission-earned-1"
            )
        )
        // Duplicate delivery must not duplicate commission.
        val duplicate = repo.recordCommission(
            SuzekCommissionDraft(
                feeAgreementId = agreement.id, dealId = deal.id,
                state = SuzekCommissionState.EARNED,
                triggerType = SuzekFeeTrigger.CUSTOMER_PAYMENT,
                triggerEvidence = "Customer payment receipt saved.",
                baseAmountMinorUnits = 5_000_000,
                idempotencyKey = "commission-earned-1"
            )
        )
        assertEquals(earned.id, duplicate.id)
        repo.recordCommission(
            SuzekCommissionDraft(
                feeAgreementId = agreement.id, dealId = deal.id,
                state = SuzekCommissionState.INVOICED,
                triggerType = SuzekFeeTrigger.CUSTOMER_PAYMENT,
                triggerEvidence = "Invoice issued.",
                baseAmountMinorUnits = 5_000_000,
                invoiceRef = "INV-1",
                idempotencyKey = "commission-invoiced-1"
            )
        )
        val received = repo.recordCommission(
            SuzekCommissionDraft(
                feeAgreementId = agreement.id, dealId = deal.id,
                state = SuzekCommissionState.RECEIVED,
                triggerType = SuzekFeeTrigger.CUSTOMER_PAYMENT,
                triggerEvidence = "Bank receipt saved.",
                baseAmountMinorUnits = 5_000_000,
                paymentRef = "PAY-1",
                idempotencyKey = "commission-received-1"
            )
        )
        repo.advanceOpportunityStage(opportunity.id, SuzekPipelineStage.COMMISSION_DUE, "Commission invoiced.")
        repo.advanceOpportunityStage(opportunity.id, SuzekPipelineStage.COMMISSION_PAID, "Commission received.")

        // Trace commission back to original evidence.
        val lineage = repo.lineageForCommission(received.id)
        assertEquals(agreement.id, lineage.feeAgreement?.id)
        assertEquals(deal.id, lineage.deal?.id)
        assertEquals(introduction.id, lineage.introduction?.id)
        assertEquals(opportunity.id, lineage.opportunity?.id)
        assertEquals(match.id, lineage.match?.id)
        assertEquals(need.id, lineage.need?.id)
        assertEquals(capability.id, lineage.capability?.id)
        assertTrue(lineage.observations.map { it.id }.containsAll(listOf(buyerObservation.id, supplierObservation.id)))
        assertTrue(lineage.claims.isNotEmpty())
        assertTrue(lineage.events.isNotEmpty())

        // Reverse: original evidence downstream to commission.
        val downstream = repo.downstreamFromObservation(buyerObservation.id)
        assertTrue(downstream.needs.map { it.id }.contains(need.id))
        assertTrue(downstream.matches.map { it.id }.contains(match.id))
        assertTrue(downstream.commissions.map { it.id }.contains(received.id))
        Unit
    }

    @Test
    fun recruitmentEmployerCandidateSameFoundationWithConsentGate() = runBlocking {
        repo.ensureSourceRegistry()
        val employerObservation = repo.recordObservation(
            SuzekObservationDraft(
                sourceInstanceId = "linkedin",
                externalItemId = "job-post-1",
                title = "Hiring CNC operator in Krakow",
                rawContent = "We are hiring a CNC operator in Krakow. Polish and English needed.",
                accessBasis = "Authorized access. Unreviewed evidence."
            )
        )
        val candidateObservation = repo.recordObservation(
            SuzekObservationDraft(
                sourceInstanceId = "user-provided",
                externalItemId = "candidate-cv-1",
                title = "CNC operator candidate",
                rawContent = "CNC operator, Krakow, Polish and English, available now.",
                accessBasis = "Candidate supplied their profile."
            )
        )
        val employer = repo.createEntity(
            SuzekEntityDraft(
                entityType = SuzekEntityType.COMPANY,
                displayName = "Actual Employer Manufacturing",
                country = "Poland",
                sourcePosition = SuzekSourcePosition.FIRST_SOURCE
            )
        )
        val candidate = repo.createEntity(
            SuzekEntityDraft(
                entityType = SuzekEntityType.PERSON,
                displayName = "Candidate One",
                country = "Poland",
                privacyScope = "PRIVATE",
                sourcePosition = SuzekSourcePosition.FIRST_SOURCE
            )
        )
        val need = repo.createNeed(
            SuzekNeedDraft(
                ownerEntityId = employer.id,
                domain = SuzekDomainKind.RECRUITMENT,
                title = "CNC operator in Krakow",
                criteria = listOf(
                    SuzekCriterion("skills", "Skills", true, setOf("cnc")),
                    SuzekCriterion("location", "Location", true, setOf("krakow")),
                    SuzekCriterion("language", "Language", true, setOf("polish", "english"))
                ),
                estimatedValueLowMinorUnits = 960_000,
                estimatedValueHighMinorUnits = 1_440_000,
                estimateBasis = "Stated monthly salary range times twelve. Estimate.",
                currency = "PLN",
                sourceObservationId = employerObservation.id
            )
        )
        val capability = repo.createCapability(
            SuzekCapabilityDraft(
                providerEntityId = candidate.id,
                domain = SuzekDomainKind.RECRUITMENT,
                title = "CNC operator available now",
                attributes = mapOf(
                    "skills" to listOf("cnc"),
                    "location" to listOf("krakow"),
                    "language" to listOf("polish", "english")
                ),
                consentState = SuzekConsentState.NOT_ASKED,
                sourceObservationId = candidateObservation.id
            )
        )
        // Without candidate consent the match cannot become reviewable.
        val blocked = repo.evaluateMatch(need.id, capability.id)
        assertEquals(SuzekMatchState.NEEDS_INFORMATION, blocked.state)
        try {
            repo.decideMatch(blocked.id, "QUALIFIED", "Trying to skip consent.")
            fail("Qualifying without consent must fail.")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("reviewable"))
        }
        // Candidate grants consent. Capability row is updated through a new
        // capability record version in real use; here consent is granted by
        // updating the stored row to prove the gate opens only then.
        val granted = capability.copy(consentState = SuzekConsentState.GRANTED, updatedAt = now)
        db.suzekCapabilityDao().update(granted)
        val match = repo.evaluateMatch(need.id, capability.id)
        assertEquals(SuzekMatchState.REVIEWABLE, match.state)
        repo.decideMatch(match.id, "QUALIFIED", "Skills, location and language evidenced. Consent granted.", "Yusuf")
        val opportunity = repo.createOpportunity(match.id)
        val introduction = repo.createIntroduction(
            SuzekIntroductionDraft(
                opportunityId = opportunity.id,
                channel = "MUSE_ZARA",
                consentBasis = "Candidate granted permission to share profile with this employer.",
                approvedScope = "Profile summary only. No private contact details.",
                draftText = "Introducing a CNC operator candidate in Krakow.",
                evidenceRefs = listOf(employerObservation.id, candidateObservation.id)
            )
        )
        repo.approveIntroduction(introduction.id, "hr@employer.example", "Yusuf", now + 86_400_000)
        repo.updateIntroductionStatus(
            introduction.id, SuzekIntroductionStatus.CONFIRMED_SENT,
            receiptEvidence = "Zara receipt recorded after Yusuf approval."
        )
        val deal = repo.createDeal(
            SuzekDealDraft(
                opportunityId = opportunity.id,
                introductionId = introduction.id,
                title = "CNC operator hire",
                currency = "PLN",
                valueMinorUnits = 1_200_000,
                valueBasis = "First year salary basis stated by employer.",
                stage = "AGREED"
            )
        )
        val agreement = repo.createFeeAgreement(
            SuzekFeeAgreementDraft(
                payerEntityId = employer.id,
                payeeLabel = "Yusuf",
                basis = SuzekFeeBasis.PERCENTAGE,
                percentageBasisPoints = 1000,
                currency = "PLN",
                calculationBase = "First year salary",
                triggerType = SuzekFeeTrigger.HIRE_START,
                opportunityId = opportunity.id,
                dealId = deal.id
            )
        )
        repo.acceptFeeAgreement(agreement.id, "Employer accepted fee terms in writing.")
        val earned = repo.recordCommission(
            SuzekCommissionDraft(
                feeAgreementId = agreement.id, dealId = deal.id,
                state = SuzekCommissionState.EARNED,
                triggerType = SuzekFeeTrigger.HIRE_START,
                triggerEvidence = "Candidate started work. Employer confirmed.",
                baseAmountMinorUnits = 1_200_000,
                idempotencyKey = "recruitment-commission-1"
            )
        )
        assertEquals(120_000L, earned.amountMinorUnits)
        val lineage = repo.lineageForCommission(earned.id)
        assertEquals(need.id, lineage.need?.id)
        assertEquals(capability.id, lineage.capability?.id)
        assertTrue(
            lineage.observations.map { it.id }
                .containsAll(listOf(employerObservation.id, candidateObservation.id))
        )
        Unit
    }

    @Test
    fun unknownMandatoryNeverPassesAndServicesAssetsPartnershipsShareEngine() = runBlocking {
        val owner = repo.createEntity(
            SuzekEntityDraft(SuzekEntityType.COMPANY, "Owner Co", sourcePosition = SuzekSourcePosition.FIRST_SOURCE)
        )
        val provider = repo.createEntity(
            SuzekEntityDraft(SuzekEntityType.COMPANY, "Provider Co", sourcePosition = SuzekSourcePosition.FIRST_SOURCE)
        )
        // Services with unknown mandatory proof.
        val serviceNeed = repo.createNeed(
            SuzekNeedDraft(
                ownerEntityId = owner.id, domain = SuzekDomainKind.SERVICES,
                title = "Fix outbound follow up",
                criteria = listOf(
                    SuzekCriterion("problemCategory", "Problem category", true, setOf("follow up")),
                    SuzekCriterion("proofKind", "Proof", true, setOf("case study"))
                )
            )
        )
        val serviceCapability = repo.createCapability(
            SuzekCapabilityDraft(
                providerEntityId = provider.id, domain = SuzekDomainKind.SERVICES,
                title = "Follow up systems",
                attributes = mapOf("problemCategory" to listOf("follow up"))
            )
        )
        assertEquals(
            SuzekMatchState.NEEDS_INFORMATION,
            repo.evaluateMatch(serviceNeed.id, serviceCapability.id).state
        )
        // Assets and partnerships are representable on the same engine.
        val assetNeed = repo.createNeed(
            SuzekNeedDraft(
                ownerEntityId = owner.id, domain = SuzekDomainKind.ASSETS,
                title = "Used injection moulding machine",
                criteria = listOf(SuzekCriterion("assetCategory", "Asset category", true, setOf("injection moulding")))
            )
        )
        val assetCapability = repo.createCapability(
            SuzekCapabilityDraft(
                providerEntityId = provider.id, domain = SuzekDomainKind.ASSETS,
                title = "Injection moulding machine for sale",
                attributes = mapOf("assetCategory" to listOf("injection moulding"))
            )
        )
        assertEquals(SuzekMatchState.REVIEWABLE, repo.evaluateMatch(assetNeed.id, assetCapability.id).state)
        val partnerNeed = repo.createNeed(
            SuzekNeedDraft(
                ownerEntityId = owner.id, domain = SuzekDomainKind.PARTNERSHIPS,
                title = "Distribution partner in Germany",
                criteria = listOf(SuzekCriterion("geography", "Geography", true, setOf("germany")))
            )
        )
        val partnerCapability = repo.createCapability(
            SuzekCapabilityDraft(
                providerEntityId = provider.id, domain = SuzekDomainKind.PARTNERSHIPS,
                title = "German channel partner",
                attributes = mapOf("geography" to listOf("germany"))
            )
        )
        assertEquals(SuzekMatchState.REVIEWABLE, repo.evaluateMatch(partnerNeed.id, partnerCapability.id).state)
        Unit
    }

    @Test
    fun firstSourceRanksTopMiddlemanNeedsReasonAndScoringBreakdown() = runBlocking {
        val first = repo.createEntity(
            SuzekEntityDraft(SuzekEntityType.COMPANY, "Producer", sourcePosition = SuzekSourcePosition.FIRST_SOURCE)
        )
        try {
            repo.createEntity(
                SuzekEntityDraft(SuzekEntityType.COMPANY, "Broker", sourcePosition = SuzekSourcePosition.MIDDLEMAN)
            )
            fail("Middleman without reason must fail.")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("really necessary"))
        }
        val middleman = repo.createEntity(
            SuzekEntityDraft(
                SuzekEntityType.COMPANY, "Broker",
                sourcePosition = SuzekSourcePosition.MIDDLEMAN,
                sourcePositionReason = "Only route to a closed tender. Recorded by Yusuf."
            )
        )
        val qualified = repo.qualifyEntity(
            first.id, intent = 90.0, valueScore = 80.0, abilityToPay = 70.0,
            footprint = 60.0, reachability = 90.0, fit = 85.0,
            freshness = 100.0, evidenceQuality = 80.0
        )
        assertTrue(qualified.qualificationScore >= 70.0)
        assertTrue(qualified.qualificationJson.contains("firstSource"))
        assertTrue(qualified.qualificationJson.contains("APPROACH"))
        repo.qualifyEntity(middleman.id, intent = 90.0, valueScore = 80.0)
        val ranked = repo.rankedEntities()
        assertEquals(first.id, ranked.first().id)
        assertEquals(middleman.id, ranked.last().id)
        Unit
    }

    @Test
    fun agentBridgeDuplicateDeliveryDoesNotDuplicateObservation() = runBlocking {
        repo.ensureSourceRegistry()
        val payload = """{"sourceInstanceId":"muse-zara","externalItemId":"signal-1","title":"Someone looking for plastic buyers","rawContent":"Raw material seller looking for buyers and sellers, focus plastic."}"""
        val first = repo.enqueueAgentMessage(
            SuzekAgentMessageDraft(
                direction = "INBOX", messageType = "observation.created",
                operationId = "op-1", taskId = "task-1", runId = "run-1",
                actorId = "zara", scope = "suzek-hunt",
                idempotencyKey = "obs-signal-1", payloadJson = payload
            )
        )
        val duplicate = repo.enqueueAgentMessage(
            SuzekAgentMessageDraft(
                direction = "INBOX", messageType = "observation.created",
                operationId = "op-1", taskId = "task-1", runId = "run-1",
                actorId = "zara", scope = "suzek-hunt",
                idempotencyKey = "obs-signal-1", payloadJson = payload
            )
        )
        assertEquals(first.id, duplicate.id)
        repo.processAgentMessage(first.id)
        repo.processAgentMessage(first.id)
        assertEquals(1, db.suzekObservationDao().getAll().size)
        // Ambiguous external outcome goes to review, never blind retry.
        val ambiguous = repo.enqueueAgentMessage(
            SuzekAgentMessageDraft(
                direction = "INBOX", messageType = "action.ambiguous",
                operationId = "op-2", taskId = "task-1", runId = "run-1",
                actorId = "zara", scope = "suzek-hunt",
                idempotencyKey = "ambiguous-1", payloadJson = "{}"
            )
        )
        assertEquals("NEEDS_REVIEW", repo.processAgentMessage(ambiguous.id).status)
        Unit
    }

    @Test
    fun legacyProjectionIsIdempotentAndBackupRoundTripsSuzekGraph() = runBlocking {
        db.organizationDao().insert(
            OrganizationEntity(
                id = "org-1", canonicalName = "Legacy Buyer", websiteUrl = "https://buyer.example",
                domain = "buyer.example", country = "Poland", city = "Krakow",
                industry = "Plastics", notes = null, createdAt = now, updatedAt = now
            )
        )
        db.organizationDao().insert(
            OrganizationEntity(
                id = "org-2", canonicalName = "Legacy Supplier", websiteUrl = null,
                domain = null, country = "Poland", city = null,
                industry = "Recycling", notes = null, createdAt = now, updatedAt = now
            )
        )
        db.buyerRequirementDao().insert(
            BuyerRequirementEntity(
                id = "req-1", organizationId = "org-1", title = "PP granules",
                description = "Monthly need", status = "OPEN", destinationCountry = "Poland",
                destinationCity = "Krakow", requiredByText = null, currency = "PLN",
                budgetMinorUnits = 1_000_000, notes = null, createdAt = now, updatedAt = now
            )
        )
        db.supplierOfferDao().insert(
            SupplierOfferEntity(
                id = "offer-1", organizationId = "org-2", title = "PP supply",
                description = "Monthly supply", status = "AVAILABLE", currency = "PLN",
                originCountry = "Poland", originCity = null, notes = null,
                createdAt = now, updatedAt = now
            )
        )
        val first = repo.projectLegacyGraph()
        assertEquals(2, first.entities)
        assertEquals(1, first.needs)
        assertEquals(1, first.capabilities)
        assertEquals(1, first.offers)
        val second = repo.projectLegacyGraph()
        assertEquals(0, second.entities)
        assertEquals(0, second.needs)
        assertEquals(2, db.organizationDao().getAll().size)

        // Missing side tasks both directions.
        val needId = db.suzekNeedDao().getAll().single().id
        val capabilityId = db.suzekCapabilityDao().getAll().single().id
        assertNotNull(repo.ensureMissingSideTaskForNeed(needId))
        assertNotNull(repo.ensureMissingSideTaskForCapability(capabilityId))
        assertEquals(2, db.suzekMissingSideTaskDao().getAll().size)
        repo.ensureMissingSideTaskForNeed(needId)
        assertEquals(2, db.suzekMissingSideTaskDao().getAll().size)

        // Backup snapshot v14 round trip keeps the graph.
        val output = ByteArrayOutputStream()
        TraderBackupManager(db).exportEncrypted(output, "correct horse battery".toCharArray())
        val target = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            TraderBackupManager(target).restoreEncrypted(
                ByteArrayInputStream(output.toByteArray()),
                "correct horse battery".toCharArray()
            )
            assertEquals(2, target.suzekEntityDao().getAll().size)
            assertEquals(1, target.suzekNeedDao().getAll().size)
            assertTrue(target.suzekSourceInstanceDao().getAll().isNotEmpty())
            assertEquals(2, target.organizationDao().getAll().size)
        } finally {
            target.close()
        }
        Unit
    }

    @Test
    fun oldSnapshotWithoutSuzekArraysStillDecodes() {
        val manager = TraderBackupManager(db)
        val legacy = org.json.JSONObject()
            .put("formatVersion", 13)
            .put("databaseSchemaVersion", 17)
            .put("createdAt", now)
        listOf(
            "problems", "planSteps", "activityEvents", "evidence", "opportunities",
            "workflowRuns", "workflowSteps", "workflowEvents", "discoverySources",
            "proofAssets", "discoveryStrategies", "discoveryRuns", "sourceRuns",
            "discoveryDocuments", "organizations", "organizationSources",
            "organizationClaims", "organizationPeople", "organizationPersonAliases",
            "organizationPersonIdentityDecisions", "buyerRequirements",
            "buyerRequirementItems", "buyerRequirementEvidence", "supplierOffers",
            "supplierOfferItems", "supplierOfferEvidence", "sourcingReviews",
            "businessActivityEvents", "products", "productEvidence",
            "fitAssessments", "fitAssessmentEvidence", "fitAssessmentOverrides"
        ).forEach { legacy.put(it, org.json.JSONArray()) }
        val snapshot = manager.decodeSnapshot(legacy.toString())
        assertTrue(snapshot.suzekEntities.isEmpty())
        assertTrue(snapshot.suzekCommissionEvents.isEmpty())
        // A schema 18 snapshot missing SUZEK arrays is rejected, not silently emptied.
        val broken = org.json.JSONObject(legacy.toString())
            .put("formatVersion", 14)
            .put("databaseSchemaVersion", 18)
        try {
            manager.decodeSnapshot(broken.toString())
            fail("Schema 18 backup missing SUZEK arrays must be rejected.")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("SUZEK"))
        }
    }
}
