package com.yusufculcu.trader.ai

import android.app.ActivityManager
import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** Trader-owned private model store. Only catalog-pinned models become runnable. */
class TraderModelStore(context: Context) {
    enum class Status { NOT_INSTALLED, DOWNLOADING, VERIFYING, INSTALLED, PAUSED, FAILED }
    data class ModelState(val status: Status, val progress: Float = 0f, val detail: String = "")

    private val app = context.applicationContext
    private val dir = File(app.filesDir, "trader-models").apply { mkdirs() }
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "trader-model-store") }
    private val cancellation = ConcurrentHashMap<String, Boolean>()
    private val mutableStates = MutableStateFlow(TraderModelCatalog.entries.associate { spec ->
        spec.id to if (installedFile(spec) != null) ModelState(Status.INSTALLED, 1f, "Verified local model")
        else ModelState(Status.NOT_INSTALLED, 0f, "Not installed")
    })
    val states: StateFlow<Map<String, ModelState>> = mutableStates
    private val prefs = app.getSharedPreferences("trader_models", Context.MODE_PRIVATE)

    fun activeModelId(): String? = prefs.getString("active_model", null)?.takeIf { installedFile(TraderModelCatalog.find(it) ?: return null) != null }

    fun outputTokenLimit(spec: TraderModelSpec): Int =
        prefs.getInt("output_tokens_${spec.id}", spec.maxOutputTokens)
            .coerceIn(MIN_OUTPUT_TOKENS, spec.maxOutputTokens)

    fun setOutputTokenLimit(spec: TraderModelSpec, value: Int): Int {
        val safe = value.coerceIn(MIN_OUTPUT_TOKENS, spec.maxOutputTokens)
        prefs.edit().putInt("output_tokens_${spec.id}", safe).apply()
        return safe
    }
    fun setActiveModel(id: String): Boolean {
        val spec = TraderModelCatalog.find(id) ?: return false
        if (installedFile(spec) == null) return false
        prefs.edit().putString("active_model", id).apply()
        return true
    }
    fun activeModelFile(): File? = activeModelId()?.let { installedFile(TraderModelCatalog.find(it)!!) }

    /** Per-job assignment. Falls back to the active model when a job has no assignment. */
    fun assignedModelId(job: ModelJob): String? {
        val assigned = prefs.getString("job_${job.name}", null)
        val spec = assigned?.let { TraderModelCatalog.find(it) }
        if (spec != null && job in spec.jobs && installedFile(spec) != null) return spec.id
        return activeModelId()
    }

    fun assignJob(job: ModelJob, modelId: String): Boolean {
        val spec = TraderModelCatalog.find(modelId) ?: return false
        if (job !in spec.jobs || installedFile(spec) == null) return false
        prefs.edit().putString("job_${job.name}", modelId).apply()
        return true
    }

    fun applyRecommendation(recommendation: Recommendation): Int {
        var applied = 0
        for ((job, modelId) in recommendation.jobAssignments) if (assignJob(job, modelId)) applied++
        return applied
    }

    fun installedIds(): Set<String> = TraderModelCatalog.entries.filter { installedFile(it) != null }.map { it.id }.toSet()

    fun storageUsedBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L

    fun deviceProfile(): DeviceProfile = DeviceProfile.measure(app, dir)

    sealed interface DeleteResult {
        data class Deleted(val freedBytes: Long) : DeleteResult
        data class Blocked(val reason: String) : DeleteResult
    }

    /**
     * Deletes an installed model. The active model cannot be deleted unless a replacement
     * installed model is chosen or local AI is explicitly disabled.
     */
    fun deleteModel(id: String, replacementId: String? = null, disableLocalAi: Boolean = false): DeleteResult {
        val spec = TraderModelCatalog.find(id) ?: return DeleteResult.Blocked("Unknown model.")
        if (states.value[id]?.status == Status.DOWNLOADING || states.value[id]?.status == Status.VERIFYING) {
            return DeleteResult.Blocked("Pause the download before deleting ${spec.name}.")
        }
        if (activeModelId() == id) {
            when {
                replacementId != null && replacementId != id -> {
                    if (!setActiveModel(replacementId)) return DeleteResult.Blocked("Replacement model is not installed and verified.")
                }
                disableLocalAi -> prefs.edit().remove("active_model").apply()
                else -> return DeleteResult.Blocked("${spec.name} is the active model. Choose a replacement or disable local AI first.")
            }
        }
        var freed = 0L
        for (suffix in listOf("", ".sha256", ".part")) {
            val file = File(dir, spec.fileName + suffix)
            if (file.exists()) { freed += file.length(); file.delete() }
        }
        val editor = prefs.edit()
        for (job in ModelJob.entries) if (prefs.getString("job_${job.name}", null) == id) editor.remove("job_${job.name}")
        editor.apply()
        publish(id, ModelState(Status.NOT_INSTALLED, 0f, "Deleted; freed ${formatBytes(freed)}"))
        return DeleteResult.Deleted(freed)
    }

    fun recordBenchmark(benchmark: ModelBenchmark) {
        val history = benchmarkHistory(benchmark.modelId).toMutableList()
        history.add(0, benchmark)
        val trimmed = history.take(20)
        val json = org.json.JSONArray()
        for (item in trimmed) json.put(org.json.JSONObject().apply {
            put("modelId", item.modelId); put("ranAt", item.ranAtEpochMs); put("device", item.deviceModel)
            put("sdk", item.androidSdk); put("runtime", item.runtimeVersion)
            put("firstMs", item.loadAndFirstAnswerMs); put("totalMs", item.totalMs)
            put("json", item.jsonActionValid); put("tool", item.toolChoiceValid); put("extract", item.extractionValid)
            put("tr", item.turkishHandled); put("pl", item.polishHandled); put("en", item.englishHandled)
            put("ramBefore", item.availableRamBeforeBytes); put("ramAfter", item.availableRamAfterBytes)
            put("failure", item.failure)
        })
        prefs.edit().putString("benchmarks_${benchmark.modelId}", json.toString()).apply()
    }

    fun benchmarkHistory(modelId: String): List<ModelBenchmark> {
        val raw = prefs.getString("benchmarks_$modelId", null) ?: return emptyList()
        return runCatching {
            val array = org.json.JSONArray(raw)
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                ModelBenchmark(
                    modelId = item.optString("modelId", modelId), ranAtEpochMs = item.optLong("ranAt"),
                    deviceModel = item.optString("device"), androidSdk = item.optInt("sdk"),
                    runtimeVersion = item.optString("runtime"), loadAndFirstAnswerMs = item.optLong("firstMs"),
                    totalMs = item.optLong("totalMs"), jsonActionValid = item.optBoolean("json"),
                    toolChoiceValid = item.optBoolean("tool"), extractionValid = item.optBoolean("extract"),
                    turkishHandled = item.optBoolean("tr"), polishHandled = item.optBoolean("pl"),
                    englishHandled = item.optBoolean("en"), availableRamBeforeBytes = item.optLong("ramBefore"),
                    availableRamAfterBytes = item.optLong("ramAfter"), failure = item.optString("failure"),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun installedFile(spec: TraderModelSpec): File? {
        val file = File(dir, spec.fileName)
        val sidecar = File(dir, spec.fileName + ".sha256")
        return file.takeIf { it.isFile && it.length() == spec.sizeBytes && sidecar.isFile && runCatching { sidecar.readText().trim() == spec.sha256 }.getOrDefault(false) }
    }

    fun hasEnoughStorage(spec: TraderModelSpec): Boolean {
        val stats = StatFs(dir.absolutePath)
        val partial = File(dir, spec.fileName + ".part").length()
        return stats.availableBytes >= (spec.sizeBytes - partial).coerceAtLeast(0L) + STORAGE_RESERVE_BYTES
    }

    fun hasRamHeadroom(spec: TraderModelSpec): Boolean {
        if (spec.minimumFreeRamBytes <= 0L) return true
        val info = ActivityManager.MemoryInfo()
        (app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        return info.availMem >= spec.minimumFreeRamBytes
    }

    fun download(spec: TraderModelSpec) {
        if (!spec.isValidCatalogEntry() || installedFile(spec) != null) return
        if (states.value[spec.id]?.status == Status.DOWNLOADING || states.value[spec.id]?.status == Status.VERIFYING) return
        cancellation[spec.id] = false
        publish(spec.id, ModelState(Status.DOWNLOADING, detail = "Connecting to pinned source"))
        worker.execute { downloadAndVerify(spec) }
    }
    fun pause(id: String) { cancellation[id] = true }

    private fun downloadAndVerify(spec: TraderModelSpec) {
        val partial = File(dir, spec.fileName + ".part")
        val target = File(dir, spec.fileName)
        var connection: HttpURLConnection? = null
        try {
            if (!hasEnoughStorage(spec)) throw IllegalStateException("Not enough free storage for this model and safety reserve.")
            val offset = partial.length().coerceAtMost(spec.sizeBytes)
            if (offset >= spec.sizeBytes) publish(spec.id, ModelState(Status.VERIFYING, 1f, "Verifying existing partial file"))
            else publish(spec.id, ModelState(Status.DOWNLOADING, (offset.toFloat() / spec.sizeBytes), "Resuming at ${formatBytes(offset)}"))
            connection = (URL(spec.pinnedUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000; readTimeout = 45_000; instanceFollowRedirects = true
                if (offset > 0 && offset < spec.sizeBytes) setRequestProperty("Range", "bytes=$offset-")
            }
            val status = connection.responseCode
            if (status !in listOf(HttpURLConnection.HTTP_OK, HttpURLConnection.HTTP_PARTIAL)) throw IllegalStateException("Model source returned HTTP $status")
            val append = offset > 0 && status == HttpURLConnection.HTTP_PARTIAL
            val start = if (append) offset else 0L
            if (!append && partial.exists()) partial.delete()
            connection.inputStream.use { input ->
                FileOutputStream(partial, append).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = start
                    while (true) {
                        if (cancellation[spec.id] == true) throw DownloadPausedException()
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > spec.sizeBytes) throw IllegalStateException("Download exceeded pinned model size.")
                        output.write(buffer, 0, read)
                        if (total % (2 * 1024 * 1024) < read) publish(spec.id, ModelState(Status.DOWNLOADING, total.toFloat() / spec.sizeBytes, "${formatBytes(total)} / ${formatBytes(spec.sizeBytes)}"))
                    }
                    output.fd.sync()
                }
            }
            if (partial.length() != spec.sizeBytes) throw IllegalStateException("Incomplete download: ${partial.length()} of ${spec.sizeBytes} bytes")
            publish(spec.id, ModelState(Status.VERIFYING, 1f, "Checking SHA-256 integrity"))
            val digest = sha256(partial)
            if (!digest.equals(spec.sha256, ignoreCase = true)) { partial.delete(); throw IllegalStateException("SHA-256 verification failed; partial file discarded.") }
            if (target.exists() && !target.delete()) throw IllegalStateException("Could not replace previous model file")
            if (!partial.renameTo(target)) throw IllegalStateException("Verified file could not be installed")
            File(dir, spec.fileName + ".sha256").writeText(spec.sha256)
            publish(spec.id, ModelState(Status.INSTALLED, 1f, "Downloaded and SHA-256 verified"))
            if (activeModelId() == null) setActiveModel(spec.id)
        } catch (_: DownloadPausedException) {
            publish(spec.id, ModelState(Status.PAUSED, partial.length().toFloat() / spec.sizeBytes, "Paused; partial download retained"))
        } catch (error: Exception) {
            publish(spec.id, ModelState(Status.FAILED, detail = error.message ?: "Model download failed"))
        } finally {
            connection?.disconnect()
            cancellation.remove(spec.id)
        }
    }

    private fun publish(id: String, state: ModelState) {
        mutableStates.value = mutableStates.value.toMutableMap().apply { put(id, state) }
    }
    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
    private fun formatBytes(bytes: Long): String = "%.1f MB".format(bytes / 1_000_000f)

    private class DownloadPausedException : Exception()
    companion object { private const val STORAGE_RESERVE_BYTES = 150L * 1024 * 1024; const val MIN_OUTPUT_TOKENS = 128 }
}