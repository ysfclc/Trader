package com.yusufculcu.trader.rebuild.ui

import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.yusufculcu.trader.discovery.DuckDuckGoHtmlSearch
import com.yusufculcu.trader.discovery.PublicSearchRequest
import com.yusufculcu.trader.rebuild.data.*
import com.yusufculcu.trader.rebuild.kernel.*
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

/**
 * Milestone 2 operator core. Kernel owns the loop, local model proposes only
 * when verified, deterministic fallback is labelled, frontier packet needs
 * exact Yusuf approval, reply is untrusted evidence. Trader sends nothing.
 */

suspend fun createGoalRun(dao: RbDao, goal: String): String {
    val clean = goal.trim()
    val type = classifyGoal(clean)
    val runId = "run-${UUID.randomUUID()}"
    val now = System.currentTimeMillis()
    dao.insertRun(RbRun(id = runId, goal = clean, state = "QUEUED", goalType = type.name,
        blocker = "", heartbeatAtMs = now, updatedAtMs = now))
    planFor(clean, type).forEachIndexed { i, spec ->
        dao.insertStepIgnore(RbRunStep(
            id = "$runId-step-$i", runId = runId, stepIndex = i, kind = spec.kind.name,
            title = spec.title, tool = spec.tool, outputSchema = spec.outputSchema,
            state = "queued"))
    }
    return runId
}

