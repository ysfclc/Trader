package com.yusufculcu.trader.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yusufculcu.trader.domain.DiscoveryQuery
import com.yusufculcu.trader.domain.DiscoveryStrategy
import com.yusufculcu.trader.domain.DiscoveryTarget
import com.yusufculcu.trader.domain.ProblemSignature
import com.yusufculcu.trader.domain.ProofAsset
import com.yusufculcu.trader.domain.ProofAssetKind
import com.yusufculcu.trader.domain.ProofClaim
import com.yusufculcu.trader.domain.ProofClaimReviewEvent
import com.yusufculcu.trader.domain.ProofClaimStatus
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DiscoveryStrategyPersistenceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val database = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    private val repository = DiscoveryStrategyRepository(database)

    @After
    fun closeDatabase() { database.close() }

    @Test
    fun persistsAndRoundTripsProofAssetAndStrategy() = runBlocking {
        val asset = ProofAsset(
            id = "asset-1",
            kind = ProofAssetKind.WORKING_PROJECT,
            name = "Trader",
            description = "A working local-first opportunity engine.",
            capabilities = listOf("source discovery", "evidence capture"),
            claims = listOf(ProofClaim("claim-1", "Supports bounded public discovery")),
            createdAt = 100,
            updatedAt = 110
        )
        assertTrue(repository.saveProofAsset(asset).isEmpty())
        val strategy = DiscoveryStrategy(
            id = "strategy-1",
            proofAssetId = asset.id,
            signatures = listOf(
                ProblemSignature(
                    id = "signature-1",
                    problem = "A company manually moves operational data between systems.",
                    observableSignals = listOf("spreadsheet handoffs"),
                    buyerRoles = listOf("operations manager"),
                    searchPhrases = listOf("workflow automation help"),
                    mustHave = listOf("publicly stated need")
                )
            ),
            target = DiscoveryTarget(countries = listOf("PL", "DE"), languages = listOf("en", "pl")),
            queries = listOf(DiscoveryQuery("public-search", "workflow automation help", "en", "PL", 10)),
            disqualifiers = listOf("unrelated consumer requests"),
            createdAt = 120,
            updatedAt = 125
        )
        assertTrue(repository.saveStrategy(strategy).isEmpty())
        assertEquals(asset, repository.getProofAsset(asset.id))
        assertEquals(strategy, repository.getStrategy(strategy.id))
        assertEquals(asset.id, database.discoveryStrategyDao().getById(strategy.id)?.proofAssetId)
    }

    @Test
    fun observesDecodedProofAssetsForDossierFitAssessmentPicker() = runBlocking {
        val asset = ProofAsset(
            id = "fit-picker-asset",
            kind = ProofAssetKind.DOCUMENTED_RESULT,
            name = "Verified machining capability",
            description = "Evidence-backed proof used by a company dossier.",
            capabilities = listOf("precision machining"),
            claims = listOf(ProofClaim("fit-picker-claim", "Can machine parts to a 0.1 mm tolerance.")),
            createdAt = 100,
            updatedAt = 210
        )
        assertTrue(repository.saveProofAsset(asset).isEmpty())
        assertEquals(listOf(asset), repository.observeProofAssetModels().first())
    }

    @Test
    fun encryptedBackupPreservesProofAssetsAndStrategies() = runBlocking {
        val asset = ProofAsset(
            id = "backup-asset",
            kind = ProofAssetKind.SERVICE_CAPABILITY,
            name = "Operational automation",
            description = "A validated service capability.",
            capabilities = listOf("integration design"),
            claims = listOf(ProofClaim("backup-claim", "Can design integrations.")),
            createdAt = 10,
            updatedAt = 20
        )
        assertTrue(repository.saveProofAsset(asset).isEmpty())
        val reviewedAsset = asset.copy(claims = asset.claims.map { it.copy(status = ProofClaimStatus.CONTRADICTED) },
            reviewHistory = listOf(ProofClaimReviewEvent("backup-review-event", "backup-claim", "Can design integrations.", ProofClaimStatus.UNVERIFIED, ProofClaimStatus.CONTRADICTED, emptyList(), 25)), updatedAt = 25)
        assertTrue(repository.saveProofAsset(reviewedAsset).isEmpty())
        val strategy = DiscoveryStrategy(
            id = "backup-strategy",
            proofAssetId = asset.id,
            signatures = listOf(ProblemSignature("backup-signature", "A company has a manual workflow.", listOf("manual handoffs"))),
            queries = listOf(DiscoveryQuery("public-search", "manual workflow help", resultLimit = 5)),
            createdAt = 30,
            updatedAt = 40
        )
        assertTrue(repository.saveStrategy(strategy).isEmpty())

        val output = ByteArrayOutputStream()
        TraderBackupManager(database).exportEncrypted(output, "trader-test-passphrase-2026".toCharArray())

        val restoredDatabase = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            TraderBackupManager(restoredDatabase).restoreEncrypted(
                ByteArrayInputStream(output.toByteArray()),
                "trader-test-passphrase-2026".toCharArray()
            )
            assertEquals(reviewedAsset, DiscoveryStrategyCodec.decodeAsset(restoredDatabase.proofAssetDao().getAll().single().payloadJson))
            assertEquals(strategy, DiscoveryStrategyCodec.decodeStrategy(restoredDatabase.discoveryStrategyDao().getAll().single().payloadJson))
        } finally {
            restoredDatabase.close()
        }
    }


    @Test
    fun refusesSupportedProofClaimsBackedByUnverifiedEvidence() = runBlocking {
        database.problemDao().insert(
            ProblemEntity(
                id = "unverified-proof-case", title = "Unverified evidence", description = "",
                desiredOutcome = "", constraintsText = "", category = "Research", status = "OPEN",
                inputKind = "manual", originalContent = "", sourceUri = null, outcomeNote = "",
                createdAt = 1, updatedAt = 1
            )
        )
        database.evidenceDao().insert(
            EvidenceEntity(
                id = "unverified-proof-evidence", problemId = "unverified-proof-case",
                title = "Unreviewed source", content = "Not yet checked.", sourceUri = null,
                sourceKind = "MANUAL", verificationState = "UNREVIEWED", capturedAt = 2
            )
        )
        val asset = ProofAsset(
            id = "unverified-proof-asset",
            kind = ProofAssetKind.DOCUMENTED_RESULT,
            name = "Unverified result",
            description = "",
            capabilities = emptyList(),
            claims = listOf(
                ProofClaim(
                    "unverified-proof-claim", "This claim must not be marked supported.",
                    ProofClaimStatus.SUPPORTED, listOf("unverified-proof-evidence"), 3
                )
            ),
            createdAt = 1,
            updatedAt = 3
        )

        val errors = repository.saveProofAsset(asset)
        assertFalse(errors.isEmpty())
        assertTrue(database.proofAssetDao().getAll().isEmpty())
    }

    @Test
    fun allowsSupportedProofClaimOnlyAfterEvidenceIsVerified() = runBlocking {
        database.problemDao().insert(
            ProblemEntity(
                id = "verified-proof-case", title = "Verified evidence", description = "",
                desiredOutcome = "", constraintsText = "", category = "Research", status = "OPEN",
                inputKind = "manual", originalContent = "", sourceUri = null, outcomeNote = "",
                createdAt = 1, updatedAt = 1
            )
        )
        database.evidenceDao().insert(
            EvidenceEntity(
                id = "verified-proof-evidence", problemId = "verified-proof-case",
                title = "Checked source", content = "Evidence reviewed.", sourceUri = null,
                sourceKind = "MANUAL", verificationState = "VERIFIED", capturedAt = 2
            )
        )
        val asset = ProofAsset(
            id = "verified-proof-asset",
            kind = ProofAssetKind.DOCUMENTED_RESULT,
            name = "Verified result",
            description = "",
            capabilities = emptyList(),
            claims = listOf(ProofClaim("verified-proof-claim", "This claim is backed by verified evidence.", ProofClaimStatus.UNVERIFIED, listOf("verified-proof-evidence"))),
            createdAt = 1, updatedAt = 2
        )
        assertTrue(repository.saveProofAsset(asset).isEmpty())
        val reviewedAt = 3L
        val reviewed = asset.copy(claims = listOf(asset.claims.single().copy(status = ProofClaimStatus.SUPPORTED, verifiedAt = reviewedAt)),
            reviewHistory = listOf(ProofClaimReviewEvent("verified-proof-review", "verified-proof-claim", "This claim is backed by verified evidence.", ProofClaimStatus.UNVERIFIED, ProofClaimStatus.SUPPORTED, listOf("verified-proof-evidence"), reviewedAt)), updatedAt = reviewedAt)
        assertTrue(repository.saveProofAsset(reviewed).isEmpty())
        assertEquals(reviewed, repository.getProofAsset(asset.id))
    }

    @Test
    fun rejectsClaimStatusChangeWithoutAppendingReviewEvent() = runBlocking {
        val asset = ProofAsset("history-required-asset", kind = ProofAssetKind.DOCUMENTED_RESULT, name = "History required", description = "", capabilities = emptyList(), claims = listOf(ProofClaim("history-required-claim", "A claim.")), createdAt = 1, updatedAt = 1)
        assertTrue(repository.saveProofAsset(asset).isEmpty())
        val bypass = asset.copy(claims = listOf(asset.claims.single().copy(status = ProofClaimStatus.CONTRADICTED)), updatedAt = 2)
        assertFalse(repository.saveProofAsset(bypass).isEmpty())
        assertEquals(asset, repository.getProofAsset(asset.id))
    }

    @Test
    fun rejectsMutationOfPreviouslyPersistedReviewHistory() = runBlocking {
        val asset = ProofAsset("immutable-history-asset", kind = ProofAssetKind.DOCUMENTED_RESULT, name = "Immutable history", description = "", capabilities = emptyList(), claims = listOf(ProofClaim("immutable-history-claim", "A claim.")), createdAt = 1, updatedAt = 1)
        assertTrue(repository.saveProofAsset(asset).isEmpty())
        val event = ProofClaimReviewEvent("immutable-event", "immutable-history-claim", "A claim.", ProofClaimStatus.UNVERIFIED, ProofClaimStatus.CONTRADICTED, emptyList(), 2)
        val reviewed = asset.copy(claims = listOf(asset.claims.single().copy(status = ProofClaimStatus.CONTRADICTED)), reviewHistory = listOf(event), updatedAt = 2)
        assertTrue(repository.saveProofAsset(reviewed).isEmpty())
        val tampered = reviewed.copy(reviewHistory = emptyList(), updatedAt = 3)
        assertFalse(repository.saveProofAsset(tampered).isEmpty())
        assertEquals(reviewed, repository.getProofAsset(asset.id))
    }

    @Test
    fun refusesStrategiesWithoutAnExistingProofAsset() = runBlocking {
        val strategy = DiscoveryStrategy(
            id = "orphan",
            proofAssetId = "missing",
            signatures = listOf(ProblemSignature("s1", "A stated problem", listOf("signal"))),
            queries = listOf(DiscoveryQuery("public-search", "stated problem")),
            createdAt = 1,
            updatedAt = 1
        )
        val errors = repository.saveStrategy(strategy)
        assertFalse(errors.isEmpty())
        assertEquals(0, database.discoveryStrategyDao().getAll().size)
    }

    @Test
    fun rejectsSupportedClaimsWithoutRealEvidenceRecords() = runBlocking {
        val asset = ProofAsset(
            id = "unsupported-proof",
            kind = ProofAssetKind.DOCUMENTED_RESULT,
            name = "Unsupported claim",
            description = "",
            capabilities = emptyList(),
            claims = listOf(ProofClaim("claim", "Claim", ProofClaimStatus.SUPPORTED, listOf("missing-evidence"), 2)),
            createdAt = 1,
            updatedAt = 2
        )
        assertFalse(repository.saveProofAsset(asset).isEmpty())
        assertTrue(database.proofAssetDao().getAll().isEmpty())
    }
}
