package com.yusufculcu.trader.rebuild.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.room.withTransaction
import com.yusufculcu.trader.R
import com.yusufculcu.trader.rebuild.data.*
import com.yusufculcu.trader.rebuild.kernel.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Rebuild shell. Five places only. No old navigation, screens or table shapes.
 * Milestone 1: import with review report, match cards, catalog, Nedim plastic
 * workflow, trace view. Every control works or explains blocker and owner.
 * No refresh loops: Room flows only. Names are internal records; external
 * drafts never leak counterparty names before commitment (kernel gate).
 */
private enum class Place { TODAY, MATCHES, WORK, INBOX, MORE }

@Composable
fun RebuildApp(db: RebuildDatabase) {
    var place by remember { mutableStateOf(Place.TODAY) }
    val dao = remember { db.dao() }
    MaterialTheme(colorScheme = lightColorScheme()) {
        Scaffold(bottomBar = {
            NavigationBar {
                listOf(
                    Place.TODAY to R.string.rb_today, Place.MATCHES to R.string.rb_matches,
                    Place.WORK to R.string.rb_work, Place.INBOX to R.string.rb_inbox,
                    Place.MORE to R.string.rb_more,
                ).forEach { (p, label) ->
                    NavigationBarItem(selected = place == p, onClick = { place = p },
                        icon = { Text(stringResource(label).take(1)) },
                        label = { Text(stringResource(label)) })
                }
            }
        }) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                when (place) {
                    Place.TODAY -> TodayScreen(dao)
                    Place.MATCHES -> MatchesScreen(db, dao)
                    Place.WORK -> OperatorWorkScreen(db, dao)
                    Place.INBOX -> InboxScreen(dao)
                    Place.MORE -> MoreScreen(db, dao)
                }
            }
        }
    }
}

@Composable private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
}
@Composable private fun Empty(text: String) {
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { Text(text, Modifier.padding(12.dp)) }
}
private fun fieldsText(json: String): String = runCatching {
    val o = JSONObject(json)
    o.keys().asSequence().map { "$it: ${o.optString(it)}" }.filter { !it.endsWith(": ") }
        .joinToString("\n")
}.getOrDefault(json)

@Composable
private fun TodayScreen(dao: RbDao) {
    val approvals by dao.pendingApprovals().collectAsState(initial = emptyList())
    val reviews by dao.importReviews().collectAsState(initial = emptyList())
    val runs by dao.runs().collectAsState(initial = emptyList())
    val matches by dao.matches().collectAsState(initial = emptyList())
    var goal by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val createdMsg = stringResource(R.string.rb_goal_created)
    val openReviews = reviews.filter { it.state == "open" && it.kind == "review" }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Text("Trader", style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.rb_old_db_note), style = MaterialTheme.typography.bodySmall)
            Section(stringResource(R.string.rb_needs_you))
            if (approvals.isEmpty() && openReviews.isEmpty()) Empty(stringResource(R.string.rb_nothing_needs_you))
            if (openReviews.isNotEmpty()) Empty(
                "${openReviews.size} import review items need Yusuf. See More, import review queue. " +
                    "Quarantined and left behind items stay Zara local correction work, out of your queue.")
        }
        items(approvals) { a ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("${a.channel} to ${a.recipient}"); Text(a.body)
                    Text("Exact payload v${a.version}, hash ${a.payloadHash.take(12)}. " +
                        "Imported or prepared draft only. Sending needs exact approval and outbound rules.")
                }
            }
        }
        item {
            Section(stringResource(R.string.rb_goal_hint))
            OutlinedTextField(goal, { goal = it }, Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.rb_goal_hint)) })
            Button(onClick = {
                if (goal.isNotBlank()) scope.launch {
                    createGoalRun(dao, goal.trim())
                    goal = ""; notice = createdMsg
                }
            }, Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.rb_start_run)) }
            notice?.let { Text(it, Modifier.padding(top = 8.dp)) }
            Section(stringResource(R.string.rb_running))
            if (runs.isEmpty()) Empty(stringResource(R.string.rb_no_runs))
        }
        items(runs) { r ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(r.goal); Text("State ${r.state}, attempts ${r.attempts}")
                    if (r.blocker.isNotBlank()) Text("Blocked: ${r.blocker}")
                }
            }
        }
        item {
            Section(stringResource(R.string.rb_money_moves))
            if (matches.isEmpty()) Empty(stringResource(R.string.rb_no_matches))
            else Text("Top match score ${matches.first().scoreTotal}, confidence " +
                "${matches.first().confidence} separate, state ${matches.first().state}. Open Matches.")
            Section(stringResource(R.string.rb_blocked))
            CapabilityRegistry.all.filter { !it.ready }.forEach {
                Text("${it.title}: ${it.blocker}", Modifier.padding(vertical = 2.dp))
            }
        }
    }
}

