package com.yusufculcu.trader.data

import androidx.room.withTransaction
import com.yusufculcu.trader.domain.SuzekAgentMessageType
import com.yusufculcu.trader.domain.SuzekClaimClass
import com.yusufculcu.trader.domain.SuzekCommissionRules
import com.yusufculcu.trader.domain.SuzekCommissionState
import com.yusufculcu.trader.domain.SuzekConsentState
import com.yusufculcu.trader.domain.SuzekCriterion
import com.yusufculcu.trader.domain.SuzekCriterionKind
import com.yusufculcu.trader.domain.SuzekDomainKind
import com.yusufculcu.trader.domain.SuzekEntityType
import com.yusufculcu.trader.domain.SuzekFeeTerms
import com.yusufculcu.trader.domain.SuzekHash
import com.yusufculcu.trader.domain.SuzekIntroductionStatus
import com.yusufculcu.trader.domain.SuzekMatchState
import com.yusufculcu.trader.domain.SuzekMatcher
import com.yusufculcu.trader.domain.SuzekPipelineStage
import com.yusufculcu.trader.domain.SuzekQualificationRules
import com.yusufculcu.trader.domain.SuzekSourcePosition
import com.yusufculcu.trader.domain.SuzekSourceRegistry
import com.yusufculcu.trader.domain.SuzekValue
import com.yusufculcu.trader.domain.SuzekVerificationState
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * SUZEK repository. One graph for trade, recruitment, services, assets and
 * partnerships. Legacy Trader records are projected, never replaced.
 * Every meaningful change appends a graph event. Stage changes carry actor,
 * reason and evidence. Unknown stays unknown.
 */
