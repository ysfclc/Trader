package com.yusufculcu.trader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yusufculcu.trader.BuildConfig
import com.yusufculcu.trader.agent.AgentOperatorController
import com.yusufculcu.trader.agent.AgentRunStatus
import com.yusufculcu.trader.agent.TraderAccessibilityService

/**
 * SUZEK operator panel, integrated into Field. Yusuf enters a goal, sees
 * model and accessibility readiness, the current run and step, the exact
 * approval payload with approve and reject, pause, takeover, stop, frontier
 * packet preview, evidence cards and the final result. Every button works,
 * queues real work with state, or explains its blocker and owner.
 */
@Composable
fun AgentOperatorSection(
    controller: AgentOperatorController,
    onOpenBrowser: () -> Unit,
    onOpenModels: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by controller.state.collectAsState()
    val context = LocalContext.current
    var goal by remember { mutableStateOf("") }
    var watchTitle by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { controller.refresh() }

    Card(
        modifier = modifier.fillMaxWidth().testTag("agent-operator"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("SUZEK operator", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "Local model proposes one action at a time. Trader kernel owns policy, approvals and truth. " +
                    (if (BuildConfig.ACCESSIBILITY_INCLUDED) {
                        "Hands and eyes: Trader browser and Android apps. "
                    } else {
                        "Hands and eyes in this installable build: Trader browser only. Android app control needs the operator build. "
                    }) +
                    "Bigger questions escalate to a frontier chat only after you approve the exact packet.",
                style = MaterialTheme.typography.bodySmall
            )

            // Readiness, truthful per runtime.
            val profile = state.modelProfile
            Text(
                "Model: " + (profile?.readiness ?: "checking…"),
                style = MaterialTheme.typography.bodySmall
            )
            if (profile != null && !profile.installed) {
                OutlinedButton(onClick = onOpenModels) { Text("Open Model Hub") }
            }
            Text(
                "App control: " + (state.accessibilityReadiness ?: "ready (accessibility service connected)"),
                style = MaterialTheme.typography.bodySmall
            )
            if (BuildConfig.ACCESSIBILITY_INCLUDED && state.accessibilityReadiness != null && !state.killSwitchOn) {
                OutlinedButton(onClick = { TraderAccessibilityService.openSettings(context) }) {
                    Text("Open Android accessibility settings")
                }
            }
            if (BuildConfig.ACCESSIBILITY_INCLUDED) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = state.killSwitchOn,
                        onCheckedChange = { controller.setKillSwitch(it) }
                    )
                    Text("  Accessibility kill switch", style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(
                "Browser: " + (state.browserReadiness ?: "ready (Trader browser open)"),
                style = MaterialTheme.typography.bodySmall
            )
            if (state.browserReadiness != null) {
                OutlinedButton(onClick = onOpenBrowser) { Text("Open Browser tab") }
            }

            OutlinedTextField(
                value = goal,
                onValueChange = { goal = it },
                label = { Text("Goal for SUZEK") },
                placeholder = { Text("Find first-source heel producers in Poland and structure what they offer") },
                modifier = Modifier.fillMaxWidth().testTag("agent-goal"),
                minLines = 2
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { controller.startGoal(goal); goal = "" },
                    enabled = goal.isNotBlank() && !state.busy,
                    modifier = Modifier.testTag("agent-start")
                ) { Text("Start run") }
                OutlinedButton(
                    onClick = { controller.manualSearch(goal) },
                    enabled = goal.isNotBlank() && !state.busy
                ) { Text("Search only (no model)") }
            }
            Text(
                "Search only is deterministic and works without a model. Start run needs a verified local model; " +
                    "there is no silent cloud fallback.",
                style = MaterialTheme.typography.bodySmall
            )

            if (state.message.isNotBlank()) {
                Text(state.message, style = MaterialTheme.typography.bodyMedium)
            }

            // Runs grouped activity; conversation is not the task queue.
            if (state.runs.isNotEmpty()) {
                Text("Runs", fontWeight = FontWeight.Bold)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.runs.take(12).forEach { run ->
                        AssistChip(
                            onClick = { controller.selectRun(run.id) },
                            label = {
                                Text(
                                    (if (run.id == state.selectedRunId) "● " else "") +
                                        run.status.name + " · " + run.goal.take(28)
                                )
                            }
                        )
                    }
                }
            }

            val run = state.selectedRun
            if (run != null) {
                Text(
                    "Run ${run.id.take(8)} · ${run.status} · step ${run.stepCount}/${run.maxSteps} · surface ${run.surface}" +
                        (run.modelId?.let { " · model $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold
                )
                Text(run.goal, style = MaterialTheme.typography.bodyMedium)
                if (run.blocker.isNotBlank()) Text(run.blocker, style = MaterialTheme.typography.bodySmall)
                if (run.finalSummary.isNotBlank()) {
                    Text("Result: ${run.finalSummary}", style = MaterialTheme.typography.bodyMedium)
                }

                val pending = state.pendingApproval
                if (pending != null) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("agent-approval")
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Approval needed. Exact payload:", fontWeight = FontWeight.Bold)
                            Text(pending.approvalPayload.orEmpty(), style = MaterialTheme.typography.bodySmall)
                            Text(
                                "Any change to target or payload resets this approval. " +
                                    "Outreach sends also respect recipient Mon-Fri 09:00-17:00.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { controller.approvePending() },
                                    enabled = !state.busy,
                                    modifier = Modifier.testTag("agent-approve")
                                ) { Text("Approve exact payload") }
                                OutlinedButton(
                                    onClick = { controller.rejectPending() },
                                    enabled = !state.busy
                                ) { Text("Reject") }
                            }
                            OutlinedButton(
                                onClick = { controller.approvePending(urgentOverride = true) },
                                enabled = !state.busy
                            ) { Text("Approve as urgent (skip timing window)") }
                        }
                    }
                }

                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!run.status.isTerminal) {
                        OutlinedButton(
                            onClick = { controller.resume(run.id) },
                            enabled = !state.busy && pending == null
                        ) { Text("Resume") }
                        OutlinedButton(onClick = { controller.pause() }, enabled = state.busy) { Text("Pause") }
                        OutlinedButton(onClick = { controller.takeover() }, enabled = state.busy) { Text("Take over") }
                        OutlinedButton(onClick = { controller.cancel() }) { Text("Stop run") }
                    }
                    OutlinedButton(onClick = onOpenBrowser) { Text("Browser") }
                    OutlinedButton(
                        onClick = { controller.captureFrontierReply() },
                        enabled = !state.busy
                    ) { Text("Capture frontier reply") }
                }
                if (run.status == AgentRunStatus.BLOCKED && profile?.installed != true) {
                    Text(
                        "Blocked owner: Yusuf installs a verified model in Model Hub, or uses Search only.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (state.steps.isNotEmpty()) {
                    Text("Steps", fontWeight = FontWeight.Bold)
                    state.steps.takeLast(10).forEach { step ->
                        Text(
                            "${step.index + 1}. ${step.toolId} · ${step.status}" +
                                (step.modelId?.let { " · $it" } ?: "") +
                                "\n" + step.resultSummary.ifBlank { step.error }.take(220),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                if (state.cards.isNotEmpty()) {
                    Text("Evidence cards", fontWeight = FontWeight.Bold)
                    state.cards.takeLast(8).forEach { card ->
                        Text(
                            "[${card.id}] ${card.claimClass} ${card.title}\n${card.summary.take(200)}" +
                                (card.sourceUrl?.let { "\n$it" } ?: ""),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            // Read-only responsibilities. No fake always-on background work.
            Text("Read-only watches", fontWeight = FontWeight.Bold)
            Text(
                "A watch observes and reports; it cannot send, publish or control accounts. " +
                    "It runs when Trader is open and it is due, inside quiet hours and cooldown. " +
                    "Android background execution is not faked.",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedTextField(
                value = watchTitle,
                onValueChange = { watchTitle = it },
                label = { Text("Watch title (uses goal above, every 6 hours)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            OutlinedButton(
                onClick = {
                    controller.addResponsibility(watchTitle, goal, intervalHours = 6)
                    watchTitle = ""
                },
                enabled = watchTitle.isNotBlank() && goal.isNotBlank()
            ) { Text("Save read-only watch") }
            state.responsibilities.forEach { responsibility ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Switch(
                        checked = responsibility.enabled,
                        onCheckedChange = { controller.toggleResponsibility(responsibility) }
                    )
                    Text(
                        "${responsibility.title} · every ${responsibility.intervalMillis / 3_600_000}h · " +
                            if (responsibility.enabled) "on" else "off",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            OutlinedButton(onClick = { controller.evaluateResponsibilities() }) {
                Text("Run due watches now")
            }
        }
    }
}
