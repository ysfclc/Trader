package com.yusufculcu.trader.data

import androidx.room.withTransaction
import com.yusufculcu.trader.domain.OpportunityRules
import com.yusufculcu.trader.domain.DiscoveryStrategyRules
import com.yusufculcu.trader.discovery.DiscoverySourceConfig
import com.yusufculcu.trader.discovery.DiscoverySourceStore
import com.yusufculcu.trader.discovery.RssAtomFeedAdapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Portable, passphrase-protected backup for every persisted Trader record.
 *
 * File format: magic + format version + PBKDF2 iteration count + random salt + random GCM IV
 * + AES-GCM ciphertext/authentication tag. Header bytes are authenticated as AAD.
 * The passphrase and derived key are never persisted.
 */
class TraderBackupManager(
    private val database: TraderDatabase,
    private val discoverySourceStore: DiscoverySourceStore? = null
) {
    suspend fun exportEncrypted(output: OutputStream, passphrase: CharArray) = withContext(Dispatchers.IO) {
        try {
            requireValidPassphrase(passphrase)
            val discoverySources = discoverySourceStore?.list().orEmpty()
            val snapshot = database.withTransaction {
                BackupSnapshot(
                    problems = database.problemDao().getAll(),
                    planSteps = database.planStepDao().getAll(),
                    activityEvents = database.activityDao().getAll(),
                    evidence = database.evidenceDao().getAll(),
                    opportunities = database.opportunityDao().getAll(),
                    workflowRuns = database.workflowRunDao().getAll(),
                    workflowSteps = database.workflowStepDao().getAll(),
                    workflowEvents = database.workflowEventDao().getAll(),
                    discoverySources = discoverySources,
                    proofAssets = database.proofAssetDao().getAll(),
                    discoveryStrategies = database.discoveryStrategyDao().getAll(),
                    discoveryRuns = database.discoveryRunDao().getAll(),
                    sourceRuns = database.sourceRunDao().getAll(),
                    discoveryDocuments = database.discoveryDocumentDao().getAll(),
                    organizations = database.organizationDao().getAll(),
                    organizationSources = database.organizationSourceDao().getAll(),
                    organizationClaims = database.organizationClaimDao().getAll(),
                    organizationPeople = database.organizationPersonDao().getAll(),
                    organizationPersonAliases = database.organizationPersonAliasDao().getAll(),
                    organizationPersonIdentityDecisions = database.organizationPersonIdentityDecisionDao().getAll(),
                    buyerRequirements = database.buyerRequirementDao().getAll(),
                    buyerRequirementItems = database.buyerRequirementLineItemDao().getAll(),
                    buyerRequirementEvidence = database.buyerRequirementEvidenceDao().getAll(),
                    supplierOffers = database.supplierOfferDao().getAll(),
                    supplierOfferItems = database.supplierOfferLineItemDao().getAll(),
                    supplierOfferEvidence = database.supplierOfferEvidenceDao().getAll(),
                    sourcingReviews = database.sourcingReviewDao().getAll(),
                    businessActivityEvents = database.businessActivityDao().getAll(),
                    products = database.productDao().getAll(),
                    productEvidence = database.productEvidenceDao().getAll(),
                    fitAssessments = database.fitAssessmentDao().getAll(),
                    fitAssessmentEvidence = database.fitAssessmentEvidenceDao().getAll(),
                    fitAssessmentOverrides = database.fitAssessmentOverrideDao().getAll(),
                    suzekEntities = database.suzekEntityDao().getAll(),
                    suzekEntityRoles = database.suzekEntityRoleDao().getAll(),
                    suzekObservations = database.suzekObservationDao().getAll(),
                    suzekClaims = database.suzekClaimDao().getAll(),
                    suzekRelationships = database.suzekRelationshipDao().getAll(),
                    suzekNeeds = database.suzekNeedDao().getAll(),
                    suzekCapabilities = database.suzekCapabilityDao().getAll(),
                    suzekOffers = database.suzekOfferDao().getAll(),
                    suzekMatches = database.suzekMatchDao().getAll(),
                    suzekMatchDecisions = database.suzekMatchDecisionDao().getAll(),
                    suzekOpportunities = database.suzekOpportunityDao().getAll(),
                    suzekIntroductions = database.suzekIntroductionDao().getAll(),
                    suzekDeals = database.suzekDealDao().getAll(),
                    suzekFeeAgreements = database.suzekFeeAgreementDao().getAll(),
                    suzekCommissionEvents = database.suzekCommissionEventDao().getAll(),
                    suzekAgentMessages = database.suzekAgentMessageDao().getAll(),
                    suzekGraphEvents = database.suzekGraphEventDao().getAll(),
                    suzekSourceInstances = database.suzekSourceInstanceDao().getAll(),
                    suzekMissingSideTasks = database.suzekMissingSideTaskDao().getAll(),
                    agentRuns = database.agentRunDao().getAll(),
                    agentSteps = database.agentStepDao().getAll(),
                    agentCards = database.agentCardDao().getAll(),
                    agentResponsibilities = database.agentResponsibilityDao().getAll()
                )
            }
            val cleartext = encodeSnapshot(snapshot).toByteArray(StandardCharsets.UTF_8)
            try {
                require(cleartext.size <= MAX_BACKUP_BYTES) { "Workspace is too large for one backup file." }
                val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
                val iv = ByteArray(IV_BYTES).also(random::nextBytes)
                val header = ByteBuffer.allocate(HEADER_BYTES)
                    .put(MAGIC)
                    .put(FORMAT_VERSION)
                    .putInt(KDF_ITERATIONS)
                    .put(salt)
                    .put(iv)
                    .array()
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, deriveKey(passphrase, salt, KDF_ITERATIONS), GCMParameterSpec(GCM_TAG_BITS, iv))
                cipher.updateAAD(header)
                output.write(header)
                output.write(cipher.doFinal(cleartext))
                output.flush()
            } finally {
                cleartext.fill(0)
            }
        } finally {
            passphrase.fill(0.toChar())
        }
    }

    suspend fun restoreEncrypted(input: InputStream, passphrase: CharArray) = withContext(Dispatchers.IO) {
        var encrypted: ByteArray? = null
        try {
            requireValidPassphrase(passphrase)
            val fileBytes = readBounded(input)
            encrypted = fileBytes
            require(fileBytes.size >= HEADER_BYTES + GCM_TAG_BYTES) { "This file is not a complete Trader backup." }
            val header = fileBytes.copyOfRange(0, HEADER_BYTES)
            val headerBuffer = ByteBuffer.wrap(header)
            val magic = ByteArray(MAGIC.size)
            headerBuffer.get(magic)
            require(magic.contentEquals(MAGIC)) { "This is not a Trader backup file." }
            require(headerBuffer.get() == FORMAT_VERSION) { "This Trader backup version is not supported by this app." }
            val iterations = headerBuffer.int
            require(iterations in MIN_KDF_ITERATIONS..MAX_KDF_ITERATIONS) { "Backup security parameters are not supported." }
            val salt = ByteArray(SALT_BYTES).also { headerBuffer.get(it) }
            val iv = ByteArray(IV_BYTES).also { headerBuffer.get(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(passphrase, salt, iterations), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(header)
            val cleartext = try {
                cipher.doFinal(fileBytes, HEADER_BYTES, fileBytes.size - HEADER_BYTES)
            } catch (_: AEADBadTagException) {
                throw IllegalArgumentException("The passphrase is incorrect or the backup file has been damaged.")
            }
            try {
                val snapshot = decodeSnapshot(String(cleartext, StandardCharsets.UTF_8))
                require(snapshot.discoverySources.isEmpty() || discoverySourceStore != null) {
                    "This backup contains discovery sources; use the full Trader app restore flow."
                }
                val previousSources = discoverySourceStore?.list()
                try {
                    // SharedPreferences cannot join Room's transaction; apply settings first and compensate on DB failure.
                    discoverySourceStore?.replaceAll(snapshot.discoverySources)
                    database.withTransaction {
                        database.agentCardDao().deleteAll()
                        database.agentStepDao().deleteAll()
                        database.agentRunDao().deleteAll()
                        database.agentResponsibilityDao().deleteAll()
                        database.suzekCommissionEventDao().deleteAll()
                        database.suzekFeeAgreementDao().deleteAll()
                        database.suzekDealDao().deleteAll()
                        database.suzekIntroductionDao().deleteAll()
                        database.suzekOpportunityDao().deleteAll()
                        database.suzekMatchDecisionDao().deleteAll()
                        database.suzekMatchDao().deleteAll()
                        database.suzekOfferDao().deleteAll()
                        database.suzekCapabilityDao().deleteAll()
                        database.suzekNeedDao().deleteAll()
                        database.suzekRelationshipDao().deleteAll()
                        database.suzekClaimDao().deleteAll()
                        database.suzekObservationDao().deleteAll()
                        database.suzekEntityRoleDao().deleteAll()
                        database.suzekEntityDao().deleteAll()
                        database.suzekAgentMessageDao().deleteAll()
                        database.suzekGraphEventDao().deleteAll()
                        database.suzekMissingSideTaskDao().deleteAll()
                        database.suzekSourceInstanceDao().deleteAll()
                        database.workflowEventDao().deleteAll()
                        database.fitAssessmentOverrideDao().deleteAll()
                        database.fitAssessmentEvidenceDao().deleteAll()
                        database.fitAssessmentDao().deleteAll()
                        database.sourcingReviewDao().deleteAll()
                        database.businessActivityDao().deleteAll()
                        database.productEvidenceDao().deleteAll()
                        database.productDao().deleteAll()
                        database.supplierOfferEvidenceDao().deleteAll()
                        database.supplierOfferLineItemDao().deleteAll()
                        database.supplierOfferDao().deleteAll()
                        database.buyerRequirementEvidenceDao().deleteAll()
                        database.buyerRequirementLineItemDao().deleteAll()
                        database.buyerRequirementDao().deleteAll()
                        database.organizationPersonAliasDao().deleteAll()
                        database.organizationPersonIdentityDecisionDao().deleteAll()
                        database.organizationPersonDao().deleteAll()
                        database.organizationClaimDao().deleteAll()
                        database.organizationSourceDao().deleteAll()
                        database.organizationDao().deleteAll()
                        database.discoveryDocumentDao().deleteAll()
                        database.sourceRunDao().deleteAll()
                        database.discoveryRunDao().deleteAll()
                        database.discoveryStrategyDao().deleteAll()
                        database.proofAssetDao().deleteAll()
                        database.workflowStepDao().deleteAll()
                        database.workflowRunDao().deleteAll()
                        database.planStepDao().deleteAll()
                        database.activityDao().deleteAll()
                        database.evidenceDao().deleteAll()
                        database.opportunityDao().deleteAll()
                        database.problemDao().deleteAll()

                        database.problemDao().insertAll(snapshot.problems)
                        database.opportunityDao().insertAll(snapshot.opportunities)
                        database.planStepDao().insertAll(snapshot.planSteps)
                        database.activityDao().insertAll(snapshot.activityEvents)
                        database.evidenceDao().insertAll(snapshot.evidence)
                        database.workflowRunDao().insertAll(snapshot.workflowRuns)
                        database.workflowStepDao().insertAll(snapshot.workflowSteps)
                        database.workflowEventDao().insertAll(snapshot.workflowEvents)
                        database.proofAssetDao().insertAll(snapshot.proofAssets)
                        database.discoveryStrategyDao().insertAll(snapshot.discoveryStrategies)
                        database.discoveryRunDao().insertAll(snapshot.discoveryRuns)
                        database.sourceRunDao().insertAll(snapshot.sourceRuns)
                        database.discoveryDocumentDao().insertAll(snapshot.discoveryDocuments)
                        database.organizationDao().insertAll(snapshot.organizations)
                        database.organizationSourceDao().insertAll(snapshot.organizationSources)
                        database.productDao().insertAll(snapshot.products)
                        database.productEvidenceDao().insertAll(snapshot.productEvidence)
                        database.organizationClaimDao().insertAll(snapshot.organizationClaims)
                        database.fitAssessmentDao().insertAll(snapshot.fitAssessments)
                        database.fitAssessmentEvidenceDao().insertAll(snapshot.fitAssessmentEvidence)
                        database.fitAssessmentOverrideDao().insertAll(snapshot.fitAssessmentOverrides)
                        database.organizationPersonDao().insertAll(snapshot.organizationPeople)
                        database.organizationPersonAliasDao().insertAll(snapshot.organizationPersonAliases)
                        database.organizationPersonIdentityDecisionDao().insertAll(snapshot.organizationPersonIdentityDecisions)
                        database.buyerRequirementDao().insertAll(snapshot.buyerRequirements)
                        database.buyerRequirementLineItemDao().insertAll(snapshot.buyerRequirementItems)
                        database.buyerRequirementEvidenceDao().insertAll(snapshot.buyerRequirementEvidence)
                        database.supplierOfferDao().insertAll(snapshot.supplierOffers)
                        database.supplierOfferLineItemDao().insertAll(snapshot.supplierOfferItems)
                        database.supplierOfferEvidenceDao().insertAll(snapshot.supplierOfferEvidence)
                        database.sourcingReviewDao().insertAll(snapshot.sourcingReviews)
                        database.businessActivityDao().insertAll(snapshot.businessActivityEvents)
                        database.suzekSourceInstanceDao().insertAll(snapshot.suzekSourceInstances)
                        database.suzekEntityDao().insertAll(snapshot.suzekEntities)
                        database.suzekEntityRoleDao().insertAll(snapshot.suzekEntityRoles)
                        database.suzekObservationDao().insertAll(parentFirst(snapshot.suzekObservations, { it.id }, { it.supersedesObservationId }))
                        database.suzekClaimDao().insertAll(parentFirst(snapshot.suzekClaims, { it.id }, { it.supersedesClaimId }))
                        database.suzekRelationshipDao().insertAll(snapshot.suzekRelationships)
                        database.suzekNeedDao().insertAll(snapshot.suzekNeeds)
                        database.suzekCapabilityDao().insertAll(snapshot.suzekCapabilities)
                        database.suzekOfferDao().insertAll(snapshot.suzekOffers)
                        database.suzekMatchDao().insertAll(snapshot.suzekMatches)
                        database.suzekMatchDecisionDao().insertAll(snapshot.suzekMatchDecisions)
                        database.suzekOpportunityDao().insertAll(snapshot.suzekOpportunities)
                        database.suzekIntroductionDao().insertAll(snapshot.suzekIntroductions)
                        database.suzekDealDao().insertAll(snapshot.suzekDeals)
                        database.suzekFeeAgreementDao().insertAll(parentFirst(snapshot.suzekFeeAgreements, { it.id }, { it.supersedesAgreementId }))
                        database.suzekCommissionEventDao().insertAll(parentFirst(snapshot.suzekCommissionEvents, { it.id }, { it.correctionOfEventId }))
                        database.suzekMissingSideTaskDao().insertAll(snapshot.suzekMissingSideTasks)
                        database.suzekGraphEventDao().insertAll(snapshot.suzekGraphEvents)
                        database.suzekAgentMessageDao().insertAll(snapshot.suzekAgentMessages)
                        database.agentRunDao().insertAll(snapshot.agentRuns)
                        database.agentStepDao().insertAll(snapshot.agentSteps)
                        database.agentCardDao().insertAll(snapshot.agentCards)
                        database.agentResponsibilityDao().insertAll(snapshot.agentResponsibilities)
                    }
                } catch (failure: Throwable) {
                    if (previousSources != null) {
                        runCatching { discoverySourceStore?.replaceAll(previousSources) }
                            .onFailure(failure::addSuppressed)
                    }
                    throw failure
                }
            } finally {
                cleartext.fill(0)
            }
        } finally {
            encrypted?.fill(0)
            passphrase.fill(0.toChar())
        }
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_BITS)
        return try {
            val encoded = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            try {
                SecretKeySpec(encoded, "AES")
            } finally {
                encoded.fill(0)
            }
        } finally {
            spec.clearPassword()
        }
    }

    private fun readBounded(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(output.size().toLong() + count <= MAX_BACKUP_BYTES + HEADER_BYTES + GCM_TAG_BYTES) { "Backup file exceeds the supported size limit." }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun requireValidPassphrase(passphrase: CharArray) {
        require(passphrase.size >= MIN_PASSPHRASE_LENGTH) {
            "Use a passphrase with at least $MIN_PASSPHRASE_LENGTH characters."
        }
    }

    private fun encodeSnapshot(snapshot: BackupSnapshot): String {
        val root = JSONObject()
            .put("formatVersion", SNAPSHOT_VERSION)
            .put("databaseSchemaVersion", DATABASE_SCHEMA_VERSION)
            .put("createdAt", System.currentTimeMillis())
            .put("problems", jsonArray(snapshot.problems, ::encodeProblem))
            .put("planSteps", jsonArray(snapshot.planSteps, ::encodePlanStep))
            .put("activityEvents", jsonArray(snapshot.activityEvents, ::encodeActivity))
            .put("evidence", jsonArray(snapshot.evidence, ::encodeEvidence))
            .put("opportunities", jsonArray(snapshot.opportunities, ::encodeOpportunity))
            .put("workflowRuns", jsonArray(snapshot.workflowRuns, ::encodeWorkflowRun))
            .put("workflowSteps", jsonArray(snapshot.workflowSteps, ::encodeWorkflowStep))
            .put("workflowEvents", jsonArray(snapshot.workflowEvents, ::encodeWorkflowEvent))
            .put("discoverySources", jsonArray(snapshot.discoverySources, ::encodeDiscoverySource))
            .put("proofAssets", jsonArray(snapshot.proofAssets, ::encodeProofAsset))
            .put("discoveryStrategies", jsonArray(snapshot.discoveryStrategies, ::encodeDiscoveryStrategy))
            .put("discoveryRuns", jsonArray(snapshot.discoveryRuns, ::encodeDiscoveryRun))
            .put("sourceRuns", jsonArray(snapshot.sourceRuns, ::encodeSourceRun))
            .put("discoveryDocuments", jsonArray(snapshot.discoveryDocuments, ::encodeDiscoveryDocument))
            .put("organizations", jsonArray(snapshot.organizations, ::encodeOrganization))
            .put("organizationSources", jsonArray(snapshot.organizationSources, ::encodeOrganizationSource))
            .put("organizationClaims", jsonArray(snapshot.organizationClaims, ::encodeOrganizationClaim))
            .put("organizationPeople", jsonArray(snapshot.organizationPeople, ::encodeOrganizationPerson))
            .put("organizationPersonAliases", jsonArray(snapshot.organizationPersonAliases, ::encodeOrganizationPersonAlias))
            .put("organizationPersonIdentityDecisions", jsonArray(snapshot.organizationPersonIdentityDecisions, ::encodeOrganizationPersonIdentityDecision))
            .put("buyerRequirements", jsonArray(snapshot.buyerRequirements, ::encodeBuyerRequirement))
            .put("buyerRequirementItems", jsonArray(snapshot.buyerRequirementItems, ::encodeBuyerRequirementItem))
            .put("buyerRequirementEvidence", jsonArray(snapshot.buyerRequirementEvidence, ::encodeBuyerRequirementEvidence))
            .put("supplierOffers", jsonArray(snapshot.supplierOffers, ::encodeSupplierOffer))
            .put("supplierOfferItems", jsonArray(snapshot.supplierOfferItems, ::encodeSupplierOfferItem))
            .put("supplierOfferEvidence", jsonArray(snapshot.supplierOfferEvidence, ::encodeSupplierOfferEvidence))
            .put("sourcingReviews", jsonArray(snapshot.sourcingReviews, ::encodeSourcingReview))
            .put("businessActivityEvents", jsonArray(snapshot.businessActivityEvents, ::encodeBusinessActivity))
            .put("products", jsonArray(snapshot.products, ::encodeProduct))
            .put("productEvidence", jsonArray(snapshot.productEvidence, ::encodeProductEvidence))
            .put("fitAssessments", jsonArray(snapshot.fitAssessments, ::encodeFitAssessment))
            .put("fitAssessmentEvidence", jsonArray(snapshot.fitAssessmentEvidence, ::encodeFitAssessmentEvidence))
            .put("fitAssessmentOverrides", jsonArray(snapshot.fitAssessmentOverrides, ::encodeFitAssessmentOverride))
            .put("suzekEntities", jsonArray(snapshot.suzekEntities, ::encodeSuzekEntities))
            .put("suzekEntityRoles", jsonArray(snapshot.suzekEntityRoles, ::encodeSuzekEntityRoles))
            .put("suzekObservations", jsonArray(snapshot.suzekObservations, ::encodeSuzekObservations))
            .put("suzekClaims", jsonArray(snapshot.suzekClaims, ::encodeSuzekClaims))
            .put("suzekRelationships", jsonArray(snapshot.suzekRelationships, ::encodeSuzekRelationships))
            .put("suzekNeeds", jsonArray(snapshot.suzekNeeds, ::encodeSuzekNeeds))
            .put("suzekCapabilities", jsonArray(snapshot.suzekCapabilities, ::encodeSuzekCapabilities))
            .put("suzekOffers", jsonArray(snapshot.suzekOffers, ::encodeSuzekOffers))
            .put("suzekMatches", jsonArray(snapshot.suzekMatches, ::encodeSuzekMatches))
            .put("suzekMatchDecisions", jsonArray(snapshot.suzekMatchDecisions, ::encodeSuzekMatchDecisions))
            .put("suzekOpportunities", jsonArray(snapshot.suzekOpportunities, ::encodeSuzekOpportunities))
            .put("suzekIntroductions", jsonArray(snapshot.suzekIntroductions, ::encodeSuzekIntroductions))
            .put("suzekDeals", jsonArray(snapshot.suzekDeals, ::encodeSuzekDeals))
            .put("suzekFeeAgreements", jsonArray(snapshot.suzekFeeAgreements, ::encodeSuzekFeeAgreements))
            .put("suzekCommissionEvents", jsonArray(snapshot.suzekCommissionEvents, ::encodeSuzekCommissionEvents))
            .put("suzekAgentMessages", jsonArray(snapshot.suzekAgentMessages, ::encodeSuzekAgentMessages))
            .put("suzekGraphEvents", jsonArray(snapshot.suzekGraphEvents, ::encodeSuzekGraphEvents))
            .put("suzekSourceInstances", jsonArray(snapshot.suzekSourceInstances, ::encodeSuzekSourceInstances))
            .put("suzekMissingSideTasks", jsonArray(snapshot.suzekMissingSideTasks, ::encodeSuzekMissingSideTasks))
            .put("agentRuns", jsonArray(snapshot.agentRuns, ::encodeAgentRuns))
            .put("agentSteps", jsonArray(snapshot.agentSteps, ::encodeAgentSteps))
            .put("agentCards", jsonArray(snapshot.agentCards, ::encodeAgentCards))
            .put("agentResponsibilities", jsonArray(snapshot.agentResponsibilities, ::encodeAgentResponsibilities))
        return root.toString()
    }

    internal fun decodeSnapshot(text: String): BackupSnapshot {
        val root = JSONObject(text)
        val snapshotVersion = root.getInt("formatVersion")
        require(snapshotVersion in MIN_SNAPSHOT_VERSION..SNAPSHOT_VERSION) { "This backup format is not supported." }
        val backupSchemaVersion = root.getInt("databaseSchemaVersion")
        require(backupSchemaVersion in MIN_SUPPORTED_DATABASE_SCHEMA_VERSION..DATABASE_SCHEMA_VERSION) {
            "This backup was created for an unsupported Trader database schema."
        }
        val opportunities = if (backupSchemaVersion >= 4) {
            require(root.has("opportunities")) { "Backup is missing its opportunity records." }
            decodeArray(root, "opportunities", ::decodeOpportunity)
        } else {
            emptyList()
        }
        val snapshot = BackupSnapshot(
            problems = decodeArray(root, "problems", ::decodeProblem),
            planSteps = decodeArray(root, "planSteps", ::decodePlanStep),
            activityEvents = decodeArray(root, "activityEvents", ::decodeActivity),
            evidence = decodeArray(root, "evidence", ::decodeEvidence),
            opportunities = opportunities,
            workflowRuns = decodeArray(root, "workflowRuns", ::decodeWorkflowRun),
            workflowSteps = decodeArray(root, "workflowSteps", ::decodeWorkflowStep),
            workflowEvents = decodeArray(root, "workflowEvents", ::decodeWorkflowEvent),
            discoverySources = if (snapshotVersion >= 2) decodeArray(root, "discoverySources", ::decodeDiscoverySource) else emptyList(),
            proofAssets = if (backupSchemaVersion >= 5) decodeArray(root, "proofAssets", ::decodeProofAsset) else emptyList(),
            discoveryStrategies = if (backupSchemaVersion >= 5) decodeArray(root, "discoveryStrategies", ::decodeDiscoveryStrategy) else emptyList(),
            discoveryRuns = if (backupSchemaVersion >= 6 && root.has("discoveryRuns")) decodeArray(root, "discoveryRuns", ::decodeDiscoveryRun) else emptyList(),
            sourceRuns = if (backupSchemaVersion >= 6 && root.has("sourceRuns")) decodeArray(root, "sourceRuns", ::decodeSourceRun) else emptyList(),
            discoveryDocuments = if (backupSchemaVersion >= 7 && root.has("discoveryDocuments")) decodeArray(root, "discoveryDocuments", ::decodeDiscoveryDocument) else emptyList(),
            organizations = if (backupSchemaVersion >= 8 && root.has("organizations")) decodeArray(root, "organizations", ::decodeOrganization) else emptyList(),
            organizationSources = if (backupSchemaVersion >= 8 && root.has("organizationSources")) decodeArray(root, "organizationSources", ::decodeOrganizationSource) else emptyList(),
            organizationClaims = if (backupSchemaVersion >= 8 && root.has("organizationClaims")) decodeArray(root, "organizationClaims", ::decodeOrganizationClaim) else emptyList(),
            organizationPeople = if (backupSchemaVersion >= 9) { require(root.has("organizationPeople")) { "Backup is missing its company contact records." }; decodeArray(root, "organizationPeople", ::decodeOrganizationPerson) } else emptyList(),
            organizationPersonAliases = if (backupSchemaVersion >= 17) { require(root.has("organizationPersonAliases")) { "Backup is missing contact aliases." }; decodeArray(root, "organizationPersonAliases", ::decodeOrganizationPersonAlias) } else emptyList(),
            organizationPersonIdentityDecisions = if (backupSchemaVersion >= 17) { require(root.has("organizationPersonIdentityDecisions")) { "Backup is missing identity review history." }; decodeArray(root, "organizationPersonIdentityDecisions", ::decodeOrganizationPersonIdentityDecision) } else emptyList(),
            buyerRequirements = if (backupSchemaVersion >= 10) { require(root.has("buyerRequirements")) { "Backup is missing buyer requirements." }; decodeArray(root, "buyerRequirements", ::decodeBuyerRequirement) } else emptyList(),
            buyerRequirementItems = if (backupSchemaVersion >= 10) { require(root.has("buyerRequirementItems")) { "Backup is missing buyer requirement line items." }; decodeArray(root, "buyerRequirementItems", ::decodeBuyerRequirementItem) } else emptyList(),
            buyerRequirementEvidence = if (backupSchemaVersion >= 10) { require(root.has("buyerRequirementEvidence")) { "Backup is missing buyer requirement evidence links." }; decodeArray(root, "buyerRequirementEvidence", ::decodeBuyerRequirementEvidence) } else emptyList(),
            supplierOffers = if (backupSchemaVersion >= 11) { require(root.has("supplierOffers")) { "Backup is missing supplier offers." }; decodeArray(root, "supplierOffers", ::decodeSupplierOffer) } else emptyList(),
            supplierOfferItems = if (backupSchemaVersion >= 11) { require(root.has("supplierOfferItems")) { "Backup is missing supplier offer line items." }; decodeArray(root, "supplierOfferItems", ::decodeSupplierOfferItem) } else emptyList(),
            supplierOfferEvidence = if (backupSchemaVersion >= 11) { require(root.has("supplierOfferEvidence")) { "Backup is missing supplier offer evidence links." }; decodeArray(root, "supplierOfferEvidence", ::decodeSupplierOfferEvidence) } else emptyList(),
            sourcingReviews = if (backupSchemaVersion >= 11) { require(root.has("sourcingReviews")) { "Backup is missing sourcing review decisions." }; decodeArray(root, "sourcingReviews", ::decodeSourcingReview) } else emptyList(),
            businessActivityEvents = if (backupSchemaVersion >= 12) { require(root.has("businessActivityEvents")) { "Backup is missing business activity history." }; decodeArray(root, "businessActivityEvents", ::decodeBusinessActivity) } else emptyList(),
            products = if (backupSchemaVersion >= 14) { require(root.has("products")) { "Backup is missing product catalogue records." }; decodeArray(root, "products", ::decodeProduct) } else emptyList(),
            productEvidence = if (backupSchemaVersion >= 14) { require(root.has("productEvidence")) { "Backup is missing product evidence links." }; decodeArray(root, "productEvidence", ::decodeProductEvidence) } else emptyList(),
            fitAssessments = if (backupSchemaVersion >= 16) { require(root.has("fitAssessments")) { "Backup is missing fit assessments." }; decodeArray(root, "fitAssessments", ::decodeFitAssessment) } else emptyList(),
            fitAssessmentEvidence = if (backupSchemaVersion >= 16) { require(root.has("fitAssessmentEvidence")) { "Backup is missing fit assessment evidence links." }; decodeArray(root, "fitAssessmentEvidence", ::decodeFitAssessmentEvidence) } else emptyList(),
            fitAssessmentOverrides = if (backupSchemaVersion >= 16) { require(root.has("fitAssessmentOverrides")) { "Backup is missing fit assessment reviewer history." }; decodeArray(root, "fitAssessmentOverrides", ::decodeFitAssessmentOverride) } else emptyList(),
            suzekEntities = if (backupSchemaVersion >= 18) { require(root.has("suzekEntities")) { "Backup is missing SUZEK suzekEntities records." }; decodeArray(root, "suzekEntities", ::decodeSuzekEntities) } else emptyList(),
            suzekEntityRoles = if (backupSchemaVersion >= 18) { require(root.has("suzekEntityRoles")) { "Backup is missing SUZEK suzekEntityRoles records." }; decodeArray(root, "suzekEntityRoles", ::decodeSuzekEntityRoles) } else emptyList(),
            suzekObservations = if (backupSchemaVersion >= 18) { require(root.has("suzekObservations")) { "Backup is missing SUZEK suzekObservations records." }; decodeArray(root, "suzekObservations", ::decodeSuzekObservations) } else emptyList(),
            suzekClaims = if (backupSchemaVersion >= 18) { require(root.has("suzekClaims")) { "Backup is missing SUZEK suzekClaims records." }; decodeArray(root, "suzekClaims", ::decodeSuzekClaims) } else emptyList(),
            suzekRelationships = if (backupSchemaVersion >= 18) { require(root.has("suzekRelationships")) { "Backup is missing SUZEK suzekRelationships records." }; decodeArray(root, "suzekRelationships", ::decodeSuzekRelationships) } else emptyList(),
            suzekNeeds = if (backupSchemaVersion >= 18) { require(root.has("suzekNeeds")) { "Backup is missing SUZEK suzekNeeds records." }; decodeArray(root, "suzekNeeds", ::decodeSuzekNeeds) } else emptyList(),
            suzekCapabilities = if (backupSchemaVersion >= 18) { require(root.has("suzekCapabilities")) { "Backup is missing SUZEK suzekCapabilities records." }; decodeArray(root, "suzekCapabilities", ::decodeSuzekCapabilities) } else emptyList(),
            suzekOffers = if (backupSchemaVersion >= 18) { require(root.has("suzekOffers")) { "Backup is missing SUZEK suzekOffers records." }; decodeArray(root, "suzekOffers", ::decodeSuzekOffers) } else emptyList(),
            suzekMatches = if (backupSchemaVersion >= 18) { require(root.has("suzekMatches")) { "Backup is missing SUZEK suzekMatches records." }; decodeArray(root, "suzekMatches", ::decodeSuzekMatches) } else emptyList(),
            suzekMatchDecisions = if (backupSchemaVersion >= 18) { require(root.has("suzekMatchDecisions")) { "Backup is missing SUZEK suzekMatchDecisions records." }; decodeArray(root, "suzekMatchDecisions", ::decodeSuzekMatchDecisions) } else emptyList(),
            suzekOpportunities = if (backupSchemaVersion >= 18) { require(root.has("suzekOpportunities")) { "Backup is missing SUZEK suzekOpportunities records." }; decodeArray(root, "suzekOpportunities", ::decodeSuzekOpportunities) } else emptyList(),
            suzekIntroductions = if (backupSchemaVersion >= 18) { require(root.has("suzekIntroductions")) { "Backup is missing SUZEK suzekIntroductions records." }; decodeArray(root, "suzekIntroductions", ::decodeSuzekIntroductions) } else emptyList(),
            suzekDeals = if (backupSchemaVersion >= 18) { require(root.has("suzekDeals")) { "Backup is missing SUZEK suzekDeals records." }; decodeArray(root, "suzekDeals", ::decodeSuzekDeals) } else emptyList(),
            suzekFeeAgreements = if (backupSchemaVersion >= 18) { require(root.has("suzekFeeAgreements")) { "Backup is missing SUZEK suzekFeeAgreements records." }; decodeArray(root, "suzekFeeAgreements", ::decodeSuzekFeeAgreements) } else emptyList(),
            suzekCommissionEvents = if (backupSchemaVersion >= 18) { require(root.has("suzekCommissionEvents")) { "Backup is missing SUZEK suzekCommissionEvents records." }; decodeArray(root, "suzekCommissionEvents", ::decodeSuzekCommissionEvents) } else emptyList(),
            suzekAgentMessages = if (backupSchemaVersion >= 18) { require(root.has("suzekAgentMessages")) { "Backup is missing SUZEK suzekAgentMessages records." }; decodeArray(root, "suzekAgentMessages", ::decodeSuzekAgentMessages) } else emptyList(),
            suzekGraphEvents = if (backupSchemaVersion >= 18) { require(root.has("suzekGraphEvents")) { "Backup is missing SUZEK suzekGraphEvents records." }; decodeArray(root, "suzekGraphEvents", ::decodeSuzekGraphEvents) } else emptyList(),
            suzekSourceInstances = if (backupSchemaVersion >= 18) { require(root.has("suzekSourceInstances")) { "Backup is missing SUZEK suzekSourceInstances records." }; decodeArray(root, "suzekSourceInstances", ::decodeSuzekSourceInstances) } else emptyList(),
            suzekMissingSideTasks = if (backupSchemaVersion >= 18) { require(root.has("suzekMissingSideTasks")) { "Backup is missing SUZEK suzekMissingSideTasks records." }; decodeArray(root, "suzekMissingSideTasks", ::decodeSuzekMissingSideTasks) } else emptyList(),
            agentRuns = if (backupSchemaVersion >= 19) { require(root.has("agentRuns")) { "Backup is missing agent run records." }; decodeArray(root, "agentRuns", ::decodeAgentRuns) } else emptyList(),
            agentSteps = if (backupSchemaVersion >= 19) { require(root.has("agentSteps")) { "Backup is missing agent step records." }; decodeArray(root, "agentSteps", ::decodeAgentSteps) } else emptyList(),
            agentCards = if (backupSchemaVersion >= 19) { require(root.has("agentCards")) { "Backup is missing agent card records." }; decodeArray(root, "agentCards", ::decodeAgentCards) } else emptyList(),
            agentResponsibilities = if (backupSchemaVersion >= 19) { require(root.has("agentResponsibilities")) { "Backup is missing agent responsibility records." }; decodeArray(root, "agentResponsibilities", ::decodeAgentResponsibilities) } else emptyList()
        )
        validateSnapshot(snapshot)
        return snapshot
    }

    private fun validateSnapshot(snapshot: BackupSnapshot) {
        val rowCount = snapshot.problems.size.toLong() + snapshot.planSteps.size +
            snapshot.activityEvents.size + snapshot.evidence.size + snapshot.opportunities.size + snapshot.workflowRuns.size +
            snapshot.workflowSteps.size + snapshot.workflowEvents.size + snapshot.discoverySources.size + snapshot.proofAssets.size + snapshot.discoveryStrategies.size + snapshot.discoveryRuns.size + snapshot.sourceRuns.size + snapshot.discoveryDocuments.size + snapshot.organizations.size + snapshot.organizationSources.size + snapshot.organizationClaims.size + snapshot.organizationPeople.size + snapshot.organizationPersonAliases.size + snapshot.organizationPersonIdentityDecisions.size + snapshot.buyerRequirements.size + snapshot.buyerRequirementItems.size + snapshot.buyerRequirementEvidence.size + snapshot.supplierOffers.size + snapshot.supplierOfferItems.size + snapshot.supplierOfferEvidence.size + snapshot.sourcingReviews.size + snapshot.businessActivityEvents.size + snapshot.products.size + snapshot.productEvidence.size + snapshot.fitAssessments.size +
            snapshot.fitAssessmentEvidence.size + snapshot.fitAssessmentOverrides.size + snapshot.suzekEntities.size + snapshot.suzekEntityRoles.size + snapshot.suzekObservations.size + snapshot.suzekClaims.size + snapshot.suzekRelationships.size + snapshot.suzekNeeds.size + snapshot.suzekCapabilities.size + snapshot.suzekOffers.size + snapshot.suzekMatches.size + snapshot.suzekMatchDecisions.size + snapshot.suzekOpportunities.size + snapshot.suzekIntroductions.size + snapshot.suzekDeals.size + snapshot.suzekFeeAgreements.size + snapshot.suzekCommissionEvents.size + snapshot.suzekAgentMessages.size + snapshot.suzekGraphEvents.size + snapshot.suzekSourceInstances.size + snapshot.suzekMissingSideTasks.size + snapshot.agentRuns.size + snapshot.agentSteps.size + snapshot.agentCards.size + snapshot.agentResponsibilities.size
        require(rowCount <= MAX_ROWS) { "Backup contains more records than this version supports." }

        fun unique(values: List<String>, label: String) {
            require(values.size == values.toSet().size) { "Backup contains duplicate $label identifiers." }
        }
        unique(snapshot.problems.map { it.id }, "case")
        unique(snapshot.planSteps.map { it.id }, "plan-step")
        unique(snapshot.activityEvents.map { it.id }, "activity-event")
        unique(snapshot.evidence.map { it.id }, "evidence")
        unique(snapshot.opportunities.map { it.id }, "opportunity")
        unique(snapshot.opportunities.map { it.problemId }, "opportunity problem")
        unique(snapshot.workflowRuns.map { it.id }, "workflow-run")
        unique(snapshot.workflowSteps.map { it.id }, "workflow-step")
        unique(snapshot.workflowEvents.map { it.id }, "workflow-event")
        unique(snapshot.workflowRuns.map { it.idempotencyKey }, "workflow idempotency")
        unique(snapshot.discoverySources.map { it.id }, "discovery source")
        unique(snapshot.proofAssets.map { it.id }, "proof asset")
        unique(snapshot.discoveryStrategies.map { it.id }, "discovery strategy")
        unique(snapshot.discoveryRuns.map { it.id }, "discovery run")
        unique(snapshot.sourceRuns.map { it.id }, "source run")
        unique(snapshot.discoveryDocuments.map { it.id }, "discovery document")
        unique(snapshot.organizations.map { it.id }, "organization")
        unique(snapshot.organizationSources.map { it.id }, "organization source")
        unique(snapshot.organizationSources.map { it.organizationId + "|" + it.url }, "organization source URL")
        unique(snapshot.organizationClaims.map { it.id }, "organization claim")
        unique(snapshot.organizationPeople.map { it.id }, "organization person")
        unique(snapshot.organizationPersonAliases.map { it.id }, "organization person alias")
        unique(snapshot.organizationPersonAliases.map { it.personId + "|" + it.aliasType + "|" + it.normalizedValue }, "person alias")
        unique(snapshot.organizationPersonIdentityDecisions.map { it.id }, "person identity decision")
        unique(snapshot.buyerRequirements.map { it.id }, "buyer requirement")
        unique(snapshot.buyerRequirementItems.map { it.id }, "buyer requirement line item")
        unique(snapshot.buyerRequirementEvidence.map { it.id }, "buyer requirement evidence link")
        unique(snapshot.buyerRequirementEvidence.map { it.requirementId + "|" + it.sourceId }, "buyer requirement evidence pair")
        unique(snapshot.supplierOffers.map { it.id }, "supplier offer")
        unique(snapshot.supplierOfferItems.map { it.id }, "supplier offer line item")
        unique(snapshot.supplierOfferEvidence.map { it.id }, "supplier offer evidence link")
        unique(snapshot.supplierOfferEvidence.map { it.offerId + "|" + it.sourceId }, "supplier offer evidence pair")
        unique(snapshot.sourcingReviews.map { it.id }, "sourcing review")
        unique(snapshot.businessActivityEvents.map { it.id }, "business activity event")
        unique(snapshot.products.map { it.id }, "product")
        unique(snapshot.products.mapNotNull { row -> row.skuKey?.let { row.organizationId + "|" + it } }, "company product SKU")
        unique(snapshot.productEvidence.map { it.id }, "product evidence link")
        unique(snapshot.productEvidence.map { it.productId + "|" + it.sourceId }, "product evidence pair")
        unique(snapshot.fitAssessments.map { it.id }, "fit assessment")
        unique(snapshot.fitAssessments.map { it.organizationId + "|" + it.proofAssetId }, "company/proof fit assessment")
        unique(snapshot.fitAssessmentEvidence.map { it.id }, "fit assessment evidence")
        unique(snapshot.fitAssessmentEvidence.map { it.assessmentId + "|" + it.organizationClaimId + "|" + it.proofClaimId }, "fit assessment evidence pair")
        unique(snapshot.fitAssessmentOverrides.map { it.id }, "fit assessment reviewer override")
        unique(snapshot.sourcingReviews.map { it.buyerRequirementId + "|" + it.supplierOfferId }, "sourcing review pair")
        require(snapshot.supplierOffers.all { it.organizationId in snapshot.organizations.map(OrganizationEntity::id) }) { "Supplier offer references a missing company." }
        require(snapshot.supplierOfferItems.all { it.offerId in snapshot.supplierOffers.map(SupplierOfferEntity::id) }) { "Supplier offer item references a missing offer." }
        require(snapshot.supplierOfferEvidence.all { link -> link.offerId in snapshot.supplierOffers.map(SupplierOfferEntity::id) && link.sourceId in snapshot.organizationSources.map(OrganizationSourceEntity::id) && snapshot.supplierOffers.first { it.id == link.offerId }.organizationId == snapshot.organizationSources.first { it.id == link.sourceId }.organizationId }) { "Supplier offer evidence link is invalid." }
        require(snapshot.sourcingReviews.all { it.buyerRequirementId in snapshot.buyerRequirements.map(BuyerRequirementEntity::id) && it.supplierOfferId in snapshot.supplierOffers.map(SupplierOfferEntity::id) && it.status in SourcingReviewStatus.ALL }) { "Sourcing review decision is invalid." }
        require(snapshot.businessActivityEvents.all { event ->
            event.id.isNotBlank() && event.organizationId.isNotBlank() && event.organizationId.length <= 128 &&
                event.organizationName.isNotBlank() && event.organizationName.length <= 200 &&
                event.entityType in BusinessActivityEntityType.ALL && event.entityId.isNotBlank() && event.entityId.length <= 128 &&
                event.entityLabel.isNotBlank() && event.entityLabel.length <= 300 && event.eventType in BusinessActivityAction.ALL &&
                (event.fromStatus == null || event.fromStatus.length <= 80) && (event.toStatus == null || event.toStatus.length <= 80) &&
                event.summary.isNotBlank() && event.summary.length <= 200 && event.details.length <= 2_000 && event.occurredAt >= 0
        }) { "Backup contains invalid business activity history." }
        require(snapshot.buyerRequirements.all { it.organizationId in snapshot.organizations.map(OrganizationEntity::id) }) { "Buyer requirement references a missing company." }
        require(snapshot.buyerRequirementItems.all { it.requirementId in snapshot.buyerRequirements.map(BuyerRequirementEntity::id) }) { "Buyer requirement line item references a missing requirement." }
        require(snapshot.buyerRequirementEvidence.all { link -> link.requirementId in snapshot.buyerRequirements.map(BuyerRequirementEntity::id) && link.sourceId in snapshot.organizationSources.map(OrganizationSourceEntity::id) && snapshot.buyerRequirements.first { it.id == link.requirementId }.organizationId == snapshot.organizationSources.first { it.id == link.sourceId }.organizationId }) { "Buyer requirement evidence link is invalid." }
        unique(snapshot.discoverySources.map { it.feedUrl.lowercase() }, "discovery feed URL")
        require(snapshot.discoverySources.all {
            it.adapterId == RssAtomFeedAdapter.ADAPTER_ID && it.name.isNotBlank() && it.name.length <= 100 &&
                it.id.isNotBlank() && it.id.length <= 128 && (it.lastCheckedAt == null || it.lastCheckedAt >= 0)
        }) { "Backup contains an invalid discovery source." }
        snapshot.discoverySources.forEach { RssAtomFeedAdapter.validateFeedUrl(it.feedUrl) }

        val proofAssets = snapshot.proofAssets.map { DiscoveryStrategyCodec.decodeAsset(it.payloadJson) }
        val strategies = snapshot.discoveryStrategies.map { DiscoveryStrategyCodec.decodeStrategy(it.payloadJson) }
        require(snapshot.proofAssets.all { row -> row.id.isNotBlank() && row.schemaVersion == 1 && row.kind.isNotBlank() && row.payloadJson.length <= 64_000 }) { "Backup contains an invalid proof asset." }
        require(snapshot.discoveryStrategies.all { row -> row.id.isNotBlank() && row.schemaVersion == 1 && row.payloadJson.length <= 128_000 }) { "Backup contains an invalid discovery strategy." }
        require(proofAssets.all { DiscoveryStrategyRules.validate(it).isEmpty() }) { "Backup contains an invalid proof asset payload." }
        require(snapshot.proofAssets.all { row ->
            val asset = proofAssets.firstOrNull { it.id == row.id }
            asset != null && asset.schemaVersion == row.schemaVersion && asset.kind.name == row.kind &&
                asset.createdAt == row.createdAt && asset.updatedAt == row.updatedAt
        }) { "Proof asset metadata does not match its payload." }
        require(strategies.all { strategy -> DiscoveryStrategyRules.validate(strategy, proofAssets).isEmpty() }) { "Backup contains an invalid discovery strategy payload." }
        require(snapshot.discoveryStrategies.all { row ->
            val strategy = strategies.firstOrNull { it.id == row.id }
            strategy != null && row.proofAssetId in snapshot.proofAssets.map { it.id } &&
                strategy.proofAssetId == row.proofAssetId && strategy.schemaVersion == row.schemaVersion &&
                strategy.createdAt == row.createdAt && strategy.updatedAt == row.updatedAt
        }) { "A discovery strategy is invalid or points to a missing proof asset." }
        val strategyIds = snapshot.discoveryStrategies.map { it.id }.toSet()
        require(snapshot.discoveryRuns.all { it.id.isNotBlank() && it.objective.isNotBlank() && it.objective.length <= 2000 && (it.strategyId == null || it.strategyId in strategyIds) && it.status in setOf(DiscoveryRunStatus.CREATED, DiscoveryRunStatus.RUNNING, DiscoveryRunStatus.COMPLETED, DiscoveryRunStatus.PARTIAL, DiscoveryRunStatus.FAILED, DiscoveryRunStatus.CANCELLED) }) { "Backup contains an invalid discovery run." }
        val discoveryRuns = snapshot.discoveryRuns.associateBy { it.id }
        require(snapshot.sourceRuns.all { it.id.isNotBlank() && it.discoveryRunId in discoveryRuns && it.sourceId.isNotBlank() && it.adapterId.isNotBlank() && it.resultCount >= 0 && it.status in setOf(SourceRunStatus.PENDING, SourceRunStatus.RUNNING, SourceRunStatus.SUCCEEDED, SourceRunStatus.FAILED, SourceRunStatus.SKIPPED, SourceRunStatus.CANCELLED) && (it.errorCode == null || it.errorCode.length <= 80) && (it.errorMessage == null || it.errorMessage.length <= 2000) }) { "Backup contains an invalid source run." }
        require(snapshot.discoveryDocuments.all { it.id.isNotBlank() && it.discoveryRunId in discoveryRuns && it.sourceId.isNotBlank() && it.sourceId.length <= 128 && it.sourceName.isNotBlank() && it.sourceName.length <= 200 && it.nativeId.length <= 4096 && it.title.length <= 300 && it.url.startsWith("https://") && it.url.length <= 2048 && it.summary.length <= 4000 && it.retrievedAt >= 0 && (it.publishedAt == null || it.publishedAt >= 0) }) { "Backup contains an invalid discovery document." }
        val organizationIds = snapshot.organizations.map { it.id }.toSet()
        val organizationSources = snapshot.organizationSources.associateBy { it.id }
        val peopleById = snapshot.organizationPeople.associateBy { it.id }
        require(snapshot.organizationPersonAliases.all { alias ->
            val person = peopleById[alias.personId]
            alias.id.isNotBlank() && person != null && alias.organizationId in organizationIds && person.organizationId == alias.organizationId && alias.aliasType in PersonAliasType.ALL && alias.value.isNotBlank() && alias.value.length <= 512 && alias.normalizedValue.isNotBlank() && alias.normalizedValue.length <= 512 && alias.provenanceKind in PersonAliasProvenance.ALL && ((alias.provenanceKind == PersonAliasProvenance.OPERATOR_ENTERED && alias.sourceId == null) || (alias.provenanceKind == PersonAliasProvenance.SOURCE_LINKED && (alias.sourceId == null || organizationSources[alias.sourceId]?.organizationId == alias.organizationId))) && (alias.note == null || alias.note.length <= 1000) && alias.createdAt >= 0
        }) { "Backup contains an invalid contact alias or provenance relationship." }
        require(snapshot.organizationPersonIdentityDecisions.all { decision ->
            val first = peopleById[decision.firstPersonId]; val second = peopleById[decision.secondPersonId]
            decision.id.isNotBlank() && decision.organizationId in organizationIds && first != null && second != null && first.organizationId == decision.organizationId && second.organizationId == decision.organizationId && decision.firstPersonId < decision.secondPersonId && decision.firstPersonId != decision.secondPersonId && decision.decision in PersonIdentityDecisionKind.ALL && (decision.rationale == null || decision.rationale.length <= 1000) && (decision.sourceId == null || organizationSources[decision.sourceId]?.organizationId == decision.organizationId) && decision.reviewedAt >= 0
        }) { "Backup contains invalid contact identity review history." }
        require(snapshot.organizationPeople.all { person ->
            person.id.isNotBlank() && person.organizationId in organizationIds && person.fullName.isNotBlank() && person.fullName.length <= 160 &&
                (person.role == null || person.role.length <= 160) && (person.email == null || (person.email.length <= 254 && Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(person.email))) &&
                (person.phone == null || person.phone.length <= 64) && (person.profileUrl == null || (person.profileUrl.startsWith("https://") && person.profileUrl.length <= 2048 && runCatching { java.net.URI(person.profileUrl).host?.let { it.equals("linkedin.com", true) || it.endsWith(".linkedin.com", true) } == true }.getOrDefault(false))) &&
                (person.notes == null || person.notes.length <= 2000) && person.createdAt >= 0 && person.updatedAt >= person.createdAt
        }) { "Backup contains an invalid organization contact or missing company relationship." }
        require(snapshot.organizations.all {
            it.id.isNotBlank() && it.canonicalName.isNotBlank() && it.canonicalName.length <= 200 &&
                (it.websiteUrl == null || (it.websiteUrl.startsWith("https://") && it.websiteUrl.length <= 2_048)) &&
                (it.domain == null || (it.domain.isNotBlank() && it.domain.length <= 253)) &&
                (it.country == null || it.country.length <= 120) && (it.city == null || it.city.length <= 120) &&
                (it.industry == null || it.industry.length <= 160) && (it.notes == null || it.notes.length <= 4_000) &&
                it.createdAt >= 0 && it.updatedAt >= it.createdAt
        }) { "Backup contains an invalid organization." }
        require(snapshot.organizationSources.all {
            it.id.isNotBlank() && it.organizationId in organizationIds && it.sourceKind in OrganizationSourceKind.ALL &&
                it.title.isNotBlank() && it.title.length <= 300 && it.url.startsWith("https://") &&
                it.url.length <= 2_048 && !it.url.contains("@") && it.excerpt.length <= 8_000 && it.capturedAt >= 0
        }) { "Backup contains an invalid organization source." }
        val productsById = snapshot.products.associateBy { it.id }
        require(snapshot.products.all { row ->
            val skuValid = if (row.skuCode == null) row.skuKey == null else
                row.skuCode.isNotBlank() && row.skuCode == row.skuCode.trim() && row.skuCode.length <= 80 &&
                    row.skuKey == row.skuCode.uppercase(java.util.Locale.ROOT)
            row.id.isNotBlank() && row.organizationId in organizationIds && skuValid &&
                (row.skuKey == null || row.skuKey.length <= 80) &&
                row.name.isNotBlank() && row.name.length <= 200 &&
                (row.description == null || row.description.length <= 4_000) &&
                (row.specification == null || row.specification.length <= 2_000) &&
                (row.material == null || row.material.length <= 120) &&
                (row.unit == null || row.unit.length <= 40) &&
                row.status in ProductStatus.ALL && row.createdAt >= 0 && row.updatedAt >= row.createdAt
        }) { "Backup contains an invalid product catalogue record." }
        require(snapshot.productEvidence.all { link ->
            val product = productsById[link.productId]
            val source = organizationSources[link.sourceId]
            link.id.isNotBlank() && product != null && source != null &&
                product.organizationId == source.organizationId && link.linkedAt >= 0
        }) { "Backup contains a product evidence link with a missing or cross-company relationship." }
        require(snapshot.organizationClaims.all {
            val source = organizationSources[it.sourceId]
            it.id.isNotBlank() && it.organizationId in organizationIds && source != null &&
                source.organizationId == it.organizationId && it.field.isNotBlank() && it.field.length <= 80 &&
                it.statement.isNotBlank() && it.statement.length <= 2_000 && it.reviewState in OrganizationClaimState.ALL &&
                (it.reviewNote == null || it.reviewNote.length <= 1_000) &&
                ((it.reviewState == OrganizationClaimState.UNREVIEWED && it.reviewedAt == null) ||
                    (it.reviewState != OrganizationClaimState.UNREVIEWED && it.reviewedAt != null && it.reviewedAt >= 0)) &&
                it.createdAt >= 0 && it.updatedAt >= it.createdAt
        }) { "Backup contains an invalid organization claim or missing source relationship." }
        val evidenceIds = snapshot.evidence.map { it.id }.toSet()
        require(proofAssets.flatMap { it.claims }.flatMap { it.evidenceIds }.all { it in evidenceIds }) {
            "A proof claim points to a missing evidence record."
        }

        val fitAssessmentsById = snapshot.fitAssessments.associateBy { it.id }
        val fitProofAssets = proofAssets.associateBy { it.id }
        val fitCompanyClaims = snapshot.organizationClaims.associateBy { it.id }
        require(snapshot.fitAssessments.all { row ->
            val asset = fitProofAssets[row.proofAssetId]
            val saved = row.computedSnapshotJson?.let { value ->
                runCatching { FitAssessmentSnapshotCodec.decode(value) }.getOrNull()
            }
            row.id.isNotBlank() && row.organizationId in organizationIds && asset != null &&
                row.computedOutcome in com.yusufculcu.trader.domain.FitAssessmentOutcome.values().map { it.name } &&
                row.computedSnapshotJson != null && row.computedSnapshotJson.length <= 1_000_000 &&
                row.evaluatedAt >= 0 && row.createdAt >= 0 && row.updatedAt >= row.createdAt &&
                row.updatedAt >= row.evaluatedAt && saved != null &&
                saved.organizationId == row.organizationId && saved.proofAssetId == row.proofAssetId &&
                saved.evaluatedAt == row.evaluatedAt && saved.outcome.name == row.computedOutcome
        }) { "Backup contains an invalid fit assessment or computed snapshot." }
        require(snapshot.fitAssessmentEvidence.all { link ->
            val assessment = fitAssessmentsById[link.assessmentId]
            val claim = fitCompanyClaims[link.organizationClaimId]
            val relationship = runCatching {
                com.yusufculcu.trader.domain.FitEvidenceRelationship.valueOf(link.relationship)
            }.getOrNull()
            link.id.isNotBlank() && assessment != null && claim != null &&
                claim.organizationId == assessment.organizationId && link.proofClaimId.isNotBlank() &&
                relationship != null &&
                (relationship == com.yusufculcu.trader.domain.FitEvidenceRelationship.UNKNOWN || link.rationale.isNotBlank()) &&
                link.rationale.length <= 1_000 && link.createdAt >= 0
        }) { "Backup contains a fit assessment evidence link with an invalid or cross-company relationship." }
        require(snapshot.fitAssessments.all { row ->
            val saved = row.computedSnapshotJson?.let { value ->
                runCatching { FitAssessmentSnapshotCodec.decode(value) }.getOrNull()
            } ?: return@all false
            val components = saved.components
            val componentIds = components.map { it.proofClaimId }
            val componentOutcomesValid = components.all { component ->
                val expected = when {
                    component.supportingEvidence.isNotEmpty() && component.contradictingEvidence.isNotEmpty() ->
                        com.yusufculcu.trader.domain.FitComponentOutcome.CONFLICTED
                    component.contradictingEvidence.isNotEmpty() ->
                        com.yusufculcu.trader.domain.FitComponentOutcome.CONTRADICTED
                    component.supportingEvidence.isNotEmpty() ->
                        com.yusufculcu.trader.domain.FitComponentOutcome.SUPPORTED
                    else -> com.yusufculcu.trader.domain.FitComponentOutcome.UNKNOWN
                }
                component.outcome == expected &&
                    component.supportingEvidence.all { it.proofClaimId == component.proofClaimId && it.effectiveState == com.yusufculcu.trader.domain.FitEvidenceFindingState.SUPPORTS } &&
                    component.contradictingEvidence.all { it.proofClaimId == component.proofClaimId && it.effectiveState == com.yusufculcu.trader.domain.FitEvidenceFindingState.CONTRADICTS } &&
                    component.unknownEvidence.all { it.proofClaimId == component.proofClaimId && it.effectiveState == com.yusufculcu.trader.domain.FitEvidenceFindingState.UNKNOWN }
            }
            val counts = com.yusufculcu.trader.domain.FitAssessmentCounts(
                supported = components.count { it.outcome == com.yusufculcu.trader.domain.FitComponentOutcome.SUPPORTED },
                contradicted = components.count { it.outcome == com.yusufculcu.trader.domain.FitComponentOutcome.CONTRADICTED },
                conflicted = components.count { it.outcome == com.yusufculcu.trader.domain.FitComponentOutcome.CONFLICTED },
                unknown = components.count { it.outcome == com.yusufculcu.trader.domain.FitComponentOutcome.UNKNOWN }
            )
            val outcome = when {
                counts.conflicted > 0 -> com.yusufculcu.trader.domain.FitAssessmentOutcome.CONFLICTED
                counts.contradicted > 0 -> com.yusufculcu.trader.domain.FitAssessmentOutcome.CONTRADICTED
                counts.unknown == 0 && counts.supported == components.size -> com.yusufculcu.trader.domain.FitAssessmentOutcome.SUPPORTED
                counts.supported > 0 -> com.yusufculcu.trader.domain.FitAssessmentOutcome.PARTIAL
                else -> com.yusufculcu.trader.domain.FitAssessmentOutcome.UNKNOWN
            }
            components.isNotEmpty() && componentIds.all { it.isNotBlank() } &&
                componentIds.size == componentIds.toSet().size && componentOutcomesValid &&
                saved.counts == counts && saved.outcome == outcome
        }) { "Backup contains a structurally inconsistent computed fit assessment snapshot." }
        require(snapshot.fitAssessmentOverrides.all { row ->
            row.id.isNotBlank() && row.assessmentId in fitAssessmentsById &&
                row.decision in com.yusufculcu.trader.domain.FitAssessmentOverrideDecision.values().map { it.name } &&
                row.rationale.isNotBlank() && row.rationale.length <= 1_000 &&
                (row.reviewerLabel == null || row.reviewerLabel.length <= 120) &&
                row.reviewedAt >= fitAssessmentsById.getValue(row.assessmentId).createdAt
        }) { "Backup contains invalid fit assessment reviewer history." }

        val problems = snapshot.problems.map { it.id }.toSet()
        val runs = snapshot.workflowRuns.associateBy { it.id }
        val steps = snapshot.workflowSteps.associateBy { it.id }
        require(snapshot.planSteps.all { it.problemId in problems }) { "A plan step points to a missing case." }
        require(snapshot.activityEvents.all { it.problemId in problems }) { "An activity event points to a missing case." }
        require(snapshot.evidence.all { it.problemId in problems }) { "An evidence record points to a missing case." }
        require(snapshot.opportunities.all { it.problemId in problems }) { "An opportunity points to a missing case." }
        require(snapshot.opportunities.all {
            OpportunityRules.isValidLane(it.lane) && OpportunityRules.isValidStage(it.stage) && it.opportunityName.isNotBlank()
        }) { "An opportunity contains an unsupported lane, stage or missing name." }
        require(snapshot.workflowRuns.all { it.problemId in problems }) { "A workflow points to a missing case." }
        require(snapshot.workflowSteps.all { it.workflowRunId in runs }) { "A workflow step points to a missing run." }
        require(snapshot.workflowEvents.all { event ->
            val run = runs[event.workflowRunId]
            run != null && (event.stepId == null || steps[event.stepId]?.workflowRunId == run.id)
        }) { "A workflow event points to a missing run or unrelated step." }

        unique(snapshot.suzekEntities.map { it.id }, "suzek suzekEntities")
        unique(snapshot.suzekEntityRoles.map { it.id }, "suzek suzekEntityRoles")
        unique(snapshot.suzekObservations.map { it.id }, "suzek suzekObservations")
        unique(snapshot.suzekClaims.map { it.id }, "suzek suzekClaims")
        unique(snapshot.suzekRelationships.map { it.id }, "suzek suzekRelationships")
        unique(snapshot.suzekNeeds.map { it.id }, "suzek suzekNeeds")
        unique(snapshot.suzekCapabilities.map { it.id }, "suzek suzekCapabilities")
        unique(snapshot.suzekOffers.map { it.id }, "suzek suzekOffers")
        unique(snapshot.suzekMatches.map { it.id }, "suzek suzekMatches")
        unique(snapshot.suzekMatchDecisions.map { it.id }, "suzek suzekMatchDecisions")
        unique(snapshot.suzekOpportunities.map { it.id }, "suzek suzekOpportunities")
        unique(snapshot.suzekIntroductions.map { it.id }, "suzek suzekIntroductions")
        unique(snapshot.suzekDeals.map { it.id }, "suzek suzekDeals")
        unique(snapshot.suzekFeeAgreements.map { it.id }, "suzek suzekFeeAgreements")
        unique(snapshot.suzekCommissionEvents.map { it.id }, "suzek suzekCommissionEvents")
        unique(snapshot.suzekAgentMessages.map { it.id }, "suzek suzekAgentMessages")
        unique(snapshot.suzekGraphEvents.map { it.id }, "suzek suzekGraphEvents")
        unique(snapshot.suzekSourceInstances.map { it.id }, "suzek suzekSourceInstances")
        unique(snapshot.suzekMissingSideTasks.map { it.id }, "suzek suzekMissingSideTasks")
        val suzekEntityIds = snapshot.suzekEntities.map { it.id }.toSet()
        val suzekObservationIds = snapshot.suzekObservations.map { it.id }.toSet()
        val suzekNeedIds = snapshot.suzekNeeds.map { it.id }.toSet()
        val suzekCapabilityIds = snapshot.suzekCapabilities.map { it.id }.toSet()
        val suzekMatchIds = snapshot.suzekMatches.map { it.id }.toSet()
        val suzekOpportunityIds = snapshot.suzekOpportunities.map { it.id }.toSet()
        val suzekDealIds = snapshot.suzekDeals.map { it.id }.toSet()
        val suzekFeeIds = snapshot.suzekFeeAgreements.map { it.id }.toSet()
        require(snapshot.suzekEntities.all { it.id.isNotBlank() && it.displayName.isNotBlank() && it.sourcePosition in com.yusufculcu.trader.domain.SuzekSourcePosition.ALL }) { "Backup contains an invalid SUZEK entity." }
        require(snapshot.suzekEntityRoles.all { it.entityId in suzekEntityIds && (it.contextEntityId == null || it.contextEntityId in suzekEntityIds) }) { "Backup contains a SUZEK role with a missing entity." }
        require(snapshot.suzekClaims.all { it.subjectEntityId in suzekEntityIds && (it.observationId == null || it.observationId in suzekObservationIds) && it.claimClass in com.yusufculcu.trader.domain.SuzekClaimClass.ALL }) { "Backup contains an invalid SUZEK claim." }
        require(snapshot.suzekRelationships.all { it.fromEntityId in suzekEntityIds && it.toEntityId in suzekEntityIds }) { "Backup contains a SUZEK relationship with a missing entity." }
        require(snapshot.suzekNeeds.all { it.ownerEntityId in suzekEntityIds && it.domain in com.yusufculcu.trader.domain.SuzekDomainKind.ALL && (it.sourceObservationId == null || it.sourceObservationId in suzekObservationIds) }) { "Backup contains an invalid SUZEK need." }
        require(snapshot.suzekCapabilities.all { it.providerEntityId in suzekEntityIds && it.domain in com.yusufculcu.trader.domain.SuzekDomainKind.ALL && (it.sourceObservationId == null || it.sourceObservationId in suzekObservationIds) }) { "Backup contains an invalid SUZEK capability." }
        require(snapshot.suzekOffers.all { it.providerEntityId in suzekEntityIds && (it.capabilityId == null || it.capabilityId in suzekCapabilityIds) && (it.needId == null || it.needId in suzekNeedIds) }) { "Backup contains an invalid SUZEK offer." }
        require(snapshot.suzekMatches.all { it.needId in suzekNeedIds && (it.capabilityId == null || it.capabilityId in suzekCapabilityIds) && it.state in com.yusufculcu.trader.domain.SuzekMatchState.ALL }) { "Backup contains an invalid SUZEK match." }
        require(snapshot.suzekMatchDecisions.all { it.matchId in suzekMatchIds }) { "Backup contains a SUZEK match decision with a missing match." }
        require(snapshot.suzekOpportunities.all { it.matchId in suzekMatchIds && it.demandEntityId in suzekEntityIds && it.supplyEntityId in suzekEntityIds && it.stage in com.yusufculcu.trader.domain.SuzekPipelineStage.ALL }) { "Backup contains an invalid SUZEK opportunity." }
        require(snapshot.suzekIntroductions.all { it.opportunityId in suzekOpportunityIds && it.demandEntityId in suzekEntityIds && it.supplyEntityId in suzekEntityIds && it.status in com.yusufculcu.trader.domain.SuzekIntroductionStatus.ALL }) { "Backup contains an invalid SUZEK introduction." }
        require(snapshot.suzekDeals.all { it.opportunityId in suzekOpportunityIds && it.demandEntityId in suzekEntityIds && it.supplyEntityId in suzekEntityIds }) { "Backup contains an invalid SUZEK deal." }
        require(snapshot.suzekFeeAgreements.all { it.payerEntityId in suzekEntityIds && (it.opportunityId == null || it.opportunityId in suzekOpportunityIds) && (it.dealId == null || it.dealId in suzekDealIds) }) { "Backup contains an invalid SUZEK fee agreement." }
        require(snapshot.suzekCommissionEvents.all { it.feeAgreementId in suzekFeeIds && it.dealId in suzekDealIds && it.state in com.yusufculcu.trader.domain.SuzekCommissionState.ALL }) { "Backup contains an invalid SUZEK commission event." }
        unique(snapshot.suzekAgentMessages.map { it.idempotencyKey }, "suzek agent message idempotency")
        unique(snapshot.suzekCommissionEvents.map { it.idempotencyKey }, "suzek commission idempotency")
        unique(snapshot.suzekIntroductions.map { it.attributionKey }, "suzek introduction attribution")
        unique(snapshot.suzekSourceInstances.map { it.sourceKey }, "suzek source key")
        requireUniquePositions(snapshot.planSteps.map { it.problemId to it.position }, "plan-step")
        requireUniquePositions(snapshot.workflowSteps.map { it.workflowRunId to it.position }, "workflow-step")
    }

    private fun requireUniquePositions(values: List<Pair<String, Int>>, label: String) {
        require(values.size == values.toSet().size) { "Backup contains duplicate $label positions." }
    }

    private fun <T> jsonArray(values: List<T>, encode: (T) -> JSONObject): JSONArray =
        JSONArray().apply { values.forEach { put(encode(it)) } }

    private fun <T> decodeArray(root: JSONObject, key: String, decode: (JSONObject) -> T): List<T> {
        val array = root.getJSONArray(key)
        require(array.length() <= MAX_ROWS) { "Backup contains too many $key records." }
        return List(array.length()) { index -> decode(array.getJSONObject(index)) }
    }

    private fun encodeProblem(row: ProblemEntity) = json(
        "id" to row.id, "title" to row.title, "description" to row.description,
        "desiredOutcome" to row.desiredOutcome, "constraintsText" to row.constraintsText,
        "category" to row.category, "status" to row.status, "inputKind" to row.inputKind,
        "originalContent" to row.originalContent, "sourceUri" to row.sourceUri,
        "outcomeNote" to row.outcomeNote, "createdAt" to row.createdAt,
        "updatedAt" to row.updatedAt, "archivedAt" to row.archivedAt
    )

    private fun decodeProblem(o: JSONObject) = ProblemEntity(
        id = o.getString("id"), title = o.getString("title"), description = o.getString("description"),
        desiredOutcome = o.getString("desiredOutcome"), constraintsText = o.getString("constraintsText"),
        category = o.getString("category"), status = o.getString("status"), inputKind = o.getString("inputKind"),
        originalContent = o.getString("originalContent"), sourceUri = o.stringOrNull("sourceUri"),
        outcomeNote = o.getString("outcomeNote"), createdAt = o.getLong("createdAt"),
        updatedAt = o.getLong("updatedAt"), archivedAt = o.longOrNull("archivedAt")
    )

    private fun encodePlanStep(row: PlanStepEntity) = json(
        "id" to row.id, "problemId" to row.problemId, "title" to row.title,
        "rationale" to row.rationale, "requiredCapability" to row.requiredCapability,
        "expectedResult" to row.expectedResult, "status" to row.status,
        "position" to row.position, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt
    )

    private fun decodePlanStep(o: JSONObject) = PlanStepEntity(
        id = o.getString("id"), problemId = o.getString("problemId"), title = o.getString("title"),
        rationale = o.getString("rationale"), requiredCapability = o.getString("requiredCapability"),
        expectedResult = o.getString("expectedResult"), status = o.getString("status"),
        position = o.getInt("position"), createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt")
    )

    private fun encodeActivity(row: ActivityEventEntity) = json(
        "id" to row.id, "problemId" to row.problemId, "eventType" to row.eventType,
        "summary" to row.summary, "details" to row.details, "occurredAt" to row.occurredAt
    )

    private fun decodeActivity(o: JSONObject) = ActivityEventEntity(
        id = o.getString("id"), problemId = o.getString("problemId"), eventType = o.getString("eventType"),
        summary = o.getString("summary"), details = o.getString("details"), occurredAt = o.getLong("occurredAt")
    )

    private fun encodeEvidence(row: EvidenceEntity) = json(
        "id" to row.id, "problemId" to row.problemId, "title" to row.title, "content" to row.content,
        "sourceUri" to row.sourceUri, "sourceKind" to row.sourceKind,
        "verificationState" to row.verificationState, "capturedAt" to row.capturedAt
    )

    private fun decodeEvidence(o: JSONObject) = EvidenceEntity(
        id = o.getString("id"), problemId = o.getString("problemId"), title = o.getString("title"),
        content = o.getString("content"), sourceUri = o.stringOrNull("sourceUri"),
        sourceKind = o.getString("sourceKind"), verificationState = o.getString("verificationState"),
        capturedAt = o.getLong("capturedAt")
    )

    private fun encodeOpportunity(row: OpportunityEntity) = json(
        "id" to row.id, "problemId" to row.problemId, "lane" to row.lane,
        "organizationName" to row.organizationName, "opportunityName" to row.opportunityName,
        "contactName" to row.contactName, "contactRoute" to row.contactRoute, "fitNotes" to row.fitNotes,
        "stage" to row.stage, "nextAction" to row.nextAction, "followUpAt" to row.followUpAt,
        "createdAt" to row.createdAt, "updatedAt" to row.updatedAt
    )

    private fun decodeOpportunity(o: JSONObject) = OpportunityEntity(
        id = o.getString("id"), problemId = o.getString("problemId"), lane = o.getString("lane"),
        organizationName = o.getString("organizationName"), opportunityName = o.getString("opportunityName"),
        contactName = o.getString("contactName"), contactRoute = o.getString("contactRoute"),
        fitNotes = o.getString("fitNotes"), stage = o.getString("stage"), nextAction = o.getString("nextAction"),
        followUpAt = o.longOrNull("followUpAt"), createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt")
    )

    private fun encodeWorkflowRun(row: WorkflowRunEntity) = json(
        "id" to row.id, "problemId" to row.problemId, "title" to row.title, "status" to row.status,
        "idempotencyKey" to row.idempotencyKey, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt,
        "startedAt" to row.startedAt, "finishedAt" to row.finishedAt, "lastError" to row.lastError
    )

    private fun decodeWorkflowRun(o: JSONObject) = WorkflowRunEntity(
        id = o.getString("id"), problemId = o.getString("problemId"), title = o.getString("title"),
        status = o.getString("status"), idempotencyKey = o.getString("idempotencyKey"),
        createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"),
        startedAt = o.longOrNull("startedAt"), finishedAt = o.longOrNull("finishedAt"),
        lastError = o.stringOrNull("lastError")
    )

    private fun encodeWorkflowStep(row: WorkflowStepEntity) = json(
        "id" to row.id, "workflowRunId" to row.workflowRunId, "title" to row.title,
        "capabilityId" to row.capabilityId, "inputJson" to row.inputJson,
        "expectedPostcondition" to row.expectedPostcondition, "status" to row.status,
        "position" to row.position, "retrySafe" to row.retrySafe, "requiresApproval" to row.requiresApproval,
        "payloadHash" to row.payloadHash, "approvedPayloadHash" to row.approvedPayloadHash,
        "approvedAt" to row.approvedAt, "attemptCount" to row.attemptCount, "lastError" to row.lastError,
        "createdAt" to row.createdAt, "updatedAt" to row.updatedAt,
        "startedAt" to row.startedAt, "finishedAt" to row.finishedAt
    )

    private fun decodeWorkflowStep(o: JSONObject) = WorkflowStepEntity(
        id = o.getString("id"), workflowRunId = o.getString("workflowRunId"), title = o.getString("title"),
        capabilityId = o.getString("capabilityId"), inputJson = o.getString("inputJson"),
        expectedPostcondition = o.getString("expectedPostcondition"), status = o.getString("status"),
        position = o.getInt("position"), retrySafe = o.getBoolean("retrySafe"),
        requiresApproval = o.getBoolean("requiresApproval"), payloadHash = o.getString("payloadHash"),
        approvedPayloadHash = o.stringOrNull("approvedPayloadHash"), approvedAt = o.longOrNull("approvedAt"),
        attemptCount = o.getInt("attemptCount"), lastError = o.stringOrNull("lastError"),
        createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"),
        startedAt = o.longOrNull("startedAt"), finishedAt = o.longOrNull("finishedAt")
    )

    private fun encodeWorkflowEvent(row: WorkflowEventEntity) = json(
        "id" to row.id, "workflowRunId" to row.workflowRunId, "stepId" to row.stepId,
        "eventType" to row.eventType, "fromStatus" to row.fromStatus, "toStatus" to row.toStatus,
        "summary" to row.summary, "details" to row.details, "occurredAt" to row.occurredAt
    )

    private fun decodeWorkflowEvent(o: JSONObject) = WorkflowEventEntity(
        id = o.getString("id"), workflowRunId = o.getString("workflowRunId"), stepId = o.stringOrNull("stepId"),
        eventType = o.getString("eventType"), fromStatus = o.stringOrNull("fromStatus"),
        toStatus = o.stringOrNull("toStatus"), summary = o.getString("summary"),
        details = o.getString("details"), occurredAt = o.getLong("occurredAt")
    )

    private fun encodeProofAsset(row: ProofAssetEntity) = json(
        "id" to row.id, "schemaVersion" to row.schemaVersion, "kind" to row.kind,
        "payloadJson" to row.payloadJson, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt
    )

    private fun decodeProofAsset(o: JSONObject) = ProofAssetEntity(
        id = o.getString("id"), schemaVersion = o.getInt("schemaVersion"), kind = o.getString("kind"),
        payloadJson = o.getString("payloadJson"), createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt")
    )

    private fun encodeDiscoveryRun(row: DiscoveryRunEntity) = json(
        "id" to row.id, "strategyId" to row.strategyId, "objective" to row.objective, "status" to row.status,
        "createdAt" to row.createdAt, "startedAt" to row.startedAt, "finishedAt" to row.finishedAt,
        "cancellationRequestedAt" to row.cancellationRequestedAt, "lastError" to row.lastError
    )
    private fun decodeDiscoveryRun(o: JSONObject) = DiscoveryRunEntity(
        id = o.getString("id"), strategyId = o.stringOrNull("strategyId"), objective = o.getString("objective"), status = o.getString("status"),
        createdAt = o.getLong("createdAt"), startedAt = o.longOrNull("startedAt"), finishedAt = o.longOrNull("finishedAt"),
        cancellationRequestedAt = o.longOrNull("cancellationRequestedAt"), lastError = o.stringOrNull("lastError")
    )
    private fun encodeDiscoveryDocument(row: DiscoveryDocumentEntity) = json("id" to row.id, "discoveryRunId" to row.discoveryRunId, "sourceId" to row.sourceId, "sourceName" to row.sourceName, "nativeId" to row.nativeId, "title" to row.title, "url" to row.url, "summary" to row.summary, "publishedAt" to row.publishedAt, "retrievedAt" to row.retrievedAt)
    private fun decodeDiscoveryDocument(o: JSONObject) = DiscoveryDocumentEntity(o.getString("id"), o.getString("discoveryRunId"), o.getString("sourceId"), o.getString("sourceName"), o.getString("nativeId"), o.getString("title"), o.getString("url"), o.getString("summary"), o.longOrNull("publishedAt"), o.getLong("retrievedAt"))

    private fun encodeOrganization(row: OrganizationEntity) = json(
        "id" to row.id, "canonicalName" to row.canonicalName, "websiteUrl" to row.websiteUrl,
        "domain" to row.domain, "country" to row.country, "city" to row.city, "industry" to row.industry,
        "notes" to row.notes, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt
    )
    private fun decodeOrganization(o: JSONObject) = OrganizationEntity(
        id = o.getString("id"), canonicalName = o.getString("canonicalName"),
        websiteUrl = o.stringOrNull("websiteUrl"), domain = o.stringOrNull("domain"),
        country = o.stringOrNull("country"), city = o.stringOrNull("city"),
        industry = o.stringOrNull("industry"), notes = o.stringOrNull("notes"),
        createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt")
    )
    private fun encodeOrganizationSource(row: OrganizationSourceEntity) = json(
        "id" to row.id, "organizationId" to row.organizationId, "sourceKind" to row.sourceKind,
        "title" to row.title, "url" to row.url, "excerpt" to row.excerpt, "capturedAt" to row.capturedAt
    )
    private fun decodeOrganizationSource(o: JSONObject) = OrganizationSourceEntity(
        id = o.getString("id"), organizationId = o.getString("organizationId"),
        sourceKind = o.getString("sourceKind"), title = o.getString("title"),
        url = o.getString("url"), excerpt = o.getString("excerpt"), capturedAt = o.getLong("capturedAt")
    )
    private fun encodeOrganizationClaim(row: OrganizationClaimEntity) = json(
        "id" to row.id, "organizationId" to row.organizationId, "sourceId" to row.sourceId,
        "field" to row.field, "statement" to row.statement, "reviewState" to row.reviewState,
        "reviewNote" to row.reviewNote, "reviewedAt" to row.reviewedAt,
        "createdAt" to row.createdAt, "updatedAt" to row.updatedAt
    )
    private fun decodeOrganizationClaim(o: JSONObject) = OrganizationClaimEntity(
        id = o.getString("id"), organizationId = o.getString("organizationId"),
        sourceId = o.getString("sourceId"), field = o.getString("field"),
        statement = o.getString("statement"), reviewState = o.getString("reviewState"),
        reviewNote = o.stringOrNull("reviewNote"), reviewedAt = o.longOrNull("reviewedAt"),
        createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt")
    )

    private fun encodeSupplierOffer(row: SupplierOfferEntity) = json("id" to row.id, "organizationId" to row.organizationId, "title" to row.title, "description" to row.description, "status" to row.status, "currency" to row.currency, "originCountry" to row.originCountry, "originCity" to row.originCity, "notes" to row.notes, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt, "deletedAt" to row.deletedAt)
    private fun decodeSupplierOffer(o: JSONObject) = SupplierOfferEntity(o.getString("id"), o.getString("organizationId"), o.getString("title"), o.stringOrNull("description"), o.getString("status"), o.stringOrNull("currency"), o.stringOrNull("originCountry"), o.stringOrNull("originCity"), o.stringOrNull("notes"), o.getLong("createdAt"), o.getLong("updatedAt"), o.longOrNull("deletedAt"))
    private fun encodeSupplierOfferItem(row: SupplierOfferLineItemEntity) = json("id" to row.id, "offerId" to row.offerId, "productName" to row.productName, "specification" to row.specification, "material" to row.material, "quantityAvailable" to row.quantityAvailable, "quantityUnit" to row.quantityUnit, "minimumOrderQuantity" to row.minimumOrderQuantity, "unitPriceMinorUnits" to row.unitPriceMinorUnits, "currency" to row.currency, "leadTimeDays" to row.leadTimeDays, "createdAt" to row.createdAt)
    private fun decodeSupplierOfferItem(o: JSONObject) = SupplierOfferLineItemEntity(o.getString("id"), o.getString("offerId"), o.getString("productName"), o.stringOrNull("specification"), o.stringOrNull("material"), o.stringOrNull("quantityAvailable"), o.stringOrNull("quantityUnit"), o.stringOrNull("minimumOrderQuantity"), o.longOrNull("unitPriceMinorUnits"), o.stringOrNull("currency"), o.optInt("leadTimeDays").takeIf { !o.isNull("leadTimeDays") }, o.getLong("createdAt"))
    private fun encodeSupplierOfferEvidence(row: SupplierOfferEvidenceEntity) = json("id" to row.id, "offerId" to row.offerId, "sourceId" to row.sourceId, "linkedAt" to row.linkedAt)
    private fun decodeSupplierOfferEvidence(o: JSONObject) = SupplierOfferEvidenceEntity(o.getString("id"), o.getString("offerId"), o.getString("sourceId"), o.getLong("linkedAt"))
    private fun encodeSourcingReview(row: SourcingReviewEntity) = json("id" to row.id, "buyerRequirementId" to row.buyerRequirementId, "supplierOfferId" to row.supplierOfferId, "status" to row.status, "rationale" to row.rationale, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt)
    private fun decodeSourcingReview(o: JSONObject) = SourcingReviewEntity(o.getString("id"), o.getString("buyerRequirementId"), o.getString("supplierOfferId"), o.getString("status"), o.stringOrNull("rationale"), o.getLong("createdAt"), o.getLong("updatedAt"))

    private fun encodeProduct(row: ProductEntity) = json(
        "id" to row.id, "organizationId" to row.organizationId, "skuCode" to row.skuCode,
        "skuKey" to row.skuKey, "name" to row.name, "description" to row.description,
        "specification" to row.specification, "material" to row.material, "unit" to row.unit,
        "status" to row.status, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt
    )
    private fun decodeProduct(o: JSONObject) = ProductEntity(
        id = o.getString("id"), organizationId = o.getString("organizationId"),
        skuCode = o.stringOrNull("skuCode"), skuKey = o.stringOrNull("skuKey"),
        name = o.getString("name"), description = o.stringOrNull("description"),
        specification = o.stringOrNull("specification"), material = o.stringOrNull("material"),
        unit = o.stringOrNull("unit"), status = o.getString("status"),
        createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt")
    )
    private fun encodeProductEvidence(row: ProductEvidenceEntity) = json(
        "id" to row.id, "productId" to row.productId, "sourceId" to row.sourceId, "linkedAt" to row.linkedAt
    )
    private fun decodeProductEvidence(o: JSONObject) = ProductEvidenceEntity(
        id = o.getString("id"), productId = o.getString("productId"),
        sourceId = o.getString("sourceId"), linkedAt = o.getLong("linkedAt")
    )

    private fun encodeFitAssessment(row: FitAssessmentEntity) = json(
        "id" to row.id, "organizationId" to row.organizationId, "proofAssetId" to row.proofAssetId,
        "computedOutcome" to row.computedOutcome, "computedSnapshotJson" to row.computedSnapshotJson,
        "evaluatedAt" to row.evaluatedAt, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt
    )
    private fun decodeFitAssessment(o: JSONObject) = FitAssessmentEntity(
        id = o.getString("id"), organizationId = o.getString("organizationId"),
        proofAssetId = o.getString("proofAssetId"), computedOutcome = o.getString("computedOutcome"),
        computedSnapshotJson = o.stringOrNull("computedSnapshotJson"), evaluatedAt = o.getLong("evaluatedAt"),
        createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt")
    )
    private fun encodeFitAssessmentEvidence(row: FitAssessmentEvidenceEntity) = json(
        "id" to row.id, "assessmentId" to row.assessmentId, "organizationClaimId" to row.organizationClaimId,
        "proofClaimId" to row.proofClaimId, "relationship" to row.relationship, "rationale" to row.rationale,
        "createdAt" to row.createdAt
    )
    private fun decodeFitAssessmentEvidence(o: JSONObject) = FitAssessmentEvidenceEntity(
        id = o.getString("id"), assessmentId = o.getString("assessmentId"),
        organizationClaimId = o.getString("organizationClaimId"), proofClaimId = o.getString("proofClaimId"),
        relationship = o.getString("relationship"), rationale = o.getString("rationale"),
        createdAt = o.getLong("createdAt")
    )
    private fun encodeFitAssessmentOverride(row: FitAssessmentOverrideEntity) = json(
        "id" to row.id, "assessmentId" to row.assessmentId, "decision" to row.decision,
        "rationale" to row.rationale, "reviewerLabel" to row.reviewerLabel, "reviewedAt" to row.reviewedAt
    )
    private fun decodeFitAssessmentOverride(o: JSONObject) = FitAssessmentOverrideEntity(
        id = o.getString("id"), assessmentId = o.getString("assessmentId"), decision = o.getString("decision"),
        rationale = o.getString("rationale"), reviewerLabel = o.stringOrNull("reviewerLabel"),
        reviewedAt = o.getLong("reviewedAt")
    )

    private fun encodeBusinessActivity(row: BusinessActivityEntity) = json(
        "id" to row.id, "organizationId" to row.organizationId, "organizationName" to row.organizationName,
        "entityType" to row.entityType, "entityId" to row.entityId, "entityLabel" to row.entityLabel,
        "eventType" to row.eventType, "fromStatus" to row.fromStatus, "toStatus" to row.toStatus,
        "summary" to row.summary, "details" to row.details, "occurredAt" to row.occurredAt
    )

    private fun decodeBusinessActivity(o: JSONObject) = BusinessActivityEntity(
        id = o.getString("id"), organizationId = o.getString("organizationId"),
        organizationName = o.getString("organizationName"), entityType = o.getString("entityType"),
        entityId = o.getString("entityId"), entityLabel = o.getString("entityLabel"),
        eventType = o.getString("eventType"), fromStatus = o.stringOrNull("fromStatus"),
        toStatus = o.stringOrNull("toStatus"), summary = o.getString("summary"),
        details = o.getString("details"), occurredAt = o.getLong("occurredAt")
    )

    private fun encodeBuyerRequirement(row: BuyerRequirementEntity) = json("id" to row.id, "organizationId" to row.organizationId, "title" to row.title, "description" to row.description, "status" to row.status, "destinationCountry" to row.destinationCountry, "destinationCity" to row.destinationCity, "requiredByText" to row.requiredByText, "currency" to row.currency, "budgetMinorUnits" to row.budgetMinorUnits, "notes" to row.notes, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt, "deletedAt" to row.deletedAt)
    private fun decodeBuyerRequirement(o: JSONObject) = BuyerRequirementEntity(o.getString("id"),o.getString("organizationId"),o.getString("title"),o.stringOrNull("description"),o.getString("status"),o.stringOrNull("destinationCountry"),o.stringOrNull("destinationCity"),o.stringOrNull("requiredByText"),o.stringOrNull("currency"),o.longOrNull("budgetMinorUnits"),o.stringOrNull("notes"),o.getLong("createdAt"),o.getLong("updatedAt"),o.longOrNull("deletedAt"))
    private fun encodeBuyerRequirementItem(row: BuyerRequirementLineItemEntity) = json("id" to row.id, "requirementId" to row.requirementId, "productName" to row.productName, "specification" to row.specification, "quantity" to row.quantity, "unit" to row.unit, "targetUnitPriceMinorUnits" to row.targetUnitPriceMinorUnits, "createdAt" to row.createdAt)
    private fun decodeBuyerRequirementItem(o: JSONObject) = BuyerRequirementLineItemEntity(o.getString("id"),o.getString("requirementId"),o.getString("productName"),o.stringOrNull("specification"),o.stringOrNull("quantity"),o.stringOrNull("unit"),o.longOrNull("targetUnitPriceMinorUnits"),o.getLong("createdAt"))
    private fun encodeBuyerRequirementEvidence(row: BuyerRequirementEvidenceEntity) = json("id" to row.id, "requirementId" to row.requirementId, "sourceId" to row.sourceId, "linkedAt" to row.linkedAt)
    private fun decodeBuyerRequirementEvidence(o: JSONObject) = BuyerRequirementEvidenceEntity(o.getString("id"),o.getString("requirementId"),o.getString("sourceId"),o.getLong("linkedAt"))

    private fun encodeOrganizationPerson(row: OrganizationPersonEntity) = json("id" to row.id, "organizationId" to row.organizationId, "fullName" to row.fullName, "role" to row.role, "email" to row.email, "phone" to row.phone, "profileUrl" to row.profileUrl, "notes" to row.notes, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt)
    private fun decodeOrganizationPerson(o: JSONObject) = OrganizationPersonEntity(o.getString("id"), o.getString("organizationId"), o.getString("fullName"), o.stringOrNull("role"), o.stringOrNull("email"), o.stringOrNull("phone"), o.stringOrNull("profileUrl"), o.stringOrNull("notes"), o.getLong("createdAt"), o.getLong("updatedAt"))
    private fun encodeOrganizationPersonAlias(row: OrganizationPersonAliasEntity) = json("id" to row.id, "personId" to row.personId, "organizationId" to row.organizationId, "aliasType" to row.aliasType, "value" to row.value, "normalizedValue" to row.normalizedValue, "sourceId" to row.sourceId, "provenanceKind" to row.provenanceKind, "note" to row.note, "createdAt" to row.createdAt)
    private fun decodeOrganizationPersonAlias(o: JSONObject) = OrganizationPersonAliasEntity(o.getString("id"), o.getString("personId"), o.getString("organizationId"), o.getString("aliasType"), o.getString("value"), o.getString("normalizedValue"), o.stringOrNull("sourceId"), o.getString("provenanceKind"), o.stringOrNull("note"), o.getLong("createdAt"))
    private fun encodeOrganizationPersonIdentityDecision(row: OrganizationPersonIdentityDecisionEntity) = json("id" to row.id, "organizationId" to row.organizationId, "firstPersonId" to row.firstPersonId, "secondPersonId" to row.secondPersonId, "decision" to row.decision, "rationale" to row.rationale, "sourceId" to row.sourceId, "reviewedAt" to row.reviewedAt)
    private fun decodeOrganizationPersonIdentityDecision(o: JSONObject) = OrganizationPersonIdentityDecisionEntity(o.getString("id"), o.getString("organizationId"), o.getString("firstPersonId"), o.getString("secondPersonId"), o.getString("decision"), o.stringOrNull("rationale"), o.stringOrNull("sourceId"), o.getLong("reviewedAt"))

    private fun encodeSourceRun(row: SourceRunEntity) = json(
        "id" to row.id, "discoveryRunId" to row.discoveryRunId, "sourceId" to row.sourceId, "adapterId" to row.adapterId,
        "status" to row.status, "startedAt" to row.startedAt, "finishedAt" to row.finishedAt, "resultCount" to row.resultCount,
        "errorCode" to row.errorCode, "errorMessage" to row.errorMessage
    )
    private fun decodeSourceRun(o: JSONObject) = SourceRunEntity(
        id = o.getString("id"), discoveryRunId = o.getString("discoveryRunId"), sourceId = o.getString("sourceId"), adapterId = o.getString("adapterId"),
        status = o.getString("status"), startedAt = o.longOrNull("startedAt"), finishedAt = o.longOrNull("finishedAt"), resultCount = o.getInt("resultCount"),
        errorCode = o.stringOrNull("errorCode"), errorMessage = o.stringOrNull("errorMessage")
    )

    private fun encodeDiscoveryStrategy(row: DiscoveryStrategyEntity) = json(
        "id" to row.id, "proofAssetId" to row.proofAssetId, "schemaVersion" to row.schemaVersion,
        "payloadJson" to row.payloadJson, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt
    )

    private fun decodeDiscoveryStrategy(o: JSONObject) = DiscoveryStrategyEntity(
        id = o.getString("id"), proofAssetId = o.getString("proofAssetId"), schemaVersion = o.getInt("schemaVersion"),
        payloadJson = o.getString("payloadJson"), createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt")
    )

    private fun encodeDiscoverySource(row: DiscoverySourceConfig) = json(
        "id" to row.id, "adapterId" to row.adapterId, "name" to row.name, "feedUrl" to row.feedUrl,
        "enabled" to row.enabled, "lastCheckedAt" to row.lastCheckedAt, "lastError" to row.lastError
    )

    private fun decodeDiscoverySource(o: JSONObject) = DiscoverySourceConfig(
        id = o.getString("id"),
        adapterId = o.getString("adapterId"),
        name = o.getString("name"),
        feedUrl = o.getString("feedUrl"),
        enabled = o.optBoolean("enabled", true),
        lastCheckedAt = o.longOrNull("lastCheckedAt"),
        lastError = o.stringOrNull("lastError")
    )

    private fun encodeSuzekEntities(row: SuzekEntityEntity) = json("id" to row.id, "entityType" to row.entityType, "displayName" to row.displayName, "normalizedName" to row.normalizedName, "aliasesJson" to row.aliasesJson, "identityKeysJson" to row.identityKeysJson, "locale" to row.locale, "privacyScope" to row.privacyScope, "lifecycleStatus" to row.lifecycleStatus, "contactRoute" to row.contactRoute, "contactPermission" to row.contactPermission, "category" to row.category, "geographyLabel" to row.geographyLabel, "country" to row.country, "language" to row.language, "ownerLabel" to row.ownerLabel, "nextAction" to row.nextAction, "sourcePosition" to row.sourcePosition, "sourcePositionReason" to row.sourcePositionReason, "qualificationScore" to row.qualificationScore, "qualificationJson" to row.qualificationJson, "legacyRefType" to row.legacyRefType, "legacyRefId" to row.legacyRefId, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt)
    private fun decodeSuzekEntities(o: JSONObject) = SuzekEntityEntity(id = o.getString("id"), entityType = o.getString("entityType"), displayName = o.getString("displayName"), normalizedName = o.getString("normalizedName"), aliasesJson = o.getString("aliasesJson"), identityKeysJson = o.getString("identityKeysJson"), locale = o.stringOrNull("locale"), privacyScope = o.getString("privacyScope"), lifecycleStatus = o.getString("lifecycleStatus"), contactRoute = o.stringOrNull("contactRoute"), contactPermission = o.getString("contactPermission"), category = o.stringOrNull("category"), geographyLabel = o.stringOrNull("geographyLabel"), country = o.stringOrNull("country"), language = o.stringOrNull("language"), ownerLabel = o.stringOrNull("ownerLabel"), nextAction = o.stringOrNull("nextAction"), sourcePosition = o.getString("sourcePosition"), sourcePositionReason = o.stringOrNull("sourcePositionReason"), qualificationScore = o.getDouble("qualificationScore"), qualificationJson = o.getString("qualificationJson"), legacyRefType = o.stringOrNull("legacyRefType"), legacyRefId = o.stringOrNull("legacyRefId"), createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"))
    private fun encodeSuzekEntityRoles(row: SuzekEntityRoleEntity) = json("id" to row.id, "entityId" to row.entityId, "role" to row.role, "contextEntityId" to row.contextEntityId, "contextLabel" to row.contextLabel, "validFrom" to row.validFrom, "validTo" to row.validTo, "confidence" to row.confidence, "verificationState" to row.verificationState, "evidenceRefsJson" to row.evidenceRefsJson, "createdAt" to row.createdAt)
    private fun decodeSuzekEntityRoles(o: JSONObject) = SuzekEntityRoleEntity(id = o.getString("id"), entityId = o.getString("entityId"), role = o.getString("role"), contextEntityId = o.stringOrNull("contextEntityId"), contextLabel = o.stringOrNull("contextLabel"), validFrom = o.longOrNull("validFrom"), validTo = o.longOrNull("validTo"), confidence = o.getDouble("confidence"), verificationState = o.getString("verificationState"), evidenceRefsJson = o.getString("evidenceRefsJson"), createdAt = o.getLong("createdAt"))
    private fun encodeSuzekObservations(row: SuzekObservationEntity) = json("id" to row.id, "sourceInstanceId" to row.sourceInstanceId, "externalItemId" to row.externalItemId, "url" to row.url, "title" to row.title, "rawContent" to row.rawContent, "excerpt" to row.excerpt, "authorLabel" to row.authorLabel, "publishedAt" to row.publishedAt, "capturedAt" to row.capturedAt, "contentHash" to row.contentHash, "language" to row.language, "parserVersion" to row.parserVersion, "captureRunId" to row.captureRunId, "accessBasis" to row.accessBasis, "retentionNote" to row.retentionNote, "supersedesObservationId" to row.supersedesObservationId, "legacyRefType" to row.legacyRefType, "legacyRefId" to row.legacyRefId, "createdAt" to row.createdAt)
    private fun decodeSuzekObservations(o: JSONObject) = SuzekObservationEntity(id = o.getString("id"), sourceInstanceId = o.getString("sourceInstanceId"), externalItemId = o.getString("externalItemId"), url = o.stringOrNull("url"), title = o.getString("title"), rawContent = o.getString("rawContent"), excerpt = o.getString("excerpt"), authorLabel = o.stringOrNull("authorLabel"), publishedAt = o.longOrNull("publishedAt"), capturedAt = o.getLong("capturedAt"), contentHash = o.getString("contentHash"), language = o.stringOrNull("language"), parserVersion = o.getString("parserVersion"), captureRunId = o.stringOrNull("captureRunId"), accessBasis = o.getString("accessBasis"), retentionNote = o.stringOrNull("retentionNote"), supersedesObservationId = o.stringOrNull("supersedesObservationId"), legacyRefType = o.stringOrNull("legacyRefType"), legacyRefId = o.stringOrNull("legacyRefId"), createdAt = o.getLong("createdAt"))
    private fun encodeSuzekClaims(row: SuzekClaimEntity) = json("id" to row.id, "subjectEntityId" to row.subjectEntityId, "predicate" to row.predicate, "rawValue" to row.rawValue, "normalizedValue" to row.normalizedValue, "dataType" to row.dataType, "unit" to row.unit, "currency" to row.currency, "validFrom" to row.validFrom, "validTo" to row.validTo, "observationId" to row.observationId, "extractorId" to row.extractorId, "extractorVersion" to row.extractorVersion, "confidence" to row.confidence, "claimClass" to row.claimClass, "verificationStatus" to row.verificationStatus, "reviewerDecision" to row.reviewerDecision, "supersedesClaimId" to row.supersedesClaimId, "legacyRefType" to row.legacyRefType, "legacyRefId" to row.legacyRefId, "createdAt" to row.createdAt)
    private fun decodeSuzekClaims(o: JSONObject) = SuzekClaimEntity(id = o.getString("id"), subjectEntityId = o.getString("subjectEntityId"), predicate = o.getString("predicate"), rawValue = o.getString("rawValue"), normalizedValue = o.stringOrNull("normalizedValue"), dataType = o.getString("dataType"), unit = o.stringOrNull("unit"), currency = o.stringOrNull("currency"), validFrom = o.longOrNull("validFrom"), validTo = o.longOrNull("validTo"), observationId = o.stringOrNull("observationId"), extractorId = o.getString("extractorId"), extractorVersion = o.getString("extractorVersion"), confidence = o.getDouble("confidence"), claimClass = o.getString("claimClass"), verificationStatus = o.getString("verificationStatus"), reviewerDecision = o.stringOrNull("reviewerDecision"), supersedesClaimId = o.stringOrNull("supersedesClaimId"), legacyRefType = o.stringOrNull("legacyRefType"), legacyRefId = o.stringOrNull("legacyRefId"), createdAt = o.getLong("createdAt"))
    private fun encodeSuzekRelationships(row: SuzekRelationshipEntity) = json("id" to row.id, "fromEntityId" to row.fromEntityId, "relationshipType" to row.relationshipType, "toEntityId" to row.toEntityId, "contextLabel" to row.contextLabel, "validFrom" to row.validFrom, "validTo" to row.validTo, "provenanceKind" to row.provenanceKind, "confidence" to row.confidence, "resolutionState" to row.resolutionState, "evidenceRefsJson" to row.evidenceRefsJson, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt)
    private fun decodeSuzekRelationships(o: JSONObject) = SuzekRelationshipEntity(id = o.getString("id"), fromEntityId = o.getString("fromEntityId"), relationshipType = o.getString("relationshipType"), toEntityId = o.getString("toEntityId"), contextLabel = o.stringOrNull("contextLabel"), validFrom = o.longOrNull("validFrom"), validTo = o.longOrNull("validTo"), provenanceKind = o.getString("provenanceKind"), confidence = o.getDouble("confidence"), resolutionState = o.getString("resolutionState"), evidenceRefsJson = o.getString("evidenceRefsJson"), createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"))
    private fun encodeSuzekNeeds(row: SuzekNeedEntity) = json("id" to row.id, "ownerEntityId" to row.ownerEntityId, "domain" to row.domain, "title" to row.title, "originalWording" to row.originalWording, "desiredOutcome" to row.desiredOutcome, "constraintsJson" to row.constraintsJson, "attributesJson" to row.attributesJson, "urgency" to row.urgency, "locationLabel" to row.locationLabel, "country" to row.country, "quantityText" to row.quantityText, "budgetMinorUnits" to row.budgetMinorUnits, "currency" to row.currency, "estimatedValueLowMinorUnits" to row.estimatedValueLowMinorUnits, "estimatedValueHighMinorUnits" to row.estimatedValueHighMinorUnits, "estimateBasis" to row.estimateBasis, "valueScore" to row.valueScore, "category" to row.category, "language" to row.language, "ownerLabel" to row.ownerLabel, "nextAction" to row.nextAction, "deadlineAt" to row.deadlineAt, "status" to row.status, "authorityState" to row.authorityState, "consentState" to row.consentState, "sourceObservationId" to row.sourceObservationId, "legacyRefType" to row.legacyRefType, "legacyRefId" to row.legacyRefId, "expiresAt" to row.expiresAt, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt)
    private fun decodeSuzekNeeds(o: JSONObject) = SuzekNeedEntity(id = o.getString("id"), ownerEntityId = o.getString("ownerEntityId"), domain = o.getString("domain"), title = o.getString("title"), originalWording = o.getString("originalWording"), desiredOutcome = o.getString("desiredOutcome"), constraintsJson = o.getString("constraintsJson"), attributesJson = o.getString("attributesJson"), urgency = o.stringOrNull("urgency"), locationLabel = o.stringOrNull("locationLabel"), country = o.stringOrNull("country"), quantityText = o.stringOrNull("quantityText"), budgetMinorUnits = o.longOrNull("budgetMinorUnits"), currency = o.stringOrNull("currency"), estimatedValueLowMinorUnits = o.longOrNull("estimatedValueLowMinorUnits"), estimatedValueHighMinorUnits = o.longOrNull("estimatedValueHighMinorUnits"), estimateBasis = o.stringOrNull("estimateBasis"), valueScore = o.getDouble("valueScore"), category = o.stringOrNull("category"), language = o.stringOrNull("language"), ownerLabel = o.stringOrNull("ownerLabel"), nextAction = o.stringOrNull("nextAction"), deadlineAt = o.longOrNull("deadlineAt"), status = o.getString("status"), authorityState = o.getString("authorityState"), consentState = o.getString("consentState"), sourceObservationId = o.stringOrNull("sourceObservationId"), legacyRefType = o.stringOrNull("legacyRefType"), legacyRefId = o.stringOrNull("legacyRefId"), expiresAt = o.longOrNull("expiresAt"), createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"))
    private fun encodeSuzekCapabilities(row: SuzekCapabilityEntity) = json("id" to row.id, "providerEntityId" to row.providerEntityId, "domain" to row.domain, "title" to row.title, "originalWording" to row.originalWording, "attributesJson" to row.attributesJson, "capacityText" to row.capacityText, "availabilityText" to row.availabilityText, "geographyLabel" to row.geographyLabel, "country" to row.country, "proofRefsJson" to row.proofRefsJson, "constraintsJson" to row.constraintsJson, "category" to row.category, "language" to row.language, "estimatedValueLowMinorUnits" to row.estimatedValueLowMinorUnits, "estimatedValueHighMinorUnits" to row.estimatedValueHighMinorUnits, "estimateBasis" to row.estimateBasis, "valueScore" to row.valueScore, "ownerLabel" to row.ownerLabel, "nextAction" to row.nextAction, "status" to row.status, "verificationState" to row.verificationState, "consentState" to row.consentState, "sourceObservationId" to row.sourceObservationId, "legacyRefType" to row.legacyRefType, "legacyRefId" to row.legacyRefId, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt)
    private fun decodeSuzekCapabilities(o: JSONObject) = SuzekCapabilityEntity(id = o.getString("id"), providerEntityId = o.getString("providerEntityId"), domain = o.getString("domain"), title = o.getString("title"), originalWording = o.getString("originalWording"), attributesJson = o.getString("attributesJson"), capacityText = o.stringOrNull("capacityText"), availabilityText = o.stringOrNull("availabilityText"), geographyLabel = o.stringOrNull("geographyLabel"), country = o.stringOrNull("country"), proofRefsJson = o.getString("proofRefsJson"), constraintsJson = o.getString("constraintsJson"), category = o.stringOrNull("category"), language = o.stringOrNull("language"), estimatedValueLowMinorUnits = o.longOrNull("estimatedValueLowMinorUnits"), estimatedValueHighMinorUnits = o.longOrNull("estimatedValueHighMinorUnits"), estimateBasis = o.stringOrNull("estimateBasis"), valueScore = o.getDouble("valueScore"), ownerLabel = o.stringOrNull("ownerLabel"), nextAction = o.stringOrNull("nextAction"), status = o.getString("status"), verificationState = o.getString("verificationState"), consentState = o.getString("consentState"), sourceObservationId = o.stringOrNull("sourceObservationId"), legacyRefType = o.stringOrNull("legacyRefType"), legacyRefId = o.stringOrNull("legacyRefId"), createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"))
    private fun encodeSuzekOffers(row: SuzekOfferEntity) = json("id" to row.id, "providerEntityId" to row.providerEntityId, "capabilityId" to row.capabilityId, "needId" to row.needId, "domain" to row.domain, "title" to row.title, "scopeText" to row.scopeText, "lineItemsJson" to row.lineItemsJson, "termsText" to row.termsText, "priceMinorUnits" to row.priceMinorUnits, "currency" to row.currency, "validUntil" to row.validUntil, "availabilityText" to row.availabilityText, "exclusionsText" to row.exclusionsText, "status" to row.status, "evidenceRefsJson" to row.evidenceRefsJson, "valueScore" to row.valueScore, "legacyRefType" to row.legacyRefType, "legacyRefId" to row.legacyRefId, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt)
    private fun decodeSuzekOffers(o: JSONObject) = SuzekOfferEntity(id = o.getString("id"), providerEntityId = o.getString("providerEntityId"), capabilityId = o.stringOrNull("capabilityId"), needId = o.stringOrNull("needId"), domain = o.getString("domain"), title = o.getString("title"), scopeText = o.getString("scopeText"), lineItemsJson = o.getString("lineItemsJson"), termsText = o.stringOrNull("termsText"), priceMinorUnits = o.longOrNull("priceMinorUnits"), currency = o.stringOrNull("currency"), validUntil = o.longOrNull("validUntil"), availabilityText = o.stringOrNull("availabilityText"), exclusionsText = o.stringOrNull("exclusionsText"), status = o.getString("status"), evidenceRefsJson = o.getString("evidenceRefsJson"), valueScore = o.getDouble("valueScore"), legacyRefType = o.stringOrNull("legacyRefType"), legacyRefId = o.stringOrNull("legacyRefId"), createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"))
    private fun encodeSuzekMatches(row: SuzekMatchEntity) = json("id" to row.id, "needId" to row.needId, "capabilityId" to row.capabilityId, "offerId" to row.offerId, "domain" to row.domain, "ruleSetVersion" to row.ruleSetVersion, "criteriaJson" to row.criteriaJson, "scoreComponentsJson" to row.scoreComponentsJson, "totalScore" to row.totalScore, "valueScore" to row.valueScore, "state" to row.state, "evidenceRefsJson" to row.evidenceRefsJson, "freshnessAt" to row.freshnessAt, "reviewerDecision" to row.reviewerDecision, "reviewerNote" to row.reviewerNote, "reviewedAt" to row.reviewedAt, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt)
    private fun decodeSuzekMatches(o: JSONObject) = SuzekMatchEntity(id = o.getString("id"), needId = o.getString("needId"), capabilityId = o.stringOrNull("capabilityId"), offerId = o.stringOrNull("offerId"), domain = o.getString("domain"), ruleSetVersion = o.getString("ruleSetVersion"), criteriaJson = o.getString("criteriaJson"), scoreComponentsJson = o.getString("scoreComponentsJson"), totalScore = o.getDouble("totalScore"), valueScore = o.getDouble("valueScore"), state = o.getString("state"), evidenceRefsJson = o.getString("evidenceRefsJson"), freshnessAt = o.getLong("freshnessAt"), reviewerDecision = o.stringOrNull("reviewerDecision"), reviewerNote = o.stringOrNull("reviewerNote"), reviewedAt = o.longOrNull("reviewedAt"), createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"))
    private fun encodeSuzekMatchDecisions(row: SuzekMatchDecisionEntity) = json("id" to row.id, "matchId" to row.matchId, "decision" to row.decision, "rationale" to row.rationale, "reviewerLabel" to row.reviewerLabel, "decidedAt" to row.decidedAt)
    private fun decodeSuzekMatchDecisions(o: JSONObject) = SuzekMatchDecisionEntity(id = o.getString("id"), matchId = o.getString("matchId"), decision = o.getString("decision"), rationale = o.getString("rationale"), reviewerLabel = o.stringOrNull("reviewerLabel"), decidedAt = o.getLong("decidedAt"))
    private fun encodeSuzekOpportunities(row: SuzekOpportunityEntity) = json("id" to row.id, "matchId" to row.matchId, "domain" to row.domain, "title" to row.title, "demandEntityId" to row.demandEntityId, "supplyEntityId" to row.supplyEntityId, "intermediationRole" to row.intermediationRole, "qualificationState" to row.qualificationState, "nextAction" to row.nextAction, "estimatedValueLowMinorUnits" to row.estimatedValueLowMinorUnits, "estimatedValueHighMinorUnits" to row.estimatedValueHighMinorUnits, "currency" to row.currency, "estimateBasis" to row.estimateBasis, "expectedCommissionMinorUnits" to row.expectedCommissionMinorUnits, "expectedCommissionBasis" to row.expectedCommissionBasis, "valueScore" to row.valueScore, "qualificationScore" to row.qualificationScore, "qualificationJson" to row.qualificationJson, "stage" to row.stage, "stageReason" to row.stageReason, "ownerLabel" to row.ownerLabel, "status" to row.status, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt)
    private fun decodeSuzekOpportunities(o: JSONObject) = SuzekOpportunityEntity(id = o.getString("id"), matchId = o.getString("matchId"), domain = o.getString("domain"), title = o.getString("title"), demandEntityId = o.getString("demandEntityId"), supplyEntityId = o.getString("supplyEntityId"), intermediationRole = o.getString("intermediationRole"), qualificationState = o.getString("qualificationState"), nextAction = o.getString("nextAction"), estimatedValueLowMinorUnits = o.longOrNull("estimatedValueLowMinorUnits"), estimatedValueHighMinorUnits = o.longOrNull("estimatedValueHighMinorUnits"), currency = o.stringOrNull("currency"), estimateBasis = o.stringOrNull("estimateBasis"), expectedCommissionMinorUnits = o.longOrNull("expectedCommissionMinorUnits"), expectedCommissionBasis = o.stringOrNull("expectedCommissionBasis"), valueScore = o.getDouble("valueScore"), qualificationScore = o.getDouble("qualificationScore"), qualificationJson = o.getString("qualificationJson"), stage = o.getString("stage"), stageReason = o.stringOrNull("stageReason"), ownerLabel = o.stringOrNull("ownerLabel"), status = o.getString("status"), createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"))
    private fun encodeSuzekIntroductions(row: SuzekIntroductionEntity) = json("id" to row.id, "opportunityId" to row.opportunityId, "demandEntityId" to row.demandEntityId, "supplyEntityId" to row.supplyEntityId, "initiatorLabel" to row.initiatorLabel, "channel" to row.channel, "consentBasis" to row.consentBasis, "approvedScope" to row.approvedScope, "draftText" to row.draftText, "draftEvidenceRefsJson" to row.draftEvidenceRefsJson, "approvalPayloadHash" to row.approvalPayloadHash, "approvedBy" to row.approvedBy, "approvedAt" to row.approvedAt, "approvalExpiresAt" to row.approvalExpiresAt, "status" to row.status, "receiptEvidence" to row.receiptEvidence, "attributionKey" to row.attributionKey, "outcome" to row.outcome, "followUpAt" to row.followUpAt, "sentAt" to row.sentAt, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt)
    private fun decodeSuzekIntroductions(o: JSONObject) = SuzekIntroductionEntity(id = o.getString("id"), opportunityId = o.getString("opportunityId"), demandEntityId = o.getString("demandEntityId"), supplyEntityId = o.getString("supplyEntityId"), initiatorLabel = o.getString("initiatorLabel"), channel = o.getString("channel"), consentBasis = o.getString("consentBasis"), approvedScope = o.getString("approvedScope"), draftText = o.getString("draftText"), draftEvidenceRefsJson = o.getString("draftEvidenceRefsJson"), approvalPayloadHash = o.stringOrNull("approvalPayloadHash"), approvedBy = o.stringOrNull("approvedBy"), approvedAt = o.longOrNull("approvedAt"), approvalExpiresAt = o.longOrNull("approvalExpiresAt"), status = o.getString("status"), receiptEvidence = o.stringOrNull("receiptEvidence"), attributionKey = o.getString("attributionKey"), outcome = o.stringOrNull("outcome"), followUpAt = o.longOrNull("followUpAt"), sentAt = o.longOrNull("sentAt"), createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"))
    private fun encodeSuzekDeals(row: SuzekDealEntity) = json("id" to row.id, "opportunityId" to row.opportunityId, "introductionId" to row.introductionId, "domain" to row.domain, "title" to row.title, "demandEntityId" to row.demandEntityId, "supplyEntityId" to row.supplyEntityId, "currency" to row.currency, "valueMinorUnits" to row.valueMinorUnits, "valueBasis" to row.valueBasis, "stage" to row.stage, "keyDatesJson" to row.keyDatesJson, "milestoneText" to row.milestoneText, "outcome" to row.outcome, "closeReason" to row.closeReason, "evidenceRefsJson" to row.evidenceRefsJson, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt)
    private fun decodeSuzekDeals(o: JSONObject) = SuzekDealEntity(id = o.getString("id"), opportunityId = o.getString("opportunityId"), introductionId = o.stringOrNull("introductionId"), domain = o.getString("domain"), title = o.getString("title"), demandEntityId = o.getString("demandEntityId"), supplyEntityId = o.getString("supplyEntityId"), currency = o.stringOrNull("currency"), valueMinorUnits = o.longOrNull("valueMinorUnits"), valueBasis = o.stringOrNull("valueBasis"), stage = o.getString("stage"), keyDatesJson = o.getString("keyDatesJson"), milestoneText = o.stringOrNull("milestoneText"), outcome = o.stringOrNull("outcome"), closeReason = o.stringOrNull("closeReason"), evidenceRefsJson = o.getString("evidenceRefsJson"), createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"))
    private fun encodeSuzekFeeAgreements(row: SuzekFeeAgreementEntity) = json("id" to row.id, "opportunityId" to row.opportunityId, "dealId" to row.dealId, "payerEntityId" to row.payerEntityId, "payeeLabel" to row.payeeLabel, "payeeEntityId" to row.payeeEntityId, "basis" to row.basis, "amountMinorUnits" to row.amountMinorUnits, "percentageBasisPoints" to row.percentageBasisPoints, "currency" to row.currency, "calculationBase" to row.calculationBase, "triggerType" to row.triggerType, "capMinorUnits" to row.capMinorUnits, "floorMinorUnits" to row.floorMinorUnits, "protectionUntil" to row.protectionUntil, "recurringScope" to row.recurringScope, "territory" to row.territory, "exclusions" to row.exclusions, "dueTerms" to row.dueTerms, "acceptanceState" to row.acceptanceState, "acceptanceEvidence" to row.acceptanceEvidence, "agreementDate" to row.agreementDate, "status" to row.status, "supersedesAgreementId" to row.supersedesAgreementId, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt)
    private fun decodeSuzekFeeAgreements(o: JSONObject) = SuzekFeeAgreementEntity(id = o.getString("id"), opportunityId = o.stringOrNull("opportunityId"), dealId = o.stringOrNull("dealId"), payerEntityId = o.getString("payerEntityId"), payeeLabel = o.getString("payeeLabel"), payeeEntityId = o.stringOrNull("payeeEntityId"), basis = o.getString("basis"), amountMinorUnits = o.longOrNull("amountMinorUnits"), percentageBasisPoints = if (o.isNull("percentageBasisPoints")) null else o.getInt("percentageBasisPoints"), currency = o.getString("currency"), calculationBase = o.getString("calculationBase"), triggerType = o.getString("triggerType"), capMinorUnits = o.longOrNull("capMinorUnits"), floorMinorUnits = o.longOrNull("floorMinorUnits"), protectionUntil = o.longOrNull("protectionUntil"), recurringScope = o.stringOrNull("recurringScope"), territory = o.stringOrNull("territory"), exclusions = o.stringOrNull("exclusions"), dueTerms = o.stringOrNull("dueTerms"), acceptanceState = o.getString("acceptanceState"), acceptanceEvidence = o.stringOrNull("acceptanceEvidence"), agreementDate = o.longOrNull("agreementDate"), status = o.getString("status"), supersedesAgreementId = o.stringOrNull("supersedesAgreementId"), createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"))
    private fun encodeSuzekCommissionEvents(row: SuzekCommissionEventEntity) = json("id" to row.id, "feeAgreementId" to row.feeAgreementId, "dealId" to row.dealId, "triggerType" to row.triggerType, "triggerEvidence" to row.triggerEvidence, "calculationInputsJson" to row.calculationInputsJson, "amountMinorUnits" to row.amountMinorUnits, "currency" to row.currency, "state" to row.state, "invoiceRef" to row.invoiceRef, "paymentRef" to row.paymentRef, "occurredAt" to row.occurredAt, "correctionOfEventId" to row.correctionOfEventId, "idempotencyKey" to row.idempotencyKey, "createdAt" to row.createdAt)
    private fun decodeSuzekCommissionEvents(o: JSONObject) = SuzekCommissionEventEntity(id = o.getString("id"), feeAgreementId = o.getString("feeAgreementId"), dealId = o.getString("dealId"), triggerType = o.getString("triggerType"), triggerEvidence = o.getString("triggerEvidence"), calculationInputsJson = o.getString("calculationInputsJson"), amountMinorUnits = o.getLong("amountMinorUnits"), currency = o.getString("currency"), state = o.getString("state"), invoiceRef = o.stringOrNull("invoiceRef"), paymentRef = o.stringOrNull("paymentRef"), occurredAt = o.getLong("occurredAt"), correctionOfEventId = o.stringOrNull("correctionOfEventId"), idempotencyKey = o.getString("idempotencyKey"), createdAt = o.getLong("createdAt"))
    private fun encodeSuzekAgentMessages(row: SuzekAgentMessageEntity) = json("id" to row.id, "direction" to row.direction, "messageType" to row.messageType, "operationId" to row.operationId, "taskId" to row.taskId, "runId" to row.runId, "schemaVersion" to row.schemaVersion, "actorId" to row.actorId, "scope" to row.scope, "idempotencyKey" to row.idempotencyKey, "payloadJson" to row.payloadJson, "payloadHash" to row.payloadHash, "evidenceRefsJson" to row.evidenceRefsJson, "status" to row.status, "approvalRecipient" to row.approvalRecipient, "approvalChannel" to row.approvalChannel, "approvalExpiresAt" to row.approvalExpiresAt, "errorText" to row.errorText, "createdAt" to row.createdAt, "processedAt" to row.processedAt)
    private fun decodeSuzekAgentMessages(o: JSONObject) = SuzekAgentMessageEntity(id = o.getString("id"), direction = o.getString("direction"), messageType = o.getString("messageType"), operationId = o.getString("operationId"), taskId = o.getString("taskId"), runId = o.getString("runId"), schemaVersion = o.getInt("schemaVersion"), actorId = o.getString("actorId"), scope = o.getString("scope"), idempotencyKey = o.getString("idempotencyKey"), payloadJson = o.getString("payloadJson"), payloadHash = o.getString("payloadHash"), evidenceRefsJson = o.getString("evidenceRefsJson"), status = o.getString("status"), approvalRecipient = o.stringOrNull("approvalRecipient"), approvalChannel = o.stringOrNull("approvalChannel"), approvalExpiresAt = o.longOrNull("approvalExpiresAt"), errorText = o.stringOrNull("errorText"), createdAt = o.getLong("createdAt"), processedAt = o.longOrNull("processedAt"))
    private fun encodeSuzekGraphEvents(row: SuzekGraphEventEntity) = json("id" to row.id, "eventType" to row.eventType, "subjectType" to row.subjectType, "subjectId" to row.subjectId, "actorKind" to row.actorKind, "actorId" to row.actorId, "operationId" to row.operationId, "runId" to row.runId, "beforeState" to row.beforeState, "afterState" to row.afterState, "summary" to row.summary, "evidenceRefsJson" to row.evidenceRefsJson, "idempotencyKey" to row.idempotencyKey, "result" to row.result, "occurredAt" to row.occurredAt, "recordedAt" to row.recordedAt)
    private fun decodeSuzekGraphEvents(o: JSONObject) = SuzekGraphEventEntity(id = o.getString("id"), eventType = o.getString("eventType"), subjectType = o.getString("subjectType"), subjectId = o.getString("subjectId"), actorKind = o.getString("actorKind"), actorId = o.getString("actorId"), operationId = o.stringOrNull("operationId"), runId = o.stringOrNull("runId"), beforeState = o.stringOrNull("beforeState"), afterState = o.stringOrNull("afterState"), summary = o.getString("summary"), evidenceRefsJson = o.getString("evidenceRefsJson"), idempotencyKey = o.stringOrNull("idempotencyKey"), result = o.getString("result"), occurredAt = o.getLong("occurredAt"), recordedAt = o.getLong("recordedAt"))
    private fun encodeSuzekSourceInstances(row: SuzekSourceInstanceEntity) = json("id" to row.id, "sourceKey" to row.sourceKey, "displayName" to row.displayName, "family" to row.family, "adapterId" to row.adapterId, "status" to row.status, "accessBasis" to row.accessBasis, "capabilityJson" to row.capabilityJson, "lastRunAt" to row.lastRunAt, "lastError" to row.lastError, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt)
    private fun decodeSuzekSourceInstances(o: JSONObject) = SuzekSourceInstanceEntity(id = o.getString("id"), sourceKey = o.getString("sourceKey"), displayName = o.getString("displayName"), family = o.getString("family"), adapterId = o.stringOrNull("adapterId"), status = o.getString("status"), accessBasis = o.getString("accessBasis"), capabilityJson = o.getString("capabilityJson"), lastRunAt = o.longOrNull("lastRunAt"), lastError = o.stringOrNull("lastError"), createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"))
    private fun encodeSuzekMissingSideTasks(row: SuzekMissingSideTaskEntity) = json("id" to row.id, "direction" to row.direction, "domain" to row.domain, "needId" to row.needId, "capabilityId" to row.capabilityId, "objective" to row.objective, "strategyRef" to row.strategyRef, "status" to row.status, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt)
    private fun decodeSuzekMissingSideTasks(o: JSONObject) = SuzekMissingSideTaskEntity(id = o.getString("id"), direction = o.getString("direction"), domain = o.getString("domain"), needId = o.stringOrNull("needId"), capabilityId = o.stringOrNull("capabilityId"), objective = o.getString("objective"), strategyRef = o.stringOrNull("strategyRef"), status = o.getString("status"), createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"))


    private fun encodeAgentRuns(row: AgentRunEntity) = json("id" to row.id, "goal" to row.goal, "status" to row.status, "surface" to row.surface, "stepCount" to row.stepCount, "maxSteps" to row.maxSteps, "modelId" to row.modelId, "recipientTimeZone" to row.recipientTimeZone, "urgent" to row.urgent, "activeConversation" to row.activeConversation, "finalSummary" to row.finalSummary, "blocker" to row.blocker, "createdAt" to row.createdAt, "updatedAt" to row.updatedAt)
    private fun decodeAgentRuns(o: JSONObject) = AgentRunEntity(id = o.getString("id"), goal = o.getString("goal"), status = o.getString("status"), surface = o.getString("surface"), stepCount = o.getInt("stepCount"), maxSteps = o.getInt("maxSteps"), modelId = o.stringOrNull("modelId"), recipientTimeZone = o.stringOrNull("recipientTimeZone"), urgent = o.getBoolean("urgent"), activeConversation = o.getBoolean("activeConversation"), finalSummary = o.getString("finalSummary"), blocker = o.getString("blocker"), createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"))
    private fun encodeAgentSteps(row: AgentStepEntity) = json("id" to row.id, "runId" to row.runId, "stepIndex" to row.stepIndex, "toolId" to row.toolId, "argsJson" to row.argsJson, "why" to row.why, "status" to row.status, "effectClass" to row.effectClass, "approvalHash" to row.approvalHash, "approvalPayload" to row.approvalPayload, "resultSummary" to row.resultSummary, "observationSummary" to row.observationSummary, "cardIdsJson" to row.cardIdsJson, "modelId" to row.modelId, "error" to row.error, "startedAt" to row.startedAt, "finishedAt" to row.finishedAt)
    private fun decodeAgentSteps(o: JSONObject) = AgentStepEntity(id = o.getString("id"), runId = o.getString("runId"), stepIndex = o.getInt("stepIndex"), toolId = o.getString("toolId"), argsJson = o.getString("argsJson"), why = o.getString("why"), status = o.getString("status"), effectClass = o.getString("effectClass"), approvalHash = o.stringOrNull("approvalHash"), approvalPayload = o.stringOrNull("approvalPayload"), resultSummary = o.getString("resultSummary"), observationSummary = o.getString("observationSummary"), cardIdsJson = o.getString("cardIdsJson"), modelId = o.stringOrNull("modelId"), error = o.getString("error"), startedAt = o.getLong("startedAt"), finishedAt = o.longOrNull("finishedAt"))
    private fun encodeAgentCards(row: AgentCardEntity) = json("id" to row.id, "runId" to row.runId, "kind" to row.kind, "title" to row.title, "summary" to row.summary, "sourceUrl" to row.sourceUrl, "provenance" to row.provenance, "claimClass" to row.claimClass, "rawContent" to row.rawContent, "createdAt" to row.createdAt)
    private fun decodeAgentCards(o: JSONObject) = AgentCardEntity(id = o.getString("id"), runId = o.getString("runId"), kind = o.getString("kind"), title = o.getString("title"), summary = o.getString("summary"), sourceUrl = o.stringOrNull("sourceUrl"), provenance = o.getString("provenance"), claimClass = o.getString("claimClass"), rawContent = o.getString("rawContent"), createdAt = o.getLong("createdAt"))
    private fun encodeAgentResponsibilities(row: AgentResponsibilityEntity) = json("id" to row.id, "title" to row.title, "goal" to row.goal, "scope" to row.scope, "intervalMillis" to row.intervalMillis, "readOnly" to row.readOnly, "maxStepsPerRun" to row.maxStepsPerRun, "quietStartHour" to row.quietStartHour, "quietEndHour" to row.quietEndHour, "cooldownMillis" to row.cooldownMillis, "notifyPolicy" to row.notifyPolicy, "enabled" to row.enabled, "lastRunAt" to row.lastRunAt, "nextDueAt" to row.nextDueAt, "createdAt" to row.createdAt)
    private fun decodeAgentResponsibilities(o: JSONObject) = AgentResponsibilityEntity(id = o.getString("id"), title = o.getString("title"), goal = o.getString("goal"), scope = o.getString("scope"), intervalMillis = o.getLong("intervalMillis"), readOnly = o.getBoolean("readOnly"), maxStepsPerRun = o.getInt("maxStepsPerRun"), quietStartHour = o.getInt("quietStartHour"), quietEndHour = o.getInt("quietEndHour"), cooldownMillis = o.getLong("cooldownMillis"), notifyPolicy = o.getString("notifyPolicy"), enabled = o.getBoolean("enabled"), lastRunAt = o.longOrNull("lastRunAt"), nextDueAt = o.getLong("nextDueAt"), createdAt = o.getLong("createdAt"))

    /** Self referencing rows insert parent first so foreign keys hold in any snapshot order. */
    private fun <T> parentFirst(rows: List<T>, id: (T) -> String, parentId: (T) -> String?): List<T> {
        val byId = rows.associateBy(id)
        val done = mutableSetOf<String>()
        val result = mutableListOf<T>()
        fun visit(row: T, seen: MutableSet<String>) {
            val rowId = id(row)
            if (rowId in done || rowId in seen) return
            seen += rowId
            parentId(row)?.let { byId[it] }?.let { visit(it, seen) }
            done += rowId
            result += row
        }
        rows.forEach { visit(it, mutableSetOf()) }
        return result
    }

    private fun json(vararg values: Pair<String, Any?>) = JSONObject().apply {
        values.forEach { (key, value) -> put(key, value ?: JSONObject.NULL) }
    }

    private fun JSONObject.stringOrNull(key: String): String? = if (isNull(key)) null else getString(key)
    private fun JSONObject.longOrNull(key: String): Long? = if (isNull(key)) null else getLong(key)

    internal data class BackupSnapshot(
        val problems: List<ProblemEntity>,
        val planSteps: List<PlanStepEntity>,
        val activityEvents: List<ActivityEventEntity>,
        val evidence: List<EvidenceEntity>,
        val opportunities: List<OpportunityEntity>,
        val workflowRuns: List<WorkflowRunEntity>,
        val workflowSteps: List<WorkflowStepEntity>,
        val workflowEvents: List<WorkflowEventEntity>,
        val discoverySources: List<DiscoverySourceConfig> = emptyList(),
        val proofAssets: List<ProofAssetEntity> = emptyList(),
        val discoveryStrategies: List<DiscoveryStrategyEntity> = emptyList(),
        val discoveryRuns: List<DiscoveryRunEntity> = emptyList(),
        val sourceRuns: List<SourceRunEntity> = emptyList(),
        val discoveryDocuments: List<DiscoveryDocumentEntity> = emptyList(),
        val organizations: List<OrganizationEntity> = emptyList(),
        val organizationSources: List<OrganizationSourceEntity> = emptyList(),
        val organizationClaims: List<OrganizationClaimEntity> = emptyList(),
        val organizationPeople: List<OrganizationPersonEntity> = emptyList(),
        val organizationPersonAliases: List<OrganizationPersonAliasEntity> = emptyList(),
        val organizationPersonIdentityDecisions: List<OrganizationPersonIdentityDecisionEntity> = emptyList(),
        val buyerRequirements: List<BuyerRequirementEntity> = emptyList(),
        val buyerRequirementItems: List<BuyerRequirementLineItemEntity> = emptyList(),
        val buyerRequirementEvidence: List<BuyerRequirementEvidenceEntity> = emptyList(),
        val supplierOffers: List<SupplierOfferEntity> = emptyList(),
        val supplierOfferItems: List<SupplierOfferLineItemEntity> = emptyList(),
        val supplierOfferEvidence: List<SupplierOfferEvidenceEntity> = emptyList(),
        val sourcingReviews: List<SourcingReviewEntity> = emptyList(),
        val businessActivityEvents: List<BusinessActivityEntity> = emptyList(),
        val products: List<ProductEntity> = emptyList(),
        val productEvidence: List<ProductEvidenceEntity> = emptyList(),
        val fitAssessments: List<FitAssessmentEntity> = emptyList(),
        val fitAssessmentEvidence: List<FitAssessmentEvidenceEntity> = emptyList(),
        val fitAssessmentOverrides: List<FitAssessmentOverrideEntity> = emptyList(),
        val suzekEntities: List<SuzekEntityEntity> = emptyList(),
        val suzekEntityRoles: List<SuzekEntityRoleEntity> = emptyList(),
        val suzekObservations: List<SuzekObservationEntity> = emptyList(),
        val suzekClaims: List<SuzekClaimEntity> = emptyList(),
        val suzekRelationships: List<SuzekRelationshipEntity> = emptyList(),
        val suzekNeeds: List<SuzekNeedEntity> = emptyList(),
        val suzekCapabilities: List<SuzekCapabilityEntity> = emptyList(),
        val suzekOffers: List<SuzekOfferEntity> = emptyList(),
        val suzekMatches: List<SuzekMatchEntity> = emptyList(),
        val suzekMatchDecisions: List<SuzekMatchDecisionEntity> = emptyList(),
        val suzekOpportunities: List<SuzekOpportunityEntity> = emptyList(),
        val suzekIntroductions: List<SuzekIntroductionEntity> = emptyList(),
        val suzekDeals: List<SuzekDealEntity> = emptyList(),
        val suzekFeeAgreements: List<SuzekFeeAgreementEntity> = emptyList(),
        val suzekCommissionEvents: List<SuzekCommissionEventEntity> = emptyList(),
        val suzekAgentMessages: List<SuzekAgentMessageEntity> = emptyList(),
        val suzekGraphEvents: List<SuzekGraphEventEntity> = emptyList(),
        val suzekSourceInstances: List<SuzekSourceInstanceEntity> = emptyList(),
        val suzekMissingSideTasks: List<SuzekMissingSideTaskEntity> = emptyList(),
        val agentRuns: List<AgentRunEntity> = emptyList(),
        val agentSteps: List<AgentStepEntity> = emptyList(),
        val agentCards: List<AgentCardEntity> = emptyList(),
        val agentResponsibilities: List<AgentResponsibilityEntity> = emptyList()
    )

    companion object {
        private const val MIN_SNAPSHOT_VERSION = 1
        private const val SNAPSHOT_VERSION = 15
        private const val DATABASE_SCHEMA_VERSION = 19
        private const val MIN_SUPPORTED_DATABASE_SCHEMA_VERSION = 3
        private const val FORMAT_VERSION: Byte = 1
        private val MAGIC = "TRDBKUP!".toByteArray(StandardCharsets.US_ASCII)
        private const val SALT_BYTES = 16
        private const val IV_BYTES = 12
        private const val HEADER_BYTES = 8 + 1 + 4 + SALT_BYTES + IV_BYTES
        private const val KEY_BITS = 256
        private const val GCM_TAG_BITS = 128
        private const val GCM_TAG_BYTES = 16
        private const val KDF_ITERATIONS = 210_000
        private const val MIN_KDF_ITERATIONS = 100_000
        private const val MAX_KDF_ITERATIONS = 1_000_000
        private const val MIN_PASSPHRASE_LENGTH = 12
        private const val MAX_BACKUP_BYTES = 49 * 1024 * 1024
        private const val MAX_ROWS = 100_000
        private val random = SecureRandom()
    }
}