class SuzekRepository(
    private val database: TraderDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idGen: () -> String = { UUID.randomUUID().toString() }
) {
    fun observeEntities(): Flow<List<SuzekEntityEntity>> = database.suzekEntityDao().observeAll()
    fun observeObservations(): Flow<List<SuzekObservationEntity>> = database.suzekObservationDao().observeAll()
    fun observeClaims(): Flow<List<SuzekClaimEntity>> = database.suzekClaimDao().observeAll()
    fun observeRelationships(): Flow<List<SuzekRelationshipEntity>> = database.suzekRelationshipDao().observeAll()
    fun observeNeeds(): Flow<List<SuzekNeedEntity>> = database.suzekNeedDao().observeAll()
    fun observeCapabilities(): Flow<List<SuzekCapabilityEntity>> = database.suzekCapabilityDao().observeAll()
    fun observeOffers(): Flow<List<SuzekOfferEntity>> = database.suzekOfferDao().observeAll()
    fun observeMatches(): Flow<List<SuzekMatchEntity>> = database.suzekMatchDao().observeAll()
    fun observeOpportunities(): Flow<List<SuzekOpportunityEntity>> = database.suzekOpportunityDao().observeAll()
    fun observeIntroductions(): Flow<List<SuzekIntroductionEntity>> = database.suzekIntroductionDao().observeAll()
    fun observeDeals(): Flow<List<SuzekDealEntity>> = database.suzekDealDao().observeAll()
    fun observeFeeAgreements(): Flow<List<SuzekFeeAgreementEntity>> = database.suzekFeeAgreementDao().observeAll()
    fun observeCommissionEvents(): Flow<List<SuzekCommissionEventEntity>> = database.suzekCommissionEventDao().observeAll()
    fun observeAgentMessages(): Flow<List<SuzekAgentMessageEntity>> = database.suzekAgentMessageDao().observeAll()
    fun observeGraphEvents(): Flow<List<SuzekGraphEventEntity>> = database.suzekGraphEventDao().observeAll()
    fun observeSourceInstances(): Flow<List<SuzekSourceInstanceEntity>> = database.suzekSourceInstanceDao().observeAll()
    fun observeMissingSideTasks(): Flow<List<SuzekMissingSideTaskEntity>> = database.suzekMissingSideTaskDao().observeAll()

    suspend fun ensureSourceRegistry(): Int = database.withTransaction { ensureSourceRegistryLocked() }

    private suspend fun ensureSourceRegistryLocked(): Int {
        val existing = database.suzekSourceInstanceDao().getAll().associateBy { it.sourceKey }
        var created = 0
        SuzekSourceRegistry.DECLARATIONS.forEach { declaration ->
            if (declaration.sourceKey !in existing) {
                val now = clock()
                database.suzekSourceInstanceDao().insert(
                    SuzekSourceInstanceEntity(
                        id = "source:" + declaration.sourceKey,
                        sourceKey = declaration.sourceKey,
                        displayName = declaration.displayName,
                        family = declaration.family,
                        adapterId = declaration.adapterId,
                        status = declaration.status,
                        accessBasis = declaration.accessBasis,
                        capabilityJson = "{}",
                        lastRunAt = null,
                        lastError = null,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                created++
            }
        }
        return created
    }

    suspend fun createEntity(draft: SuzekEntityDraft): SuzekEntityEntity = database.withTransaction {
        require(draft.entityType in SuzekEntityType.ALL) { "Unknown entity type." }
        require(draft.sourcePosition in SuzekSourcePosition.ALL) { "Unknown source position." }
        if (draft.sourcePosition == SuzekSourcePosition.MIDDLEMAN) {
            require(!draft.sourcePositionReason.isNullOrBlank()) {
                "A middleman record needs the reason it is really necessary."
            }
        }
        require(draft.displayName.isNotBlank()) { "An entity needs a name." }
        val now = clock()
        val row = SuzekEntityEntity(
            id = draft.id ?: idGen(),
            entityType = draft.entityType,
            displayName = draft.displayName.trim(),
            normalizedName = normalize(draft.displayName),
            aliasesJson = encodeStringList(draft.aliases),
            identityKeysJson = encodeStringList(draft.identityKeys),
            locale = draft.locale,
            privacyScope = draft.privacyScope,
            lifecycleStatus = draft.lifecycleStatus,
            contactRoute = draft.contactRoute,
            contactPermission = draft.contactPermission,
            category = draft.category,
            geographyLabel = draft.geographyLabel,
            country = draft.country,
            language = draft.language,
            ownerLabel = draft.ownerLabel,
            nextAction = draft.nextAction,
            sourcePosition = draft.sourcePosition,
            sourcePositionReason = draft.sourcePositionReason,
            qualificationScore = draft.qualificationScore,
            qualificationJson = draft.qualificationJson,
            legacyRefType = draft.legacyRefType,
            legacyRefId = draft.legacyRefId,
            createdAt = now,
            updatedAt = now
        )
        database.suzekEntityDao().insert(row)
        appendEvent("entity.created", "ENTITY", row.id, draft.actorKind, draft.actorId,
            "Entity created: ${row.displayName}", draft.evidenceRefs)
        row
    }

    suspend fun addRole(
        entityId: String, role: String, contextEntityId: String? = null,
        contextLabel: String? = null, confidence: Double = 1.0,
        verificationState: String = SuzekVerificationState.UNREVIEWED,
        evidenceRefs: List<String> = emptyList()
    ): SuzekEntityRoleEntity = database.withTransaction {
        require(database.suzekEntityDao().getById(entityId) != null) { "Entity does not exist." }
        require(role.isNotBlank()) { "A role needs a name." }
        val row = SuzekEntityRoleEntity(
            id = idGen(), entityId = entityId, role = role.trim(),
            contextEntityId = contextEntityId, contextLabel = contextLabel,
            validFrom = clock(), validTo = null, confidence = confidence,
            verificationState = verificationState,
            evidenceRefsJson = encodeStringList(evidenceRefs), createdAt = clock()
        )
        database.suzekEntityRoleDao().insert(row)
        row
    }

    /**
     * Immutable observation capture. Same source, external item and content hash
     * returns the existing row, so duplicate delivery never duplicates evidence.
     * Changed content under the same external item is a new observation.
     */
    suspend fun recordObservation(draft: SuzekObservationDraft): SuzekObservationEntity =
        database.withTransaction { recordObservationLocked(draft) }

    private suspend fun recordObservationLocked(draft: SuzekObservationDraft): SuzekObservationEntity {
        require(draft.sourceInstanceId.isNotBlank()) { "An observation needs a source." }
        require(draft.title.isNotBlank() || draft.rawContent.isNotBlank()) { "An observation needs content." }
        val hash = SuzekHash.sha256(
            listOf(draft.url.orEmpty(), draft.title, draft.rawContent).joinToString("\n")
        )
        val existing = database.suzekObservationDao().getAll().firstOrNull {
            it.sourceInstanceId == draft.sourceInstanceId &&
                it.externalItemId == draft.externalItemId && it.contentHash == hash
        }
        if (existing != null) return existing
        val now = clock()
        val row = SuzekObservationEntity(
            id = draft.id ?: idGen(),
            sourceInstanceId = draft.sourceInstanceId,
            externalItemId = draft.externalItemId,
            url = draft.url,
            title = draft.title.trim(),
            rawContent = draft.rawContent,
            excerpt = draft.excerpt.ifBlank { draft.rawContent.take(500) },
            authorLabel = draft.authorLabel,
            publishedAt = draft.publishedAt,
            capturedAt = draft.capturedAt ?: now,
            contentHash = hash,
            language = draft.language,
            parserVersion = draft.parserVersion,
            captureRunId = draft.captureRunId,
            accessBasis = draft.accessBasis,
            retentionNote = draft.retentionNote,
            supersedesObservationId = draft.supersedesObservationId,
            legacyRefType = draft.legacyRefType,
            legacyRefId = draft.legacyRefId,
            createdAt = now
        )
        database.suzekObservationDao().insert(row)
        appendEvent("observation.created", "OBSERVATION", row.id, draft.actorKind, draft.actorId,
            "Observation captured from ${row.sourceInstanceId}: ${row.title}", listOf(row.id))
        return row
    }

    suspend fun addClaim(draft: SuzekClaimDraft): SuzekClaimEntity = database.withTransaction {
        require(database.suzekEntityDao().getById(draft.subjectEntityId) != null) { "Claim subject does not exist." }
        require(draft.claimClass in SuzekClaimClass.ALL) { "Unknown claim class." }
        require(draft.predicate.isNotBlank() && draft.rawValue.isNotBlank()) { "A claim needs a predicate and a value." }
        val row = SuzekClaimEntity(
            id = draft.id ?: idGen(),
            subjectEntityId = draft.subjectEntityId,
            predicate = draft.predicate.trim(),
            rawValue = draft.rawValue,
            normalizedValue = draft.normalizedValue,
            dataType = draft.dataType,
            unit = draft.unit,
            currency = draft.currency,
            validFrom = draft.validFrom,
            validTo = draft.validTo,
            observationId = draft.observationId,
            extractorId = draft.extractorId,
            extractorVersion = draft.extractorVersion,
            confidence = draft.confidence,
            claimClass = draft.claimClass,
            verificationStatus = draft.verificationStatus,
            reviewerDecision = draft.reviewerDecision,
            supersedesClaimId = draft.supersedesClaimId,
            legacyRefType = draft.legacyRefType,
            legacyRefId = draft.legacyRefId,
            createdAt = clock()
        )
        database.suzekClaimDao().insert(row)
        appendEvent("claim.extracted", "CLAIM", row.id, draft.actorKind, draft.actorId,
            "Claim recorded: ${row.predicate}", listOfNotNull(row.observationId))
        row
    }

    /** Correction keeps the old claim and supersedes it. History stays traceable. */
    suspend fun correctClaim(
        claimId: String, correctedValue: String, rationale: String,
        actorKind: String = "USER", actorId: String = "operator"
    ): SuzekClaimEntity = database.withTransaction {
        val old = database.suzekClaimDao().getById(claimId)
            ?: throw IllegalArgumentException("Claim does not exist.")
        require(correctedValue.isNotBlank() && rationale.isNotBlank()) {
            "A correction needs a value and a reason."
        }
        val row = old.copy(
            id = idGen(),
            rawValue = correctedValue,
            claimClass = SuzekClaimClass.HUMAN_CONFIRMED,
            verificationStatus = SuzekVerificationState.HUMAN_CONFIRMED,
            reviewerDecision = rationale,
            supersedesClaimId = old.id,
            legacyRefType = null,
            legacyRefId = null,
            createdAt = clock()
        )
        database.suzekClaimDao().insert(row)
        appendEvent("claim.corrected", "CLAIM", row.id, actorKind, actorId,
            "Claim corrected. Reason: $rationale", listOf(old.id))
        row
    }

    suspend fun addRelationship(
        fromEntityId: String, relationshipType: String, toEntityId: String,
        contextLabel: String? = null, provenanceKind: String = "USER_STATEMENT",
        confidence: Double = 1.0, resolutionState: String = "CONFIRMED",
        evidenceRefs: List<String> = emptyList()
    ): SuzekRelationshipEntity = database.withTransaction {
        require(database.suzekEntityDao().getById(fromEntityId) != null) { "Source entity does not exist." }
        require(database.suzekEntityDao().getById(toEntityId) != null) { "Target entity does not exist." }
        require(relationshipType.isNotBlank()) { "A relationship needs a type." }
        val now = clock()
        val row = SuzekRelationshipEntity(
            id = idGen(), fromEntityId = fromEntityId,
            relationshipType = relationshipType.trim(), toEntityId = toEntityId,
            contextLabel = contextLabel, validFrom = now, validTo = null,
            provenanceKind = provenanceKind, confidence = confidence,
            resolutionState = resolutionState,
            evidenceRefsJson = encodeStringList(evidenceRefs),
            createdAt = now, updatedAt = now
        )
        database.suzekRelationshipDao().insert(row)
        appendEvent("relationship.created", "RELATIONSHIP", row.id, "USER", "operator",
            "Relationship recorded: ${row.relationshipType}", evidenceRefs)
        row
    }

    suspend fun createNeed(draft: SuzekNeedDraft): SuzekNeedEntity = database.withTransaction {
        require(draft.domain in SuzekDomainKind.ALL) { "Unknown SUZEK domain." }
        require(database.suzekEntityDao().getById(draft.ownerEntityId) != null) { "Need owner does not exist." }
        require(draft.title.isNotBlank()) { "A need needs a title. Someone is looking for something." }
        val now = clock()
        val row = SuzekNeedEntity(
            id = draft.id ?: idGen(),
            ownerEntityId = draft.ownerEntityId,
            domain = draft.domain,
            title = draft.title.trim(),
            originalWording = draft.originalWording.ifBlank { draft.title },
            desiredOutcome = draft.desiredOutcome.ifBlank { draft.title },
            constraintsJson = encodeCriteria(draft.criteria),
            attributesJson = encodeAttributes(draft.attributes),
            urgency = draft.urgency,
            locationLabel = draft.locationLabel,
            country = draft.country,
            quantityText = draft.quantityText,
            budgetMinorUnits = draft.budgetMinorUnits,
            currency = draft.currency,
            estimatedValueLowMinorUnits = draft.estimatedValueLowMinorUnits,
            estimatedValueHighMinorUnits = draft.estimatedValueHighMinorUnits,
            estimateBasis = draft.estimateBasis,
            valueScore = SuzekValue.scoreForRange(
                draft.estimatedValueLowMinorUnits ?: draft.budgetMinorUnits,
                draft.estimatedValueHighMinorUnits ?: draft.budgetMinorUnits
            ),
            category = draft.category,
            language = draft.language,
            ownerLabel = draft.ownerLabel,
            nextAction = draft.nextAction,
            deadlineAt = draft.deadlineAt,
            status = draft.status,
            authorityState = draft.authorityState,
            consentState = draft.consentState,
            sourceObservationId = draft.sourceObservationId,
            legacyRefType = draft.legacyRefType,
            legacyRefId = draft.legacyRefId,
            expiresAt = draft.expiresAt,
            createdAt = now,
            updatedAt = now
        )
        database.suzekNeedDao().insert(row)
        appendEvent("need.created", "NEED", row.id, draft.actorKind, draft.actorId,
            "Need recorded: ${row.title}", listOfNotNull(row.sourceObservationId))
        row
    }

    suspend fun createCapability(draft: SuzekCapabilityDraft): SuzekCapabilityEntity =
        database.withTransaction {
            require(draft.domain in SuzekDomainKind.ALL) { "Unknown SUZEK domain." }
            require(database.suzekEntityDao().getById(draft.providerEntityId) != null) { "Capability provider does not exist." }
            require(draft.title.isNotBlank()) { "A capability needs a title. Someone is offering something." }
            val now = clock()
            val row = SuzekCapabilityEntity(
                id = draft.id ?: idGen(),
                providerEntityId = draft.providerEntityId,
                domain = draft.domain,
                title = draft.title.trim(),
                originalWording = draft.originalWording.ifBlank { draft.title },
                attributesJson = encodeAttributes(draft.attributes),
                capacityText = draft.capacityText,
                availabilityText = draft.availabilityText,
                geographyLabel = draft.geographyLabel,
                country = draft.country,
                proofRefsJson = encodeStringList(draft.proofRefs),
                constraintsJson = encodeAttributes(draft.constraints),
                category = draft.category,
                language = draft.language,
                estimatedValueLowMinorUnits = draft.estimatedValueLowMinorUnits,
                estimatedValueHighMinorUnits = draft.estimatedValueHighMinorUnits,
                estimateBasis = draft.estimateBasis,
                valueScore = SuzekValue.scoreForRange(
                    draft.estimatedValueLowMinorUnits, draft.estimatedValueHighMinorUnits
                ),
                ownerLabel = draft.ownerLabel,
                nextAction = draft.nextAction,
                status = draft.status,
                verificationState = draft.verificationState,
                consentState = draft.consentState,
                sourceObservationId = draft.sourceObservationId,
                legacyRefType = draft.legacyRefType,
                legacyRefId = draft.legacyRefId,
                createdAt = now,
                updatedAt = now
            )
            database.suzekCapabilityDao().insert(row)
            appendEvent("capability.created", "CAPABILITY", row.id, draft.actorKind, draft.actorId,
                "Capability recorded: ${row.title}", listOfNotNull(row.sourceObservationId))
            row
        }

    suspend fun createOffer(draft: SuzekOfferDraft): SuzekOfferEntity = database.withTransaction {
        require(draft.domain in SuzekDomainKind.ALL) { "Unknown SUZEK domain." }
        require(database.suzekEntityDao().getById(draft.providerEntityId) != null) { "Offer provider does not exist." }
        val now = clock()
        val row = SuzekOfferEntity(
            id = draft.id ?: idGen(),
            providerEntityId = draft.providerEntityId,
            capabilityId = draft.capabilityId,
            needId = draft.needId,
            domain = draft.domain,
            title = draft.title.trim(),
            scopeText = draft.scopeText,
            lineItemsJson = draft.lineItemsJson,
            termsText = draft.termsText,
            priceMinorUnits = draft.priceMinorUnits,
            currency = draft.currency,
            validUntil = draft.validUntil,
            availabilityText = draft.availabilityText,
            exclusionsText = draft.exclusionsText,
            status = draft.status,
            evidenceRefsJson = encodeStringList(draft.evidenceRefs),
            valueScore = SuzekValue.scoreForMinorUnits(draft.priceMinorUnits),
            legacyRefType = draft.legacyRefType,
            legacyRefId = draft.legacyRefId,
            createdAt = now,
            updatedAt = now
        )
        database.suzekOfferDao().insert(row)
        appendEvent("offer.created", "OFFER", row.id, draft.actorKind, draft.actorId,
            "Offer recorded: ${row.title}", draft.evidenceRefs)
        row
    }

    /**
     * Evaluate and persist a match snapshot. Re-evaluating the same pair updates
     * the snapshot and appends an event, so decisions stay reconstructable.
     */
    suspend fun evaluateMatch(
        needId: String, capabilityId: String, offerId: String? = null,
        actorKind: String = "RULE", actorId: String = "suzek-matcher"
    ): SuzekMatchEntity = database.withTransaction {
        val need = database.suzekNeedDao().getById(needId)
            ?: throw IllegalArgumentException("Need does not exist.")
        val capability = database.suzekCapabilityDao().getById(capabilityId)
            ?: throw IllegalArgumentException("Capability does not exist.")
        require(need.domain == capability.domain) {
            "Need and capability domains differ. One graph, but a match needs one domain."
        }
        val criteria = decodeCriteria(need.constraintsJson)
        require(criteria.isNotEmpty()) { "This need has no structured criteria yet." }
        val attributes = decodeAttributes(capability.attributesJson)
            .mapValues { it.value.toSet() }
            .toMutableMap()
        capability.country?.let { attributes.putIfAbsent("country", setOf(it)) }
        capability.category?.let { attributes.putIfAbsent("category", setOf(it)) }
        capability.language?.let { attributes.putIfAbsent("language", setOf(it)) }
        val evidenceRefs = (listOfNotNull(need.sourceObservationId, capability.sourceObservationId) +
            decodeStringList(capability.proofRefsJson)).distinct()
        val evaluation = SuzekMatcher.evaluate(
            domain = need.domain,
            criteria = criteria,
            capabilityAttributes = attributes,
            capabilityAttributeEvidence = criteria.associate { it.key to evidenceRefs },
            capabilityConsentState = capability.consentState,
            needExpiresAt = need.expiresAt,
            capabilityFreshnessAt = capability.updatedAt,
            now = clock(),
            valueScore = maxOf(need.valueScore, capability.valueScore)
        )
        val now = clock()
        val existing = database.suzekMatchDao().getAll().firstOrNull {
            it.needId == needId && it.capabilityId == capabilityId
        }
        val row = SuzekMatchEntity(
            id = existing?.id ?: idGen(),
            needId = needId,
            capabilityId = capabilityId,
            offerId = offerId ?: existing?.offerId,
            domain = need.domain,
            ruleSetVersion = evaluation.ruleSetVersion,
            criteriaJson = encodeOutcomes(evaluation),
            scoreComponentsJson = encodeScoreComponents(evaluation.scoreComponents),
            totalScore = evaluation.totalScore,
            valueScore = evaluation.valueScore,
            state = if (existing?.reviewerDecision == "QUALIFIED" &&
                evaluation.state == SuzekMatchState.REVIEWABLE
            ) SuzekMatchState.QUALIFIED else evaluation.state,
            evidenceRefsJson = encodeStringList(evidenceRefs),
            freshnessAt = now,
            reviewerDecision = existing?.reviewerDecision,
            reviewerNote = existing?.reviewerNote,
            reviewedAt = existing?.reviewedAt,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        if (existing == null) database.suzekMatchDao().insert(row)
        else database.suzekMatchDao().update(row)
        appendEvent("match.proposed", "MATCH", row.id, actorKind, actorId,
            "Match evaluated as ${row.state}. Next: ${evaluation.nextAction}", evidenceRefs)
        row
    }

    suspend fun decideMatch(
        matchId: String, decision: String, rationale: String, reviewerLabel: String? = null
    ): SuzekMatchEntity = database.withTransaction {
        val match = database.suzekMatchDao().getById(matchId)
            ?: throw IllegalArgumentException("Match does not exist.")
        require(decision in setOf("QUALIFIED", "REJECTED", "NEEDS_INFORMATION")) { "Unknown match decision." }
        require(rationale.isNotBlank()) { "A match decision needs a reason." }
        if (decision == "QUALIFIED") {
            require(match.state == SuzekMatchState.REVIEWABLE || match.state == SuzekMatchState.QUALIFIED) {
                "Only a reviewable match can be qualified. Unknown mandatory information blocks qualification."
            }
        }
        val now = clock()
        database.suzekMatchDecisionDao().insert(
            SuzekMatchDecisionEntity(idGen(), matchId, decision, rationale, reviewerLabel, now)
        )
        val updated = match.copy(
            state = decision, reviewerDecision = decision,
            reviewerNote = rationale, reviewedAt = now, updatedAt = now
        )
        database.suzekMatchDao().update(updated)
        appendEvent("decision.recorded", "MATCH", matchId, "USER", reviewerLabel ?: "operator",
            "Match decision $decision. Reason: $rationale", decodeStringList(match.evidenceRefsJson),
            beforeState = match.state, afterState = decision)
        updated
    }

    suspend fun createOpportunity(matchId: String, title: String? = null): SuzekOpportunityEntity =
        database.withTransaction {
            val match = database.suzekMatchDao().getById(matchId)
                ?: throw IllegalArgumentException("Match does not exist.")
            require(match.state == SuzekMatchState.QUALIFIED) {
                "An opportunity needs a qualified match first."
            }
            val existing = database.suzekOpportunityDao().getAll().firstOrNull { it.matchId == matchId }
            if (existing != null) return@withTransaction existing
            val need = database.suzekNeedDao().getById(match.needId)
                ?: throw IllegalStateException("Match need is missing.")
            val capability = match.capabilityId?.let { database.suzekCapabilityDao().getById(it) }
                ?: throw IllegalStateException("Match capability is missing.")
            val now = clock()
            val row = SuzekOpportunityEntity(
                id = idGen(),
                matchId = matchId,
                domain = match.domain,
                title = title?.trim()?.ifBlank { null } ?: "${need.title} / ${capability.title}",
                demandEntityId = need.ownerEntityId,
                supplyEntityId = capability.providerEntityId,
                intermediationRole = "INTRODUCER",
                qualificationState = "QUALIFIED",
                nextAction = "Confirm permission to approach both sides.",
                estimatedValueLowMinorUnits = need.estimatedValueLowMinorUnits,
                estimatedValueHighMinorUnits = need.estimatedValueHighMinorUnits,
                currency = need.currency,
                estimateBasis = need.estimateBasis,
                expectedCommissionMinorUnits = null,
                expectedCommissionBasis = null,
                valueScore = match.valueScore,
                qualificationScore = 0.0,
                qualificationJson = "{}",
                stage = SuzekPipelineStage.MATCHED,
                stageReason = "Qualified match created the opportunity.",
                ownerLabel = need.ownerLabel,
                status = "OPEN",
                createdAt = now,
                updatedAt = now
            )
            database.suzekOpportunityDao().insert(row)
            appendEvent("opportunity.created", "OPPORTUNITY", row.id, "USER", "operator",
                "Opportunity created at stage ${SuzekPipelineStage.label(row.stage)}.",
                decodeStringList(match.evidenceRefsJson),
                afterState = row.stage)
            row
        }

    suspend fun advanceOpportunityStage(
        opportunityId: String, toStage: String, reason: String,
        actorKind: String = "USER", actorId: String = "operator",
        evidenceRefs: List<String> = emptyList()
    ): SuzekOpportunityEntity = database.withTransaction {
        val opportunity = database.suzekOpportunityDao().getById(opportunityId)
            ?: throw IllegalArgumentException("Opportunity does not exist.")
        require(SuzekPipelineStage.canTransition(opportunity.stage, toStage, reason)) {
            "Stage move from ${opportunity.stage} to $toStage is not allowed without a valid reason."
        }
        val updated = opportunity.copy(
            stage = toStage, stageReason = reason,
            status = if (toStage == SuzekPipelineStage.LOST) "LOST" else opportunity.status,
            updatedAt = clock()
        )
        database.suzekOpportunityDao().update(updated)
        appendEvent("opportunity.stage_changed", "OPPORTUNITY", opportunityId, actorKind, actorId,
            "Stage ${SuzekPipelineStage.label(opportunity.stage)} to ${SuzekPipelineStage.label(toStage)}. Reason: $reason",
            evidenceRefs, beforeState = opportunity.stage, afterState = toStage)
        updated
    }

    suspend fun createIntroduction(draft: SuzekIntroductionDraft): SuzekIntroductionEntity =
        database.withTransaction {
            val opportunity = database.suzekOpportunityDao().getById(draft.opportunityId)
                ?: throw IllegalArgumentException("Opportunity does not exist.")
            require(draft.channel in SuzekIntroductionStatus.SUPPORTED_CHANNELS) {
                "Unsupported introduction channel. Supported channels are user handoffs."
            }
            require(draft.consentBasis.isNotBlank()) { "An introduction needs a consent or permission basis." }
            require(draft.approvedScope.isNotBlank()) { "An introduction needs an approved scope." }
            require(draft.draftText.isNotBlank()) { "An introduction needs draft text linked to evidence." }
            val demandEntity = database.suzekEntityDao().getById(opportunity.demandEntityId)
            val supplyEntity = database.suzekEntityDao().getById(opportunity.supplyEntityId)
            if (demandEntity?.sourcePosition == SuzekSourcePosition.MIDDLEMAN ||
                supplyEntity?.sourcePosition == SuzekSourcePosition.MIDDLEMAN
            ) {
                require(!draft.middlemanReason.isNullOrBlank()) {
                    "A middleman is involved. Record why that is really necessary before introducing."
                }
            }
            if (opportunity.domain == SuzekDomainKind.RECRUITMENT) {
                val match = database.suzekMatchDao().getById(opportunity.matchId)
                val capability = match?.capabilityId?.let { database.suzekCapabilityDao().getById(it) }
                require(capability?.consentState == SuzekConsentState.GRANTED) {
                    "Candidate consent is required before sharing this profile with an employer."
                }
            }
            val now = clock()
            val row = SuzekIntroductionEntity(
                id = draft.id ?: idGen(),
                opportunityId = draft.opportunityId,
                demandEntityId = opportunity.demandEntityId,
                supplyEntityId = opportunity.supplyEntityId,
                initiatorLabel = draft.initiatorLabel,
                channel = draft.channel,
                consentBasis = draft.consentBasis,
                approvedScope = draft.approvedScope,
                draftText = draft.draftText,
                draftEvidenceRefsJson = encodeStringList(draft.evidenceRefs),
                approvalPayloadHash = null,
                approvedBy = null,
                approvedAt = null,
                approvalExpiresAt = null,
                status = SuzekIntroductionStatus.AWAITING_APPROVAL,
                receiptEvidence = null,
                attributionKey = draft.attributionKey ?: ("intro:" + idGen()),
                outcome = null,
                followUpAt = draft.followUpAt,
                sentAt = null,
                createdAt = now,
                updatedAt = now
            )
            database.suzekIntroductionDao().insert(row)
            appendEvent("introduction.drafted", "INTRODUCTION", row.id, draft.actorKind, draft.actorId,
                "Introduction draft created for approval.", draft.evidenceRefs,
                afterState = row.status)
            row
        }

    /** Exact approval: recipient, channel, payload and scope are bound by hash with an expiry. */
    suspend fun approveIntroduction(
        introductionId: String, recipient: String, approvedBy: String,
        approvalExpiresAt: Long
    ): SuzekIntroductionEntity = database.withTransaction {
        val intro = database.suzekIntroductionDao().getById(introductionId)
            ?: throw IllegalArgumentException("Introduction does not exist.")
        require(recipient.isNotBlank() && approvedBy.isNotBlank()) { "Approval needs a recipient and an approver." }
        require(approvalExpiresAt > clock()) { "Approval expiry must be in the future." }
        val hash = SuzekHash.approvalPayloadHash(recipient, intro.channel, intro.draftText, intro.approvedScope)
        val updated = intro.copy(
            approvalPayloadHash = hash,
            approvedBy = approvedBy,
            approvedAt = clock(),
            approvalExpiresAt = approvalExpiresAt,
            status = SuzekIntroductionStatus.APPROVED,
            updatedAt = clock()
        )
        database.suzekIntroductionDao().update(updated)
        appendEvent("approval.granted", "INTRODUCTION", introductionId, "USER", approvedBy,
            "Introduction approved for $recipient through ${intro.channel}.",
            decodeStringList(intro.draftEvidenceRefsJson),
            beforeState = intro.status, afterState = updated.status)
        updated
    }

    suspend fun verifyIntroductionApproval(
        introductionId: String, recipient: String, payloadText: String
    ): Boolean {
        val intro = database.suzekIntroductionDao().getById(introductionId) ?: return false
        val hash = intro.approvalPayloadHash ?: return false
        val expires = intro.approvalExpiresAt ?: return false
        if (expires < clock()) return false
        return hash == SuzekHash.approvalPayloadHash(recipient, intro.channel, payloadText, intro.approvedScope)
    }

    suspend fun updateIntroductionStatus(
        introductionId: String, status: String, receiptEvidence: String? = null,
        outcome: String? = null, followUpAt: Long? = null,
        actorKind: String = "USER", actorId: String = "operator"
    ): SuzekIntroductionEntity = database.withTransaction {
        val intro = database.suzekIntroductionDao().getById(introductionId)
            ?: throw IllegalArgumentException("Introduction does not exist.")
        require(status in SuzekIntroductionStatus.ALL) { "Unknown introduction status." }
        if (status == SuzekIntroductionStatus.HANDED_OFF || status == SuzekIntroductionStatus.CONFIRMED_SENT) {
            require(intro.status == SuzekIntroductionStatus.APPROVED ||
                intro.status == SuzekIntroductionStatus.HANDED_OFF ||
                intro.status == SuzekIntroductionStatus.AMBIGUOUS) {
                "An introduction must be approved before handoff."
            }
            val expires = intro.approvalExpiresAt
            require(expires != null && expires >= clock()) { "Introduction approval has expired." }
        }
        if (status == SuzekIntroductionStatus.CONFIRMED_SENT) {
            require(!receiptEvidence.isNullOrBlank()) {
                "Confirmed sent needs receipt evidence. A handoff is not a send."
            }
        }
        val now = clock()
        val updated = intro.copy(
            status = status,
            receiptEvidence = receiptEvidence ?: intro.receiptEvidence,
            outcome = outcome ?: intro.outcome,
            followUpAt = followUpAt ?: intro.followUpAt,
            sentAt = if (status == SuzekIntroductionStatus.CONFIRMED_SENT) now else intro.sentAt,
            updatedAt = now
        )
        database.suzekIntroductionDao().update(updated)
        appendEvent(
            if (status == SuzekIntroductionStatus.AMBIGUOUS) "action.ambiguous" else "introduction.status_changed",
            "INTRODUCTION", introductionId, actorKind, actorId,
            "Introduction status $status." + (outcome?.let { " Outcome: $it" } ?: ""),
            listOfNotNull(receiptEvidence),
            beforeState = intro.status, afterState = status
        )
        updated
    }

    suspend fun createDeal(draft: SuzekDealDraft): SuzekDealEntity = database.withTransaction {
        val opportunity = database.suzekOpportunityDao().getById(draft.opportunityId)
            ?: throw IllegalArgumentException("Opportunity does not exist.")
        val now = clock()
        val row = SuzekDealEntity(
            id = draft.id ?: idGen(),
            opportunityId = draft.opportunityId,
            introductionId = draft.introductionId,
            domain = opportunity.domain,
            title = draft.title.trim().ifBlank { opportunity.title },
            demandEntityId = opportunity.demandEntityId,
            supplyEntityId = opportunity.supplyEntityId,
            currency = draft.currency ?: opportunity.currency,
            valueMinorUnits = draft.valueMinorUnits,
            valueBasis = draft.valueBasis,
            stage = draft.stage,
            keyDatesJson = draft.keyDatesJson,
            milestoneText = draft.milestoneText,
            outcome = draft.outcome,
            closeReason = draft.closeReason,
            evidenceRefsJson = encodeStringList(draft.evidenceRefs),
            createdAt = now,
            updatedAt = now
        )
        database.suzekDealDao().insert(row)
        appendEvent("deal.event_recorded", "DEAL", row.id, draft.actorKind, draft.actorId,
            "Deal recorded at stage ${row.stage}.", draft.evidenceRefs, afterState = row.stage)
        row
    }

    suspend fun advanceDealStage(
        dealId: String, stage: String, reason: String,
        valueMinorUnits: Long? = null, valueBasis: String? = null,
        evidenceRefs: List<String> = emptyList()
    ): SuzekDealEntity = database.withTransaction {
        val deal = database.suzekDealDao().getById(dealId)
            ?: throw IllegalArgumentException("Deal does not exist.")
        require(reason.isNotBlank()) { "A deal stage change needs a reason." }
        val updated = deal.copy(
            stage = stage,
            valueMinorUnits = valueMinorUnits ?: deal.valueMinorUnits,
            valueBasis = valueBasis ?: deal.valueBasis,
            evidenceRefsJson = encodeStringList(
                (decodeStringList(deal.evidenceRefsJson) + evidenceRefs).distinct()
            ),
            updatedAt = clock()
        )
        database.suzekDealDao().update(updated)
        appendEvent("deal.event_recorded", "DEAL", dealId, "USER", "operator",
            "Deal stage ${deal.stage} to $stage. Reason: $reason", evidenceRefs,
            beforeState = deal.stage, afterState = stage)
        updated
    }

    suspend fun createFeeAgreement(draft: SuzekFeeAgreementDraft): SuzekFeeAgreementEntity =
        database.withTransaction {
            require(database.suzekEntityDao().getById(draft.payerEntityId) != null) { "Fee payer does not exist." }
            require(draft.currency.isNotBlank()) { "A fee agreement needs a currency." }
            require(draft.calculationBase.isNotBlank()) { "A fee agreement needs a calculation base." }
            // Validate arithmetic shape now. A rate is never invented here.
            SuzekCommissionRules.calculate(draft.terms(), draft.sampleBaseMinorUnits ?: 0)
            val now = clock()
            val row = SuzekFeeAgreementEntity(
                id = draft.id ?: idGen(),
                opportunityId = draft.opportunityId,
                dealId = draft.dealId,
                payerEntityId = draft.payerEntityId,
                payeeLabel = draft.payeeLabel,
                payeeEntityId = draft.payeeEntityId,
                basis = draft.basis,
                amountMinorUnits = draft.amountMinorUnits,
                percentageBasisPoints = draft.percentageBasisPoints,
                currency = draft.currency,
                calculationBase = draft.calculationBase,
                triggerType = draft.triggerType,
                capMinorUnits = draft.capMinorUnits,
                floorMinorUnits = draft.floorMinorUnits,
                protectionUntil = draft.protectionUntil,
                recurringScope = draft.recurringScope,
                territory = draft.territory,
                exclusions = draft.exclusions,
                dueTerms = draft.dueTerms,
                acceptanceState = draft.acceptanceState,
                acceptanceEvidence = draft.acceptanceEvidence,
                agreementDate = draft.agreementDate,
                status = draft.status,
                supersedesAgreementId = draft.supersedesAgreementId,
                createdAt = now,
                updatedAt = now
            )
            database.suzekFeeAgreementDao().insert(row)
            appendEvent("fee_agreement.recorded", "FEE_AGREEMENT", row.id, draft.actorKind, draft.actorId,
                "Fee agreement recorded. Acceptance: ${row.acceptanceState}.",
                listOfNotNull(row.acceptanceEvidence), afterState = row.status)
            row
        }

    suspend fun acceptFeeAgreement(
        agreementId: String, acceptanceEvidence: String, agreementDate: Long = clock()
    ): SuzekFeeAgreementEntity = database.withTransaction {
        val agreement = database.suzekFeeAgreementDao().getById(agreementId)
            ?: throw IllegalArgumentException("Fee agreement does not exist.")
        require(acceptanceEvidence.isNotBlank()) { "Acceptance needs evidence." }
        val updated = agreement.copy(
            acceptanceState = "ACCEPTED",
            acceptanceEvidence = acceptanceEvidence,
            agreementDate = agreementDate,
            status = "ACTIVE",
            updatedAt = clock()
        )
        database.suzekFeeAgreementDao().update(updated)
        appendEvent("fee_agreement.accepted", "FEE_AGREEMENT", agreementId, "USER", "operator",
            "Fee agreement accepted with evidence.", listOf(acceptanceEvidence),
            beforeState = agreement.acceptanceState, afterState = "ACCEPTED")
        updated
    }

    /**
     * Record a commission event. Duplicate idempotency keys return the existing
     * event. Earned, invoiced and received each need their evidence chain.
     */
    suspend fun recordCommission(draft: SuzekCommissionDraft): SuzekCommissionEventEntity =
        database.withTransaction {
            val existing = database.suzekCommissionEventDao().getAll()
                .firstOrNull { it.idempotencyKey == draft.idempotencyKey }
            if (existing != null) return@withTransaction existing
            val agreement = database.suzekFeeAgreementDao().getById(draft.feeAgreementId)
                ?: throw IllegalArgumentException("Fee agreement does not exist.")
            val deal = database.suzekDealDao().getById(draft.dealId)
                ?: throw IllegalArgumentException("Deal does not exist.")
            require(draft.state in SuzekCommissionState.ALL) { "Unknown commission state." }
            val terms = SuzekFeeTerms(
                basis = agreement.basis,
                amountMinorUnits = agreement.amountMinorUnits,
                percentageBasisPoints = agreement.percentageBasisPoints,
                currency = agreement.currency,
                calculationBase = agreement.calculationBase,
                triggerType = agreement.triggerType,
                capMinorUnits = agreement.capMinorUnits,
                floorMinorUnits = agreement.floorMinorUnits,
                acceptanceState = agreement.acceptanceState,
                acceptanceEvidence = agreement.acceptanceEvidence
            )
            val amount = draft.amountMinorUnits
                ?: SuzekCommissionRules.calculate(terms, draft.baseAmountMinorUnits)
            when (draft.state) {
                SuzekCommissionState.EARNED -> {
                    val blocker = SuzekCommissionRules.earnedBlocker(
                        terms, draft.triggerType, draft.triggerEvidence
                    )
                    require(blocker == null) { blocker ?: "Commission cannot be earned yet." }
                }
                SuzekCommissionState.INVOICED -> {
                    require(!draft.invoiceRef.isNullOrBlank()) { "Invoiced commission needs an invoice reference." }
                    require(hasCommissionState(agreement.id, deal.id, SuzekCommissionState.EARNED)) {
                        "Commission must be earned before it can be invoiced."
                    }
                }
                SuzekCommissionState.RECEIVED -> {
                    require(!draft.paymentRef.isNullOrBlank()) { "Received commission needs a payment reference." }
                    require(hasCommissionState(agreement.id, deal.id, SuzekCommissionState.EARNED)) {
                        "Commission must be earned before it can be received."
                    }
                }
                SuzekCommissionState.REVERSED -> {
                    require(draft.correctionOfEventId != null) {
                        "A reversal must link to the event it corrects."
                    }
                }
            }
            val now = clock()
            val row = SuzekCommissionEventEntity(
                id = draft.id ?: idGen(),
                feeAgreementId = draft.feeAgreementId,
                dealId = draft.dealId,
                triggerType = draft.triggerType,
                triggerEvidence = draft.triggerEvidence.orEmpty(),
                calculationInputsJson = JSONObject()
                    .put("baseAmountMinorUnits", draft.baseAmountMinorUnits ?: JSONObject.NULL)
                    .put("basis", agreement.basis)
                    .put("calculationBase", agreement.calculationBase)
                    .put("label", if (draft.state == SuzekCommissionState.EXPECTED) "estimate" else "actual")
                    .toString(),
                amountMinorUnits = amount,
                currency = agreement.currency,
                state = draft.state,
                invoiceRef = draft.invoiceRef,
                paymentRef = draft.paymentRef,
                occurredAt = draft.occurredAt ?: now,
                correctionOfEventId = draft.correctionOfEventId,
                idempotencyKey = draft.idempotencyKey,
                createdAt = now
            )
            database.suzekCommissionEventDao().insert(row)
            appendEvent("commission.event_recorded", "COMMISSION_EVENT", row.id,
                draft.actorKind, draft.actorId,
                "Commission ${row.state}: ${row.amountMinorUnits} ${row.currency} minor units.",
                listOfNotNull(draft.triggerEvidence), afterState = row.state)
            row
        }

    private suspend fun hasCommissionState(agreementId: String, dealId: String, state: String): Boolean =
        database.suzekCommissionEventDao().getAll().any {
            it.feeAgreementId == agreementId && it.dealId == dealId && it.state == state
        }

    /** Full lineage from commission back to original evidence. */
    suspend fun lineageForCommission(commissionEventId: String): SuzekLineage {
        val commission = database.suzekCommissionEventDao().getById(commissionEventId)
            ?: throw IllegalArgumentException("Commission event does not exist.")
        val agreement = database.suzekFeeAgreementDao().getById(commission.feeAgreementId)
        val deal = database.suzekDealDao().getById(commission.dealId)
        val opportunity = deal?.let { database.suzekOpportunityDao().getById(it.opportunityId) }
            ?: agreement?.opportunityId?.let { database.suzekOpportunityDao().getById(it) }
        val introduction = deal?.introductionId?.let { database.suzekIntroductionDao().getById(it) }
            ?: opportunity?.let { opp ->
                database.suzekIntroductionDao().getAll().firstOrNull { it.opportunityId == opp.id }
            }
        val match = opportunity?.let { database.suzekMatchDao().getById(it.matchId) }
        val need = match?.let { database.suzekNeedDao().getById(it.needId) }
        val capability = match?.capabilityId?.let { database.suzekCapabilityDao().getById(it) }
        val offer = match?.offerId?.let { database.suzekOfferDao().getById(it) }
        val entityIds = listOfNotNull(
            opportunity?.demandEntityId, opportunity?.supplyEntityId,
            need?.ownerEntityId, capability?.providerEntityId, agreement?.payerEntityId
        ).distinct()
        val claims = database.suzekClaimDao().getAll().filter { it.subjectEntityId in entityIds }
        val observationIds = (listOfNotNull(need?.sourceObservationId, capability?.sourceObservationId) +
            claims.mapNotNull { it.observationId } +
            (match?.let { decodeStringList(it.evidenceRefsJson) } ?: emptyList())).distinct()
        val observations = database.suzekObservationDao().getAll().filter { it.id in observationIds }
        val events = database.suzekGraphEventDao().getAll().filter { event ->
            event.subjectId in listOfNotNull(
                commission.id, agreement?.id, deal?.id, introduction?.id,
                opportunity?.id, match?.id, need?.id, capability?.id
            )
        }.sortedBy { it.occurredAt }
        return SuzekLineage(
            commission = commission, feeAgreement = agreement, deal = deal,
            introduction = introduction, opportunity = opportunity, match = match,
            need = need, capability = capability, offer = offer,
            claims = claims, observations = observations, events = events
        )
    }

    /** Reverse lineage: what an original observation contributed to downstream. */
    suspend fun downstreamFromObservation(observationId: String): SuzekDownstream {
        val observation = database.suzekObservationDao().getById(observationId)
            ?: throw IllegalArgumentException("Observation does not exist.")
        val claims = database.suzekClaimDao().getAll().filter { it.observationId == observationId }
        val needs = database.suzekNeedDao().getAll().filter { it.sourceObservationId == observationId }
        val capabilities = database.suzekCapabilityDao().getAll()
            .filter { it.sourceObservationId == observationId }
        val matches = database.suzekMatchDao().getAll().filter { match ->
            match.needId in needs.map { it.id } ||
                match.capabilityId in capabilities.map { it.id } ||
                observationId in decodeStringList(match.evidenceRefsJson)
        }
        val opportunities = database.suzekOpportunityDao().getAll()
            .filter { it.matchId in matches.map { m -> m.id } }
        val deals = database.suzekDealDao().getAll()
            .filter { it.opportunityId in opportunities.map { o -> o.id } }
        val commissions = database.suzekCommissionEventDao().getAll()
            .filter { it.dealId in deals.map { d -> d.id } }
        return SuzekDownstream(observation, claims, needs, capabilities, matches, opportunities, deals, commissions)
    }

    suspend fun entityInspector(entityId: String): SuzekEntityInspector {
        val entity = database.suzekEntityDao().getById(entityId)
            ?: throw IllegalArgumentException("Entity does not exist.")
        return SuzekEntityInspector(
            entity = entity,
            roles = database.suzekEntityRoleDao().getAll().filter { it.entityId == entityId },
            claims = database.suzekClaimDao().getAll().filter { it.subjectEntityId == entityId },
            relationships = database.suzekRelationshipDao().getAll()
                .filter { it.fromEntityId == entityId || it.toEntityId == entityId },
            needs = database.suzekNeedDao().getAll().filter { it.ownerEntityId == entityId },
            capabilities = database.suzekCapabilityDao().getAll().filter { it.providerEntityId == entityId },
            events = database.suzekGraphEventDao().getAll()
                .filter { it.subjectId == entityId }.sortedBy { it.occurredAt }
        )
    }

    suspend fun relationshipInspector(relationshipId: String): SuzekRelationshipEntity =
        database.suzekRelationshipDao().getById(relationshipId)
            ?: throw IllegalArgumentException("Relationship does not exist.")

    /** Durable agent bridge message. Duplicate idempotency keys return the existing row. */
    suspend fun enqueueAgentMessage(draft: SuzekAgentMessageDraft): SuzekAgentMessageEntity =
        database.withTransaction {
            require(draft.messageType in SuzekAgentMessageType.ALL) { "Unknown agent message type." }
            require(draft.direction in setOf("INBOX", "OUTBOX")) { "Direction must be INBOX or OUTBOX." }
            val existing = database.suzekAgentMessageDao().getAll()
                .firstOrNull { it.idempotencyKey == draft.idempotencyKey }
            if (existing != null) return@withTransaction existing
            val now = clock()
            val row = SuzekAgentMessageEntity(
                id = draft.id ?: idGen(),
                direction = draft.direction,
                messageType = draft.messageType,
                operationId = draft.operationId,
                taskId = draft.taskId,
                runId = draft.runId,
                schemaVersion = SuzekAgentMessageType.SCHEMA_VERSION,
                actorId = draft.actorId,
                scope = draft.scope,
                idempotencyKey = draft.idempotencyKey,
                payloadJson = draft.payloadJson,
                payloadHash = SuzekHash.sha256(draft.payloadJson),
                evidenceRefsJson = encodeStringList(draft.evidenceRefs),
                status = draft.status,
                approvalRecipient = draft.approvalRecipient,
                approvalChannel = draft.approvalChannel,
                approvalExpiresAt = draft.approvalExpiresAt,
                errorText = null,
                createdAt = now,
                processedAt = null
            )
            database.suzekAgentMessageDao().insert(row)
            appendEvent("agent.message_recorded", "AGENT_MESSAGE", row.id, "AGENT", draft.actorId,
                "Agent message ${row.messageType} recorded in ${row.direction}.", draft.evidenceRefs,
                afterState = row.status)
            row
        }

    /**
     * Process one inbox message. Observation creation is idempotent. Ambiguous
     * external outcomes enter review and are never retried blindly.
     */
    suspend fun processAgentMessage(messageId: String): SuzekAgentMessageEntity =
        database.withTransaction {
            val message = database.suzekAgentMessageDao().getById(messageId)
                ?: throw IllegalArgumentException("Agent message does not exist.")
            if (message.processedAt != null) return@withTransaction message
            val now = clock()
            val updated = try {
                when (message.messageType) {
                    "observation.created" -> {
                        val payload = JSONObject(message.payloadJson)
                        recordObservationLocked(
                            SuzekObservationDraft(
                                sourceInstanceId = payload.optString("sourceInstanceId", "muse-zara"),
                                externalItemId = payload.optString("externalItemId", message.operationId),
                                url = payload.optString("url").ifBlank { null },
                                title = payload.optString("title", "Agent observation"),
                                rawContent = payload.optString("rawContent"),
                                excerpt = payload.optString("excerpt"),
                                authorLabel = payload.optString("authorLabel").ifBlank { null },
                                language = payload.optString("language").ifBlank { null },
                                parserVersion = payload.optString("parserVersion", "muse-bridge-1"),
                                captureRunId = message.runId,
                                accessBasis = payload.optString(
                                    "accessBasis", "Recorded by Zara in Muse with Yusuf approval gates."
                                ),
                                actorKind = "AGENT",
                                actorId = message.actorId
                            )
                        )
                        message.copy(status = "PROCESSED", processedAt = now)
                    }
                    "action.ambiguous" -> message.copy(status = "NEEDS_REVIEW", processedAt = now)
                    else -> message.copy(status = "PROCESSED", processedAt = now)
                }
            } catch (failure: Exception) {
                message.copy(
                    status = "FAILED", processedAt = now,
                    errorText = (failure.message ?: failure.javaClass.simpleName).take(1000)
                )
            }
            database.suzekAgentMessageDao().update(updated)
            appendEvent("agent.message_processed", "AGENT_MESSAGE", messageId, "RULE", "suzek-bridge",
                "Agent message processed as ${updated.status}.",
                decodeStringList(message.evidenceRefsJson),
                beforeState = message.status, afterState = updated.status)
            updated
        }

    suspend fun createMissingSideTask(
        direction: String, domain: String, objective: String,
        needId: String? = null, capabilityId: String? = null, strategyRef: String? = null
    ): SuzekMissingSideTaskEntity = database.withTransaction {
        require(direction in setOf("DEMAND_FIRST", "SUPPLY_FIRST", "NETWORK_FIRST")) {
            "Unknown discovery direction."
        }
        require(objective.isNotBlank()) { "A missing side task needs an objective." }
        val now = clock()
        val row = SuzekMissingSideTaskEntity(
            id = idGen(), direction = direction, domain = domain,
            needId = needId, capabilityId = capabilityId, objective = objective.trim(),
            strategyRef = strategyRef, status = "OPEN", createdAt = now, updatedAt = now
        )
        database.suzekMissingSideTaskDao().insert(row)
        appendEvent("task.created", "MISSING_SIDE_TASK", row.id, "USER", "operator",
            "Missing side task: ${row.objective}", listOfNotNull(needId, capabilityId),
            afterState = row.status)
        row
    }

    /** Demand first: a need without a qualified match needs supply discovery. */
    suspend fun ensureMissingSideTaskForNeed(needId: String): SuzekMissingSideTaskEntity? {
        val need = database.suzekNeedDao().getById(needId) ?: return null
        val qualified = database.suzekMatchDao().getAll().any {
            it.needId == needId && it.state == SuzekMatchState.QUALIFIED
        }
        if (qualified) return null
        val existing = database.suzekMissingSideTaskDao().getAll()
            .firstOrNull { it.needId == needId && it.status == "OPEN" }
        if (existing != null) return existing
        return createMissingSideTask(
            direction = "DEMAND_FIRST", domain = need.domain,
            objective = "Find who can offer this: ${need.title}",
            needId = needId
        )
    }

    /** Supply first: a capability without a qualified match needs demand discovery. */
    suspend fun ensureMissingSideTaskForCapability(capabilityId: String): SuzekMissingSideTaskEntity? {
        val capability = database.suzekCapabilityDao().getById(capabilityId) ?: return null
        val qualified = database.suzekMatchDao().getAll().any {
            it.capabilityId == capabilityId && it.state == SuzekMatchState.QUALIFIED
        }
        if (qualified) return null
        val existing = database.suzekMissingSideTaskDao().getAll()
            .firstOrNull { it.capabilityId == capabilityId && it.status == "OPEN" }
        if (existing != null) return existing
        return createMissingSideTask(
            direction = "SUPPLY_FIRST", domain = capability.domain,
            objective = "Find who is looking for this: ${capability.title}",
            capabilityId = capabilityId
        )
    }

    /**
     * One real source end to end: a discovery document becomes an immutable
     * observation with provenance. Called inside the discovery save transaction.
     */
    suspend fun ingestDiscoveryDocument(
        runId: String, sourceId: String, sourceName: String, nativeId: String,
        title: String, url: String, summary: String,
        publishedAt: Long?, retrievedAt: Long
    ): SuzekObservationEntity = database.withTransaction {
        ingestDiscoveryDocumentLocked(runId, sourceId, sourceName, nativeId, title, url, summary, publishedAt, retrievedAt)
    }

    /** Caller must already hold a transaction, for example discovery save. */
    suspend fun ingestDiscoveryDocumentLocked(
        runId: String, sourceId: String, sourceName: String, nativeId: String,
        title: String, url: String, summary: String,
        publishedAt: Long?, retrievedAt: Long
    ): SuzekObservationEntity {
        ensureSourceRegistryLocked()
        return recordObservationLocked(
            SuzekObservationDraft(
                sourceInstanceId = if (sourceId.contains("duckduckgo")) {
                    "duckduckgo-public-search"
                } else {
                    "rss-atom-feeds"
                },
                externalItemId = nativeId.ifBlank { url },
                url = url,
                title = title.ifBlank { url },
                rawContent = summary,
                excerpt = summary.take(500),
                authorLabel = sourceName,
                publishedAt = publishedAt,
                capturedAt = retrievedAt,
                parserVersion = "discovery-adapter-1",
                captureRunId = runId,
                accessBasis = "Bounded public source run in the app. Unreviewed evidence.",
                actorKind = "ADAPTER",
                actorId = sourceId
            )
        )
    }

    /**
     * Project legacy Trader records into the graph. Deterministic identifiers
     * and legacy references make this idempotent. Originals are never changed.
     */
    suspend fun projectLegacyGraph(): SuzekProjectionResult = database.withTransaction {
        ensureSourceRegistryLocked()
        var entities = 0
        var observations = 0
        var claims = 0
        var needs = 0
        var capabilities = 0
        var offers = 0

        val existingEntities = database.suzekEntityDao().getAll().map { it.id }.toMutableSet()
        suspend fun ensureEntity(row: SuzekEntityEntity) {
            if (row.id !in existingEntities) {
                database.suzekEntityDao().insert(row)
                existingEntities += row.id
                entities++
            }
        }
        val now = clock()
        database.organizationDao().getAll().forEach { org ->
            ensureEntity(
                SuzekEntityEntity(
                    id = "legacy:organization:${org.id}",
                    entityType = SuzekEntityType.COMPANY,
                    displayName = org.canonicalName,
                    normalizedName = normalize(org.canonicalName),
                    aliasesJson = "[]",
                    identityKeysJson = encodeStringList(listOfNotNull(org.domain, org.websiteUrl)),
                    locale = null,
                    privacyScope = "PRIVATE",
                    lifecycleStatus = "ACTIVE",
                    contactRoute = org.websiteUrl,
                    contactPermission = SuzekConsentState.UNKNOWN,
                    category = org.industry,
                    geographyLabel = listOfNotNull(org.city, org.country).joinToString(", ").ifBlank { null },
                    country = org.country,
                    language = null,
                    ownerLabel = null,
                    nextAction = null,
                    sourcePosition = SuzekSourcePosition.UNKNOWN,
                    sourcePositionReason = null,
                    qualificationScore = 0.0,
                    qualificationJson = "{}",
                    legacyRefType = "organization",
                    legacyRefId = org.id,
                    createdAt = org.createdAt,
                    updatedAt = org.updatedAt
                )
            )
        }
        database.organizationPersonDao().getAll().forEach { person ->
            ensureEntity(
                SuzekEntityEntity(
                    id = "legacy:person:${person.id}",
                    entityType = SuzekEntityType.PERSON,
                    displayName = person.fullName,
                    normalizedName = normalize(person.fullName),
                    aliasesJson = "[]",
                    identityKeysJson = encodeStringList(listOfNotNull(person.email, person.profileUrl)),
                    locale = null,
                    privacyScope = "PRIVATE",
                    lifecycleStatus = "ACTIVE",
                    contactRoute = person.email ?: person.phone ?: person.profileUrl,
                    contactPermission = SuzekConsentState.UNKNOWN,
                    category = person.role,
                    geographyLabel = null,
                    country = null,
                    language = null,
                    ownerLabel = null,
                    nextAction = null,
                    sourcePosition = SuzekSourcePosition.UNKNOWN,
                    sourcePositionReason = null,
                    qualificationScore = 0.0,
                    qualificationJson = "{}",
                    legacyRefType = "organization_person",
                    legacyRefId = person.id,
                    createdAt = person.createdAt,
                    updatedAt = person.updatedAt
                )
            )
            val relationshipId = "legacy:relationship:person-org:${person.id}"
            if (database.suzekRelationshipDao().getById(relationshipId) == null) {
                database.suzekRelationshipDao().insert(
                    SuzekRelationshipEntity(
                        id = relationshipId,
                        fromEntityId = "legacy:person:${person.id}",
                        relationshipType = "WORKS_AT",
                        toEntityId = "legacy:organization:${person.organizationId}",
                        contextLabel = person.role,
                        validFrom = person.createdAt,
                        validTo = null,
                        provenanceKind = "LEGACY_PROJECTION",
                        confidence = 1.0,
                        resolutionState = "CONFIRMED",
                        evidenceRefsJson = "[]",
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
        }
        database.productDao().getAll().forEach { product ->
            ensureEntity(
                SuzekEntityEntity(
                    id = "legacy:product:${product.id}",
                    entityType = SuzekEntityType.PRODUCT,
                    displayName = product.name,
                    normalizedName = normalize(product.name),
                    aliasesJson = encodeStringList(listOfNotNull(product.skuCode)),
                    identityKeysJson = encodeStringList(listOfNotNull(product.skuKey)),
                    locale = null,
                    privacyScope = "PRIVATE",
                    lifecycleStatus = product.status,
                    contactRoute = null,
                    contactPermission = SuzekConsentState.UNKNOWN,
                    category = product.material,
                    geographyLabel = null,
                    country = null,
                    language = null,
                    ownerLabel = null,
                    nextAction = null,
                    sourcePosition = SuzekSourcePosition.UNKNOWN,
                    sourcePositionReason = null,
                    qualificationScore = 0.0,
                    qualificationJson = "{}",
                    legacyRefType = "product",
                    legacyRefId = product.id,
                    createdAt = product.createdAt,
                    updatedAt = product.updatedAt
                )
            )
        }

        val existingObservations = database.suzekObservationDao().getAll().map { it.id }.toMutableSet()
        suspend fun ensureObservation(row: SuzekObservationEntity) {
            if (row.id !in existingObservations) {
                database.suzekObservationDao().insert(row)
                existingObservations += row.id
                observations++
            }
        }
        database.organizationSourceDao().getAll().forEach { source ->
            ensureObservation(
                SuzekObservationEntity(
                    id = "legacy:organization_source:${source.id}",
                    sourceInstanceId = "user-provided",
                    externalItemId = source.id,
                    url = source.url,
                    title = source.title,
                    rawContent = source.excerpt,
                    excerpt = source.excerpt.take(500),
                    authorLabel = source.sourceKind,
                    publishedAt = null,
                    capturedAt = source.capturedAt,
                    contentHash = SuzekHash.sha256(source.url + "\n" + source.title + "\n" + source.excerpt),
                    language = null,
                    parserVersion = "legacy-projection-1",
                    captureRunId = null,
                    accessBasis = "Saved company source in Trader. Projected without changing its meaning.",
                    retentionNote = null,
                    supersedesObservationId = null,
                    legacyRefType = "organization_source",
                    legacyRefId = source.id,
                    createdAt = source.capturedAt
                )
            )
        }
        database.evidenceDao().getAll().forEach { evidence ->
            ensureObservation(
                SuzekObservationEntity(
                    id = "legacy:evidence:${evidence.id}",
                    sourceInstanceId = "user-provided",
                    externalItemId = evidence.id,
                    url = evidence.sourceUri,
                    title = evidence.title,
                    rawContent = evidence.content,
                    excerpt = evidence.content.take(500),
                    authorLabel = evidence.sourceKind,
                    publishedAt = null,
                    capturedAt = evidence.capturedAt,
                    contentHash = SuzekHash.sha256(
                        evidence.sourceUri.orEmpty() + "\n" + evidence.title + "\n" + evidence.content
                    ),
                    language = null,
                    parserVersion = "legacy-projection-1",
                    captureRunId = null,
                    accessBasis = "Saved case evidence in Trader. Verification state stays as recorded.",
                    retentionNote = null,
                    supersedesObservationId = null,
                    legacyRefType = "evidence_record",
                    legacyRefId = evidence.id,
                    createdAt = evidence.capturedAt
                )
            )
        }
        database.discoveryDocumentDao().getAll().forEach { document ->
            ensureObservation(
                SuzekObservationEntity(
                    id = "legacy:discovery_document:${document.id}",
                    sourceInstanceId = if (document.sourceId.contains("duckduckgo"))
                        "duckduckgo-public-search" else "rss-atom-feeds",
                    externalItemId = document.nativeId.ifBlank { document.url },
                    url = document.url,
                    title = document.title,
                    rawContent = document.summary,
                    excerpt = document.summary.take(500),
                    authorLabel = document.sourceName,
                    publishedAt = document.publishedAt,
                    capturedAt = document.retrievedAt,
                    contentHash = SuzekHash.sha256(document.url + "\n" + document.title + "\n" + document.summary),
                    language = null,
                    parserVersion = "legacy-projection-1",
                    captureRunId = document.discoveryRunId,
                    accessBasis = "Bounded public source run in the app. Unreviewed evidence.",
                    retentionNote = null,
                    supersedesObservationId = null,
                    legacyRefType = "discovery_document",
                    legacyRefId = document.id,
                    createdAt = document.retrievedAt
                )
            )
        }

        val existingClaims = database.suzekClaimDao().getAll().map { it.id }.toMutableSet()
        database.organizationClaimDao().getAll().forEach { claim ->
            val id = "legacy:organization_claim:${claim.id}"
            if (id !in existingClaims) {
                database.suzekClaimDao().insert(
                    SuzekClaimEntity(
                        id = id,
                        subjectEntityId = "legacy:organization:${claim.organizationId}",
                        predicate = claim.field,
                        rawValue = claim.statement,
                        normalizedValue = null,
                        dataType = "TEXT",
                        unit = null,
                        currency = null,
                        validFrom = claim.createdAt,
                        validTo = null,
                        observationId = "legacy:organization_source:${claim.sourceId}",
                        extractorId = "legacy-projection",
                        extractorVersion = "1",
                        confidence = 1.0,
                        claimClass = when (claim.reviewState) {
                            "SUPPORTED" -> SuzekClaimClass.HUMAN_CONFIRMED
                            "CONTRADICTED", "REJECTED" -> SuzekClaimClass.CONTRADICTED
                            else -> SuzekClaimClass.SOURCE_STATEMENT
                        },
                        verificationStatus = when (claim.reviewState) {
                            "SUPPORTED" -> SuzekVerificationState.SOURCE_SUPPORTED
                            "CONTRADICTED" -> SuzekVerificationState.CONTRADICTED
                            "REJECTED" -> SuzekVerificationState.REJECTED
                            else -> SuzekVerificationState.UNREVIEWED
                        },
                        reviewerDecision = claim.reviewNote,
                        supersedesClaimId = null,
                        legacyRefType = "organization_claim",
                        legacyRefId = claim.id,
                        createdAt = claim.createdAt
                    )
                )
                claims++
            }
        }

        val existingNeeds = database.suzekNeedDao().getAll().map { it.id }.toMutableSet()
        val requirementItems = database.buyerRequirementLineItemDao().getAll().groupBy { it.requirementId }
        database.buyerRequirementDao().getAll().forEach { requirement ->
            val id = "legacy:buyer_requirement:${requirement.id}"
            if (id !in existingNeeds) {
                val items = requirementItems[requirement.id].orEmpty()
                val criteria = buildList {
                    items.firstOrNull()?.productName?.let {
                        add(SuzekCriterion("category", "Category", true, setOf(it)))
                    }
                    requirement.destinationCountry?.let {
                        add(SuzekCriterion("country", "Country", false, setOf(it)))
                    }
                }
                database.suzekNeedDao().insert(
                    SuzekNeedEntity(
                        id = id,
                        ownerEntityId = "legacy:organization:${requirement.organizationId}",
                        domain = SuzekDomainKind.TRADE,
                        title = requirement.title,
                        originalWording = requirement.description ?: requirement.title,
                        desiredOutcome = requirement.title,
                        constraintsJson = encodeCriteria(criteria),
                        attributesJson = encodeAttributes(
                            mapOf(
                                "category" to items.map { it.productName },
                                "specification" to items.mapNotNull { it.specification }
                            )
                        ),
                        urgency = requirement.requiredByText,
                        locationLabel = listOfNotNull(
                            requirement.destinationCity, requirement.destinationCountry
                        ).joinToString(", ").ifBlank { null },
                        country = requirement.destinationCountry,
                        quantityText = items.firstOrNull()?.quantity,
                        budgetMinorUnits = requirement.budgetMinorUnits,
                        currency = requirement.currency,
                        estimatedValueLowMinorUnits = requirement.budgetMinorUnits,
                        estimatedValueHighMinorUnits = requirement.budgetMinorUnits,
                        estimateBasis = if (requirement.budgetMinorUnits != null)
                            "Buyer stated budget." else null,
                        valueScore = SuzekValue.scoreForMinorUnits(requirement.budgetMinorUnits),
                        category = items.firstOrNull()?.productName,
                        language = null,
                        ownerLabel = null,
                        nextAction = null,
                        deadlineAt = null,
                        status = requirement.status,
                        authorityState = SuzekConsentState.UNKNOWN,
                        consentState = SuzekConsentState.UNKNOWN,
                        sourceObservationId = null,
                        legacyRefType = "buyer_requirement",
                        legacyRefId = requirement.id,
                        expiresAt = null,
                        createdAt = requirement.createdAt,
                        updatedAt = requirement.updatedAt
                    )
                )
                needs++
            }
        }

        val existingCapabilities = database.suzekCapabilityDao().getAll().map { it.id }.toMutableSet()
        val existingOffers = database.suzekOfferDao().getAll().map { it.id }.toMutableSet()
        val offerItems = database.supplierOfferLineItemDao().getAll().groupBy { it.offerId }
        database.supplierOfferDao().getAll().forEach { offer ->
            val capabilityId = "legacy:supplier_offer_capability:${offer.id}"
            val items = offerItems[offer.id].orEmpty()
            if (capabilityId !in existingCapabilities) {
                database.suzekCapabilityDao().insert(
                    SuzekCapabilityEntity(
                        id = capabilityId,
                        providerEntityId = "legacy:organization:${offer.organizationId}",
                        domain = SuzekDomainKind.TRADE,
                        title = offer.title,
                        originalWording = offer.description ?: offer.title,
                        attributesJson = encodeAttributes(
                            mapOf(
                                "category" to items.map { it.productName },
                                "material" to items.mapNotNull { it.material },
                                "country" to listOfNotNull(offer.originCountry),
                                "leadTimeDays" to items.mapNotNull { it.leadTimeDays?.toString() }
                            )
                        ),
                        capacityText = items.firstOrNull()?.quantityAvailable,
                        availabilityText = offer.status,
                        geographyLabel = listOfNotNull(offer.originCity, offer.originCountry)
                            .joinToString(", ").ifBlank { null },
                        country = offer.originCountry,
                        proofRefsJson = "[]",
                        constraintsJson = "{}",
                        category = items.firstOrNull()?.productName,
                        language = null,
                        estimatedValueLowMinorUnits = null,
                        estimatedValueHighMinorUnits = null,
                        estimateBasis = null,
                        valueScore = 0.0,
                        ownerLabel = null,
                        nextAction = null,
                        status = offer.status,
                        verificationState = SuzekVerificationState.UNREVIEWED,
                        consentState = SuzekConsentState.UNKNOWN,
                        sourceObservationId = null,
                        legacyRefType = "supplier_offer",
                        legacyRefId = offer.id,
                        createdAt = offer.createdAt,
                        updatedAt = offer.updatedAt
                    )
                )
                capabilities++
            }
            val offerId = "legacy:supplier_offer:${offer.id}"
            if (offerId !in existingOffers) {
                val firstPrice = items.firstOrNull { it.unitPriceMinorUnits != null }
                database.suzekOfferDao().insert(
                    SuzekOfferEntity(
                        id = offerId,
                        providerEntityId = "legacy:organization:${offer.organizationId}",
                        capabilityId = capabilityId,
                        needId = null,
                        domain = SuzekDomainKind.TRADE,
                        title = offer.title,
                        scopeText = offer.description ?: offer.title,
                        lineItemsJson = JSONArray().apply {
                            items.forEach { item ->
                                put(JSONObject()
                                    .put("productName", item.productName)
                                    .put("specification", item.specification ?: JSONObject.NULL)
                                    .put("material", item.material ?: JSONObject.NULL)
                                    .put("quantityAvailable", item.quantityAvailable ?: JSONObject.NULL)
                                    .put("minimumOrderQuantity", item.minimumOrderQuantity ?: JSONObject.NULL)
                                    .put("unitPriceMinorUnits", item.unitPriceMinorUnits ?: JSONObject.NULL)
                                    .put("currency", item.currency ?: JSONObject.NULL)
                                    .put("leadTimeDays", item.leadTimeDays ?: JSONObject.NULL))
                            }
                        }.toString(),
                        termsText = offer.notes,
                        priceMinorUnits = firstPrice?.unitPriceMinorUnits,
                        currency = firstPrice?.currency ?: offer.currency,
                        validUntil = null,
                        availabilityText = offer.status,
                        exclusionsText = null,
                        status = offer.status,
                        evidenceRefsJson = "[]",
                        valueScore = SuzekValue.scoreForMinorUnits(firstPrice?.unitPriceMinorUnits),
                        legacyRefType = "supplier_offer",
                        legacyRefId = offer.id,
                        createdAt = offer.createdAt,
                        updatedAt = offer.updatedAt
                    )
                )
                offers++
            }
        }

        appendEvent("graph.projected", "GRAPH", "legacy", "RULE", "legacy-projection",
            "Legacy projection created $entities entities, $observations observations, " +
                "$claims claims, $needs needs, $capabilities capabilities, $offers offers.",
            emptyList())
        SuzekProjectionResult(entities, observations, claims, needs, capabilities, offers)
    }

    /**
     * Proper qualification scoring with visible components. Unknown components
     * score nothing. First source ranks top, middlemen last.
     */
    suspend fun qualifyEntity(
        entityId: String,
        intent: Double? = null, valueScore: Double? = null,
        abilityToPay: Double? = null, footprint: Double? = null,
        reachability: Double? = null, fit: Double? = null,
        freshness: Double? = null, evidenceQuality: Double? = null
    ): SuzekEntityEntity = database.withTransaction {
        val entity = database.suzekEntityDao().getById(entityId)
            ?: throw IllegalArgumentException("Entity does not exist.")
        val qualification = SuzekQualificationRules.score(
            intent = intent, sourcePosition = entity.sourcePosition,
            valueScore = valueScore, abilityToPay = abilityToPay,
            footprint = footprint, reachability = reachability,
            fit = fit, freshness = freshness, evidenceQuality = evidenceQuality
        )
        val json = JSONObject()
            .put("total", qualification.total)
            .put("band", qualification.band)
            .put("components", JSONArray().apply {
                qualification.components.forEach { component ->
                    put(JSONObject()
                        .put("key", component.key)
                        .put("label", component.label)
                        .put("score", component.score ?: JSONObject.NULL)
                        .put("basis", component.basis))
                }
            })
            .toString()
        val updated = entity.copy(
            qualificationScore = qualification.total,
            qualificationJson = json,
            updatedAt = clock()
        )
        database.suzekEntityDao().update(updated)
        appendEvent("entity.qualified", "ENTITY", entityId, "RULE", "suzek-qualification",
            "Qualification ${qualification.total.toInt()} of 100, band ${qualification.band}.",
            emptyList())
        updated
    }

    /** First source top, then qualification, then value. Middlemen last. */
    suspend fun rankedEntities(): List<SuzekEntityEntity> =
        database.suzekEntityDao().getAll().sortedWith(
            compareBy<SuzekEntityEntity> { SuzekSourcePosition.rankTier(it.sourcePosition) }
                .thenByDescending { it.qualificationScore }
                .thenBy { it.displayName }
        )

    suspend fun search(query: String): SuzekSearchResult {
        val needle = normalize(query)
        if (needle.isBlank()) return SuzekSearchResult(emptyList(), emptyList(), emptyList(), emptyList())
        return SuzekSearchResult(
            entities = database.suzekEntityDao().getAll()
                .filter { normalize(it.displayName).contains(needle) },
            needs = database.suzekNeedDao().getAll()
                .filter { normalize(it.title).contains(needle) }
                .sortedByDescending { it.valueScore },
            capabilities = database.suzekCapabilityDao().getAll()
                .filter { normalize(it.title).contains(needle) }
                .sortedByDescending { it.valueScore },
            observations = database.suzekObservationDao().getAll()
                .filter { normalize(it.title).contains(needle) || normalize(it.excerpt).contains(needle) }
        )
    }

    private suspend fun appendEvent(
        eventType: String, subjectType: String, subjectId: String,
        actorKind: String, actorId: String, summary: String,
        evidenceRefs: List<String>, beforeState: String? = null, afterState: String? = null,
        idempotencyKey: String? = null, result: String = "SUCCEEDED"
    ) {
        if (idempotencyKey != null) {
            val existing = database.suzekGraphEventDao().getAll()
                .firstOrNull { it.idempotencyKey == idempotencyKey }
            if (existing != null) return
        }
        val now = clock()
        database.suzekGraphEventDao().insert(
            SuzekGraphEventEntity(
                id = idGen(),
                eventType = eventType,
                subjectType = subjectType,
                subjectId = subjectId,
                actorKind = actorKind,
                actorId = actorId,
                operationId = null,
                runId = null,
                beforeState = beforeState,
                afterState = afterState,
                summary = summary.take(2000),
                evidenceRefsJson = encodeStringList(evidenceRefs),
                idempotencyKey = idempotencyKey,
                result = result,
                occurredAt = now,
                recordedAt = now
            )
        )
    }

    companion object {
        fun normalize(value: String): String =
            value.trim().lowercase().replace(Regex("\\s+"), " ")

        fun encodeStringList(values: List<String>): String =
            JSONArray().apply { values.forEach { put(it) } }.toString()

        fun decodeStringList(json: String): List<String> = runCatching {
            val array = JSONArray(json)
            List(array.length()) { array.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())

        fun encodeAttributes(attributes: Map<String, List<String>>): String {
            val root = JSONObject()
            attributes.forEach { (key, values) ->
                root.put(key, JSONArray().apply { values.forEach { put(it) } })
            }
            return root.toString()
        }

        fun decodeAttributes(json: String): Map<String, List<String>> = runCatching {
            val root = JSONObject(json)
            val result = mutableMapOf<String, List<String>>()
            root.keys().forEach { key ->
                val array = root.optJSONArray(key)
                if (array != null) {
                    result[key] = List(array.length()) { array.optString(it) }
                        .filter { it.isNotBlank() }
                } else {
                    root.optString(key).takeIf { it.isNotBlank() }?.let { result[key] = listOf(it) }
                }
            }
            result
        }.getOrDefault(emptyMap())

        fun encodeCriteria(criteria: List<SuzekCriterion>): String =
            JSONArray().apply {
                criteria.forEach { criterion ->
                    put(JSONObject()
                        .put("key", criterion.key)
                        .put("label", criterion.label)
                        .put("mandatory", criterion.mandatory)
                        .put("expectedValues", JSONArray().apply {
                            criterion.expectedValues.forEach { put(it) }
                        })
                        .put("kind", criterion.kind.name)
                        .put("evidenceRefs", JSONArray().apply {
                            criterion.evidenceRefs.forEach { put(it) }
                        }))
                }
            }.toString()

        fun decodeCriteria(json: String): List<SuzekCriterion> = runCatching {
            val array = JSONArray(json)
            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                SuzekCriterion(
                    key = item.getString("key"),
                    label = item.optString("label", item.getString("key")),
                    mandatory = item.optBoolean("mandatory", true),
                    expectedValues = decodeStringList(item.optJSONArray("expectedValues")?.toString() ?: "[]").toSet(),
                    kind = runCatching {
                        SuzekCriterionKind.valueOf(item.optString("kind", "VALUE_IN"))
                    }.getOrDefault(SuzekCriterionKind.VALUE_IN),
                    evidenceRefs = decodeStringList(item.optJSONArray("evidenceRefs")?.toString() ?: "[]")
                )
            }
        }.getOrDefault(emptyList())

        fun encodeOutcomes(evaluation: com.yusufculcu.trader.domain.SuzekMatchEvaluation): String =
            JSONArray().apply {
                evaluation.outcomes.forEach { outcome ->
                    put(JSONObject()
                        .put("key", outcome.criterion.key)
                        .put("label", outcome.criterion.label)
                        .put("mandatory", outcome.criterion.mandatory)
                        .put("expectedValues", JSONArray().apply {
                            outcome.criterion.expectedValues.forEach { put(it) }
                        })
                        .put("actualValues", JSONArray().apply {
                            outcome.actualValues.forEach { put(it) }
                        })
                        .put("result", outcome.result.name)
                        .put("explanation", outcome.explanation)
                        .put("evidenceRefs", JSONArray().apply {
                            outcome.evidenceRefs.forEach { put(it) }
                        }))
                }
            }.toString()

        fun encodeScoreComponents(components: Map<String, Double>): String {
            val root = JSONObject()
            components.forEach { (key, value) -> root.put(key, value) }
            return root.toString()
        }
    }
}

data class SuzekEntityDraft(
    val entityType: String,
    val displayName: String,
    val id: String? = null,
    val aliases: List<String> = emptyList(),
    val identityKeys: List<String> = emptyList(),
    val locale: String? = null,
    val privacyScope: String = "PRIVATE",
    val lifecycleStatus: String = "ACTIVE",
    val contactRoute: String? = null,
    val contactPermission: String = SuzekConsentState.UNKNOWN,
    val category: String? = null,
    val geographyLabel: String? = null,
    val country: String? = null,
    val language: String? = null,
    val ownerLabel: String? = null,
    val nextAction: String? = null,
    val sourcePosition: String = SuzekSourcePosition.UNKNOWN,
    val sourcePositionReason: String? = null,
    val qualificationScore: Double = 0.0,
    val qualificationJson: String = "{}",
    val legacyRefType: String? = null,
    val legacyRefId: String? = null,
    val actorKind: String = "USER",
    val actorId: String = "operator",
    val evidenceRefs: List<String> = emptyList()
)

data class SuzekObservationDraft(
    val sourceInstanceId: String,
    val externalItemId: String,
    val title: String,
    val rawContent: String = "",
    val id: String? = null,
    val url: String? = null,
    val excerpt: String = "",
    val authorLabel: String? = null,
    val publishedAt: Long? = null,
    val capturedAt: Long? = null,
    val language: String? = null,
    val parserVersion: String = "manual-1",
    val captureRunId: String? = null,
    val accessBasis: String = "Supplied or captured with user authorization.",
    val retentionNote: String? = null,
    val supersedesObservationId: String? = null,
    val legacyRefType: String? = null,
    val legacyRefId: String? = null,
    val actorKind: String = "USER",
    val actorId: String = "operator"
)

data class SuzekClaimDraft(
    val subjectEntityId: String,
    val predicate: String,
    val rawValue: String,
    val id: String? = null,
    val normalizedValue: String? = null,
    val dataType: String = "TEXT",
    val unit: String? = null,
    val currency: String? = null,
    val validFrom: Long? = null,
    val validTo: Long? = null,
    val observationId: String? = null,
    val extractorId: String = "operator",
    val extractorVersion: String = "1",
    val confidence: Double = 1.0,
    val claimClass: String = SuzekClaimClass.USER_STATEMENT,
    val verificationStatus: String = SuzekVerificationState.UNREVIEWED,
    val reviewerDecision: String? = null,
    val supersedesClaimId: String? = null,
    val legacyRefType: String? = null,
    val legacyRefId: String? = null,
    val actorKind: String = "USER",
    val actorId: String = "operator"
)

data class SuzekNeedDraft(
    val ownerEntityId: String,
    val domain: String,
    val title: String,
    val id: String? = null,
    val originalWording: String = "",
    val desiredOutcome: String = "",
    val criteria: List<SuzekCriterion> = emptyList(),
    val attributes: Map<String, List<String>> = emptyMap(),
    val urgency: String? = null,
    val locationLabel: String? = null,
    val country: String? = null,
    val quantityText: String? = null,
    val budgetMinorUnits: Long? = null,
    val currency: String? = null,
    val estimatedValueLowMinorUnits: Long? = null,
    val estimatedValueHighMinorUnits: Long? = null,
    val estimateBasis: String? = null,
    val category: String? = null,
    val language: String? = null,
    val ownerLabel: String? = null,
    val nextAction: String? = null,
    val deadlineAt: Long? = null,
    val status: String = "OPEN",
    val authorityState: String = SuzekConsentState.UNKNOWN,
    val consentState: String = SuzekConsentState.UNKNOWN,
    val sourceObservationId: String? = null,
    val legacyRefType: String? = null,
    val legacyRefId: String? = null,
    val expiresAt: Long? = null,
    val actorKind: String = "USER",
    val actorId: String = "operator"
)

data class SuzekCapabilityDraft(
    val providerEntityId: String,
    val domain: String,
    val title: String,
    val id: String? = null,
    val originalWording: String = "",
    val attributes: Map<String, List<String>> = emptyMap(),
    val capacityText: String? = null,
    val availabilityText: String? = null,
    val geographyLabel: String? = null,
    val country: String? = null,
    val proofRefs: List<String> = emptyList(),
    val constraints: Map<String, List<String>> = emptyMap(),
    val category: String? = null,
    val language: String? = null,
    val estimatedValueLowMinorUnits: Long? = null,
    val estimatedValueHighMinorUnits: Long? = null,
    val estimateBasis: String? = null,
    val ownerLabel: String? = null,
    val nextAction: String? = null,
    val status: String = "OPEN",
    val verificationState: String = SuzekVerificationState.UNREVIEWED,
    val consentState: String = SuzekConsentState.UNKNOWN,
    val sourceObservationId: String? = null,
    val legacyRefType: String? = null,
    val legacyRefId: String? = null,
    val actorKind: String = "USER",
    val actorId: String = "operator"
)

data class SuzekOfferDraft(
    val providerEntityId: String,
    val domain: String,
    val title: String,
    val id: String? = null,
    val capabilityId: String? = null,
    val needId: String? = null,
    val scopeText: String = "",
    val lineItemsJson: String = "[]",
    val termsText: String? = null,
    val priceMinorUnits: Long? = null,
    val currency: String? = null,
    val validUntil: Long? = null,
    val availabilityText: String? = null,
    val exclusionsText: String? = null,
    val status: String = "OPEN",
    val evidenceRefs: List<String> = emptyList(),
    val legacyRefType: String? = null,
    val legacyRefId: String? = null,
    val actorKind: String = "USER",
    val actorId: String = "operator"
)

data class SuzekIntroductionDraft(
    val opportunityId: String,
    val channel: String,
    val consentBasis: String,
    val approvedScope: String,
    val draftText: String,
    val id: String? = null,
    val initiatorLabel: String = "Yusuf",
    val evidenceRefs: List<String> = emptyList(),
    val attributionKey: String? = null,
    val middlemanReason: String? = null,
    val followUpAt: Long? = null,
    val actorKind: String = "USER",
    val actorId: String = "operator"
)

data class SuzekDealDraft(
    val opportunityId: String,
    val title: String = "",
    val id: String? = null,
    val introductionId: String? = null,
    val currency: String? = null,
    val valueMinorUnits: Long? = null,
    val valueBasis: String? = null,
    val stage: String = "OPEN",
    val keyDatesJson: String = "{}",
    val milestoneText: String? = null,
    val outcome: String? = null,
    val closeReason: String? = null,
    val evidenceRefs: List<String> = emptyList(),
    val actorKind: String = "USER",
    val actorId: String = "operator"
)

data class SuzekFeeAgreementDraft(
    val payerEntityId: String,
    val payeeLabel: String,
    val basis: String,
    val currency: String,
    val calculationBase: String,
    val triggerType: String,
    val id: String? = null,
    val opportunityId: String? = null,
    val dealId: String? = null,
    val payeeEntityId: String? = null,
    val amountMinorUnits: Long? = null,
    val percentageBasisPoints: Int? = null,
    val capMinorUnits: Long? = null,
    val floorMinorUnits: Long? = null,
    val protectionUntil: Long? = null,
    val recurringScope: String? = null,
    val territory: String? = null,
    val exclusions: String? = null,
    val dueTerms: String? = null,
    val acceptanceState: String = "NOT_ACCEPTED",
    val acceptanceEvidence: String? = null,
    val agreementDate: Long? = null,
    val status: String = "DRAFT",
    val supersedesAgreementId: String? = null,
    val sampleBaseMinorUnits: Long? = null,
    val actorKind: String = "USER",
    val actorId: String = "operator"
) {
    fun terms(): SuzekFeeTerms = SuzekFeeTerms(
        basis = basis,
        amountMinorUnits = amountMinorUnits,
        percentageBasisPoints = percentageBasisPoints,
        currency = currency,
        calculationBase = calculationBase,
        triggerType = triggerType,
        capMinorUnits = capMinorUnits,
        floorMinorUnits = floorMinorUnits,
        acceptanceState = acceptanceState,
        acceptanceEvidence = acceptanceEvidence
    )
}

data class SuzekCommissionDraft(
    val feeAgreementId: String,
    val dealId: String,
    val state: String,
    val triggerType: String,
    val idempotencyKey: String,
    val id: String? = null,
    val triggerEvidence: String? = null,
    val baseAmountMinorUnits: Long? = null,
    val amountMinorUnits: Long? = null,
    val invoiceRef: String? = null,
    val paymentRef: String? = null,
    val occurredAt: Long? = null,
    val correctionOfEventId: String? = null,
    val actorKind: String = "USER",
    val actorId: String = "operator"
)

data class SuzekAgentMessageDraft(
    val direction: String,
    val messageType: String,
    val operationId: String,
    val taskId: String,
    val runId: String,
    val actorId: String,
    val scope: String,
    val idempotencyKey: String,
    val payloadJson: String,
    val id: String? = null,
    val evidenceRefs: List<String> = emptyList(),
    val status: String = "PENDING",
    val approvalRecipient: String? = null,
    val approvalChannel: String? = null,
    val approvalExpiresAt: Long? = null
)

data class SuzekProjectionResult(
    val entities: Int, val observations: Int, val claims: Int,
    val needs: Int, val capabilities: Int, val offers: Int
)

data class SuzekLineage(
    val commission: SuzekCommissionEventEntity,
    val feeAgreement: SuzekFeeAgreementEntity?,
    val deal: SuzekDealEntity?,
    val introduction: SuzekIntroductionEntity?,
    val opportunity: SuzekOpportunityEntity?,
    val match: SuzekMatchEntity?,
    val need: SuzekNeedEntity?,
    val capability: SuzekCapabilityEntity?,
    val offer: SuzekOfferEntity?,
    val claims: List<SuzekClaimEntity>,
    val observations: List<SuzekObservationEntity>,
    val events: List<SuzekGraphEventEntity>
)

data class SuzekDownstream(
    val observation: SuzekObservationEntity,
    val claims: List<SuzekClaimEntity>,
    val needs: List<SuzekNeedEntity>,
    val capabilities: List<SuzekCapabilityEntity>,
    val matches: List<SuzekMatchEntity>,
    val opportunities: List<SuzekOpportunityEntity>,
    val deals: List<SuzekDealEntity>,
    val commissions: List<SuzekCommissionEventEntity>
)

data class SuzekEntityInspector(
    val entity: SuzekEntityEntity,
    val roles: List<SuzekEntityRoleEntity>,
    val claims: List<SuzekClaimEntity>,
    val relationships: List<SuzekRelationshipEntity>,
    val needs: List<SuzekNeedEntity>,
    val capabilities: List<SuzekCapabilityEntity>,
    val events: List<SuzekGraphEventEntity>
)

data class SuzekSearchResult(
    val entities: List<SuzekEntityEntity>,
    val needs: List<SuzekNeedEntity>,
    val capabilities: List<SuzekCapabilityEntity>,
    val observations: List<SuzekObservationEntity>
)
