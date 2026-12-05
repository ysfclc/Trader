package com.yusufculcu.trader.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yusufculcu.trader.R
import com.yusufculcu.trader.data.CaptureClassificationState
import com.yusufculcu.trader.data.CaptureDraft
import com.yusufculcu.trader.data.CaptureClassificationState
import com.yusufculcu.trader.data.CaptureEntity
import com.yusufculcu.trader.data.CaptureMethod
import com.yusufculcu.trader.data.CaptureRepository
import com.yusufculcu.trader.data.CaptureTriageStatus
import com.yusufculcu.trader.data.CaptureType
import com.yusufculcu.trader.ui.theme.TraderTokens
import com.yusufculcu.trader.ui.theme.traderColors
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

@Composable
fun CaptureInboxScreen(
    repository: CaptureRepository,
    modifier: Modifier = Modifier,
    onOpenSource: (String) -> Unit = {}
) {
    val capturesState by remember(repository) { repository.observeAll() }.collectAsState(initial = null)
    val captures = capturesState.orEmpty()
    val scope = rememberCoroutineScope()
    val savedMessage = stringResource(R.string.captures_saved)
    val saveFailedMessage = stringResource(R.string.captures_save_failed)
    val classifiedMessage = stringResource(R.string.captures_classified)
    val reviewFailedMessage = stringResource(R.string.captures_review_failed)
    val dismissedMessage = stringResource(R.string.captures_dismissed)
    val reopenedMessage = stringResource(R.string.captures_reopened)
    var showAll by rememberSaveable { mutableStateOf(false) }
    var selectedCapture by remember { mutableStateOf<CaptureEntity?>(null) }
    var showComposer by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val needsReview = captures.count { it.triageStatus == CaptureTriageStatus.UNREVIEWED }
    val visible = remember(captures, showAll) {
        if (showAll) captures
        else captures.filter { it.triageStatus == CaptureTriageStatus.UNREVIEWED }
    }

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = TraderTokens.Gutter.compact),
        verticalArrangement = Arrangement.spacedBy(TraderTokens.Space.x4)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(TraderTokens.Space.x1)) {
            Text(
                stringResource(R.string.captures_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.traderColors.textPrimary
            )
            Text(
                stringResource(R.string.captures_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.traderColors.textSecondary
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.traderColors.surfaceRaised,
            border = BorderStroke(TraderTokens.Stroke.standard, MaterialTheme.traderColors.border)
        ) {
            Row(
                modifier = Modifier.padding(TraderTokens.Space.x4),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TraderTokens.Space.x3)
            ) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Inbox,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(TraderTokens.Space.x1)
                ) {
                    Text(
                        stringResource(R.string.captures_review_boundary_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.traderColors.textPrimary
                    )
                    Text(
                        stringResource(R.string.captures_review_boundary_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.traderColors.textSecondary
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TraderTokens.Space.x2)
        ) {
            FilterChip(
                selected = !showAll,
                onClick = { showAll = false },
                label = { Text(stringResource(R.string.captures_needs_review, needsReview)) }
            )
            FilterChip(
                selected = showAll,
                onClick = { showAll = true },
                label = { Text(stringResource(R.string.captures_all)) }
            )
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = { showComposer = true },
                modifier = Modifier.size(48.dp).semantics {
                    contentDescription = stringResource(R.string.captures_note_action)
                }
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
            }
        }

        if (feedback != null) {
            Text(
                feedback!!,
                color = MaterialTheme.traderColors.success,
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (error != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    error!!,
                    modifier = Modifier.padding(TraderTokens.Space.x3),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        when {
            capturesState == null -> {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            visible.isEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = TraderTokens.Space.x8),
                    verticalArrangement = Arrangement.spacedBy(TraderTokens.Space.x2),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Rounded.Inbox,
                        contentDescription = null,
                        tint = MaterialTheme.traderColors.textSecondary,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        stringResource(if (showAll) R.string.captures_empty_all_title else R.string.captures_empty_review_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.traderColors.textPrimary
                    )
                    Text(
                        stringResource(if (showAll) R.string.captures_empty_all_body else R.string.captures_empty_review_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.traderColors.textSecondary
                    )
                    OutlinedButton(onClick = { showComposer = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Text(stringResource(R.string.captures_new_note))
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(TraderTokens.Space.x2)
                ) {
                    items(visible, key = { it.id }) { capture ->
                        CaptureCard(
                            capture = capture,
                            onClick = {
                                selectedCapture = capture
                                feedback = null
                                error = null
                            }
                        )
                    }
                }
            }
        }
    }

    if (showComposer) {
        CaptureComposerDialog(
            busy = busy,
            error = error,
            onDismiss = { if (!busy) { showComposer = false; error = null } },
            onSave = { draft ->
                scope.launch {
                    busy = true
                    error = null
                    runCatching { repository.capture(draft) }
                        .onSuccess {
                            showComposer = false
                            feedback = savedMessage
                        }
                        .onFailure {
                            error = it.message ?: saveFailedMessage
                        }
                    busy = false
                }
            }
        )
    }

    selectedCapture?.let { capture ->
        CaptureReviewDialog(
            capture = capture,
            busy = busy,
            onDismiss = { if (!busy) selectedCapture = null },
            onOpenSource = onOpenSource,
            onConfirm = { type ->
                scope.launch {
                    busy = true
                    error = null
                    runCatching { repository.confirmClassification(capture.id, type) }
                        .onSuccess {
                            selectedCapture = null
                            feedback = classifiedMessage
                        }
                        .onFailure { error = it.message ?: reviewFailedMessage }
                    busy = false
                }
            },
            onDismissCapture = {
                scope.launch {
                    busy = true
                    error = null
                    runCatching { repository.dismiss(capture.id) }
                        .onSuccess {
                            selectedCapture = null
                            feedback = dismissedMessage
                        }
                        .onFailure { error = it.message ?: reviewFailedMessage }
                    busy = false
                }
            },
            onReopen = {
                scope.launch {
                    busy = true
                    error = null
                    runCatching { repository.reopen(capture.id) }
                        .onSuccess {
                            selectedCapture = null
                            feedback = reopenedMessage
                        }
                        .onFailure { error = it.message ?: reviewFailedMessage }
                    busy = false
                }
            }
        )
    }
}

@Composable
private fun CaptureCard(capture: CaptureEntity, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.traderColors.surfaceRaised),
        border = BorderStroke(TraderTokens.Stroke.standard, MaterialTheme.traderColors.border)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(TraderTokens.Space.x4),
            verticalArrangement = Arrangement.spacedBy(TraderTokens.Space.x2)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CaptureStatePill(capture = capture)
                Spacer(Modifier.weight(1f))
                Text(
                    formatCaptureDate(capture.capturedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.traderColors.textSecondary
                )
            }
            Text(
                capture.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.traderColors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                capture.content.replace(Regex("\\s+"), " ").trim(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.traderColors.textSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (capture.sourceUri == null) Icons.Rounded.Inbox else Icons.Rounded.Link,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.traderColors.textSecondary
                )
                Text(
                    capture.sourceLabel ?: captureMethodLabel(capture.captureMethod),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.traderColors.textSecondary,
                    modifier = Modifier.padding(start = TraderTokens.Space.x1)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    stringResource(R.string.captures_open_review),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun CaptureStatePill(capture: CaptureEntity) {
    val label = when (capture.triageStatus) {
        CaptureTriageStatus.DISMISSED -> stringResource(R.string.captures_state_dismissed)
        CaptureTriageStatus.REVIEWED -> {
            val confirmedType = capture.confirmedType
            if (confirmedType != null) captureTypeLabel(confirmedType)
            else stringResource(R.string.captures_state_reviewed)
        }
        else -> stringResource(R.string.captures_state_unclassified)
    }
    val tint = when (capture.triageStatus) {
        CaptureTriageStatus.DISMISSED -> MaterialTheme.traderColors.textSecondary
        CaptureTriageStatus.REVIEWED -> MaterialTheme.traderColors.success
        else -> MaterialTheme.traderColors.warning
    }
    Surface(
        color = tint.copy(alpha = 0.12f),
        contentColor = tint,
        shape = CircleShape
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = TraderTokens.Space.x2, vertical = TraderTokens.Space.x1),
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun CaptureReviewDialog(
    capture: CaptureEntity,
    busy: Boolean,
    onDismiss: () -> Unit,
    onOpenSource: (String) -> Unit,
    onConfirm: (String) -> Unit,
    onDismissCapture: () -> Unit,
    onReopen: () -> Unit
) {
    var selectedType by remember(capture.id, capture.confirmedType) { mutableStateOf(capture.confirmedType) }
    var expanded by rememberSaveable(capture.id) { mutableStateOf(false) }
    val types = remember {
        listOf(
            CaptureType.RESEARCH,
            CaptureType.PROBLEM_OR_GOAL,
            CaptureType.ORGANIZATION,
            CaptureType.PERSON,
            CaptureType.BUYER_REQUIREMENT,
            CaptureType.SUPPLIER_CAPABILITY,
            CaptureType.SUPPLIER_OFFER,
            CaptureType.PRODUCT,
            CaptureType.JOB_OR_ROLE,
            CaptureType.SERVICE_NEED,
            CaptureType.COMMUNICATION,
            CaptureType.TASK_OR_FOLLOW_UP
        )
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.captures_review_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(TraderTokens.Space.x3)
            ) {
                CaptureStatePill(capture)
                Text(capture.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    capture.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.traderColors.textPrimary
                )
                Text(
                    stringResource(
                        R.string.captures_provenance,
                        capture.sourceLabel ?: captureMethodLabel(capture.captureMethod),
                        formatCaptureDate(capture.capturedAt)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.traderColors.textSecondary
                )
                if (capture.sourceUri != null) {
                    TextButton(onClick = { onOpenSource(capture.sourceUri) }, enabled = !busy) {
                        Icon(Icons.Rounded.Link, contentDescription = null)
                        Text(stringResource(R.string.captures_open_source))
                    }
                }
                Text(
                    stringResource(R.string.captures_choose_type),
                    style = MaterialTheme.typography.titleSmall
                )
                Box {
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy &&
                            capture.triageStatus != CaptureTriageStatus.DISMISSED &&
                            capture.classificationState != CaptureClassificationState.CONFIRMED
                    ) {
                        Text(
                            if (selectedType != null) captureTypeLabel(selectedType!!)
                            else stringResource(R.string.captures_type_unselected),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        types.forEach { type ->
                            DropdownMenuItem(
                                text = { Text(captureTypeLabel(type)) },
                                onClick = { selectedType = type; expanded = false }
                            )
                        }
                    }
                }
                Text(
                    stringResource(R.string.captures_type_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.traderColors.textSecondary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { selectedType?.let(onConfirm) },
                enabled = !busy &&
                    capture.triageStatus != CaptureTriageStatus.DISMISSED &&
                    capture.classificationState != CaptureClassificationState.CONFIRMED &&
                    selectedType != null && selectedType in CaptureType.ALL
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Check, contentDescription = null)
                }
                Text(stringResource(R.string.captures_confirm_type))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(TraderTokens.Space.x1)) {
                if (
                    capture.triageStatus == CaptureTriageStatus.DISMISSED ||
                    capture.classificationState == CaptureClassificationState.CONFIRMED
                ) {
                    TextButton(onClick = onReopen, enabled = !busy) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Text(stringResource(R.string.captures_reopen))
                    }
                } else {
                    TextButton(onClick = onDismissCapture, enabled = !busy) {
                        Icon(Icons.Rounded.Archive, contentDescription = null)
                        Text(stringResource(R.string.captures_dismiss))
                    }
                }
                TextButton(onClick = onDismiss, enabled = !busy) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}

@Composable
private fun CaptureComposerDialog(
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (CaptureDraft) -> Unit
) {
    var title by rememberSaveable { mutableStateOf("") }
    var content by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.captures_new_note)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(TraderTokens.Space.x2)
            ) {
                Text(
                    stringResource(R.string.captures_composer_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.traderColors.textSecondary
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(180) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.captures_title_field)) },
                    singleLine = true,
                    enabled = !busy
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it.take(20_000) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.captures_content_field)) },
                    minLines = 4,
                    maxLines = 8,
                    enabled = !busy
                )
                OutlinedTextField(
                    value = source,
                    onValueChange = { source = it.take(2_048) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.captures_source_field)) },
                    singleLine = true,
                    enabled = !busy
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val cleanContent = content.trim()
                    if (cleanTitle.isBlank() || cleanContent.isBlank()) return@Button
                    onSave(
                        CaptureDraft(
                            captureMethod = CaptureMethod.MANUAL_NOTE,
                            title = cleanTitle,
                            content = content,
                            sourceUri = source.trim().ifBlank { null },
                            sourceLabel = if (source.isBlank()) null else "Trader note"
                        )
                    )
                },
                enabled = !busy && title.isNotBlank() && content.isNotBlank()
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.captures_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun captureTypeLabel(type: String): String = when (type) {
    CaptureType.RESEARCH -> stringResource(R.string.capture_type_research)
    CaptureType.PROBLEM_OR_GOAL -> stringResource(R.string.capture_type_problem)
    CaptureType.ORGANIZATION -> stringResource(R.string.capture_type_organization)
    CaptureType.PERSON -> stringResource(R.string.capture_type_person)
    CaptureType.BUYER_REQUIREMENT -> stringResource(R.string.capture_type_buyer_requirement)
    CaptureType.SUPPLIER_CAPABILITY -> stringResource(R.string.capture_type_supplier_capability)
    CaptureType.SUPPLIER_OFFER -> stringResource(R.string.capture_type_supplier_offer)
    CaptureType.PRODUCT -> stringResource(R.string.capture_type_product)
    CaptureType.JOB_OR_ROLE -> stringResource(R.string.capture_type_job)
    CaptureType.SERVICE_NEED -> stringResource(R.string.capture_type_service_need)
    CaptureType.COMMUNICATION -> stringResource(R.string.capture_type_communication)
    CaptureType.TASK_OR_FOLLOW_UP -> stringResource(R.string.capture_type_task)
    else -> stringResource(R.string.captures_type_unselected)
}

@Composable
private fun captureMethodLabel(method: String): String = when (method) {
    CaptureMethod.MANUAL_NOTE -> stringResource(R.string.captures_method_manual)
    CaptureMethod.SHARED_TEXT -> stringResource(R.string.captures_method_shared_text)
    CaptureMethod.SHARED_URL -> stringResource(R.string.captures_method_shared_url)
    CaptureMethod.BROWSER_PAGE -> stringResource(R.string.captures_method_browser)
    CaptureMethod.MEMO_BROWSER_SHARE -> stringResource(R.string.captures_method_memo)
    CaptureMethod.PUBLIC_DISCOVERY -> stringResource(R.string.captures_method_discovery)
    else -> stringResource(R.string.captures_method_other)
}

private fun formatCaptureDate(timestamp: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(timestamp))