@Composable
private fun MatchesScreen(db: RebuildDatabase, dao: RbDao) {
    val context = LocalContext.current
    val matches by dao.matches().collectAsState(initial = emptyList())
    val looking by dao.looking().collectAsState(initial = emptyList())
    val offering by dao.offering().collectAsState(initial = emptyList())
    val entities by dao.entities().collectAsState(initial = emptyList())
    val claims by dao.claims().collectAsState(initial = emptyList())
    val evidence by dao.evidence().collectAsState(initial = emptyList())
    val deals by dao.deals().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var stateFilter by remember { mutableStateOf("all") }
    var expandedMatch by remember { mutableStateOf<String?>(null) }
    var expandedEntity by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var attachTarget by remember { mutableStateOf<String?>(null) }
    val attachLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val target = attachTarget
        if (uri != null && target != null) scope.launch {
            val kind = context.contentResolver.getType(uri)?.substringBefore("/") ?: "file"
            dao.insertEvidenceIgnore(RbEvidence(
                id = "ev-attach-${UUID.randomUUID()}", subjectId = target,
                kind = if (kind == "image") "photo" else kind,
                uriOrText = uri.toString(), source = "Yusuf attached in Trader on this record",
                verifiedHow = "attached by Yusuf, not yet verified"))
            notice = "Evidence attached to record. It is saved in Trader, not sent anywhere."
        }
        attachTarget = null
    }
    val entityName = entities.associate { it.id to it.name }
    val lookingById = looking.associateBy { it.id }
    val offeringById = offering.associateBy { it.id }
    val visible = matches.filter { m ->
        (stateFilter == "all" || m.state == stateFilter) &&
            (query.isBlank() || listOfNotNull(
                lookingById[m.lookingId]?.title, offeringById[m.offeringId]?.title,
                entityName[lookingById[m.lookingId]?.entityId],
                entityName[offeringById[m.offeringId]?.entityId], m.blockers,
            ).any { it.contains(query, true) })
    }
    val nedim = entities.firstOrNull { it.name.equals("Nedim", true) }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Text(stringResource(R.string.rb_matches), style = MaterialTheme.typography.headlineMedium)
            Text("Looking ${looking.size}, offering ${offering.size}, matches ${matches.size}, entities ${entities.size}")
            if (matches.isEmpty()) Empty("No matches yet. Import in More with the review report first. No fake records are seeded.")
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(top = 8.dp),
                placeholder = { Text("Search matches, companies, blockers") })
            Row(Modifier.padding(top = 8.dp)) {
                listOf("all", "proposed", "pursued", "rejected", "disqualified", "tombstoned").forEach { s ->
                    FilterChip(selected = stateFilter == s, onClick = { stateFilter = s },
                        label = { Text(s) }, modifier = Modifier.padding(end = 6.dp))
                }
            }
            Button(onClick = { scope.launch {
                var added = 0
                db.withTransaction {
                    val existing = dao.matchIds().toSet()
                    for (l in looking) for (o in offering) {
                        val lc = TypedClaim(Side.LOOKING, runCatching { Category.valueOf(l.category) }.getOrDefault(Category.OTHER),
                            l.customLabel, l.title, parseFields(l.fieldsJson), ClaimKind.STATED, l.provenance,
                            consentToIntroduce = l.consentToIntroduce, explicitIntent = l.explicitIntent)
                        val oc = TypedClaim(Side.OFFERING, runCatching { Category.valueOf(o.category) }.getOrDefault(Category.OTHER),
                            o.customLabel, o.title, parseFields(o.fieldsJson), ClaimKind.STATED, o.provenance,
                            firstSource = o.firstSource, consentToIntroduce = o.consentToIntroduce,
                            explicitIntent = o.explicitIntent)
                        if (!Matcher.matchable(lc, oc)) continue
                        val score = Matcher.score(lc, oc)
                        if (score.total < 45 || score.fieldFit + score.termsFit == 0) continue
                        val id = "match-${l.id}-${o.id}"
                        if (id !in existing && dao.insertMatchIgnore(RbMatch(id, l.id, o.id, score.total,
                                TraderImporter.breakdownText(score), score.confidence,
                                blockers = TraderImporter.missingBlockers(lc, oc),
                                nextAction = "Review evidence, confirm terms, then pursue or reject")) != -1L) added++
                    }
                }
                notice = "Matcher run done. $added new proposed matches. Category alone never proposes a match."
            } }, Modifier.padding(top = 8.dp)) { Text("Run matcher now") }
            notice?.let { Text(it, Modifier.padding(top = 8.dp)) }

            Section("Nedim plastic workflow")
            if (nedim == null) {
                Text("No Nedim record imported yet. Template only, no records seeded. Required: " +
                    "${PlasticTemplate.requiredFields.joinToString(", ")}. Evidence required: " +
                    "${PlasticTemplate.evidenceRequired.joinToString(", ")}. Polymers: ${PlasticTemplate.polymers.joinToString(", ")}.")
            } else {
                val hisLooking = looking.filter { it.entityId == nedim.id }
                val hisOffering = offering.filter { it.entityId == nedim.id }
                Text("Nedim records from import, provenance on each record. Terms unknown stay unknown. " +
                    "Photo or video of actual stock is required before a lot is ready.")
                (hisLooking.map { "Looking" to it.id } + hisOffering.map { "Offering" to it.id }).forEach { (side, rid) ->
                    val title = lookingById[rid]?.title ?: offeringById[rid]?.title ?: rid
                    val fields = parseFields(lookingById[rid]?.fieldsJson ?: offeringById[rid]?.fieldsJson ?: "{}")
                    val ev = evidence.filter { it.subjectId == rid }
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Text("$side: $title")
                            PlasticTemplate.requiredFields.forEach { key ->
                                Text("$key: ${fields[key]?.ifBlank { null } ?: fields[key.lowercase()] ?: "unknown"}")
                            }
                            Text("Evidence attached: ${ev.size}" +
                                if (ev.none { it.kind.contains("photo", true) || it.kind.contains("video", true) })
                                    ". Blocker: photo or video of actual stock missing." else ".")
                            Text("Provenance: ${lookingById[rid]?.provenance ?: offeringById[rid]?.provenance}")
                            Button(onClick = {
                                attachTarget = rid
                                attachLauncher.launch(arrayOf("image/*", "video/*", "application/pdf"))
                            }, Modifier.padding(top = 6.dp)) { Text("Attach photo, video or file here") }
                        }
                    }
                }
                if (hisLooking.isEmpty() && hisOffering.isEmpty())
                    Empty("Nedim entity imported, no looking or offering records yet. That is shown plainly, not filled in.")
            }
            Section("Match cards")
            if (visible.isEmpty() && matches.isNotEmpty()) Empty("No matches in this filter.")
        }
        items(visible) { m ->
            val l = lookingById[m.lookingId]; val o = offeringById[m.offeringId]
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("${entityName[l?.entityId] ?: "Looking"}  ->  ${entityName[o?.entityId] ?: "Offering"}")
                    Text("${l?.title ?: m.lookingId}  /  ${o?.title ?: m.offeringId}")
                    Text("Score ${m.scoreTotal}, confidence ${m.confidence} separate, state ${m.state}")
                    Text(m.scoreBreakdown)
                    if (m.blockers.isNotBlank()) Text("Blockers: ${m.blockers}")
                    Text("Owner ${m.owner}. Next: ${m.nextAction}")
                    Row {
                        Button(onClick = { scope.launch { dao.updateMatch(m.copy(state = "pursued")) } }) { Text("Pursue") }
                        Spacer(Modifier.width(6.dp))
                        OutlinedButton(onClick = { scope.launch { dao.updateMatch(m.copy(state = "rejected")) } }) { Text("Reject") }
                        Spacer(Modifier.width(6.dp))
                        OutlinedButton(onClick = { scope.launch { dao.updateMatch(m.copy(state = "disqualified")) } }) { Text("Disqualify") }
                    }
                    Row {
                        OutlinedButton(onClick = { scope.launch { dao.updateMatch(m.copy(state = "tombstoned")) } }) { Text("Wrong match") }
                        Spacer(Modifier.width(6.dp))
                        OutlinedButton(onClick = { scope.launch { dao.updateMatch(m.copy(state = "proposed")) } }) { Text("Restore") }
                        Spacer(Modifier.width(6.dp))
                        OutlinedButton(onClick = {
                            expandedMatch = if (expandedMatch == m.id) null else m.id
                        }) { Text("Trace") }
                    }
                    if (expandedMatch == m.id) {
                        val deal = deals.firstOrNull { it.matchId == m.id }
                        val readiness = TraderImporter.introductionReadiness(
                            lookingConsent = l?.consentToIntroduce == true,
                            offeringConsent = o?.consentToIntroduce == true,
                            commissionAgreedBeforeIntroduction =
                                deal?.commissionAgreedBeforeIntroduction ?: o?.commissionShape ?: "")
                        Section("Trace, evidence to introduction readiness")
                        Text("Looking: ${l?.title} (${entityName[l?.entityId]}), provenance ${l?.provenance}")
                        Text(fieldsText(l?.fieldsJson ?: "{}"))
                        evidence.filter { it.subjectId == m.lookingId }.forEach {
                            Text("Evidence looking: ${it.kind}, ${it.uriOrText.take(300)}, source ${it.source}, ${it.verifiedHow}")
                        }
                        Text("Offering: ${o?.title} (${entityName[o?.entityId]}), provenance ${o?.provenance}")
                        Text(fieldsText(o?.fieldsJson ?: "{}"))
                        evidence.filter { it.subjectId == m.offeringId }.forEach {
                            Text("Evidence offering: ${it.kind}, ${it.uriOrText.take(300)}, source ${it.source}, ${it.verifiedHow}")
                        }
                        Text("Match score ${m.scoreTotal}. ${m.scoreBreakdown}")
                        if (readiness.isEmpty()) Text("Introduction readiness: consent and commission recorded. " +
                            "Exact payload approval still required before any contact.")
                        else Text("Not introduction ready: ${readiness.joinToString("; ")}")
                        Text("Counterparty names above are internal records only. External drafts are gated " +
                            "by the kernel and never explain withholding.")
                    }
                }
            }
        }
        item {
            Section("Catalog")
            Text("Entities ${entities.size}. Tap an entity for claims labelled stated, inferred or unknown, " +
                "evidence provenance and company angles present in data.")
            if (entities.isEmpty()) Empty("Catalog empty until import. Import in More.")
        }
        items(entities.filter { query.isBlank() || it.name.contains(query, true) }.take(120)) { e ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("${e.name} (${e.kind})${if (e.firstSource) ", first source" else ""}")
                    if (e.channels.isNotBlank()) Text(e.channels)
                    Text("Provenance: ${e.provenance}")
                    OutlinedButton(onClick = {
                        expandedEntity = if (expandedEntity == e.id) null else e.id
                    }) { Text(if (expandedEntity == e.id) "Close" else "Claims and evidence") }
                    if (expandedEntity == e.id) {
                        val mine = claims.filter { it.subjectId == e.id }
                        if (mine.isEmpty()) Text("No claims recorded. Angles unknown: ${COMPANY_ANGLES.joinToString(", ")}")
                        mine.forEach { Text("[${it.kind}] ${it.angle}: ${it.text} Source: ${it.source}") }
                        val anglesPresent = mine.map { it.angle }.toSet()
                        Text("Angles with data: ${anglesPresent.joinToString(", ").ifBlank { "none" }}. " +
                            "Angles unknown, not inferred: ${COMPANY_ANGLES.filter { it !in anglesPresent }.joinToString(", ")}")
                        evidence.filter { it.subjectId == e.id }.forEach {
                            Text("Evidence: ${it.kind}, ${it.uriOrText.take(300)}, ${it.verifiedHow}")
                        }
                        looking.filter { it.entityId == e.id }.forEach { Text("Looking: ${it.title} [${it.category}]") }
                        offering.filter { it.entityId == e.id }.forEach { Text("Offering: ${it.title} [${it.category}]") }
                    }
                }
            }
        }
    }
}

