package com.yusufculcu.trader.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yusufculcu.trader.R
import com.yusufculcu.trader.data.SuzekCapabilityDraft
import com.yusufculcu.trader.data.SuzekCommissionDraft
import com.yusufculcu.trader.data.SuzekDealDraft
import com.yusufculcu.trader.data.SuzekEntityDraft
import com.yusufculcu.trader.data.SuzekFeeAgreementDraft
import com.yusufculcu.trader.data.SuzekIntroductionDraft
import com.yusufculcu.trader.data.SuzekLineage
import com.yusufculcu.trader.data.SuzekNeedDraft
import com.yusufculcu.trader.data.SuzekRepository
import com.yusufculcu.trader.domain.SuzekCommissionState
import com.yusufculcu.trader.domain.SuzekConsentState
import com.yusufculcu.trader.domain.SuzekCriterion
import com.yusufculcu.trader.domain.SuzekDomainKind
import com.yusufculcu.trader.domain.SuzekEntityType
import com.yusufculcu.trader.domain.SuzekFeeBasis
import com.yusufculcu.trader.domain.SuzekFeeTrigger
import com.yusufculcu.trader.domain.SuzekIntroductionStatus
import com.yusufculcu.trader.domain.SuzekMatchState
import com.yusufculcu.trader.domain.SuzekPipelineStage
import com.yusufculcu.trader.domain.SuzekSourcePosition
import kotlinx.coroutines.launch

/**
 * SUZEK Field workspace. Real records only. First source first, hunt big,
 * approvals one by one with evidence first, your next step prominent.
 * Someone is looking for something. Someone is offering something.
 * SUZEK finds both.
 */
