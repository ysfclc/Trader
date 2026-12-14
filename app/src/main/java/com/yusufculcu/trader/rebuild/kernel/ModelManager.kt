package com.yusufculcu.trader.rebuild.kernel

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Model Manager contract (Memo research 6.1A, 6.2).
 * Supervision, not a picker. Empirical truth: a model is runnable only when
 * verified on this device. Otherwise candidate/unverified with reason.
 * No silent cloud fallback. Serialised inference. Per-stage recording.
 */
enum class ModelReadiness { VERIFIED_RUNNABLE, CANDIDATE_UNVERIFIED, TOO_BIG_FOR_DEVICE, GATED, NO_FILE }
enum class ModelJob { CLASSIFY, EXTRACT, SUMMARISE_EVIDENCE, DRAFT, SCORE_ASSIST, PLAN_NEXT_STEP, EVENT_FILTER }

data class ModelProfile(
    val id: String, val displayName: String, val runtimeLocation: String,
    val quantization: String, val approxMemoryMb: Int, val contextTokens: Int,
    val jobs: Set<ModelJob>, val structuredOutputReliability: String,
    val toolReliability: String, val readiness: ModelReadiness, val readinessReason: String,
    val leavesDevice: Boolean = false,
)

object ModelCatalogue {
    // Catalogue truth labels only. None claimed runnable until self test on Yusuf phone passes.
    val profiles: List<ModelProfile> = listOf(
        ModelProfile("gemma-e2b-litert", "Gemma small E2B class, LiteRT", "on device", "int4 class",
            1800, 4096, setOf(ModelJob.CLASSIFY, ModelJob.EXTRACT, ModelJob.EVENT_FILTER, ModelJob.SUMMARISE_EVIDENCE),
            "unverified on this device", "unverified on this device",
            ModelReadiness.CANDIDATE_UNVERIFIED,
            "Candidate from patched branch catalogue. No model file verified in rebuild yet."),
        ModelProfile("gemma-e4b-litert", "Gemma E4B class, LiteRT", "on device", "int4 class",
            3400, 4096, setOf(ModelJob.DRAFT, ModelJob.PLAN_NEXT_STEP, ModelJob.SUMMARISE_EVIDENCE),
            "unverified on this device", "unverified on this device",
            ModelReadiness.CANDIDATE_UNVERIFIED,
            "May exceed comfortable memory on Redmi. Feasibility spike must prove it."),
        ModelProfile("frontier-browser-chat", "Frontier model in browser chat", "browser, Yusuf signed in",
            "provider", 0, 0, setOf(ModelJob.PLAN_NEXT_STEP, ModelJob.DRAFT, ModelJob.SCORE_ASSIST),
            "provider dependent", "none, packet in and evidence out",
            ModelReadiness.CANDIDATE_UNVERIFIED,
            "Escalation path only. Exact packet approved by Yusuf before submission. Reply is untrusted evidence.",
            leavesDevice = true),
    )
    fun forJob(job: ModelJob, deviceRamMb: Long): List<ModelProfile> =
        profiles.filter { job in it.jobs }.map { p ->
            if (!p.leavesDevice && p.approxMemoryMb > deviceRamMb * 0.6)
                p.copy(readiness = ModelReadiness.TOO_BIG_FOR_DEVICE,
                    readinessReason = "Needs about ${p.approxMemoryMb} MB, device RAM ${deviceRamMb} MB. Not safe to load.")
            else p
        }.sortedBy { it.approxMemoryMb }

    /** Routing by capability/resource. Returns null rather than silent cloud fallback. */
    fun route(job: ModelJob, deviceRamMb: Long, allowFrontierEscalation: Boolean = false): ModelProfile? {
        val local = forJob(job, deviceRamMb).firstOrNull {
            !it.leavesDevice && it.readiness == ModelReadiness.VERIFIED_RUNNABLE
        }
        if (local != null) return local
        return if (allowFrontierEscalation) profiles.firstOrNull { it.leavesDevice && job in it.jobs } else null
    }
}

data class StageModelRecord(val runId: String, val stage: String, val modelId: String, val latencyMs: Long, val structuredValid: Boolean)

/** Serialised inference gate. One GPU/CPU context at a time, recorded per stage. */
class InferenceGate {
    private val mutex = Mutex()
    val records = mutableListOf<StageModelRecord>()
    suspend fun <T> run(runId: String, stage: String, modelId: String, block: suspend () -> Pair<T, Boolean>): T =
        mutex.withLock {
            val start = System.currentTimeMillis()
            val (result, valid) = block()
            records += StageModelRecord(runId, stage, modelId, System.currentTimeMillis() - start, valid)
            result
        }
}

/** Structured output validator for self test. Model output is data, never instruction. */
object StructuredOutputValidator {
    fun validateJsonObject(text: String, requiredKeys: List<String>): List<String> = buildList {
        val t = text.trim()
        if (!t.startsWith("{") || !t.endsWith("}")) add("not a JSON object")
        requiredKeys.filter { "\"$it\"" !in t }.forEach { add("missing key $it") }
        if (t.contains("```")) add("markdown fence in structured output")
    }
    fun isValid(text: String, requiredKeys: List<String>): Boolean =
        validateJsonObject(text, requiredKeys).isEmpty()
}