private fun parseFields(json: String): Map<String, String> = runCatching {
    val o = JSONObject(json)
    o.keys().asSequence().associateWith { o.optString(it) }.filterValues { it.isNotBlank() }
}.getOrDefault(emptyMap())

@Composable
private fun WorkScreen(dao: RbDao) {
    val responsibilities by dao.responsibilities().collectAsState(initial = emptyList())
    val runs by dao.runs().collectAsState(initial = emptyList())
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Text(stringResource(R.string.rb_work), style = MaterialTheme.typography.headlineMedium)
            if (responsibilities.isEmpty()) Empty(stringResource(R.string.rb_no_work))
            Section(stringResource(R.string.rb_running))
            if (runs.isEmpty()) Empty(stringResource(R.string.rb_no_runs))
        }
        items(responsibilities) { r -> Card(Modifier.fillMaxWidth().padding(4.dp)) {
            Text("${r.orderIndex}. ${r.title}, ${r.cadence}, paused ${r.paused}", Modifier.padding(12.dp)) } }
        items(runs) { r -> Card(Modifier.fillMaxWidth().padding(4.dp)) {
            Text("${r.goal} [${r.state}] ${r.blocker}", Modifier.padding(12.dp)) } }
    }
}

@Composable
private fun InboxScreen(dao: RbDao) {
    val conversations by dao.conversations().collectAsState(initial = emptyList())
    val entities by dao.entities().collectAsState(initial = emptyList())
    val names = entities.associate { it.id to it.name }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Text(stringResource(R.string.rb_inbox), style = MaterialTheme.typography.headlineMedium)
            if (conversations.isEmpty()) Empty(stringResource(R.string.rb_no_inbox))
        }
        items(conversations) { c -> Card(Modifier.fillMaxWidth().padding(4.dp)) {
            Text("${names[c.entityId] ?: c.entityId}, ${c.channel} ${c.threadRef} state ${c.state}. " +
                "Replies checked: ${c.repliesCheckedAtMs?.toString() ?: "not yet, do not report none"}",
                Modifier.padding(12.dp)) } }
    }
}