@Composable
fun SuzekFieldScreen(
    repository: SuzekRepository,
    modifier: Modifier = Modifier,
    agentOperator: com.yusufculcu.trader.agent.AgentOperatorController? = null,
    onOpenBrowser: () -> Unit = {},
    onOpenModels: () -> Unit = {}
) {
    val entities by repository.observeEntities().collectAsState(initial = emptyList())
    val needs by repository.observeNeeds().collectAsState(initial = emptyList())
    val capabilities by repository.observeCapabilities().collectAsState(initial = emptyList())
    val matches by repository.observeMatches().collectAsState(initial = emptyList())
    val opportunities by repository.observeOpportunities().collectAsState(initial = emptyList())
    val introductions by repository.observeIntroductions().collectAsState(initial = emptyList())
    val deals by repository.observeDeals().collectAsState(initial = emptyList())
    val commissions by repository.observeCommissionEvents().collectAsState(initial = emptyList())
    val observations by repository.observeObservations().collectAsState(initial = emptyList())
    val sources by repository.observeSourceInstances().collectAsState(initial = emptyList())
    val agentMessages by repository.observeAgentMessages().collectAsState(initial = emptyList())
    val graphEvents by repository.observeGraphEvents().collectAsState(initial = emptyList())
    val missingSide by repository.observeMissingSideTasks().collectAsState(initial = emptyList())

    val scope = rememberCoroutineScope()
    var domainFilter by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var selectedEntityId by remember { mutableStateOf<String?>(null) }
    var lineage by remember { mutableStateOf<SuzekLineage?>(null) }
    var showAddEntity by remember { mutableStateOf(false) }
    var showAddNeed by remember { mutableStateOf(false) }
    var showAddOffering by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { repository.ensureSourceRegistry() }
    }

    fun run(label: String, block: suspend () -> String) {
        scope.launch {
            message = runCatching { block() }
                .getOrElse { it.message ?: label }
        }
    }

    val rankedEntities = remember(entities) {
        entities.sortedWith(
            compareBy<com.yusufculcu.trader.data.SuzekEntityEntity> {
                SuzekSourcePosition.rankTier(it.sourcePosition)
            }.thenByDescending { it.qualificationScore }
        )
    }
    val visibleNeeds = needs.filter { domainFilter == null || it.domain == domainFilter }
        .sortedByDescending { it.valueScore }
    val visibleCapabilities = capabilities.filter { domainFilter == null || it.domain == domainFilter }
        .sortedByDescending { it.valueScore }
    val visibleMatches = matches.filter { domainFilter == null || it.domain == domainFilter }
        .sortedWith(compareByDescending<com.yusufculcu.trader.data.SuzekMatchEntity> { it.valueScore }
            .thenByDescending { it.totalScore })
    val visibleOpportunities = opportunities.filter { domainFilter == null || it.domain == domainFilter }
        .sortedByDescending { it.valueScore }
    val awaitingApproval = introductions.filter { it.status == SuzekIntroductionStatus.AWAITING_APPROVAL }
    val reviewable = visibleMatches.filter { it.state == SuzekMatchState.REVIEWABLE }
    val openMissing = missingSide.filter { it.status == "OPEN" }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp).testTag("field-screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(Modifier.padding(top = 16.dp)) {
                Text(
                    stringResource(R.string.field_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = MaterialTheme.typography.headlineMedium.letterSpacing
                )
                Text(stringResource(R.string.field_tagline), color = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.field_plain_line), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (agentOperator != null) {
            item {
                AgentOperatorSection(
                    controller = agentOperator,
                    onOpenBrowser = onOpenBrowser,
                    onOpenModels = onOpenModels
                )
            }
        }
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth().testTag("field-next-step")
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.field_next_step), fontWeight = FontWeight.Bold)
                    when {
                        awaitingApproval.isNotEmpty() -> Text(
                            stringResource(R.string.field_awaiting_approval) + ": " +
                                awaitingApproval.first().draftText.take(120)
                        )
                        reviewable.isNotEmpty() -> Text(
                            stringResource(R.string.field_reviewable_match) + ". " +
                                stringResource(R.string.field_score) + " " +
                                reviewable.first().totalScore.toInt() + " of 100."
                        )
                        openMissing.isNotEmpty() -> Text(
                            stringResource(R.string.field_missing_side) + ": " +
                                openMissing.first().objective
                        )
                        else -> Text(stringResource(R.string.field_no_next_step))
                    }
                    message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        item {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = { domainFilter = null },
                    label = { Text(stringResource(R.string.field_all_domains)) }
                )
                SuzekDomainKind.ALL.forEach { domain ->
                    AssistChip(
                        onClick = { domainFilter = domain },
                        label = { Text(domain.lowercase().replaceFirstChar { it.uppercase() }) }
                    )
                }
            }
        }
        item {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = {
                    run("Projection failed.") {
                        val result = repository.projectLegacyGraph()
                        "Projected ${result.entities} entities, ${result.needs} needs, " +
                            "${result.capabilities} offerings. Originals unchanged."
                    }
                }) { Text(stringResource(R.string.field_project_legacy)) }
                OutlinedButton(onClick = {
                    run("Source registry failed.") {
                        repository.ensureSourceRegistry()
                        "Source registry is current. Statuses stay honest."
                    }
                }) { Text(stringResource(R.string.field_seed_sources)) }
                Button(
                    onClick = { showAddEntity = true },
                    modifier = Modifier.testTag("field-add-entity")
                ) { Text(stringResource(R.string.field_add_entity)) }
                Button(
                    onClick = { showAddNeed = true },
                    modifier = Modifier.testTag("field-add-need")
                ) { Text(stringResource(R.string.field_add_need)) }
                Button(
                    onClick = { showAddOffering = true },
                    modifier = Modifier.testTag("field-add-offering")
                ) { Text(stringResource(R.string.field_add_offering)) }
            }
        }

        item { SectionTitle(stringResource(R.string.field_opportunities)) }
        if (visibleOpportunities.isEmpty()) {
            item { EmptyText() }
        }
        items(visibleOpportunities, key = { it.id }) { opportunity ->
            val intro = introductions.firstOrNull { it.opportunityId == opportunity.id }
            val deal = deals.firstOrNull { it.opportunityId == opportunity.id }
            Card(Modifier.fillMaxWidth().testTag("field-opportunity-${opportunity.id}")) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(opportunity.title, fontWeight = FontWeight.Bold)
                    Text(
                        SuzekPipelineStage.label(opportunity.stage) + " · " + opportunity.domain +
                            " · " + stringResource(R.string.field_value) + " " +
                            opportunity.valueScore.toInt() + " of 100"
                    )
                    Text(opportunity.nextAction, style = MaterialTheme.typography.bodySmall)
                    opportunity.stageReason?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = {
                            val order = SuzekPipelineStage.ORDER
                            val next = order.getOrNull(order.indexOf(opportunity.stage) + 1)
                            if (next == null) {
                                message = "This opportunity is at the final stage."
                            } else {
                                run("Stage move failed.") {
                                    repository.advanceOpportunityStage(
                                        opportunity.id, next,
                                        "Advanced in Field by Yusuf."
                                    )
                                    "Stage is now ${SuzekPipelineStage.label(next)}."
                                }
                            }
                        }) { Text(stringResource(R.string.field_advance_stage)) }
                        if (intro == null) {
                            OutlinedButton(onClick = {
                                run("Introduction failed.") {
                                    val demand = entities.firstOrNull { it.id == opportunity.demandEntityId }
                                    val supply = entities.firstOrNull { it.id == opportunity.supplyEntityId }
                                    repository.createIntroduction(
                                        SuzekIntroductionDraft(
                                            opportunityId = opportunity.id,
                                            channel = "MAILTO",
                                            consentBasis = "Permission confirmed before approach. Edit in Muse if this changes.",
                                            approvedScope = "Names and need and offering summary only.",
                                            draftText = "Introducing ${demand?.displayName ?: "the buyer"} and " +
                                                "${supply?.displayName ?: "the supplier"} for ${opportunity.title}.",
                                            evidenceRefs = emptyList()
                                        )
                                    )
                                    "Introduction draft created. It waits for your exact approval."
                                }
                            }) { Text(stringResource(R.string.field_introduction)) }
                        }
                        if (deal == null) {
                            OutlinedButton(onClick = {
                                run("Deal failed.") {
                                    repository.createDeal(
                                        SuzekDealDraft(
                                            opportunityId = opportunity.id,
                                            introductionId = intro?.id,
                                            title = opportunity.title,
                                            currency = opportunity.currency,
                                            stage = "OPEN"
                                        )
                                    )
                                    "Deal recorded. Add value and terms when they are stated."
                                }
                            }) { Text(stringResource(R.string.field_deal)) }
                        }
                    }
                    if (intro != null) {
                        Text(
                            stringResource(R.string.field_introduction) + ": " + intro.status +
                                " · " + intro.channel,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(intro.draftText, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (intro.status == SuzekIntroductionStatus.AWAITING_APPROVAL) {
                                Button(onClick = {
                                    run("Approval failed.") {
                                        val demand = entities.firstOrNull { it.id == opportunity.demandEntityId }
                                        repository.approveIntroduction(
                                            intro.id,
                                            demand?.contactRoute ?: demand?.displayName ?: "recipient",
                                            "Yusuf",
                                            System.currentTimeMillis() + 7L * 86_400_000
                                        )
                                        "Approved exactly as written. Editing the draft invalidates this."
                                    }
                                }) { Text(stringResource(R.string.field_approve)) }
                            }
                            if (intro.status == SuzekIntroductionStatus.APPROVED) {
                                Button(onClick = {
                                    run("Handoff failed.") {
                                        repository.updateIntroductionStatus(
                                            intro.id, SuzekIntroductionStatus.HANDED_OFF
                                        )
                                        "Handed off. This is not a confirmed send yet."
                                    }
                                }) { Text(stringResource(R.string.field_handoff)) }
                            }
                        }
                    }
                    if (deal != null) {
                        Text(
                            stringResource(R.string.field_deal) + ": " + deal.stage +
                                (deal.valueMinorUnits?.let { " · $it ${deal.currency ?: ""} minor units" } ?: ""),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(onClick = {
                                run("Fee agreement failed.") {
                                    val agreement = repository.createFeeAgreement(
                                        SuzekFeeAgreementDraft(
                                            payerEntityId = opportunity.supplyEntityId,
                                            payeeLabel = "Yusuf",
                                            basis = SuzekFeeBasis.PERCENTAGE,
                                            percentageBasisPoints = 500,
                                            currency = deal.currency ?: opportunity.currency ?: "PLN",
                                            calculationBase = "Paid deal value",
                                            triggerType = SuzekFeeTrigger.CUSTOMER_PAYMENT,
                                            opportunityId = opportunity.id,
                                            dealId = deal.id,
                                            dueTerms = "Agreed before introduction. Seller pays. Transparent, success only."
                                        )
                                    )
                                    "Fee agreement drafted at 5 percent. It earns nothing until accepted with evidence. Agreement ${agreement.id}."
                                }
                            }) { Text(stringResource(R.string.field_fee)) }
                            val dealCommissions = commissions.filter { it.dealId == deal.id }
                            dealCommissions.forEach { commission ->
                                OutlinedButton(onClick = {
                                    run("Trace failed.") {
                                        lineage = repository.lineageForCommission(commission.id)
                                        "Lineage loaded below."
                                    }
                                }) {
                                    Text(
                                        stringResource(R.string.field_commission) + " " +
                                            commission.state + " · " + stringResource(R.string.field_trace)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { SectionTitle(stringResource(R.string.field_matches)) }
        if (visibleMatches.isEmpty()) item { EmptyText() }
        items(visibleMatches, key = { it.id }) { match ->
            val need = needs.firstOrNull { it.id == match.needId }
            val capability = capabilities.firstOrNull { it.id == match.capabilityId }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        (need?.title ?: match.needId) + " / " + (capability?.title ?: ""),
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        match.state + " · " + stringResource(R.string.field_score) + " " +
                            match.totalScore.toInt() + " of 100 · " +
                            stringResource(R.string.field_value) + " " + match.valueScore.toInt()
                    )
                    Text(match.criteriaJson.take(400), style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (match.state == SuzekMatchState.REVIEWABLE) {
                            Button(onClick = {
                                run("Qualify failed.") {
                                    repository.decideMatch(
                                        match.id, "QUALIFIED",
                                        "Reviewed evidence in Field.", "Yusuf"
                                    )
                                    "Match qualified."
                                }
                            }) { Text(stringResource(R.string.field_qualify)) }
                            OutlinedButton(onClick = {
                                run("Reject failed.") {
                                    repository.decideMatch(
                                        match.id, "REJECTED",
                                        "Rejected in Field after review.", "Yusuf"
                                    )
                                    "Match rejected with reason recorded."
                                }
                            }) { Text(stringResource(R.string.field_reject)) }
                        }
                        if (match.state == SuzekMatchState.QUALIFIED &&
                            opportunities.none { it.matchId == match.id }
                        ) {
                            Button(onClick = {
                                run("Opportunity failed.") {
                                    repository.createOpportunity(match.id)
                                    "Opportunity created in the pipeline."
                                }
                            }) { Text(stringResource(R.string.field_create_opportunity)) }
                        }
                    }
                }
            }
        }

        item { SectionTitle(stringResource(R.string.field_looking_for)) }
        if (visibleNeeds.isEmpty()) item { EmptyText() }
        items(visibleNeeds, key = { it.id }) { need ->
            val owner = entities.firstOrNull { it.id == need.ownerEntityId }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(need.title, fontWeight = FontWeight.Bold)
                    Text(
                        (owner?.displayName ?: "") + " · " + need.domain + " · " + need.status +
                            " · " + stringResource(R.string.field_value) + " " + need.valueScore.toInt()
                    )
                    Text(need.originalWording, style = MaterialTheme.typography.bodySmall)
                    need.estimateBasis?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    OutlinedButton(onClick = {
                        run("Matching failed.") {
                            val candidates = capabilities.filter { it.domain == need.domain }
                            if (candidates.isEmpty()) {
                                repository.ensureMissingSideTaskForNeed(need.id)
                                "No offering side yet. Missing side task created. Hunt the offering side."
                            } else {
                                candidates.forEach { repository.evaluateMatch(need.id, it.id) }
                                "Evaluated ${candidates.size} offering records. Unknown mandatory information blocks qualification."
                            }
                        }
                    }) { Text(stringResource(R.string.field_find_matches)) }
                }
            }
        }

        item { SectionTitle(stringResource(R.string.field_offering)) }
        if (visibleCapabilities.isEmpty()) item { EmptyText() }
        items(visibleCapabilities, key = { it.id }) { capability ->
            val provider = entities.firstOrNull { it.id == capability.providerEntityId }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(capability.title, fontWeight = FontWeight.Bold)
                    Text(
                        (provider?.displayName ?: "") + " · " + capability.domain + " · " +
                            capability.verificationState + " · consent " + capability.consentState
                    )
                    Text(capability.originalWording, style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = {
                        run("Missing side failed.") {
                            repository.ensureMissingSideTaskForCapability(capability.id)
                            "Missing side checked. Demand hunt task is open if no qualified match exists."
                        }
                    }) { Text(stringResource(R.string.field_missing_side)) }
                }
            }
        }

        item { SectionTitle(stringResource(R.string.field_entities)) }
        if (rankedEntities.isEmpty()) item { EmptyText() }
        items(rankedEntities, key = { it.id }) { entity ->
            Card(
                Modifier.fillMaxWidth().clickable {
                    selectedEntityId = if (selectedEntityId == entity.id) null else entity.id
                }
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(entity.displayName, fontWeight = FontWeight.Bold)
                    Text(
                        entity.entityType + " · " + when (entity.sourcePosition) {
                            SuzekSourcePosition.FIRST_SOURCE -> stringResource(R.string.field_first_source)
                            SuzekSourcePosition.MIDDLEMAN -> stringResource(R.string.field_middleman)
                            else -> stringResource(R.string.field_unknown_position)
                        } + " · " + stringResource(R.string.field_score) + " " +
                            entity.qualificationScore.toInt() + " of 100"
                    )
                    entity.sourcePositionReason?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall)
                    }
                    if (selectedEntityId == entity.id) {
                        Text(entity.qualificationJson.take(600), style = MaterialTheme.typography.bodySmall)
                        Text(
                            listOfNotNull(entity.category, entity.geographyLabel, entity.contactRoute)
                                .joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        lineage?.let { trace ->
            item { SectionTitle(stringResource(R.string.field_trace)) }
            item {
                Card(Modifier.fillMaxWidth().testTag("field-lineage")) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            stringResource(R.string.field_commission) + ": " +
                                trace.commission.amountMinorUnits + " " + trace.commission.currency +
                                " minor units, " + trace.commission.state,
                            fontWeight = FontWeight.Bold
                        )
                        Text("Fee agreement: " + (trace.feeAgreement?.basis ?: "missing"))
                        Text("Deal: " + (trace.deal?.title ?: "missing"))
                        Text("Introduction: " + (trace.introduction?.status ?: "missing"))
                        Text("Opportunity: " + (trace.opportunity?.title ?: "missing"))
                        Text("Match: " + (trace.match?.state ?: "missing"))
                        Text("Looking for: " + (trace.need?.title ?: "missing"))
                        Text("Offering: " + (trace.capability?.title ?: "missing"))
                        trace.observations.forEach { observation ->
                            Text(
                                "Evidence: " + observation.title + " · " +
                                    observation.sourceInstanceId + " · " +
                                    (observation.url ?: "no url"),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        item { SectionTitle(stringResource(R.string.field_evidence)) }
        if (observations.isEmpty()) item { EmptyText() }
        items(observations.sortedByDescending { it.capturedAt }.take(30), key = { it.id }) { observation ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(observation.title, fontWeight = FontWeight.Bold)
                    Text(
                        observation.sourceInstanceId + " · " + observation.accessBasis,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(observation.excerpt.take(300), style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item { SectionTitle(stringResource(R.string.field_sources)) }
        items(sources, key = { it.id }) { source ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(source.displayName + " · " + source.status, fontWeight = FontWeight.Bold)
                    Text(source.accessBasis, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item { SectionTitle(stringResource(R.string.field_live_trace)) }
        if (agentMessages.isEmpty() && graphEvents.isEmpty()) item { EmptyText() }
        items(agentMessages.sortedByDescending { it.createdAt }.take(20), key = { it.id }) { agentMessage ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        agentMessage.messageType + " · " + agentMessage.status,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        agentMessage.direction + " · " + agentMessage.actorId + " · " +
                            agentMessage.scope,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        items(graphEvents.sortedByDescending { it.occurredAt }.take(30), key = { it.id }) { event ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(event.summary, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        event.eventType + " · " + event.actorKind + " " + event.actorId,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        item { Column(Modifier.padding(bottom = 24.dp)) {} }
    }

    if (showAddEntity) {
        AddEntityDialog(
            onDismiss = { showAddEntity = false },
            onSave = { name, position, reason ->
                showAddEntity = false
                run("Add failed.") {
                    repository.createEntity(
                        SuzekEntityDraft(
                            entityType = SuzekEntityType.COMPANY,
                            displayName = name,
                            sourcePosition = position,
                            sourcePositionReason = reason.ifBlank { null }
                        )
                    )
                    "Record added. Classify and qualify it before approach."
                }
            }
        )
    }
    if (showAddNeed) {
        AddNeedOfferingDialog(
            title = stringResource(R.string.field_add_need),
            entities = rankedEntities.map { it.id to it.displayName },
            onDismiss = { showAddNeed = false },
            onSave = { entityId, title, category, country ->
                showAddNeed = false
                run("Add failed.") {
                    repository.createNeed(
                        SuzekNeedDraft(
                            ownerEntityId = entityId,
                            domain = domainFilter ?: SuzekDomainKind.TRADE,
                            title = title,
                            criteria = listOfNotNull(
                                category.ifBlank { null }?.let {
                                    SuzekCriterion("category", "Category", true, setOf(it))
                                },
                                country.ifBlank { null }?.let {
                                    SuzekCriterion("country", "Country", false, setOf(it))
                                }
                            ),
                            category = category.ifBlank { null },
                            country = country.ifBlank { null },
                            consentState = SuzekConsentState.UNKNOWN
                        )
                    )
                    "Looking for recorded with structured criteria."
                }
            }
        )
    }
    if (showAddOffering) {
        AddNeedOfferingDialog(
            title = stringResource(R.string.field_add_offering),
            entities = rankedEntities.map { it.id to it.displayName },
            onDismiss = { showAddOffering = false },
            onSave = { entityId, title, category, country ->
                showAddOffering = false
                run("Add failed.") {
                    repository.createCapability(
                        SuzekCapabilityDraft(
                            providerEntityId = entityId,
                            domain = domainFilter ?: SuzekDomainKind.TRADE,
                            title = title,
                            attributes = mapOf(
                                "category" to listOfNotNull(category.ifBlank { null }),
                                "country" to listOfNotNull(country.ifBlank { null })
                            ),
                            category = category.ifBlank { null },
                            country = country.ifBlank { null }
                        )
                    )
                    "Offering recorded. Evidence and consent decide what happens next."
                }
            }
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun EmptyText() {
    Text(
        stringResource(R.string.field_empty),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun AddEntityDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var position by remember { mutableStateOf(SuzekSourcePosition.UNKNOWN) }
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.field_add_entity)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text(stringResource(R.string.field_name)) },
                    modifier = Modifier.fillMaxWidth().testTag("field-entity-name")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = { position = SuzekSourcePosition.FIRST_SOURCE },
                        label = { Text(stringResource(R.string.field_first_source)) }
                    )
                    AssistChip(
                        onClick = { position = SuzekSourcePosition.MIDDLEMAN },
                        label = { Text(stringResource(R.string.field_middleman)) }
                    )
                    AssistChip(
                        onClick = { position = SuzekSourcePosition.UNKNOWN },
                        label = { Text("Unknown") }
                    )
                }
                if (position == SuzekSourcePosition.MIDDLEMAN) {
                    OutlinedTextField(
                        value = reason, onValueChange = { reason = it },
                        label = { Text("Why is a middleman really necessary") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onSave(name.trim(), position, reason.trim()) },
                modifier = Modifier.testTag("field-entity-save")
            ) { Text(stringResource(R.string.field_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.field_cancel)) }
        }
    )
}

@Composable
private fun AddNeedOfferingDialog(
    title: String,
    entities: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var entityId by remember { mutableStateOf(entities.firstOrNull()?.first ?: "") }
    var recordTitle by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (entities.isEmpty()) {
                    Text("Add a person or company first.")
                } else {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        entities.forEach { (id, name) ->
                            AssistChip(
                                onClick = { entityId = id },
                                label = { Text(name) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = recordTitle, onValueChange = { recordTitle = it },
                    label = { Text(stringResource(R.string.field_title_label)) },
                    modifier = Modifier.fillMaxWidth().testTag("field-record-title")
                )
                OutlinedTextField(
                    value = category, onValueChange = { category = it },
                    label = { Text(stringResource(R.string.field_category)) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = country, onValueChange = { country = it },
                    label = { Text(stringResource(R.string.field_country)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (entityId.isNotBlank() && recordTitle.isNotBlank()) {
                        onSave(entityId, recordTitle.trim(), category.trim(), country.trim())
                    }
                },
                modifier = Modifier.testTag("field-record-save")
            ) { Text(stringResource(R.string.field_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.field_cancel)) }
        }
    )
}
