package com.yusufculcu.trader.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import org.json.JSONArray
import org.json.JSONObject
import com.yusufculcu.trader.discovery.DiscoverySourceStore

@RunWith(RobolectricTestRunner::class)
class TraderBackupManagerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun encryptedBackupRoundTripRestoresEveryRecordGroupAndReplacesExistingData() = runBlocking {
        val source = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        val target = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            seedCompleteWorkspace(source)
            CaptureRepository(source).confirmClassification(
                source.captureDao().getAll().single().id,
                CaptureType.PRODUCT
            )
            target.problemDao().insert(problem("local-only", "This must be replaced"))

            val output = ByteArrayOutputStream()
            TraderBackupManager(source).exportEncrypted(output, "correct horse battery".toCharArray())
            val bytes = output.toByteArray()

            assertTrue(bytes.size > 64)
            assertFalse(String(bytes, StandardCharsets.ISO_8859_1).contains("CONFIDENTIAL_CASE_TITLE"))
            TraderBackupManager(target).restoreEncrypted(
                ByteArrayInputStream(bytes),
                "correct horse battery".toCharArray()
            )

            assertEquals(listOf("case-1"), target.problemDao().getAll().map { it.id })
            assertEquals("CONFIDENTIAL_CASE_TITLE", target.problemDao().getById("case-1")?.title)
            assertEquals(1, target.planStepDao().getAll().size)
            assertEquals("Expected result", target.planStepDao().getAll().single().expectedResult)
            assertEquals(1, target.activityDao().getAll().size)
            assertEquals(1, target.evidenceDao().getAll().size)
            assertEquals("VERIFIED", target.evidenceDao().getAll().single().verificationState)
            assertEquals(1, target.opportunityDao().getAll().size)
            assertEquals("Industrial tooling introduction", target.opportunityDao().getAll().single().opportunityName)
            assertEquals("CONTACTED", target.opportunityDao().getAll().single().stage)
            assertEquals(1, target.workflowRunDao().getAll().size)
            assertEquals(1, target.workflowStepDao().getAll().size)
            assertEquals("approval-hash", target.workflowStepDao().getAll().single().approvedPayloadHash)
            assertEquals(1, target.workflowEventDao().getAll().size)
            assertEquals(1, target.discoveryRunDao().getAll().size)
            assertEquals("COMPLETED", target.discoveryRunDao().getAll().single().status)
            assertEquals(1, target.sourceRunDao().getForRun("discovery-run-1").size)
            assertEquals(3, target.sourceRunDao().getForRun("discovery-run-1").single().resultCount)
            assertEquals(1, target.discoveryDocumentDao().getAll().size)
            assertEquals("Buyer requirement", target.discoveryDocumentDao().getAll().single().title)
            assertEquals(1, target.captureDao().getAll().size)
            assertEquals("Shared note", target.captureDao().getAll().single().title)
            assertEquals(CaptureTriageStatus.REVIEWED, target.captureDao().getAll().single().triageStatus)
            assertEquals(CaptureClassificationState.CONFIRMED, target.captureDao().getAll().single().classificationState)
            assertEquals(CaptureType.PRODUCT, target.captureDao().getAll().single().confirmedType)
            assertTrue(target.captureDao().getAll().single().reviewedAt != null)
            assertEquals(null, target.captureDao().getAll().single().promotedEntityType)
            assertEquals(1, target.organizationDao().getAll().size)
            assertEquals("Acme Industrial", target.organizationDao().getAll().single().canonicalName)
            assertEquals(1, target.organizationSourceDao().getAll().size)
            assertEquals("https://acme.example/rfq", target.organizationSourceDao().getAll().single().url)
            assertEquals(1, target.organizationClaimDao().getAll().size)
            val restoredClaim = target.organizationClaimDao().getAll().single()
            assertEquals(OrganizationClaimState.SUPPORTED, restoredClaim.reviewState)
            assertEquals("Public requirement page", restoredClaim.evidenceExcerpt)
            assertEquals(1_700_000_000_012L, restoredClaim.sourceCapturedAt)
            assertEquals(OrganizationClaimExtractionMethod.OPERATOR_ENTERED, restoredClaim.extractionMethod)
            assertEquals(OrganizationClaimExtractionMethod.OPERATOR_EXTRACTOR_ID, restoredClaim.extractorId)
            assertEquals(OrganizationClaimExtractionMethod.OPERATOR_EXTRACTOR_VERSION, restoredClaim.extractorVersion)
            assertEquals(1_700_000_000_013L, restoredClaim.extractedAt)
            assertEquals(1, target.organizationPersonDao().getAll().size)
            assertEquals("Ada Buyer", target.organizationPersonDao().getAll().single().fullName)
            assertEquals("ada@acme.example", target.organizationPersonDao().getAll().single().email)
            assertEquals("User-confirmed contact", target.organizationPersonDao().getAll().single().notes)
            assertEquals(1, target.organizationPersonFactDao().getAll().size)
            val restoredPersonFact = target.organizationPersonFactDao().getAll().single()
            assertEquals("org-person-1", restoredPersonFact.personId)
            assertEquals("org-source-1", restoredPersonFact.sourceId)
            assertEquals(OrganizationPersonFactState.SUPPORTED, restoredPersonFact.reviewState)
            assertEquals("Public requirement page", restoredPersonFact.evidenceExcerpt)
            assertEquals(1_700_000_000_012L, restoredPersonFact.sourceCapturedAt)
            assertEquals(OrganizationPersonFactExtractionMethod.OPERATOR_EXTRACTOR_VERSION, restoredPersonFact.extractorVersion)
            assertEquals(1, target.buyerRequirementDao().getAll().size)
            assertEquals(1_700_000_000_026L, target.buyerRequirementDao().getAll().single().deletedAt)
            assertEquals(1, target.supplierOfferDao().getAll().size)
            assertEquals(1_700_000_000_027L, target.supplierOfferDao().getAll().single().deletedAt)
            assertEquals(1, target.supplierOfferLineItemDao().getAll().size)
            assertEquals(1, target.supplierOfferEvidenceDao().getAll().size)
            assertEquals(1, target.sourcingReviewDao().getAll().size)
            assertEquals(SourcingReviewStatus.SHORTLISTED, target.sourcingReviewDao().getAll().single().status)
            assertEquals(1, target.businessActivityDao().getAll().size)
            assertEquals("Company dossier created", target.businessActivityDao().getAll().single().summary)
            assertEquals("Acme Industrial", target.businessActivityDao().getAll().single().organizationName)
        } finally {
            source.close()
            target.close()
        }
    }

    @Test
    fun encryptedBackupRoundTripPreservesDiscoverySourceSettingsAndReplacesTargetSources() = runBlocking {
        val source = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        val target = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        val sourceStore = DiscoverySourceStore(context, "backup_source_preferences")
        val targetStore = DiscoverySourceStore(context, "backup_target_preferences")
        try {
            sourceStore.replaceAll(emptyList())
            targetStore.replaceAll(emptyList())
            val sourceConfig = sourceStore.add("Hacker News", "https://news.ycombinator.com/rss")
            sourceStore.setEnabled(sourceConfig.id, false)
            sourceStore.markChecked(sourceConfig.id, 1_700_000_000_000L, "temporary refresh error")
            targetStore.add("Local only", "https://example.test/feed.xml")

            val output = ByteArrayOutputStream()
            TraderBackupManager(source, sourceStore).exportEncrypted(output, "correct horse battery".toCharArray())
            val bytes = output.toByteArray()
            assertFalse(String(bytes, StandardCharsets.ISO_8859_1).contains("news.ycombinator.com"))

            TraderBackupManager(target, targetStore).restoreEncrypted(
                ByteArrayInputStream(bytes),
                "correct horse battery".toCharArray()
            )

            assertEquals(sourceStore.list(), targetStore.list())
            assertEquals(1, targetStore.list().size)
            assertEquals(false, targetStore.list().single().enabled)
            assertEquals("temporary refresh error", targetStore.list().single().lastError)
            assertEquals(1_700_000_000_000L, targetStore.list().single().lastCheckedAt)
        } finally {
            sourceStore.replaceAll(emptyList())
            targetStore.replaceAll(emptyList())
            source.close()
            target.close()
        }
    }

    @Test
    fun schemaSeventeenBackupBackfillsClaimProvenanceFromTheSavedSource() {
        val database = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val root = JSONObject()
                .put("formatVersion", 13)
                .put("databaseSchemaVersion", 17)
            listOf(
                "problems", "planSteps", "activityEvents", "evidence", "opportunities",
                "workflowRuns", "workflowSteps", "workflowEvents", "discoverySources",
                "proofAssets", "discoveryStrategies", "discoveryRuns", "sourceRuns", "discoveryDocuments",
                "organizationPeople", "organizationPersonAliases", "organizationPersonIdentityDecisions",
                "buyerRequirements", "buyerRequirementItems", "buyerRequirementEvidence",
                "supplierOffers", "supplierOfferItems", "supplierOfferEvidence", "sourcingReviews",
                "businessActivityEvents", "products", "productEvidence",
                "fitAssessments", "fitAssessmentEvidence", "fitAssessmentOverrides"
            ).forEach { root.put(it, JSONArray()) }
            root.put("organizations", JSONArray().put(
                JSONObject().put("id", "org").put("canonicalName", "Acme")
                    .put("createdAt", 1).put("updatedAt", 1)
            ))
            root.put("organizationSources", JSONArray().put(
                JSONObject().put("id", "source").put("organizationId", "org")
                    .put("sourceKind", OrganizationSourceKind.MANUAL_REFERENCE)
                    .put("title", "Capabilities").put("url", "https://acme.example/capabilities")
                    .put("excerpt", "Acme manufactures precision components.")
                    .put("capturedAt", 42)
            ))
            root.put("organizationClaims", JSONArray().put(
                JSONObject().put("id", "claim").put("organizationId", "org")
                    .put("sourceId", "source").put("field", "Capability")
                    .put("statement", "Manufactures precision components.")
                    .put("reviewState", OrganizationClaimState.SUPPORTED)
                    .put("createdAt", 40).put("updatedAt", 43).put("reviewedAt", 43)
            ))

            val claim = TraderBackupManager(database).decodeSnapshot(root.toString()).organizationClaims.single()
            assertEquals("Acme manufactures precision components.", claim.evidenceExcerpt)
            assertEquals(42L, claim.sourceCapturedAt)
            assertEquals(OrganizationClaimExtractionMethod.OPERATOR_ENTERED, claim.extractionMethod)
            assertEquals(OrganizationClaimExtractionMethod.LEGACY_BACKUP_EXTRACTOR_ID, claim.extractorId)
            assertEquals("snapshot-v13", claim.extractorVersion)
            assertEquals(40L, claim.extractedAt)
            assertEquals(OrganizationClaimState.SUPPORTED, claim.reviewState)
        } finally {
            database.close()
        }
    }

    @Test
    fun schemaEighteenBackupRemainsReadableWithoutPersonProfileFacts() {
        val database = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val snapshot = TraderBackupManager(database).decodeSnapshot(emptyBackupRoot(18, 14).toString())
            assertTrue(snapshot.organizationPersonFacts.isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun schemaNineteenBackupRequiresThePersonProfileFactsArray() {
        val database = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val result = runCatching { TraderBackupManager(database).decodeSnapshot(emptyBackupRoot(19, 15).toString()) }
            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("person profile facts"))
        } finally {
            database.close()
        }
    }

    @Test
    fun schemaThreeBackupSnapshotRemainsReadableWithoutOpportunityRows() {
        val database = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val legacy = JSONObject()
                .put("formatVersion", 1)
                .put("databaseSchemaVersion", 3)
                .put("problems", JSONArray())
                .put("planSteps", JSONArray())
                .put("activityEvents", JSONArray())
                .put("evidence", JSONArray())
                .put("workflowRuns", JSONArray())
                .put("workflowSteps", JSONArray())
                .put("workflowEvents", JSONArray())

            val decoded = TraderBackupManager(database).decodeSnapshot(legacy.toString())
            assertTrue(decoded.opportunities.isEmpty())
            assertTrue(decoded.discoverySources.isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun schemaElevenBackupRemainsReadableWithoutBusinessActivityHistory() {
        val database = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java).allowMainThreadQueries().build()
        try {
            val root = JSONObject().put("formatVersion", 8).put("databaseSchemaVersion", 11)
            listOf(
                "problems", "planSteps", "activityEvents", "evidence", "opportunities", "workflowRuns", "workflowSteps", "workflowEvents",
                "discoverySources", "proofAssets", "discoveryStrategies", "organizationPeople", "buyerRequirements",
                "buyerRequirementItems", "buyerRequirementEvidence", "supplierOffers", "supplierOfferItems",
                "supplierOfferEvidence", "sourcingReviews"
            ).forEach { root.put(it, JSONArray()) }
            val decoded = TraderBackupManager(database).decodeSnapshot(root.toString())
            assertTrue(decoded.businessActivityEvents.isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun schemaTwelveBackupRequiresBusinessActivityHistoryArray() {
        val database = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java).allowMainThreadQueries().build()
        try {
            val root = JSONObject().put("formatVersion", 9).put("databaseSchemaVersion", 12)
            listOf(
                "problems", "planSteps", "activityEvents", "evidence", "opportunities", "workflowRuns", "workflowSteps", "workflowEvents",
                "discoverySources", "proofAssets", "discoveryStrategies", "organizationPeople", "buyerRequirements",
                "buyerRequirementItems", "buyerRequirementEvidence", "supplierOffers", "supplierOfferItems",
                "supplierOfferEvidence", "sourcingReviews"
            ).forEach { root.put(it, JSONArray()) }
            var rejected = false
            try {
                TraderBackupManager(database).decodeSnapshot(root.toString())
            } catch (failure: IllegalArgumentException) {
                rejected = failure.message?.contains("business activity history") == true
            }
            assertTrue(rejected)
        } finally {
            database.close()
        }
    }

    @Test
    fun schemaEighteenCaptureWithoutClassificationStateRestoresAsUnclassified() {
        val database = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val capture = JSONObject()
                .put("id", "legacy-capture")
                .put("captureMethod", CaptureMethod.MANUAL_NOTE)
                .put("title", "Legacy capture")
                .put("content", "Original source content is preserved.")
                .put("sourceUri", JSONObject.NULL)
                .put("sourceLabel", "Manual note")
                .put("capturedAt", 100)
                .put("sourceTimestamp", JSONObject.NULL)
                .put("contentHash", "a".repeat(64))
                .put("dedupeKey", "b".repeat(64))
                .put("triageStatus", CaptureTriageStatus.UNREVIEWED)
                .put("suggestedType", JSONObject.NULL)
                .put("suggestionReason", JSONObject.NULL)
                .put("suggestionConfidence", JSONObject.NULL)
                .put("confirmedType", JSONObject.NULL)
                .put("promotedEntityType", JSONObject.NULL)
                .put("promotedEntityId", JSONObject.NULL)
                .put("reviewedAt", JSONObject.NULL)
                .put("updatedAt", 100)
            val root = legacySnapshotRoot(databaseSchemaVersion = 18)
                .put("captures", JSONArray().put(capture))

            val decoded = TraderBackupManager(database).decodeSnapshot(root.toString())

            assertEquals(1, decoded.captures.size)
            assertEquals(CaptureClassificationState.UNCLASSIFIED, decoded.captures.single().classificationState)
            assertEquals(CaptureTriageStatus.UNREVIEWED, decoded.captures.single().triageStatus)
            assertEquals("Original source content is preserved.", decoded.captures.single().content)
        } finally {
            database.close()
        }
    }

    @Test
    fun schemaNineteenCaptureMissingClassificationStateIsRejected() {
        val database = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val capture = JSONObject()
                .put("id", "invalid-capture")
                .put("captureMethod", CaptureMethod.MANUAL_NOTE)
                .put("title", "Legacy capture")
                .put("content", "Original source content is preserved.")
                .put("sourceUri", JSONObject.NULL)
                .put("sourceLabel", JSONObject.NULL)
                .put("capturedAt", 100)
                .put("sourceTimestamp", JSONObject.NULL)
                .put("contentHash", "a".repeat(64))
                .put("dedupeKey", "b".repeat(64))
                .put("triageStatus", CaptureTriageStatus.UNREVIEWED)
                .put("suggestedType", JSONObject.NULL)
                .put("suggestionReason", JSONObject.NULL)
                .put("suggestionConfidence", JSONObject.NULL)
                .put("confirmedType", JSONObject.NULL)
                .put("promotedEntityType", JSONObject.NULL)
                .put("promotedEntityId", JSONObject.NULL)
                .put("reviewedAt", JSONObject.NULL)
                .put("updatedAt", 100)
            val root = legacySnapshotRoot(databaseSchemaVersion = 19)
                .put("captures", JSONArray().put(capture))
            var rejected = false
            try {
                TraderBackupManager(database).decodeSnapshot(root.toString())
            } catch (failure: IllegalArgumentException) {
                rejected = failure.message?.contains("classification state") == true
            }
            assertTrue(rejected)
        } finally {
            database.close()
        }
    }

    private fun legacySnapshotRoot(databaseSchemaVersion: Int): JSONObject {
        val root = JSONObject()
            .put("formatVersion", if (databaseSchemaVersion >= 18) 14 else 13)
            .put("databaseSchemaVersion", databaseSchemaVersion)
        listOf(
            "problems", "planSteps", "activityEvents", "evidence", "opportunities",
            "workflowRuns", "workflowSteps", "workflowEvents", "discoverySources",
            "proofAssets", "discoveryStrategies", "organizationPeople",
            "organizationPersonAliases", "organizationPersonIdentityDecisions",
            "buyerRequirements", "buyerRequirementItems", "buyerRequirementEvidence",
            "supplierOffers", "supplierOfferItems", "supplierOfferEvidence",
            "sourcingReviews", "businessActivityEvents", "products", "productEvidence",
            "fitAssessments", "fitAssessmentEvidence", "fitAssessmentOverrides"
        ).forEach { root.put(it, JSONArray()) }
        return root
    }

    @Test
    fun wrongPassphraseDoesNotModifyExistingWorkspace() = runBlocking {
        val source = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        val target = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            seedCompleteWorkspace(source)
            target.problemDao().insert(problem("keep-me", "Existing local data"))
            val output = ByteArrayOutputStream()
            TraderBackupManager(source).exportEncrypted(output, "correct horse battery".toCharArray())

            var rejected = false
            try {
                TraderBackupManager(target).restoreEncrypted(
                    ByteArrayInputStream(output.toByteArray()),
                    "wrong password value".toCharArray()
                )
            } catch (_: IllegalArgumentException) {
                rejected = true
            }

            assertTrue(rejected)
            assertEquals(listOf("keep-me"), target.problemDao().getAll().map { it.id })
        } finally {
            source.close()
            target.close()
        }
    }

    @Test
    fun tamperedBackupDoesNotModifyExistingWorkspace() = runBlocking {
        val source = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        val target = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            seedCompleteWorkspace(source)
            target.problemDao().insert(problem("keep-me", "Existing local data"))
            val output = ByteArrayOutputStream()
            TraderBackupManager(source).exportEncrypted(output, "correct horse battery".toCharArray())
            val corrupted = output.toByteArray().also { it[it.lastIndex] = (it.last().toInt() xor 0x01).toByte() }

            var rejected = false
            try {
                TraderBackupManager(target).restoreEncrypted(
                    ByteArrayInputStream(corrupted),
                    "correct horse battery".toCharArray()
                )
            } catch (_: IllegalArgumentException) {
                rejected = true
            }

            assertTrue(rejected)
            assertEquals(listOf("keep-me"), target.problemDao().getAll().map { it.id })
        } finally {
            source.close()
            target.close()
        }
    }

    @Test
    fun backupRequiresAtLeastTwelvePassphraseCharacters() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            var rejected = false
            try {
                TraderBackupManager(database).exportEncrypted(ByteArrayOutputStream(), "short".toCharArray())
            } catch (_: IllegalArgumentException) {
                rejected = true
            }
            assertTrue(rejected)
        } finally {
            database.close()
        }
    }

    private suspend fun seedCompleteWorkspace(database: TraderDatabase) {
        val now = 1_700_000_000_000L
        database.problemDao().insert(problem("case-1", "CONFIDENTIAL_CASE_TITLE"))
        database.planStepDao().insert(
            PlanStepEntity("plan-1", "case-1", "Research", "Reason", "manual.task", "Expected result", "DONE", 0, now, now + 1)
        )
        database.activityDao().insert(
            ActivityEventEntity("activity-1", "case-1", "details_updated", "Changed", "Private details", now + 2)
        )
        database.evidenceDao().insert(
            EvidenceEntity("evidence-1", "case-1", "Source", "Private evidence", "https://example.test/source", "url", "VERIFIED", now + 3)
        )
        database.opportunityDao().insert(
            OpportunityEntity(
                id = "opportunity-1",
                problemId = "case-1",
                lane = "TRADE",
                organizationName = "Example Manufacturing",
                opportunityName = "Industrial tooling introduction",
                contactName = "Buyer contact",
                contactRoute = "buyer@example.test",
                fitNotes = "Buyer requirement is supported by the attached technical evidence.",
                stage = "CONTACTED",
                nextAction = "Follow up on the technical specification",
                followUpAt = now + 86_400_000L,
                createdAt = now + 3,
                updatedAt = now + 4
            )
        )
        database.workflowRunDao().insert(
            WorkflowRunEntity("run-1", "case-1", "Review", "DRAFT", "idempotency-1", now, now + 4, null, null, null)
        )
        database.workflowStepDao().insert(
            WorkflowStepEntity(
                id = "workflow-step-1",
                workflowRunId = "run-1",
                title = "Review source",
                capabilityId = "manual.task",
                inputJson = """{"source":"https://example.test"}""",
                expectedPostcondition = "Evidence reviewed",
                status = "PENDING",
                position = 0,
                retrySafe = true,
                requiresApproval = false,
                payloadHash = "payload-hash",
                approvedPayloadHash = "approval-hash",
                approvedAt = now + 5,
                attemptCount = 1,
                lastError = null,
                createdAt = now,
                updatedAt = now + 5,
                startedAt = null,
                finishedAt = null
            )
        )
        database.workflowEventDao().insert(
            WorkflowEventEntity("workflow-event-1", "run-1", "workflow-step-1", "approval_granted", null, null, "Approved", "Exact payload", now + 6)
        )
        database.discoveryRunDao().insert(DiscoveryRunEntity("discovery-run-1", null, "Find buyer requirements", "COMPLETED", now + 7, now + 8, now + 10, null, null))
        database.sourceRunDao().insert(SourceRunEntity("source-run-1", "discovery-run-1", "source-1", "rss.atom", "SUCCEEDED", now + 8, now + 9, 3, null, null))
        database.discoveryDocumentDao().insert(DiscoveryDocumentEntity("finding-1", "discovery-run-1", "source-1", "Example Feed", "native-1", "Buyer requirement", "https://example.test/requirement", "CNC machining requirement", now + 7, now + 9))
        CaptureRepository(database).capture(
            CaptureDraft(
                captureMethod = CaptureMethod.SHARED_TEXT,
                title = "Shared note",
                content = "A supplier sent a catalogue link; review before classifying.",
                sourceUri = "https://supplier.example/catalogue?session=discard-me",
                sourceLabel = "Android share",
                capturedAt = now + 9
            )
        )
        database.organizationDao().insert(
            OrganizationEntity("org-1", "Acme Industrial", "https://acme.example", "acme.example", "Poland", "Kraków", "Industrial machining", "User-entered note", now + 10, now + 11)
        )
        database.organizationSourceDao().insert(
            OrganizationSourceEntity("org-source-1", "org-1", OrganizationSourceKind.DISCOVERY_RESULT, "Acme RFQ", "https://acme.example/rfq", "Public requirement page", now + 12)
        )
        database.organizationClaimDao().insert(
            OrganizationClaimEntity(
                "org-claim-1", "org-1", "org-source-1", "Buyer requirement",
                "Requests 500 machined parts per quarter.", OrganizationClaimState.SUPPORTED, null,
                now + 13, now + 12, now + 13,
                evidenceExcerpt = "Public requirement page",
                sourceCapturedAt = now + 12,
                extractionMethod = OrganizationClaimExtractionMethod.OPERATOR_ENTERED,
                extractorId = OrganizationClaimExtractionMethod.OPERATOR_EXTRACTOR_ID,
                extractorVersion = OrganizationClaimExtractionMethod.OPERATOR_EXTRACTOR_VERSION,
                extractedAt = now + 13
            )
        )
        database.organizationPersonDao().insert(
            OrganizationPersonEntity("org-person-1", "org-1", "Ada Buyer", "Procurement Manager", "ada@acme.example", "+48 600 000 000", "https://www.linkedin.com/in/ada-buyer", "User-confirmed contact", now + 14, now + 15)
        )
        database.organizationPersonFactDao().insert(
            OrganizationPersonFactEntity(
                id = "org-person-fact-1", organizationId = "org-1", personId = "org-person-1", sourceId = "org-source-1",
                field = "Responsibilities", statement = "Ada Buyer handles procurement.", reviewState = OrganizationPersonFactState.SUPPORTED,
                reviewNote = "Reviewed against the saved source.", reviewedAt = now + 16, createdAt = now + 15, updatedAt = now + 16,
                evidenceExcerpt = "Public requirement page", sourceCapturedAt = now + 12,
                extractionMethod = OrganizationPersonFactExtractionMethod.OPERATOR_ENTERED,
                extractorId = OrganizationPersonFactExtractionMethod.OPERATOR_EXTRACTOR_ID,
                extractorVersion = OrganizationPersonFactExtractionMethod.OPERATOR_EXTRACTOR_VERSION,
                extractedAt = now + 15
            )
        )
        database.buyerRequirementDao().insert(BuyerRequirementEntity("buyer-req-1", "org-1", "CNC housings", "Buyer request", "OPEN", "Poland", "Kraków", "Q1 2027", "EUR", null, null, now + 16, now + 17, now + 26))
        database.buyerRequirementLineItemDao().insert(BuyerRequirementLineItemEntity("buyer-item-1", "buyer-req-1", "Aluminium housing", "6082-T6", "100", "pcs", 2500, now + 18))
        database.supplierOfferDao().insert(SupplierOfferEntity("offer-1", "org-1", "Machining offer", "Supplier-stated", "AVAILABLE", "EUR", "Türkiye", "Gaziantep", null, now + 19, now + 20, now + 27))
        database.supplierOfferLineItemDao().insert(SupplierOfferLineItemEntity("offer-item-1", "offer-1", "Aluminium housing", "6082-T6", "Aluminium", "150", "pcs", "50", 2200, "EUR", 21, now + 21))
        database.supplierOfferEvidenceDao().insert(SupplierOfferEvidenceEntity("offer-evidence-1", "offer-1", "org-source-1", now + 22))
        database.sourcingReviewDao().insert(SourcingReviewEntity("review-1", "buyer-req-1", "offer-1", SourcingReviewStatus.SHORTLISTED, "Human review", now + 23, now + 24))
        database.businessActivityDao().insert(
            BusinessActivityEntity(
                "business-activity-1", "org-1", "Acme Industrial", BusinessActivityEntityType.ORGANIZATION,
                "org-1", "Acme Industrial", BusinessActivityAction.CREATED, null, null,
                "Company dossier created", "", now + 25
            )
        )
    }

    private fun problem(id: String, title: String) = ProblemEntity(
        id = id,
        title = title,
        description = "Description",
        desiredOutcome = "Outcome",
        constraintsText = "Constraints",
        category = "General",
        status = "OPEN",
        inputKind = "manual",
        originalContent = "Original content",
        sourceUri = null,
        outcomeNote = "",
        createdAt = 1_700_000_000_000L,
        updatedAt = 1_700_000_000_001L,
        archivedAt = null
    )

    private fun emptyBackupRoot(schemaVersion: Int, formatVersion: Int): JSONObject {
        val root = JSONObject()
            .put("formatVersion", formatVersion)
            .put("databaseSchemaVersion", schemaVersion)
        listOf(
            "problems", "planSteps", "activityEvents", "evidence", "opportunities",
            "workflowRuns", "workflowSteps", "workflowEvents", "discoverySources",
            "proofAssets", "discoveryStrategies", "discoveryRuns", "sourceRuns", "discoveryDocuments",
            "organizations", "organizationSources", "organizationClaims", "organizationPeople",
            "organizationPersonAliases", "organizationPersonIdentityDecisions",
            "buyerRequirements", "buyerRequirementItems", "buyerRequirementEvidence",
            "supplierOffers", "supplierOfferItems", "supplierOfferEvidence", "sourcingReviews",
            "businessActivityEvents", "products", "productEvidence",
            "fitAssessments", "fitAssessmentEvidence", "fitAssessmentOverrides"
        ).forEach { root.put(it, JSONArray()) }
        return root
    }

}
