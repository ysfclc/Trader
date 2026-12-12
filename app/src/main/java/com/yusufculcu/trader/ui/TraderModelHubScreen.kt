package com.yusufculcu.trader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yusufculcu.trader.TraderApplication
import com.yusufculcu.trader.ai.CandidateModel
import com.yusufculcu.trader.ai.FitLevel
import com.yusufculcu.trader.ai.ModelFitEvaluator
import com.yusufculcu.trader.ai.ModelJob
import com.yusufculcu.trader.ai.ModelSelfTest
import com.yusufculcu.trader.ai.TraderModelCatalog
import com.yusufculcu.trader.ai.TraderModelSpec
import com.yusufculcu.trader.ai.TraderModelStore
import com.yusufculcu.trader.ai.TraderModelUpdateChecker
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TraderModelHubScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = context.applicationContext as TraderApplication
    val store = remember(app) { app.modelStore }
    val states by store.states.collectAsState()
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var jobFilter by remember { mutableStateOf<ModelJob?>(null) }
    var detail by remember { mutableStateOf<TraderModelSpec?>(null) }
    var deleteTarget by remember { mutableStateOf<TraderModelSpec?>(null) }
    var message by remember { mutableStateOf("") }
    var testingId by remember { mutableStateOf<String?>(null) }
    val updateChecker = remember(app) { TraderModelUpdateChecker(app) }
    var updateMessage by remember { mutableStateOf("") }

    val device = remember(refresh) { store.deviceProfile() }
    val installedIds = remember(states, refresh) { store.installedIds() }
    val recommendation = remember(device, installedIds) { ModelFitEvaluator.recommend(device, installedIds) }
    val activeId = remember(states, refresh) { store.activeModelId() }

    fun matches(spec: TraderModelSpec): Boolean {
        val jobOk = jobFilter == null || jobFilter in spec.jobs
        val queryOk = query.isBlank() || spec.name.contains(query, true) ||
            spec.jobs.any { it.label.contains(query, true) }
        return jobOk && queryOk
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp).testTag("model-hub"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Local AI models", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Models run on your phone. No silent cloud fallback. Jobs first: router, extractor, analyst, deep reasoning.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "This phone: ${ModelFitEvaluator.gb(device.totalRamBytes)} RAM, ${ModelFitEvaluator.gb(device.availableRamBytes)} free now, " +
                        "${ModelFitEvaluator.gb(device.freeStorageBytes)} storage free, Android SDK ${device.androidSdk}, ${device.cpuAbi}. " +
                        "Models use ${ModelFitEvaluator.gb(store.storageUsedBytes())} of storage.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodyMedium)
            }
        }

        item {
            Card(
                Modifier.fillMaxWidth().testTag("model-recommended"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Recommended for this phone", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(recommendation.explanation, style = MaterialTheme.typography.bodyMedium)
                    for ((job, modelId) in recommendation.jobAssignments) {
                        val spec = TraderModelCatalog.find(modelId)
                        val installed = modelId in installedIds
                        Text(
                            "${job.label}: ${spec?.name ?: modelId}" + if (installed) " (installed)" else " (needs download ${spec?.let { ModelFitEvaluator.gb(it.sizeBytes) } ?: ""})",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val applied = store.applyRecommendation(recommendation)
                                message = if (applied > 0) "Recommended setup applied for $applied job(s)."
                                else "Install the recommended models first, then apply."
                                refresh++
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Use recommended setup") }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    updateMessage = "Checking pinned sources..."
                                    val results = updateChecker.checkAll()
                                    updateMessage = results.values.joinToString("\n") { it.detail }
                                        .ifBlank { "No update information." }
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Check updates") }
                    }
                    if (updateMessage.isNotBlank()) {
                        Text(updateMessage, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Updates are pinned and reviewed. Nothing installs automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    label = { Text("Search models or jobs") },
                    modifier = Modifier.fillMaxWidth().testTag("model-search"),
                    singleLine = true,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = jobFilter == null, onClick = { jobFilter = null }, label = { Text("All jobs") })
                    for (job in ModelJob.entries) {
                        FilterChip(
                            selected = jobFilter == job,
                            onClick = { jobFilter = if (jobFilter == job) null else job },
                            label = { Text(job.label.substringBefore(" /")) },
                        )
                    }
                }
            }
        }

        val installed = TraderModelCatalog.entries.filter { it.id in installedIds && matches(it) }
        val available = TraderModelCatalog.entries.filter { it.id !in installedIds && matches(it) }

        if (installed.isNotEmpty()) {
            item { Text("Installed", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
            items(installed, key = { "installed-${it.id}" }) { spec ->
                ModelCard(
                    spec = spec, store = store, states = states, activeId = activeId,
                    fit = recommendation.fits[spec.id], installed = true, testing = testingId == spec.id,
                    onDetail = { detail = spec },
                    onMessage = { message = it; refresh++ },
                    onDelete = { deleteTarget = spec },
                    onTest = {
                        testingId = spec.id
                        scope.launch {
                            val result = ModelSelfTest.run(context, store, spec)
                            testingId = null
                            message = "${spec.name} self test: ${result.summary()}"
                            refresh++
                        }
                    },
                )
            }
        }

        item { Text("Available to download", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
        if (available.isEmpty()) {
            item {
                Text(
                    "No available models match. Clear the search or job filter.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(available, key = { "available-${it.id}" }) { spec ->
            ModelCard(
                spec = spec, store = store, states = states, activeId = activeId,
                fit = recommendation.fits[spec.id], installed = false, testing = false,
                onDetail = { detail = spec },
                onMessage = { message = it; refresh++ },
                onDelete = { deleteTarget = spec },
                onTest = {},
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Candidates and research", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Known models Trader cannot run yet. Each says exactly what blocks it. None can be downloaded or activated here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(TraderModelCatalog.candidates, key = { "candidate-${it.id}" }) { candidate ->
            CandidateCard(candidate)
        }

        item { DiscoveryStrategyWorkshop(app = app, modelStore = store) }
        item {
            Text(
                "Importing your own .litertlm file is blocked in this version: Trader only runs catalogue models with pinned revision, size and SHA-256. " +
                    "A safe import needs hash display, source warning, compatibility test and explicit activation, which is not built yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 24.dp),
            )
        }
    }

    detail?.let { spec ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(spec.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(spec.description)
                    Text("Jobs: ${spec.jobs.joinToString { it.label }}")
                    Text("Size: ${formatModelSize(spec.sizeBytes)} download. Artifact size is not RAM use.")
                    Text("Context: ${spec.contextTokens?.toString() ?: "not verified for this artifact"}")
                    Text("Languages: ${if (spec.languages.isEmpty()) "not verified in catalogue; self test measures Turkish, Polish, English" else spec.languages.joinToString()}")
                    Text("Modalities: ${spec.modalities.joinToString()}")
                    Text("Tool profile: ${spec.toolProfile}")
                    Text("Backend: ${spec.backendSupport}")
                    Text("Quantization: ${spec.quantization}")
                    Text("License: ${spec.licenseStatus}")
                    Text("Source: ${spec.repository} at revision ${spec.sourceRevision}")
                    Text("File: ${spec.fileName}")
                    Text("SHA-256: ${spec.sha256}")
                    Text("Strengths: ${spec.strengths.joinToString("; ")}")
                    Text("Limitations: ${spec.limitations.joinToString("; ")}")
                    Text(spec.deviceGuidance)
                    Text(spec.updatePolicy)
                    val history = store.benchmarkHistory(spec.id)
                    if (history.isNotEmpty()) {
                        Text("Self test history on this phone:", fontWeight = FontWeight.SemiBold)
                        for (item in history.take(5)) {
                            Text("${java.util.Date(item.ranAtEpochMs)} · ${item.summary()} · ${item.deviceModel} · ${item.runtimeVersion}")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { detail = null }) { Text("Close") } },
        )
    }

    deleteTarget?.let { spec ->
        val isActive = activeId == spec.id
        val replacement = TraderModelCatalog.entries.firstOrNull { it.id != spec.id && it.id in installedIds }
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete ${spec.name}?") },
            text = {
                Text(
                    "This frees about ${formatModelSize(spec.sizeBytes)}." +
                        if (isActive) " It is the active model." +
                            (replacement?.let { " ${it.name} will become active." } ?: " Local AI will be disabled until you install another model.")
                        else "",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val result = store.deleteModel(
                        spec.id,
                        replacementId = if (isActive) replacement?.id else null,
                        disableLocalAi = isActive && replacement == null,
                    )
                    message = when (result) {
                        is TraderModelStore.DeleteResult.Deleted -> "Deleted ${spec.name}, freed ${formatModelSize(result.freedBytes)}."
                        is TraderModelStore.DeleteResult.Blocked -> result.reason
                    }
                    deleteTarget = null
                    refresh++
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Keep") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelCard(
    spec: TraderModelSpec,
    store: TraderModelStore,
    states: Map<String, TraderModelStore.ModelState>,
    activeId: String?,
    fit: com.yusufculcu.trader.ai.ModelFit?,
    installed: Boolean,
    testing: Boolean,
    onDetail: () -> Unit,
    onMessage: (String) -> Unit,
    onDelete: () -> Unit,
    onTest: () -> Unit,
) {
    val state = states[spec.id] ?: TraderModelStore.ModelState(TraderModelStore.Status.NOT_INSTALLED)
    val latestBenchmark = remember(spec.id, installed) { store.benchmarkHistory(spec.id).firstOrNull() }
    Card(Modifier.fillMaxWidth().testTag("model-${spec.id}")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(spec.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(formatModelSize(spec.sizeBytes), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (job in spec.jobs) AssistChip(onClick = {}, label = { Text(job.label.substringBefore(" /")) })
                if (activeId == spec.id) AssistChip(onClick = {}, label = { Text("Active") })
                fit?.let { AssistChip(onClick = {}, label = { Text("Fit: ${it.level.name.lowercase().replace('_', ' ')}") }) }
                latestBenchmark?.let { AssistChip(onClick = {}, label = { Text("Self test ${it.passedChecks}/6") }) }
            }
            Text(
                "Context ${spec.contextTokens?.toString() ?: "unverified"} · ${spec.modalities.firstOrNull() ?: "text"} · " +
                    if (spec.languages.isEmpty()) "languages measured by self test" else spec.languages.joinToString(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            fit?.reasons?.firstOrNull()?.let {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
            if (state.status == TraderModelStore.Status.DOWNLOADING || state.status == TraderModelStore.Status.VERIFYING) {
                LinearProgressIndicator(progress = { state.progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            }
            if (state.detail.isNotBlank()) {
                Text(state.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    state.status == TraderModelStore.Status.DOWNLOADING || state.status == TraderModelStore.Status.VERIFYING ->
                        OutlinedButton(onClick = { store.pause(spec.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Pause") }
                    installed -> {
                        if (activeId != spec.id) {
                            Button(
                                onClick = { onMessage(if (store.setActiveModel(spec.id)) "${spec.name} is now active." else "Could not activate ${spec.name}.") },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("Activate") }
                        }
                        OutlinedButton(onClick = onTest, enabled = !testing, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(if (testing) "Testing..." else "Self test")
                        }
                        OutlinedButton(onClick = onDelete, modifier = Modifier.heightIn(min = 48.dp)) { Text("Delete") }
                    }
                    else -> Button(
                        onClick = { store.download(spec) },
                        enabled = fit?.level != FitLevel.DOES_NOT_FIT,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            when (state.status) {
                                TraderModelStore.Status.PAUSED -> "Resume download"
                                TraderModelStore.Status.FAILED -> "Retry download"
                                else -> "Download"
                            },
                        )
                    }
                }
                TextButton(onClick = onDetail, modifier = Modifier.heightIn(min = 48.dp)) { Text("Details") }
            }
            if (installed) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (job in spec.jobs) {
                        val assigned = store.assignedModelId(job) == spec.id
                        FilterChip(
                            selected = assigned,
                            onClick = {
                                onMessage(
                                    if (store.assignJob(job, spec.id)) "${spec.name} assigned to ${job.label}."
                                    else "Could not assign ${spec.name} to ${job.label}.",
                                )
                            },
                            label = { Text(job.label.substringBefore(" /")) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CandidateCard(candidate: CandidateModel) {
    Card(
        Modifier.fillMaxWidth().testTag("candidate-${candidate.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(candidate.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("~${formatModelSize(candidate.approxSizeBytes)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AssistChip(onClick = {}, label = { Text(candidate.availability.name.lowercase()) })
                if (candidate.gated) AssistChip(onClick = {}, label = { Text("license gated") })
                for (job in candidate.jobs) AssistChip(onClick = {}, label = { Text(job.label.substringBefore(" /")) })
            }
            Text(candidate.reason, style = MaterialTheme.typography.bodySmall)
            Text(candidate.repository, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun formatModelSize(bytes: Long): String = String.format(Locale.getDefault(), "%.0f MB", bytes / 1_000_000f)