private fun sha(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        .joinToString("") { "%02x".format(it) }

private suspend fun setRun(dao: RbDao, run: RbRun, state: String, blocker: String = run.blocker,
                           result: String = run.result, steer: String = run.steerNotes) {
    dao.updateRun(run.copy(state = state, blocker = blocker, result = result, steerNotes = steer,
        heartbeatAtMs = System.currentTimeMillis(), updatedAtMs = System.currentTimeMillis(),
        attempts = run.attempts))
}

private suspend fun setStep(dao: RbDao, step: RbRunStep, state: String, detail: String = step.detail,
                            manifest: String = step.manifest, stageMode: String = step.stageMode,
                            modelId: String = step.modelId) {
    dao.updateStep(step.copy(state = state, detail = detail, manifest = manifest,
        stageMode = stageMode, modelId = modelId, updatedAtMs = System.currentTimeMillis()))
}

/** Execute exactly one next step. Yusuf watches, pauses, steers between steps. */
suspend fun executeNextStep(db: RebuildDatabase, dao: RbDao, run: RbRun): String {
    if (run.state in listOf("PAUSED", "DONE", "FAILED", "STOPPED"))
        return "Run is ${run.state}. Resume it first, nothing executed."
    val steps = dao.stepsForRun(run.id)
    val step = steps.firstOrNull { it.state in listOf("queued", "waiting_yusuf", "waiting_approval", "blocked") }
        ?: run {
            setRun(dao, run, "DONE", blocker = "", result = "All steps done. Records and evidence are in Trader.")
            return "Run done."
        }
    if (step.state == "waiting_yusuf" || step.state == "waiting_approval")
        return "Step waiting for Yusuf: ${step.title}. Decide in Work, nothing auto-advanced."
    val evidence = dao.evidenceFor(run.id)
    val spec = StepSpec(runCatching { StepKind.valueOf(step.kind) }.getOrDefault(StepKind.PLAN),
        step.title, step.tool.ifBlank { "kernel" }, step.outputSchema, false)
    val manifest = contextManifestForStep(
        goal = run.goal,
        run = OperatorRun(run.id, run.goal,
            runCatching { GoalType.valueOf(run.goalType) }.getOrDefault(GoalType.GENERAL),
            runCatching { OperatorRunState.valueOf(run.state) }
                .getOrDefault(OperatorRunState.QUEUED), step.stepIndex,
            steerInstructions = if (run.steerNotes.isBlank()) emptyList()
                else listOf(SteerInstruction(run.steerNotes, run.createdAtMs))),
        step = spec,
        observations = evidence.map { "${it.kind}: ${it.uriOrText.take(300)} source ${it.source}" })
    val stage = decideStage(ModelJob.PLAN_NEXT_STEP, verifiedLocalAvailable = false)
    setRun(dao, run, "RUNNING", blocker = "")
    setStep(dao, step, "running", manifest = manifest.render(),
        stageMode = stage.mode.name + ": " + stage.label, modelId = "deterministic-kernel")
    return try {
        when (step.kind) {
            "PLAN" -> {
                val plan = steps.joinToString("\n") { "${it.stepIndex + 1}. ${it.title} [${it.kind}] tool ${it.tool}" }
                setStep(dao, step, "done", detail = "Deterministic plan proposal, labelled as such. " +
                    "No local model claimed.\n$plan")
                setRun(dao, run, "QUEUED", blocker = "")
                "Plan ready. Run next step when you want."
            }
            "SEARCH" -> {
                val query = (run.goal + " " + run.steerNotes).trim().take(300)
                if (!EgressPolicy.isAllowedSearchUrl(DuckDuckGoHtmlSearch.buildSearchUrl(query).toString()))
                    error("Egress policy blocked search destination")
                val response = DuckDuckGoHtmlSearch().search(PublicSearchRequest(query, limit = 8))
                if (response.results.isEmpty()) error("Search returned no results for: $query")
                var saved = 0
                response.results.forEach { r ->
                    val card = EvidenceCard(r.title, r.url, r.snippet,
                        "DuckDuckGo HTML search, query: $query", r.retrievedAt)
                    val errors = card.validationErrors()
                    if (errors.isNotEmpty()) return@forEach
                    val evId = "ev-${sha(r.url).take(20)}"
                    if (dao.insertEvidenceIgnore(RbEvidence(evId, run.id, "search_card",
                            "${r.title}\n${r.url}\n${r.snippet}",
                            card.source, "unverified search snippet, Yusuf review required",
                            r.retrievedAt)) != -1L) saved++
                    dao.insertProposalIgnore(RbProposal(
                        id = "prop-${sha(run.id + r.url).take(20)}", runId = run.id,
                        type = "EVIDENCE", title = r.title.take(200), category = "TRADE",
                        fieldsJson = JSONObject(mapOf("url" to r.url, "snippet" to r.snippet.take(500))).toString(),
                        source = card.source,
                        provenance = "Search evidence card, retrieved ${r.retrievedAt}, unverified snippet"))
                }
                setStep(dao, step, "done", detail = "Search query: $query\n" +
                    "${response.results.size} evidence cards, $saved new. Snippets are source claims, not verified facts. " +
                    "Review proposals below before anything becomes a looking or offering record.")
                setRun(dao, run, "WAITING_YUSUF", blocker = "Review search evidence proposals in Work.")
                "Search done. ${response.results.size} evidence cards waiting for your review."
            }
            "REVIEW_EVIDENCE" -> {
                // Proposals are decided in UI; this step completes once none pending for run.
                setStep(dao, step, "waiting_yusuf",
                    detail = "Approve or reject each proposal in Work. Approved evidence stays evidence. " +
                        "Looking or offering proposals create typed records only after your approval.")
                setRun(dao, run, "WAITING_YUSUF", blocker = "Evidence review needs Yusuf.")
                "Waiting for your proposal decisions. Use Mark review done in Work after deciding."
            }
            "FRONTIER_PACKET" -> {
                val facts = evidence.take(5).map { LabelledFact(it.uriOrText.take(400), ClaimKind.STATED, it.source) }
                val packet = FrontierPackets.build(
                    goal = run.goal, facts = facts,
                    unknowns = listOf("terms not confirmed", "counterparty commitment not reached",
                        "photo or video evidence may be missing"),
                    question = "From these facts only, propose typed looking or offering records and next questions. " +
                        "Mark every unknown. Do not invent price, quantity, names or commitment.",
                    provider = "Yusuf chooses provider in browser",
                    counterpartyNames = dao.entityNames())
                setStep(dao, step, "waiting_approval", detail = packet.render() +
                    "\nPACKET_HASH: ${packet.packetHash()}\nAPPROVED_HASH: none")
                setRun(dao, run, "WAITING_APPROVAL",
                    blocker = "Frontier packet needs exact Yusuf approval in Work. No auto-submit.")
                "Frontier packet ready for your exact approval."
            }
            "PROPOSE_RECORDS" -> {
                setStep(dao, step, "waiting_yusuf",
                    detail = "Record proposals from search or frontier reply are below. " +
                        "Nothing becomes a record without your approval on that exact proposal.")
                setRun(dao, run, "WAITING_YUSUF", blocker = "Proposal decisions need Yusuf.")
                "Waiting for proposal decisions."
            }
            "APPROVAL_GATE" -> {
                setStep(dao, step, "waiting_approval",
                    detail = "Any external send, submit, publish, delete or commitment stops here. " +
                        "Trader sends nothing in milestone 2. Exact payload, copy gate, timing gate and " +
                        "anonymity gate apply before any future execution route.")
                setRun(dao, run, "WAITING_APPROVAL", blocker = "Approval gate. No external action taken.")
                "Approval gate reached. Nothing sent."
            }
            else -> {
                setStep(dao, step, "blocked", detail = "Unknown step kind ${step.kind}. Fail closed.")
                setRun(dao, run, "BLOCKED", blocker = "Unknown step kind, fail closed.")
                "Blocked, unknown step."
            }
        }
    } catch (e: Exception) {
        setStep(dao, step, "blocked", detail = "Blocked: ${e.message}. No fake results. " +
            "Check connection or steer the goal, then retry this step.")
        setRun(dao, run, "BLOCKED", blocker = e.message ?: "step failed")
        "Step blocked: ${e.message}"
    }
}

suspend fun recoverStaleRuns(dao: RbDao, runs: List<RbRun>) {
    val now = System.currentTimeMillis()
    runs.filter { it.state == "RUNNING" }.forEach { run ->
        val lease = RunLease(run.id, run.heartbeatAtMs, run.leaseMs, sideEffectUncertain = false)
        if (RunRecovery.isStale(lease, now)) {
            dao.updateRun(run.copy(state = "PAUSED",
                blocker = "Recovered after restart or silence past lease. ${RunRecovery.recoveryAction(lease, now)}. " +
                    "Resume when ready, uncertain side effects are never blindly replayed.",
                attempts = run.attempts + 1, updatedAtMs = now))
        }
    }
}

@Composable
fun OperatorWorkScreen(db: RebuildDatabase, dao: RbDao) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val runs by dao.runs().collectAsState(initial = emptyList())
    val steps by dao.runSteps().collectAsState(initial = emptyList())
    val proposals by dao.proposals().collectAsState(initial = emptyList())
    val entities by dao.entities().collectAsState(initial = emptyList())
    var expanded by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var steerText by remember { mutableStateOf("") }
    var frontierReply by remember { mutableStateOf("") }
    var browserUrl by remember { mutableStateOf("https://html.duckduckgo.com/html/") }
    var browserNote by remember { mutableStateOf<String?>(null) }
    var takeover by remember { mutableStateOf(true) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    LaunchedEffect(runs.map { it.id + it.state }) { recoverStaleRuns(dao, runs) }

    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Text("Work, operator runs", style = MaterialTheme.typography.headlineMedium)
            Text("Kernel owns the loop. Local model only when verified, deterministic fallback labelled. " +
                "You watch steps, steer, pause, take over, approve or reject. Trader sends nothing.")
            Button(onClick = { scope.launch {
                createGoalRun(dao, NedimPlasticPreset.goal)
                notice = "Nedim plastic run created. Criteria unknowns stay unknown, no lots invented."
            } }, Modifier.padding(top = 8.dp)) { Text("Find plastic lots for Nedim") }
            Text("Model download: blocked until catalogue carries exact size and hash and Yusuf approves download. " +
                "No verified local model yet, stages labelled deterministic fallback.")
            Text("Nedim criteria from imported records if present, else unknowns: polymer, form, quantity, " +
                "location, price basis, photo or video of actual stock required.")
            notice?.let { Text(it, Modifier.padding(top = 8.dp)) }
            if (runs.isEmpty()) Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text("No runs yet. Give a goal in Today, or start the Nedim plastic run above.",
                    Modifier.padding(12.dp))
            }
        }
        items(runs) { run ->
            val mySteps = steps.filter { it.runId == run.id }.sortedBy { it.stepIndex }
            val myProposals = proposals.filter { it.runId == run.id }
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(run.goal, style = MaterialTheme.typography.titleMedium)
                    Text("State ${run.state}, type ${run.goalType}, attempts ${run.attempts}, " +
                        "steps ${mySteps.count { it.state == "done" }}/${mySteps.size} done")
                    if (run.blocker.isNotBlank()) Text("Blocked or waiting: ${run.blocker}")
                    if (run.steerNotes.isNotBlank()) Text("Steer notes: ${run.steerNotes}")
                    if (run.result.isNotBlank()) Text(run.result)
                    Row {
                        Button(onClick = { scope.launch { notice = executeNextStep(db, dao, run) } }) {
                            Text("Run next step")
                        }
                        Spacer(Modifier.width(6.dp))
                        OutlinedButton(onClick = {
                            expanded = if (expanded == run.id) null else run.id
                        }) { Text(if (expanded == run.id) "Close" else "Steps") }
                    }
                    Row {
                        OutlinedButton(onClick = { scope.launch {
                            dao.updateRun(run.copy(state = "PAUSED", blocker = "Paused by Yusuf.",
                                updatedAtMs = System.currentTimeMillis()))
                            notice = "Paused. State saved, survives reload."
                        } }) { Text("Pause") }
                        Spacer(Modifier.width(6.dp))
                        OutlinedButton(onClick = { scope.launch {
                            dao.updateRun(run.copy(state = "QUEUED", blocker = "",
                                heartbeatAtMs = System.currentTimeMillis(),
                                updatedAtMs = System.currentTimeMillis()))
                            notice = "Resumed to queue. Run next step when ready."
                        } }) { Text("Resume") }
                        Spacer(Modifier.width(6.dp))
                        OutlinedButton(onClick = { scope.launch {
                            dao.updateRun(run.copy(state = "STOPPED", blocker = "Stopped by Yusuf.",
                                updatedAtMs = System.currentTimeMillis()))
                            notice = "Stopped. Journal kept."
                        } }) { Text("Stop") }
                    }
                    OutlinedTextField(steerText, { steerText = it }, Modifier.fillMaxWidth(),
                        placeholder = { Text("Steer next step, for example focus PE scrap in Poland") })
                    OutlinedButton(onClick = { scope.launch {
                        val err = when {
                            steerText.isBlank() -> "Steer text blank."
                            run.state in listOf("DONE", "FAILED", "STOPPED") ->
                                "Run is ${run.state}, steer rejected."
                            else -> null
                        }
                        if (err != null) notice = err else {
                            val note = listOf(run.steerNotes, steerText.trim())
                                .filter { it.isNotBlank() }.joinToString(" | ")
                            dao.updateRun(run.copy(steerNotes = note,
                                updatedAtMs = System.currentTimeMillis()))
                            steerText = ""
                            notice = "Steer recorded. Applied at next step checkpoint."
                        }
                    } }) { Text("Steer") }

                    if (expanded == run.id) {
                        mySteps.forEach { step ->
                            Text("${step.stepIndex + 1}. ${step.title} [${step.kind}] ${step.state}" +
                                if (step.stageMode.isNotBlank()) " stage ${step.stageMode} model ${step.modelId}" else "")
                            if (step.detail.isNotBlank()) Text(step.detail.take(2500))
                            if (step.manifest.isNotBlank()) {
                                var showManifest by remember(step.id) { mutableStateOf(false) }
                                OutlinedButton(onClick = { showManifest = !showManifest }) {
                                    Text(if (showManifest) "Hide context manifest" else "Context manifest")
                                }
                                if (showManifest) Text(step.manifest)
                            }
                            if (step.kind in listOf("REVIEW_EVIDENCE", "PROPOSE_RECORDS") &&
                                step.state == "waiting_yusuf") {
                                Button(onClick = { scope.launch {
                                    dao.updateStep(step.copy(state = "done",
                                        detail = step.detail + "\nReview marked done by Yusuf.",
                                        updatedAtMs = System.currentTimeMillis()))
                                    dao.updateRun(run.copy(state = "QUEUED", blocker = "",
                                        updatedAtMs = System.currentTimeMillis()))
                                    notice = "Review done. Run next step."
                                } }) { Text("Mark review done") }
                            }
                            if (step.kind == "FRONTIER_PACKET" && step.state == "waiting_approval") {
                                val packetText = step.detail.substringBefore("\nPACKET_HASH:")
                                val hash = step.detail.substringAfter("PACKET_HASH: ")
                                    .substringBefore("\n").trim()
                                val approved = step.detail.contains("APPROVED_HASH: $hash")
                                Text(if (approved) "Exact packet approved by Yusuf. Open browser chat, paste it yourself. No auto-submit."
                                    else "Exact packet above. Approve it as shown, or steer and regenerate. Any change resets approval.")
                                Row {
                                    Button(onClick = { scope.launch {
                                        dao.updateStep(step.copy(
                                            detail = step.detail.replace("APPROVED_HASH: none", "APPROVED_HASH: $hash"),
                                            updatedAtMs = System.currentTimeMillis()))
                                        notice = "Packet approved exactly as shown."
                                    } }) { Text("Approve exact packet") }
                                    Spacer(Modifier.width(6.dp))
                                    OutlinedButton(enabled = approved, onClick = {
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"; putExtra(Intent.EXTRA_TEXT, packetText)
                                        }
                                        context.startActivity(Intent.createChooser(intent,
                                            "Paste frontier packet in browser chat"))
                                    }) { Text("Share packet") }
                                }
                                OutlinedButton(enabled = approved, onClick = {
                                    browserUrl = "https://chatgpt.com/"
                                    notice = "Browser below. You sign in and paste. Trader does not submit."
                                }) { Text("Open browser chat below") }
                                OutlinedTextField(frontierReply, { frontierReply = it },
                                    Modifier.fillMaxWidth(),
                                    placeholder = { Text("Paste frontier reply here, JSON with summary, proposals, unknowns") })
                                Button(onClick = { scope.launch {
                                    val result = validateFrontierReply(frontierReply)
                                    if (result.errors.isNotEmpty()) {
                                        notice = "Reply rejected as untrusted evidence: ${result.errors.joinToString("; ")}"
                                    } else {
                                        dao.insertEvidenceIgnore(RbEvidence(
                                            "ev-frontier-${sha(run.id + frontierReply).take(16)}",
                                            run.id, "frontier_reply", frontierReply.take(4000),
                                            "Frontier browser chat reply pasted by Yusuf",
                                            "untrusted evidence, schema validated, proposals need approval"))
                                        result.proposals.forEachIndexed { i, p ->
                                            dao.insertProposalIgnore(RbProposal(
                                                id = "prop-frontier-${sha(run.id + i + p.title).take(16)}",
                                                runId = run.id, type = p.type.name, title = p.title,
                                                category = p.category?.name ?: "TRADE",
                                                fieldsJson = JSONObject(p.fields).toString(),
                                                source = p.source,
                                                provenance = "Frontier reply untrusted, Yusuf approval required"))
                                        }
                                        dao.updateStep(step.copy(state = "done",
                                            detail = step.detail + "\nReply stored as untrusted evidence. " +
                                                "${result.proposals.size} proposals need Yusuf approval.",
                                            updatedAtMs = System.currentTimeMillis()))
                                        dao.updateRun(run.copy(state = "WAITING_YUSUF",
                                            blocker = "Frontier proposals need Yusuf approval.",
                                            updatedAtMs = System.currentTimeMillis()))
                                        frontierReply = ""
                                        notice = "Reply stored as untrusted evidence. Decide proposals below."
                                    }
                                } }) { Text("Store reply as untrusted evidence") }
                            }
                            if (step.kind == "APPROVAL_GATE" && step.state == "waiting_approval") {
                                Button(onClick = { scope.launch {
                                    dao.updateStep(step.copy(state = "done",
                                        detail = step.detail + "\nYusuf closed gate with no external action.",
                                        updatedAtMs = System.currentTimeMillis()))
                                    dao.updateRun(run.copy(state = "DONE", blocker = "",
                                        result = "Run finished at approval gate. Nothing sent, submitted or published.",
                                        updatedAtMs = System.currentTimeMillis()))
                                    notice = "Run done. Nothing sent."
                                } }) { Text("Close run, send nothing") }
                            }
                        }
                        if (myProposals.isNotEmpty()) {
                            Text("Proposals, Yusuf decides each", style = MaterialTheme.typography.titleSmall)
                            myProposals.forEach { p ->
                                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    Column(Modifier.padding(10.dp)) {
                                        Text("[${p.type}] ${p.title} state ${p.state}")
                                        Text("Source: ${p.source}")
                                        Text("Provenance: ${p.provenance}")
                                        Text(p.fieldsJson.take(600))
                                        if (p.state == "pending") Row {
                                            Button(onClick = { scope.launch {
                                                val err = approveProposal(dao, p)
                                                notice = err ?: "Proposal approved and record created or evidence kept."
                                            } }) { Text("Approve") }
                                            Spacer(Modifier.width(6.dp))
                                            OutlinedButton(onClick = { scope.launch {
                                                dao.updateProposal(p.copy(state = "rejected"))
                                                notice = "Proposal rejected. Kept in journal."
                                            } }) { Text("Reject") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Text("Trader browser", style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp))
            Text("Visible browser, app local session. Takeover means you control it and model control is " +
                "relinquished first and recorded in the run journal when you capture. Password, code, " +
                "payment and CAPTCHA screens stop automation, you do those yourself.")
            OutlinedTextField(browserUrl, { browserUrl = it }, Modifier.fillMaxWidth())
            Row {
                Button(onClick = {
                    if (!EgressPolicy.isAllowedResultUrl(browserUrl)) {
                        browserNote = "Blocked by egress policy: https public host only, no private network, no credentials in URL."
                    } else {
                        webViewRef?.loadUrl(browserUrl)
                        browserNote = "Loading $browserUrl"
                    }
                }) { Text("Open") }
                Spacer(Modifier.width(6.dp))
                OutlinedButton(onClick = {
                    takeover = !takeover
                    browserNote = if (takeover) "Takeover on. You control the browser. Model control relinquished."
                        else "Takeover off. Trader may observe or fill only when you tap those buttons."
                }) { Text(if (takeover) "Takeover on" else "Takeover off") }
            }
            Row {
                OutlinedButton(onClick = {
                    val wv = webViewRef
                    if (wv == null) browserNote = "Browser not ready yet."
                    else wv.evaluateJavascript(
                        "(function(){return document.title+'\\n'+location.href+'\\n'+document.body.innerText.slice(0,3000)})()") { raw ->
                        val text = raw?.trim('"')?.replace("\\n", "\n") ?: ""
                        val sensitive = SensitiveScreen.stopReason(wv.url ?: "", wv.title ?: "", text)
                        browserNote = if (sensitive != null)
                            "Automation stopped: $sensitive. Yusuf manual only."
                        else "Observed, distilled with budget:\n" + text.take(1500)
                    }
                }) { Text("Observe page") }
                Spacer(Modifier.width(6.dp))
                OutlinedButton(onClick = {
                    val wv = webViewRef
                    val run = runs.firstOrNull { it.state !in listOf("DONE", "STOPPED") }
                    if (wv == null || run == null) browserNote = "Need browser page and an active run to capture into."
                    else wv.evaluateJavascript(
                        "(function(){return document.title+'\\n'+location.href+'\\n'+document.body.innerText.slice(0,3000)})()") { raw ->
                        val text = raw?.trim('"')?.replace("\\n", "\n") ?: ""
                        val sensitive = SensitiveScreen.stopReason(wv.url ?: "", wv.title ?: "", text)
                        if (sensitive != null) browserNote = "Capture stopped: $sensitive."
                        else scope.launch {
                            dao.insertEvidenceIgnore(RbEvidence(
                                "ev-browser-${sha(run.id + (wv.url ?: "") + text.take(200)).take(16)}",
                                run.id, "browser_capture", text.take(3000),
                                "Trader browser capture by Yusuf, takeover=$takeover",
                                "visible page capture, unverified"))
                            browserNote = "Captured to run evidence. Takeover state recorded: $takeover."
                        }
                    }
                }) { Text("Capture to run") }
            }
            OutlinedButton(onClick = {
                val wv = webViewRef
                if (takeover) browserNote = "Takeover is on, Trader will not fill. Turn takeover off first."
                else if (wv == null) browserNote = "Browser not ready."
                else {
                    val q = runs.firstOrNull()?.goal?.replace("'", "")?.take(120) ?: ""
                    wv.evaluateJavascript(
                        "(function(){var i=document.querySelector('input[type=search],input[type=text],textarea');" +
                            "if(!i)return 'no input found';i.focus();i.value='$q';" +
                            "i.dispatchEvent(new Event('input',{bubbles:true}));return 'filled visible input, not submitted'})()") { raw ->
                        browserNote = "Fill result: $raw. Nothing submitted, you review and submit yourself."
                    }
                }
            }) { Text("Fill visible search box, do not submit") }
            browserNote?.let { Text(it, Modifier.padding(top = 8.dp)) }
            AndroidView(factory = { ctx ->
                WebView(ctx).apply {
                    webViewClient = WebViewClient()
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    CookieManager.getInstance().setAcceptCookie(true)
                    webViewRef = this
                    loadUrl(browserUrl)
                }
            }, modifier = Modifier.fillMaxWidth().height(420.dp).padding(top = 8.dp))
            Text("Entities in graph: ${entities.size}. Counterparty names stay internal, frontier packet " +
                "redaction is in kernel and tested.")
        }
    }
}

private suspend fun approveProposal(dao: RbDao, p: RbProposal): String? {
    val errors = EvidenceProposal(
        type = runCatching { ProposalType.valueOf(p.type) }.getOrDefault(ProposalType.EVIDENCE),
        category = runCatching { Category.valueOf(p.category) }.getOrNull(),
        title = p.title, source = p.source,
        evidence = if (p.type == "EVIDENCE") EvidenceCard(p.title,
            runCatching { JSONObject(p.fieldsJson).optString("url") }.getOrDefault(""),
            runCatching { JSONObject(p.fieldsJson).optString("snippet") }.getOrDefault("evidence")
                .ifBlank { "evidence" },
            p.source, System.currentTimeMillis()) else null,
        approvedByYusuf = true).validationErrors()
    if (errors.isNotEmpty()) {
        dao.updateProposal(p.copy(state = "quarantined", reason = errors.joinToString("; ")))
        return "Proposal quarantined: ${errors.joinToString("; ")}"
    }
    when (p.type) {
        "EVIDENCE" -> dao.updateProposal(p.copy(state = "approved"))
        "LOOKING", "OFFERING" -> {
            val fields = runCatching { JSONObject(p.fieldsJson) }.getOrNull()
            val entityName = fields?.optString("entityName")?.ifBlank { null } ?: "Unknown stated in proposal"
            val entityId = "entity-prop-${sha(entityName.lowercase()).take(16)}"
            dao.insertEntityIgnore(RbEntity(entityId, "COMPANY", entityName,
                provenance = p.provenance))
            if (p.type == "LOOKING") dao.insertLookingIgnore(RbLooking(
                id = "looking-${sha(p.id).take(16)}", entityId = entityId, category = p.category,
                title = p.title, fieldsJson = p.fieldsJson, provenance = p.provenance))
            else dao.insertOfferingIgnore(RbOffering(
                id = "offering-${sha(p.id).take(16)}", entityId = entityId, category = p.category,
                title = p.title, fieldsJson = p.fieldsJson, provenance = p.provenance))
            dao.updateProposal(p.copy(state = "approved"))
        }
        else -> return "Unknown proposal type, fail closed."
    }
    return null
}
