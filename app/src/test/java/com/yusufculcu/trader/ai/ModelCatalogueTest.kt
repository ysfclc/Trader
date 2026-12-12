package com.yusufculcu.trader.ai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ModelCatalogueTest {

    private fun device(
        totalRam: Long = 12_000_000_000L,
        availRam: Long = 6_000_000_000L,
        freeStorage: Long = 40_000_000_000L,
        abi: String = "arm64-v8a",
    ) = DeviceProfile(totalRam, availRam, freeStorage, 35, abi, false)

    @Test
    fun catalogueIsValidAndCandidatesAreSeparated() {
        assertTrue(TraderModelCatalog.isCatalogValid())
        assertEquals(3, TraderModelCatalog.CATALOG_VERSION)
        for (candidate in TraderModelCatalog.candidates) {
            assertNull("candidate ${candidate.id} must not be runnable", TraderModelCatalog.find(candidate.id))
            assertTrue(candidate.reason.isNotBlank())
        }
        for (entry in TraderModelCatalog.entries) {
            assertEquals(ModelAvailability.RUNNABLE, entry.availability)
            assertFalse(entry.gated)
            assertTrue(entry.jobs.isNotEmpty())
            assertEquals(64, entry.sha256.length)
        }
        assertNotNull(TraderModelCatalog.find("gemma4-e2b-it"))
        assertNotNull(TraderModelCatalog.find("gemma4-e4b-it"))
    }

    @Test
    fun recommendationPicksSmallRouterAndFittingAnalyst() {
        val recommendation = ModelFitEvaluator.recommend(device(), emptySet())
        assertEquals("qwen3-0.6b", recommendation.jobAssignments[ModelJob.ROUTER])
        assertNotNull(recommendation.jobAssignments[ModelJob.ANALYST])
        assertTrue(recommendation.downloadBytes > 0)
        assertTrue(recommendation.explanation.contains("self test"))
    }

    @Test
    fun recommendationOnTinyStorageDoesNotOfferHugeModels() {
        val recommendation = ModelFitEvaluator.recommend(
            device(freeStorage = 500_000_000L, availRam = 1_000_000_000L), emptySet(),
        )
        assertFalse(recommendation.jobAssignments.values.contains("gemma4-e4b-it"))
        assertFalse(recommendation.jobAssignments.values.contains("gemma4-e2b-it"))
        val e4bFit = ModelFitEvaluator.evaluate(
            TraderModelCatalog.find("gemma4-e4b-it")!!,
            device(freeStorage = 500_000_000L), alreadyInstalled = false,
        )
        assertEquals(FitLevel.DOES_NOT_FIT, e4bFit.level)
    }

    @Test
    fun unsupportedAbiFailsClosed() {
        val fit = ModelFitEvaluator.evaluate(
            TraderModelCatalog.defaultModel(), device(abi = "armeabi-v7a"), alreadyInstalled = false,
        )
        assertEquals(FitLevel.DOES_NOT_FIT, fit.level)
    }

    @Test
    fun deleteGuardProtectsActiveModelAndAssignmentWorks() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = TraderModelStore(context)
        val small = TraderModelCatalog.find("qwen3-0.6b")!!
        val analyst = TraderModelCatalog.find("qwen3-1.7b")!!
        installFake(context, small)
        installFake(context, analyst)
        val freshStore = TraderModelStore(context)
        assertTrue(freshStore.setActiveModel(small.id))
        val blocked = freshStore.deleteModel(small.id)
        assertTrue(blocked is TraderModelStore.DeleteResult.Blocked)
        assertTrue(freshStore.assignJob(ModelJob.ANALYST, analyst.id))
        assertEquals(analyst.id, freshStore.assignedModelId(ModelJob.ANALYST))
        assertFalse(freshStore.assignJob(ModelJob.EMBEDDING, analyst.id))
        val deleted = freshStore.deleteModel(small.id, replacementId = analyst.id)
        assertTrue(deleted is TraderModelStore.DeleteResult.Deleted)
        assertEquals(analyst.id, freshStore.activeModelId())
        assertNull(freshStore.installedFile(small))
    }

    @Test
    fun benchmarkHistoryRoundTrips() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = TraderModelStore(context)
        val benchmark = ModelBenchmark(
            modelId = "qwen3-0.6b", ranAtEpochMs = 123L, deviceModel = "Test Phone", androidSdk = 35,
            runtimeVersion = ModelSelfTest.RUNTIME_VERSION, loadAndFirstAnswerMs = 900, totalMs = 4000,
            jsonActionValid = true, toolChoiceValid = true, extractionValid = false,
            turkishHandled = false, polishHandled = true, englishHandled = true,
            availableRamBeforeBytes = 5_000_000_000L, availableRamAfterBytes = 4_500_000_000L,
        )
        store.recordBenchmark(benchmark)
        val history = store.benchmarkHistory("qwen3-0.6b")
        assertEquals(1, history.size)
        assertEquals(4, history.first().passedChecks)
        assertEquals("Test Phone", history.first().deviceModel)
    }

    private fun installFake(context: Context, spec: TraderModelSpec) {
        val dir = File(context.filesDir, "trader-models").apply { mkdirs() }
        val file = File(dir, spec.fileName)
        // Sparse file: exact catalogue length without writing gigabytes.
        java.io.RandomAccessFile(file, "rw").use { it.setLength(spec.sizeBytes) }
        File(dir, spec.fileName + ".sha256").writeText(spec.sha256)
    }
}
