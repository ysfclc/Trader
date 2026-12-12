package com.yusufculcu.trader.ai

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import java.io.File

/** Measured device facts. Artifact size is never presented as RAM use. */
data class DeviceProfile(
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val freeStorageBytes: Long,
    val androidSdk: Int,
    val cpuAbi: String,
    val lowMemory: Boolean,
) {
    companion object {
        fun measure(context: Context, storageDir: File): DeviceProfile {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val info = ActivityManager.MemoryInfo()
            manager.getMemoryInfo(info)
            val free = runCatching { StatFs(storageDir.absolutePath).availableBytes }.getOrDefault(0L)
            return DeviceProfile(
                totalRamBytes = info.totalMem,
                availableRamBytes = info.availMem,
                freeStorageBytes = free,
                androidSdk = Build.VERSION.SDK_INT,
                cpuAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
                lowMemory = info.lowMemory,
            )
        }
    }
}

enum class FitLevel { GOOD, TIGHT, RISKY, DOES_NOT_FIT }

data class ModelFit(
    val level: FitLevel,
    val reasons: List<String>,
    val storageAfterInstallBytes: Long,
)

object ModelFitEvaluator {
    const val STORAGE_RESERVE_BYTES = 150L * 1024 * 1024

    fun evaluate(spec: TraderModelSpec, device: DeviceProfile, alreadyInstalled: Boolean): ModelFit {
        val reasons = mutableListOf<String>()
        val storageAfter = if (alreadyInstalled) device.freeStorageBytes else device.freeStorageBytes - spec.sizeBytes
        var level = FitLevel.GOOD
        if (!alreadyInstalled && storageAfter < STORAGE_RESERVE_BYTES) {
            level = FitLevel.DOES_NOT_FIT
            reasons += "Not enough free storage: download is ${gb(spec.sizeBytes)} and only ${gb(device.freeStorageBytes)} is free."
        } else if (!alreadyInstalled) {
            reasons += "Download ${gb(spec.sizeBytes)}, leaving about ${gb(storageAfter)} free."
        }
        if (spec.minimumFreeRamBytes > 0) {
            when {
                device.availableRamBytes < spec.minimumFreeRamBytes -> {
                    if (level != FitLevel.DOES_NOT_FIT) level = FitLevel.RISKY
                    reasons += "Memory risk: this model wants about ${gb(spec.minimumFreeRamBytes)} free RAM before loading and ${gb(device.availableRamBytes)} is free now. Close other apps or pick a smaller model."
                }
                device.availableRamBytes < spec.minimumFreeRamBytes * 3 / 2 -> {
                    if (level == FitLevel.GOOD) level = FitLevel.TIGHT
                    reasons += "Memory is tight but workable: ${gb(device.availableRamBytes)} free RAM now."
                }
                else -> reasons += "RAM headroom looks fine: ${gb(device.availableRamBytes)} free of ${gb(device.totalRamBytes)} total."
            }
        } else {
            reasons += "Smallest memory footprint in the catalogue."
        }
        if (device.lowMemory) {
            if (level == FitLevel.GOOD) level = FitLevel.TIGHT
            reasons += "Android reports low memory right now."
        }
        if (device.cpuAbi != "arm64-v8a" && device.cpuAbi != "x86_64") {
            level = FitLevel.DOES_NOT_FIT
            reasons += "LiteRT-LM Android ships arm64-v8a and x86_64 native libraries; this device reports ${device.cpuAbi}."
        }
        return ModelFit(level, reasons, storageAfter)
    }

    /**
     * Recommended setup for this phone: smallest reliable router/extractor that fits,
     * plus the strongest analyst that fits comfortably. Explains itself, invents nothing.
     */
    fun recommend(device: DeviceProfile, installedIds: Set<String>): Recommendation {
        val runnable = TraderModelCatalog.entries
        val fits = runnable.associateWith { evaluate(it, device, it.id in installedIds) }
        val usable = runnable.filter { fits[it]?.level != FitLevel.DOES_NOT_FIT }
        val router = usable.filter { ModelJob.ROUTER in it.jobs }
            .minByOrNull { it.sizeBytes }
        val analyst = usable.filter { ModelJob.ANALYST in it.jobs && fits[it]?.level in setOf(FitLevel.GOOD, FitLevel.TIGHT) }
            .maxByOrNull { it.sizeBytes }
            ?: usable.filter { ModelJob.ANALYST in it.jobs }.minByOrNull { it.sizeBytes }
        val picks = linkedMapOf<ModelJob, String>()
        router?.let { picks[ModelJob.ROUTER] = it.id; picks[ModelJob.EXTRACTOR] = it.id }
        analyst?.let { picks[ModelJob.ANALYST] = it.id; if (ModelJob.DEEP in it.jobs) picks[ModelJob.DEEP] = it.id }
        val downloadBytes = picks.values.distinct().filter { it !in installedIds }
            .sumOf { id -> runnable.first { it.id == id }.sizeBytes }
        val explanation = buildString {
            if (router != null) append("Router and extractor: ${router.name}, the smallest model that fits, so actions stay fast. ")
            if (analyst != null && analyst.id != router?.id) append("Analyst: ${analyst.name} for evidence work. ")
            if (downloadBytes > 0) append("Total download ${gb(downloadBytes)}, leaving about ${gb(device.freeStorageBytes - downloadBytes)} free. ")
            else append("Everything recommended is already installed. ")
            append("Upstream benchmarks are not used here; run the self test on this phone for real numbers.")
        }
        return Recommendation(picks, downloadBytes, explanation, fits.mapKeys { it.key.id })
    }

    fun gb(bytes: Long): String = "%.1f GB".format(bytes / 1_000_000_000.0)
}

data class Recommendation(
    val jobAssignments: Map<ModelJob, String>,
    val downloadBytes: Long,
    val explanation: String,
    val fits: Map<String, ModelFit>,
)

/** One on-device self test run. Stored locally with device and runtime version. No invented scores. */
data class ModelBenchmark(
    val modelId: String,
    val ranAtEpochMs: Long,
    val deviceModel: String,
    val androidSdk: Int,
    val runtimeVersion: String,
    val loadAndFirstAnswerMs: Long,
    val totalMs: Long,
    val jsonActionValid: Boolean,
    val toolChoiceValid: Boolean,
    val extractionValid: Boolean,
    val turkishHandled: Boolean,
    val polishHandled: Boolean,
    val englishHandled: Boolean,
    val availableRamBeforeBytes: Long,
    val availableRamAfterBytes: Long,
    val failure: String = "",
) {
    val passedChecks: Int get() = listOf(jsonActionValid, toolChoiceValid, extractionValid, turkishHandled, polishHandled, englishHandled).count { it }
    fun summary(): String =
        if (failure.isNotBlank()) "Failed: $failure"
        else "$passedChecks/6 checks passed, first answer ${loadAndFirstAnswerMs} ms, total ${totalMs} ms"
}
