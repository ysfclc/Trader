package com.yusufculcu.trader.agent

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentKernelTest {

    // ---- Small-context design ---------------------------------------------

    @Test fun packetStaysUnderHardBudgetWithHugePageAndHistory() {
        val hugeObservation = AgentObservation(
            surface = AgentSurface.BROWSER,
            title = "Huge page ".repeat(50),
            location = "https://example.com/" + "x".repeat(500),
            textExcerpt = "lorem ipsum ".repeat(5_000),
            elements = (1..200).map {
                AgentElement("e$it", "button", "Element $it " + "y".repeat(100), clickable = true)
            },
            generation = 7
        )
        val cards = (1..50).map {
            AgentCard("card:$it", "SEARCH_RESULT", "Title $it", "summary ".repeat(100), "https://example.com/$it")
        }
        val history = (1..100).map { "step $it " + "z".repeat(500) }
        val budget = ContextBudget()
        val compiled = ContextCompiler.compile(
            goal = "goal ".repeat(500),
            runSummary = "state ".repeat(500),
            cards = cards,
            observation = hugeObservation,
            tools = AgentToolCatalogue.all,
            recentSteps = history,
            budget = budget
        )
        assertTrue(
            "packet ${compiled.totalChars} exceeds budget ${budget.maxChars}",
            compiled.totalChars <= budget.maxChars
        )
        assertTrue(compiled.truncated)
        assertTrue(compiled.manifest.count { it.startsWith("tool:") } <= 6)
        assertTrue(compiled.manifest.count { it.startsWith("card:") } <= budget.maxCards)
        assertTrue(compiled.prompt.contains("TOOLS:"))
    }

    @Test fun searchCardEntersNextPacketByIdAndSummaryOnly() {
        val card = AgentCard(
            id = "card:abc123", kind = "SEARCH_RESULT", title = "Heel producer",
            summary = "Produces heels in Poland.", sourceUrl = "https://example.com/heels",
            provenance = "DuckDuckGo public search", claimClass = AgentCard.CLAIM_STATED
        )
        val compiled = ContextCompiler.compile(
            goal = "Find heel producers",
            runSummary = "step 1/24",
            cards = listOf(card),
            observation = null,
            tools = AgentToolCatalogue.allowedFor(AgentSurface.NONE),
            recentSteps = listOf("web.search SUCCEEDED: 1 card")
        )
        assertTrue(compiled.prompt.contains("[card:abc123]"))
        assertTrue(compiled.prompt.contains("Produces heels in Poland."))
        assertTrue(compiled.manifest.contains("card:abc123"))
        // Raw page content is never in the packet; only the card slice is.
        assertFalse(compiled.prompt.contains("rawContent"))
    }

    @Test fun observationRefsAreStableAndDuplicatesDistinct() {
        val nodes = listOf(
            ObservationDistiller.RawNode("button", "Send", clickable = true, path = "0.1"),
            ObservationDistiller.RawNode("button", "Send", clickable = true, path = "0.2"),
            ObservationDistiller.RawNode("input", "Message", editable = true, path = "0.3")
        )
        val first = ObservationDistiller.distill(
            AgentSurface.APP, "Chat", "com.example.chat", "text", nodes, 1, 100
        )
        val second = ObservationDistiller.distill(
            AgentSurface.APP, "Chat", "com.example.chat", "text", nodes, 2, 200
        )
        assertEquals(first.elements.map { it.ref }, second.elements.map { it.ref })
        assertEquals(3, first.elements.map { it.ref }.distinct().size)
    }

    @Test fun accessibilityDistillationCapsNodesAndExcludesPasswordText() {
        val nodes = (1..600).map {
            ObservationDistiller.RawNode("text", "Node $it", path = "$it")
        } + ObservationDistiller.RawNode(
            "input", "hunter2-secret", editable = true, isPassword = true, path = "pw"
        )
        val observation = ObservationDistiller.distill(
            AgentSurface.APP, "Login", "com.example", "x".repeat(50_000), nodes, 1, 100
        )
        assertTrue(observation.elements.size <= 48)
        assertTrue(observation.textExcerpt.length <= 20_000)
        assertFalse(observation.elements.any { it.label.contains("hunter2") })
        assertEquals("password field", AgentPolicy.sensitiveStop(
            observation.copy(elements = observation.elements + AgentElement("e1", "input", "password field"))
        )?.substringBefore(" on"))
    }

    // ---- Parser and policy --------------------------------------------------

    @Test fun malformedModelJsonCannotExecute() {
        val allowed = AgentToolCatalogue.allowedFor(AgentSurface.NONE)
        assertTrue(AgentActionParser.parse("not json", allowed) is AgentActionParser.Result.Invalid)
        assertTrue(
            AgentActionParser.parse("""{"tool":"shell.exec","args":{"cmd":"rm"}}""", allowed)
                is AgentActionParser.Result.Invalid
        )
        assertTrue(
            AgentActionParser.parse("""{"tool":"web.search","args":{"query":"x","evil":"y"}}""", allowed)
                is AgentActionParser.Result.Invalid
        )
        assertTrue(
            AgentActionParser.parse("x".repeat(5_000), allowed) is AgentActionParser.Result.Invalid
        )
        assertTrue(
            AgentActionParser.parse("""{"tool":"web.search","args":{"query":"heels"}}""", allowed)
                is AgentActionParser.Result.Valid
        )
    }

    @Test fun timingGateSnoozesOutsideRecipientWindow() {
        // Saturday 2026-12-12 10:00 Europe/Warsaw.
        val saturday = java.time.ZonedDateTime.of(
            2026, 12, 12, 10, 0, 0, 0, java.time.ZoneId.of("Europe/Warsaw")
        ).toInstant().toEpochMilli()
        val decision = AgentPolicy.outreachTiming(saturday, "Europe/Warsaw", urgent = false, activeConversation = false)
        assertFalse(decision.allowed)
        assertTrue(decision.nextWindowStartMillis != null)
        val monday = java.time.ZonedDateTime.ofInstant(
            java.time.Instant.ofEpochMilli(decision.nextWindowStartMillis!!),
            java.time.ZoneId.of("Europe/Warsaw")
        )
        assertEquals(java.time.DayOfWeek.MONDAY, monday.dayOfWeek)
        assertEquals(9, monday.hour)
        assertTrue(AgentPolicy.outreachTiming(saturday, "Europe/Warsaw", urgent = true, activeConversation = false).allowed)
        assertTrue(AgentPolicy.outreachTiming(saturday, "Europe/Warsaw", urgent = false, activeConversation = true).allowed)
        // Monday 10:00 is inside.
        val mondayMorning = java.time.ZonedDateTime.of(
            2026, 12, 14, 10, 0, 0, 0, java.time.ZoneId.of("Europe/Warsaw")
        ).toInstant().toEpochMilli()
        assertTrue(AgentPolicy.outreachTiming(mondayMorning, "Europe/Warsaw", false, false).allowed)
    }

    @Test fun sensitiveScreensAndEgressFailClosed() {
        val captcha = AgentObservation(
            AgentSurface.BROWSER, "Check", "https://example.com",
            "Please complete the captcha to continue"
        )
        assertEquals("captcha on screen", AgentPolicy.sensitiveStop(captcha))
        assertFalse(AgentPolicy.egressAllowed("http://example.com"))
        assertFalse(AgentPolicy.egressAllowed("https://192.168.1.1/admin"))
        assertFalse(AgentPolicy.egressAllowed("https://user:pass@example.com"))
        assertFalse(AgentPolicy.egressAllowed("https://localhost:8080"))
        assertTrue(AgentPolicy.egressAllowed("https://example.com/page"))
        assertFalse(AgentPolicy.packageAllowed("com.android.settings", "com.yusufculcu.trader.debug"))
        assertTrue(AgentPolicy.packageAllowed("com.whatsapp", "com.yusufculcu.trader.debug"))
    }

    @Test fun frontierPacketWithholdsIdentityAndCarriesProvenance() {
        val cards = listOf(
            AgentCard(
                "card:1", "SEARCH_RESULT", "Acme Heels Sp. z o.o. capacity",
                "Acme Heels Sp. z o.o. states 10k pairs weekly.",
                "https://example.com/acme", "public search", AgentCard.CLAIM_STATED
            ),
            AgentCard(
                "card:2", "UNKNOWN", "Price", "Unit price unknown.",
                null, "not established", AgentCard.CLAIM_UNKNOWN
            )
        )
        val packet = FrontierPacketBuilder.build(
            goal = "Assess Acme Heels Sp. z o.o. as heel supplier",
            question = "What should Yusuf verify before introduction?",
            providerId = "claude",
            cards = cards,
            withheld = mapOf("Acme Heels Sp. z o.o." to "the producer")
        )
        val rendered = packet.render()
        assertFalse(rendered.contains("Acme"))
        assertTrue(rendered.contains("the producer"))
        assertTrue(rendered.contains("https://example.com/acme"))
        assertTrue(rendered.contains("UNKNOWNS"))
        assertTrue(rendered.contains("Unit price unknown"))
        // Silent anonymity: no explanation of a withheld name anywhere.
        assertFalse(rendered.lowercase().contains("anonymous"))
        assertFalse(rendered.lowercase().contains("withheld"))
        assertEquals("claude", packet.providerId)
    }

    @Test fun responsibilityDueRespectsQuietHoursAndCooldown() {
        val responsibility = AgentResponsibility(
            id = "r1", title = "Watch heels", goal = "check", scope = "read-only",
            intervalMillis = 6 * 3_600_000L, nextDueAt = 0, createdAt = 0
        )
        val zone = java.time.ZoneId.of("Europe/Warsaw")
        val noon = java.time.ZonedDateTime.of(2026, 12, 14, 12, 0, 0, 0, zone)
            .toInstant().toEpochMilli()
        val night = java.time.ZonedDateTime.of(2026, 12, 14, 23, 30, 0, 0, zone)
            .toInstant().toEpochMilli()
        assertTrue(responsibility.isDue(noon, zone))
        assertFalse(responsibility.isDue(night, zone))
        assertFalse(responsibility.copy(lastRunAt = noon - 60_000).isDue(noon, zone))
        assertFalse(responsibility.copy(enabled = false).isDue(noon, zone))
    }

    @Test fun toolCatalogueNeverExposesMoreThanSix() {
        for (surface in AgentSurface.entries) {
            assertTrue(AgentToolCatalogue.allowedFor(surface).size <= 6)
            val readOnly = AgentToolCatalogue.allowedFor(surface, readOnly = true)
            assertTrue(readOnly.all {
                it.effectClass == AgentEffectClass.READ_ONLY ||
                    it.id == AgentToolCatalogue.BROWSER_CAPTURE.id
            })
        }
    }

    // ---- Runtime loop with fakes -------------------------------------------

    private class FakeJournal : AgentJournal {
        val runs = mutableMapOf<String, AgentRunState>()
        val steps = mutableListOf<AgentStepRecord>()
        val cards = mutableListOf<Pair<String, AgentCard>>()
        val responsibilities = mutableListOf<AgentResponsibility>()
        override suspend fun createRun(run: AgentRunState) { runs[run.id] = run }
        override suspend fun updateRun(run: AgentRunState) { runs[run.id] = run }
        override suspend fun runById(id: String) = runs[id]
        override suspend fun runs() = runs.values.toList()
        override suspend fun appendStep(step: AgentStepRecord) { steps += step }
        override suspend fun updateStep(step: AgentStepRecord) {
            val index = steps.indexOfFirst { it.id == step.id }
            if (index >= 0) steps[index] = step else steps += step
        }
        override suspend fun stepsForRun(runId: String) = steps.filter { it.runId == runId }
        override suspend fun addCards(runId: String, cards: List<AgentCard>, rawContent: Map<String, String>) {
            cards.forEach { this.cards += runId to it }
        }
        override suspend fun cardsForRun(runId: String) = cards.filter { it.first == runId }.map { it.second }
        override suspend fun saveResponsibility(responsibility: AgentResponsibility) {
            responsibilities.removeAll { it.id == responsibility.id }
            responsibilities += responsibility
        }
        override suspend fun responsibilities() = responsibilities.toList()
    }

    private class ScriptedModel(
        private val outputs: ArrayDeque<String>,
        private val installed: Boolean = true
    ) : ModelWorker {
        var calls = 0
        override fun profile() = ModelProfile(
            modelId = if (installed) "qwen3-0.6b" else "none",
            installed = installed,
            contextBudgetChars = 6_000,
            maxOutputTokens = 700,
            readiness = if (installed) "ready" else "No local model installed."
        )
        override suspend fun propose(systemInstruction: String, prompt: String): String {
            calls++
            assertTrue(systemInstruction.length + prompt.length <= 6_000)
            return outputs.removeFirstOrNull() ?: """{"tool":"finish","args":{"summary":"done"}}"""
        }
    }

    private class RecordingAdapter(
        override val spec: AgentToolSpec,
        private val result: (AgentAction, ToolContext) -> AgentToolResult
    ) : AgentToolAdapter {
        override val runtimeId = "fake"
        var invocations = 0
        override suspend fun invoke(action: AgentAction, context: ToolContext): AgentToolResult {
            invocations++
            return result(action, context)
        }
    }

    @Test fun noModelInstalledBlocksTruthfullyWithoutFakeOutput() = runBlocking {
        val journal = FakeJournal()
        val model = ScriptedModel(ArrayDeque(), installed = false)
        val runtime = AgentRuntime(journal, emptyMap(), model)
        val run = runtime.createRun("Find heel producers")
        val result = runtime.execute(run.id)
        assertEquals(AgentRunStatus.BLOCKED, result.status)
        assertTrue(result.blocker.contains("No verified local model"))
        assertEquals(0, model.calls)
        assertTrue(journal.stepsForRun(run.id).isEmpty())
    }

    @Test fun malformedOutputNeverInvokesTool() = runBlocking {
        val journal = FakeJournal()
        val search = RecordingAdapter(AgentToolCatalogue.WEB_SEARCH) { _, _ ->
            AgentToolResult(ok = true, summary = "searched", verifiedBy = "fake")
        }
        val model = ScriptedModel(ArrayDeque(listOf("garbage", "still garbage", "more garbage", "final garbage")))
        val runtime = AgentRuntime(journal, mapOf(search.spec.id to search), model)
        val run = runtime.createRun("Find heels")
        val result = runtime.execute(run.id)
        assertEquals(0, search.invocations)
        assertEquals(AgentRunStatus.WAITING_YUSUF, result.status)
    }

    @Test fun sendBlocksWithoutApprovalAndApprovalBindsExactPayload() = runBlocking {
        val journal = FakeJournal()
        val observation = AgentObservation(
            surface = AgentSurface.APP, title = "Chat", location = "com.example.chat",
            textExcerpt = "conversation",
            elements = listOf(
                AgentElement("e-send", "button", "Send", clickable = true),
                AgentElement("e-msg", "input", "Message", editable = true)
            ),
            generation = 1
        )
        val observe = RecordingAdapter(AgentToolCatalogue.APP_OBSERVE) { _, _ ->
            AgentToolResult(
                ok = true, summary = "observed", observation = observation,
                surface = AgentSurface.APP, verifiedBy = "fake observation"
            )
        }
        val setText = RecordingAdapter(AgentToolCatalogue.APP_SET_TEXT) { _, _ ->
            AgentToolResult(
                ok = true, summary = "typed", observation = observation,
                surface = AgentSurface.APP, verifiedBy = "field equality"
            )
        }
        val click = RecordingAdapter(AgentToolCatalogue.APP_CLICK) { _, _ ->
            AgentToolResult(
                ok = true, summary = "sent", observation = observation,
                surface = AgentSurface.APP, verifiedBy = "post-tap observation"
            )
        }
        val model = ScriptedModel(
            ArrayDeque(
                listOf(
                    """{"tool":"app.observe","args":{}}""",
                    """{"tool":"app.set_text","args":{"ref":"e-msg","text":"Hello, do you produce heels?"}}""",
                    """{"tool":"app.click","args":{"ref":"e-send"}}"""
                )
            )
        )
        val adapters = listOf(observe, setText, click).associateBy { it.spec.id }
        // Monday 10:00 Warsaw so the timing gate passes after approval.
        val monday = java.time.ZonedDateTime.of(
            2026, 12, 14, 10, 0, 0, 0, java.time.ZoneId.of("Europe/Warsaw")
        ).toInstant().toEpochMilli()
        val runtime = AgentRuntime(journal, adapters, model, clock = { monday })
        val run = runtime.createRun("Message the producer", recipientTimeZone = "Europe/Warsaw")

        val waiting = runtime.execute(run.id)
        assertEquals(AgentRunStatus.WAITING_APPROVAL, waiting.status)
        assertEquals("click must not run before approval", 0, click.invocations)
        val pending = journal.stepsForRun(run.id).last {
            it.status == AgentStepStatus.AWAITING_APPROVAL
        }
        assertTrue(pending.approvalPayload!!.contains("Hello, do you produce heels?"))
        assertTrue(pending.approvalPayload!!.contains("com.example.chat"))

        // Wrong hash (payload changed) invalidates approval and does not send.
        val review = runtime.execute(
            run.id, grant = ApprovalGrant(pending.id, "0".repeat(64))
        )
        assertEquals(AgentRunStatus.NEEDS_REVIEW, review.status)
        assertEquals(0, click.invocations)
    }

    @Test fun approvedSendExecutesExactlyOnce() = runBlocking {
        val journal = FakeJournal()
        val observation = AgentObservation(
            surface = AgentSurface.APP, title = "Chat", location = "com.example.chat",
            textExcerpt = "conversation",
            elements = listOf(AgentElement("e-send", "button", "Send", clickable = true)),
            generation = 1
        )
        val observe = RecordingAdapter(AgentToolCatalogue.APP_OBSERVE) { _, _ ->
            AgentToolResult(
                ok = true, summary = "observed", observation = observation,
                surface = AgentSurface.APP, verifiedBy = "fake"
            )
        }
        val click = RecordingAdapter(AgentToolCatalogue.APP_CLICK) { _, _ ->
            AgentToolResult(
                ok = true, summary = "sent", observation = observation,
                surface = AgentSurface.APP, verifiedBy = "post-tap"
            )
        }
        val model = ScriptedModel(
            ArrayDeque(
                listOf(
                    """{"tool":"app.observe","args":{}}""",
                    """{"tool":"app.click","args":{"ref":"e-send"}}""",
                    """{"tool":"finish","args":{"summary":"Message sent after approval."}}"""
                )
            )
        )
        val monday = java.time.ZonedDateTime.of(
            2026, 12, 14, 10, 0, 0, 0, java.time.ZoneId.of("Europe/Warsaw")
        ).toInstant().toEpochMilli()
        val runtime = AgentRuntime(
            journal, listOf(observe, click).associateBy { it.spec.id }, model, clock = { monday }
        )
        val run = runtime.createRun("Send hello", recipientTimeZone = "Europe/Warsaw")
        assertEquals(AgentRunStatus.WAITING_APPROVAL, runtime.execute(run.id).status)
        val pending = journal.stepsForRun(run.id).last {
            it.status == AgentStepStatus.AWAITING_APPROVAL
        }
        val done = runtime.execute(run.id, grant = ApprovalGrant(pending.id, pending.approvalHash!!))
        assertEquals(AgentRunStatus.SUCCEEDED, done.status)
        assertEquals(1, click.invocations)
    }

    @Test fun recoveryMarksUncertainCommitNeedsReviewAndNeverReplays() = runBlocking {
        val journal = FakeJournal()
        val run = AgentRunState(
            id = "run-1", goal = "Send", status = AgentRunStatus.RUNNING,
            stepCount = 1, createdAt = 1, updatedAt = 1
        )
        journal.createRun(run)
        journal.appendStep(
            AgentStepRecord(
                id = "step-1", runId = "run-1", index = 0, toolId = "app.click",
                argsJson = "{}", status = AgentStepStatus.EXECUTING,
                effectClass = AgentEffectClass.EXTERNAL_COMMIT, startedAt = 1
            )
        )
        val runtime = AgentRuntime(journal, emptyMap(), ScriptedModel(ArrayDeque()))
        val recovered = runtime.recoverInterrupted()
        assertEquals(1, recovered.size)
        assertEquals(AgentRunStatus.NEEDS_REVIEW, recovered.first().status)
        assertEquals(
            AgentStepStatus.NEEDS_REVIEW,
            journal.stepsForRun("run-1").first().status
        )
        assertTrue(recovered.first().blocker.contains("reviews"))
    }

    @Test fun searchResultCardFlowsToFinishCitation() = runBlocking {
        val journal = FakeJournal()
        val card = AgentCard(
            "card:xyz", "SEARCH_RESULT", "Producer", "States capacity.",
            "https://example.com", "search", AgentCard.CLAIM_STATED, 1
        )
        val search = RecordingAdapter(AgentToolCatalogue.WEB_SEARCH) { _, _ ->
            AgentToolResult(ok = true, summary = "1 card", cards = listOf(card), verifiedBy = "fake")
        }
        val model = ScriptedModel(
            ArrayDeque(
                listOf(
                    """{"tool":"web.search","args":{"query":"heel producers poland"}}""",
                    """{"tool":"finish","args":{"summary":"Found one producer [card:xyz].","cardIds":"card:xyz"}}"""
                )
            )
        )
        val runtime = AgentRuntime(journal, mapOf(search.spec.id to search), model)
        val run = runtime.createRun("Find heel producers")
        val result = runtime.execute(run.id)
        assertEquals(AgentRunStatus.SUCCEEDED, result.status)
        assertEquals(listOf("card:xyz"), journal.cardsForRun(run.id).map { it.id })
        assertNotEquals("", result.finalSummary)
    }
}
