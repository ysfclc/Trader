package com.yusufculcu.trader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yusufculcu.trader.agent.AgentOperatorController
import com.yusufculcu.trader.agent.AgentRunStatus
import com.yusufculcu.trader.data.SuzekRepository
import com.yusufculcu.trader.domain.SuzekIntroductionStatus
import com.yusufculcu.trader.domain.SuzekMatchState
import com.yusufculcu.trader.ui.theme.TraderSpacing

/**
 * Operate: the home that answers in seconds. What needs Yusuf, what is
 * running, the best current matches and money moves, and what is blocked.
 * One natural-language goal composer is the main entry; exact approval
 * cards come first when action is needed. Real data only, no fake metrics.
 */
@Composable
fun OperateScreen(
    controller: AgentOperatorController,
    suzekRepository: SuzekRepository,
    onOpenBrowser: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenField: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by controller.state.collectAsState()
    val matches by suzekRepository.observeMatches().collectAsState(initial = emptyList())
    val introductions by suzekRepository.observeIntroductions().collectAsState(initial = emptyList())
    val needs by suzekRepository.observeNeeds().collectAsState(initial = emptyList())
    val capabilities by suzekRepository.observeCapabilities().collectAsState(initial = emptyList())

    val awaitingIntroductions = introductions.filter {
        it.status == SuzekIntroductionStatus.AWAITING_APPROVAL
    }
    val pendingApproval = state.pendingApproval
    val running = state.runs.filter { it.status == AgentRunStatus.RUNNING }
    val blocked = state.runs.filter {
        it.status in setOf(AgentRunStatus.BLOCKED, AgentRunStatus.NEEDS_REVIEW)
    }
    val reviewable = matches
        .filter { it.state == SuzekMatchState.REVIEWABLE || it.state == SuzekMatchState.QUALIFIED }
        .sortedWith(compareByDescending<com.yusufculcu.trader.data.SuzekMatchEntity> { it.valueScore }
            .thenByDescending { it.totalScore })
        .take(3)
    val needsYouCount = awaitingIntroductions.size +
        (if (pendingApproval != null) 1 else 0) + blocked.size

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = TraderSpacing.screen)
            .testTag("operate-screen"),
        verticalArrangement = Arrangement.spacedBy(TraderSpacing.md)
    ) {
        item {
            Column(Modifier.padding(top = TraderSpacing.lg)) {
                Text(
                    "Someone looks. Someone offers. SUZEK finds both.",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    when {
                        pendingApproval != null ->
                            "An exact payload is waiting for your approval below."
                        awaitingIntroductions.isNotEmpty() ->
                            "${awaitingIntroductions.size} introduction(s) waiting for your approval in Field."
                        blocked.isNotEmpty() ->
                            "${blocked.size} run(s) blocked or needing review. Each says why and who owns the next step."
                        running.isNotEmpty() ->
                            "${running.size} run(s) working now."
                        else ->
                            "Nothing needs you right now. Give SUZEK a goal, or check the best matches."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (needsYouCount > 0) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    }
                ),
                modifier = Modifier.fillMaxWidth().testTag("operate-needs-you")
            ) {
                Column(Modifier.padding(TraderSpacing.lg), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (needsYouCount > 0) "Needs you: $needsYouCount" else "Needs you: nothing",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (pendingApproval != null) {
                        Text(
                            "Agent approval: ${pendingApproval.toolId}. Exact payload is in the operator panel below, before approve and reject.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    awaitingIntroductions.take(2).forEach { introduction ->
                        Text(
                            "Introduction approval: ${introduction.draftText.take(120)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    blocked.take(2).forEach { run ->
                        Text(
                            "Blocked: ${run.goal.take(60)} — ${run.blocker.take(140)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (awaitingIntroductions.isNotEmpty()) {
                        OutlinedButton(onClick = onOpenField) { Text("Review in Field") }
                    }
                }
            }
        }

        item {
            AgentOperatorSection(
                controller = controller,
                onOpenBrowser = onOpenBrowser,
                onOpenModels = onOpenModels
            )
        }

        item {
            Text("Best current matches", style = MaterialTheme.typography.titleLarge)
            Text(
                "Looking for: ${needs.count { it.status == "OPEN" }} open needs · " +
                    "Offering: ${capabilities.count { it.status == "OPEN" }} open capabilities. " +
                    "Scores are deterministic graph scores, not promises.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (reviewable.isEmpty()) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(TraderSpacing.lg)) {
                        Text("No reviewable match yet.", fontWeight = FontWeight.Bold)
                        Text(
                            "That means the graph has no need and capability pair strong enough to review. " +
                                "Give SUZEK a goal above to hunt the missing side, or add what someone looks for and offers in Field.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(onClick = onOpenField) { Text("Open Field graph") }
                    }
                }
            }
        } else {
            items(reviewable, key = { it.id }) { match ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(TraderSpacing.lg), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "${match.domain} match · ${match.totalScore.toInt()} of 100 · ${match.state}",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            "Value score ${match.valueScore.toInt()}. Evidence and the decision live in Field, one tap deeper.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedButton(onClick = onOpenField) { Text("Inspect evidence") }
                    }
                }
            }
        }
        item { Column(Modifier.padding(bottom = TraderSpacing.xl)) {} }
    }
}
