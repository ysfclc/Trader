package com.yusufculcu.trader.agent

import com.yusufculcu.trader.ai.TraderLocalInference
import com.yusufculcu.trader.ai.TraderModelCatalog
import com.yusufculcu.trader.ai.ModelJob
import com.yusufculcu.trader.ai.TraderModelStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Intelligence plane: the verified on-device LiteRT-LM model as a stateless
 * bounded worker. Each call is a fresh conversation with one compiled
 * packet; the model holds no run state and grants itself nothing. When no
 * model is installed the worker reports truthfully and the kernel blocks
 * model steps while deterministic tools and the manual queue keep working.
 * There is no silent cloud fallback.
 */
class LocalModelWorker(
    private val modelStore: TraderModelStore,
    private val inference: TraderLocalInference = TraderLocalInference()
) : ModelWorker {

    @Volatile private var attempts: Int = 0
    @Volatile private var valid: Int = 0
    @Volatile private var lastLatencyMillis: Long? = null
    @Volatile private var lastFailure: String? = null

    /** Inference is serialized: never load two large models at once. */
    private val inferenceMutex = Mutex()

    /** The agent loop is a router job; per-job assignment decides the model. */
    val job: ModelJob = ModelJob.ROUTER

    override fun profile(): ModelProfile {
        val activeId = modelStore.assignedModelId(job)
        val spec = activeId?.let { TraderModelCatalog.find(it) }
        val file = spec?.let { modelStore.installedFile(it) }
        val installed = spec != null && file != null
        return ModelProfile(
            modelId = spec?.id ?: "none",
            installed = installed,
            contextBudgetChars = ModelProfile.budgetFor(spec?.maxOutputTokens ?: 700).maxChars,
            maxOutputTokens = spec?.maxOutputTokens ?: 0,
            structuredAttempts = attempts,
            structuredValid = valid,
            lastLatencyMillis = lastLatencyMillis,
            lastFailure = lastFailure,
            readiness = when {
                installed -> "Ready: ${spec!!.name} verified on device, packet budget " +
                    "${ModelProfile.budgetFor(spec.maxOutputTokens).maxChars} chars"
                activeId == null -> "No local model installed. Owner: Yusuf installs one in Model Hub."
                else -> "Active model file missing or unverified. Owner: Yusuf repairs it in Model Hub."
            }
        )
    }

    override suspend fun propose(systemInstruction: String, prompt: String): String =
        inferenceMutex.withLock { proposeLocked(systemInstruction, prompt) }

    private suspend fun proposeLocked(systemInstruction: String, prompt: String): String {
        val spec = modelStore.assignedModelId(job)?.let { TraderModelCatalog.find(it) }
            ?: throw ModelMissingException(
                "No verified local model installed. Install one in Model Hub; no cloud fallback was used."
            )
        val file = modelStore.installedFile(spec)
            ?: throw ModelMissingException(
                "Model ${spec.id} file is missing or unverified. Repair it in Model Hub."
            )
        val started = System.nanoTime()
        attempts++
        return try {
            val output = inference.generate(
                model = spec,
                verifiedModelFile = file,
                systemInstruction = systemInstruction,
                prompt = prompt,
                maxOutputTokens = minOf(modelStore.outputTokenLimit(spec), MAX_ACTION_TOKENS)
            )
            lastLatencyMillis = (System.nanoTime() - started) / 1_000_000
            if (output.trim().startsWith("{")) valid++
            output
        } catch (failure: Exception) {
            lastLatencyMillis = (System.nanoTime() - started) / 1_000_000
            lastFailure = failure.message
            throw failure
        }
    }

    companion object {
        /** One JSON action needs little output; cap it to keep the loop fast. */
        const val MAX_ACTION_TOKENS = 320
    }
}