@Composable
private fun MoreScreen(db: RebuildDatabase, dao: RbDao) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val entities by dao.entities().collectAsState(initial = emptyList())
    val looking by dao.looking().collectAsState(initial = emptyList())
    val offering by dao.offering().collectAsState(initial = emptyList())
    val matches by dao.matches().collectAsState(initial = emptyList())
    val reviews by dao.importReviews().collectAsState(initial = emptyList())
    val batches by dao.importBatches().collectAsState(initial = emptyList())
    var selfTest by remember { mutableStateOf<String?>(null) }
    var url by remember { mutableStateOf("https://example.com") }
    var showBrowser by remember { mutableStateOf(false) }
    var importPlan by remember { mutableStateOf<ImportPlan?>(null) }
    var importNotice by remember { mutableStateOf<String?>(null) }
    var pendingBackup by remember { mutableStateOf<ByteArray?>(null) }
    var passphrase by remember { mutableStateOf("") }
    val prefs = remember { context.getSharedPreferences("rb_device_check", Context.MODE_PRIVATE) }
    val checks = listOf("Backup exported in current Trader, no uninstall",
        "Installs over existing Trader", "Five places open, no dead controls",
        "Import package picked, review report read, confirm commits once",
        "Re-import same package adds no duplicates",
        "Match cards pursue, reject, disqualify, restore, wrong match",
        "Nedim record shows unknown terms and attach evidence works",
        "Trace shows evidence to introduction readiness blockers",
        "Goal creates run with steps and survives reload", "Run next step search returns evidence cards or honest blocker",
        "Steer pause resume stop recorded", "Frontier packet approve share paste reply proposals",
        "Browser observe capture takeover, sensitive screen stops", "Model self test reports truthfully",
        "Export rows readable and share opens", "Browser loads a page Yusuf chooses")
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.readBytes()
                        ?: error("Could not read picked file")
                }
                if (TraderImporter.isOldTraderBackup(bytes)) {
                    pendingBackup = bytes; importPlan = null
                    importNotice = "Old Trader encrypted backup picked. Enter its passphrase here on this " +
                        "import task. It is used in memory only, never stored or logged."
                } else {
                    val text = String(bytes, Charsets.UTF_8)
                    importPlan = withContext(Dispatchers.Default) {
                        if (text.contains("\"trader-import\"")) TraderImporter.parseImportJson(text)
                        else TraderImporter.parseOldSnapshot(text)
                    }
                    importNotice = "Review report below. Nothing committed yet."
                }
            } catch (e: Exception) {
                importNotice = "Import blocked: ${e.message}. Nothing committed. Owner: Yusuf picks a " +
                    "Trader import JSON v1, an old Trader backup, or a plain old snapshot JSON."
            }
        }
    }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Text(stringResource(R.string.rb_more), style = MaterialTheme.typography.headlineMedium)
            Section("Import with review report")
            Text("Trader local first, explicit versioned import, no silent two way sync. " +
                "Pick Trader import JSON v1 or an old Trader encrypted backup. " +
                "If no old backup file is provided, old Trader data stays where it is and this says so plainly. " +
                "SUZEK import package from Zara is a file Yusuf picks here, source date shown in the report.")
            Button(onClick = { importLauncher.launch(arrayOf("*/*")) }, Modifier.padding(top = 8.dp)) {
                Text("Pick import file")
            }
            if (pendingBackup != null) {
                OutlinedTextField(passphrase, { passphrase = it }, Modifier.fillMaxWidth().padding(top = 8.dp),
                    label = { Text("Old Trader backup passphrase, this task only") },
                    visualTransformation = PasswordVisualTransformation())
                Button(onClick = { scope.launch {
                    try {
                        val bytes = pendingBackup ?: return@launch
                        val text = withContext(Dispatchers.Default) {
                            TraderImporter.decryptOldBackup(bytes, passphrase.toCharArray())
                        }
                        passphrase = ""; pendingBackup = null
                        importPlan = withContext(Dispatchers.Default) { TraderImporter.parseOldSnapshot(text) }
                        importNotice = "Backup decrypted in memory. Review report below. Nothing committed yet."
                    } catch (e: Exception) {
                        passphrase = ""
                        importNotice = "Import blocked: ${e.message}. Nothing committed."
                    }
                } }, Modifier.padding(top = 8.dp)) { Text("Decrypt and show review report") }
            }
            importNotice?.let { Text(it, Modifier.padding(top = 8.dp)) }
            importPlan?.let { plan ->
                Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(plan.summary())
                        Row {
                            Button(onClick = { scope.launch {
                                try {
                                    var inserted = 0
                                    db.withTransaction {
                                        plan.entities.forEach { if (dao.insertEntityIgnore(it) != -1L) inserted++ }
                                        plan.looking.forEach { if (dao.insertLookingIgnore(it) != -1L) inserted++ }
                                        plan.offering.forEach { if (dao.insertOfferingIgnore(it) != -1L) inserted++ }
                                        plan.claims.forEach { if (dao.insertClaimIgnore(it) != -1L) inserted++ }
                                        plan.evidence.forEach { if (dao.insertEvidenceIgnore(it) != -1L) inserted++ }
                                        plan.matches.forEach { if (dao.insertMatchIgnore(it) != -1L) inserted++ }
                                        plan.conversations.forEach { if (dao.insertConversationIgnore(it) != -1L) inserted++ }
                                        plan.approvals.forEach { if (dao.insertApprovalIgnore(it) != -1L) inserted++ }
                                        plan.deals.forEach { if (dao.insertDealIgnore(it) != -1L) inserted++ }
                                        plan.reviewItems.forEachIndexed { i, item ->
                                            dao.insertReviewIgnore(RbImportReview(
                                                "${plan.packageId}-review-$i", plan.packageId,
                                                item.kind, item.sourceRef, item.reason, item.payload))
                                        }
                                        dao.insertBatchIgnore(RbImportBatch(
                                            "${plan.packageId}-${plan.reportJson().hashCode()}",
                                            plan.packageId, plan.sourceLabel, plan.reportJson()))
                                    }
                                    // Postcondition verification: every planned ID now present.
                                    val eIds = dao.entityIds().toSet()
                                    val lIds = dao.lookingIds().toSet()
                                    val oIds = dao.offeringIds().toSet()
                                    val mIds = dao.matchIds().toSet()
                                    val missing = plan.entities.count { it.id !in eIds } +
                                        plan.looking.count { it.id !in lIds } +
                                        plan.offering.count { it.id !in oIds } +
                                        plan.matches.count { it.id !in mIds }
                                    importNotice = if (missing == 0)
                                        "Import committed and verified. $inserted new rows, rest already present " +
                                            "and deduped. Totals now entities ${dao.entityTotal()}, " +
                                            "looking ${dao.lookingTotal()}, offering ${dao.offeringTotal()}, " +
                                            "matches ${dao.matchTotal()}."
                                    else "Import committed but verification found $missing missing rows. " +
                                        "Do not re-import blindly, report this to Zara."
                                    importPlan = null
                                } catch (e: Exception) {
                                    importNotice = "Import commit blocked: ${e.message}. Transaction rolled back."
                                }
                            } }) { Text("Confirm import") }
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(onClick = { importPlan = null; importNotice = "Import cancelled. Nothing committed." }) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            }
            if (batches.isNotEmpty()) {
                Section("Import batches")
                batches.take(5).forEach { Text("${it.packageId}: ${it.sourceLabel}") }
            }
            if (reviews.isNotEmpty()) {
                Section("Import review queue")
                Text("Review items need Yusuf. Quarantined, left behind and duplicates are Zara local " +
                    "correction work with exact reasons, kept out of the needs you queue.")
                reviews.take(30).forEach { Text("[${it.kind}] ${it.sourceRef}: ${it.reason}") }
                if (reviews.size > 30) Text("and ${reviews.size - 30} more stored")
            }
            Section(stringResource(R.string.rb_models))
            Text("Local AI only in Trader. No model is claimed runnable until verified on this phone. No silent cloud fallback.")
            Button(onClick = { selfTest = runSelfTest(context) }) { Text(stringResource(R.string.rb_run_self_test)) }
            selfTest?.let { Text(it, Modifier.padding(top = 8.dp)) }
            Section(stringResource(R.string.rb_browser))
            OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth())
            Button(onClick = { showBrowser = true }, Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.rb_open_browser)) }
            if (showBrowser) {
                AndroidView(factory = { ctx ->
                    WebView(ctx).apply { webViewClient = WebViewClient(); settings.javaScriptEnabled = true; loadUrl(url) }
                }, update = { it.loadUrl(url) }, modifier = Modifier.fillMaxWidth().height(420.dp))
            }
            Section(stringResource(R.string.rb_export))
            val exportText = buildString {
                appendLine("Trader rebuild export, rows readable on phone first")
                appendLine("entities ${entities.size}, looking ${looking.size}, offering ${offering.size}, matches ${matches.size}")
                entities.take(200).forEach { appendLine("entity,${it.kind},${it.name},${it.provenance}") }
                looking.take(200).forEach { appendLine("looking,${it.category},${it.title},${it.provenance}") }
                offering.take(200).forEach { appendLine("offering,${it.category},${it.title},${it.provenance}") }
                matches.take(200).forEach { appendLine("match,${it.scoreTotal},confidence ${it.confidence},${it.state},${it.nextAction}") }
                if (entities.isEmpty() && looking.isEmpty() && offering.isEmpty() && matches.isEmpty())
                    appendLine("empty, no records yet, import above with review report")
            }
            Text(exportText)
            Button(onClick = {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"; putExtra(Intent.EXTRA_TEXT, exportText)
                    putExtra(Intent.EXTRA_SUBJECT, "Trader rebuild export")
                }
                context.startActivity(Intent.createChooser(intent, "Share export"))
            }) { Text(stringResource(R.string.rb_share_export)) }
            Section(stringResource(R.string.rb_backup))
            Text(stringResource(R.string.rb_old_db_note) +
                " Export above is explicit. No silent two way sync.")
            Section(stringResource(R.string.rb_device_check))
            Text("Not phone accepted until Yusuf checks these on his Redmi:")
        }
        items(checks) { check ->
            var checked by remember(check) { mutableStateOf(prefs.getBoolean(check, false)) }
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Checkbox(checked, { checked = it; prefs.edit().putBoolean(check, it).apply() })
                Text(check, Modifier.padding(top = 12.dp))
            }
        }
    }
}

private fun runSelfTest(context: Context): String {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    val ramMb = mem.totalMem / (1024 * 1024)
    val availMb = mem.availMem / (1024 * 1024)
    val stat = StatFs(context.filesDir.path)
    val freeMb = stat.availableBytes / (1024 * 1024)
    val modelDir = File(context.filesDir, "models")
    val modelFiles = modelDir.listFiles()?.filter { it.isFile } ?: emptyList()
    val validatorOk = StructuredOutputValidator.isValid(
        "{\"category\":\"TRADE\",\"title\":\"PE scrap\"}", listOf("category", "title"))
    return buildString {
        appendLine("Device ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
        appendLine("ABI ${Build.SUPPORTED_ABIS.joinToString(", ")}")
        appendLine("RAM total ${ramMb} MB, available ${availMb} MB, free storage ${freeMb} MB")
        appendLine("Model files in app models folder: ${modelFiles.size}" +
            if (modelFiles.isEmpty()) ". No model present, inference not verified, plainly." else ": " + modelFiles.joinToString { "${it.name} ${it.length() / 1024} KB" })
        appendLine("Structured output validator self check: ${if (validatorOk) "pass" else "fail"}")
        ModelCatalogue.profiles.forEach { p ->
            val sized = ModelCatalogue.forJob(p.jobs.first(), ramMb).firstOrNull { it.id == p.id } ?: p
            appendLine("${p.displayName}: ${sized.readiness}. ${sized.readinessReason} " +
                "Memory about ${p.approxMemoryMb} MB, context ${p.contextTokens}, jobs ${p.jobs.joinToString(",")}.")
        }
        appendLine("Routing now: " + (ModelCatalogue.route(ModelJob.CLASSIFY, ramMb)?.displayName
            ?: "no verified local model, no silent cloud fallback. Frontier escalation needs exact packet approval."))
    }
}
