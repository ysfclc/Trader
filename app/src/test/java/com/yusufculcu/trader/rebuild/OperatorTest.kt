package com.yusufculcu.trader.rebuild

import com.yusufculcu.trader.discovery.DuckDuckGoHtmlSearch
import com.yusufculcu.trader.rebuild.kernel.*
import org.junit.Assert.*
import org.junit.Test

class OperatorTest {

    private fun run(state: OperatorRunState = OperatorRunState.QUEUED) =
        OperatorRun("r1", NedimPlasticPreset.goal, GoalType.HUNT, state = state)

    private fun card(
        title: String = "PE scrap bales Poland",
        url: String = "https://example.com/lots/pe",
        snippet: String = "Baled PE scrap, 20 t, ex location price on request.",
        source: String = "duckduckgo_html",
        retrievedAtMs: Long = 1_700_000_000_000,
    ) = EvidenceCard(title, url, snippet, source, retrievedAtMs)

    // ------------------------------------------------------------ goals and plans

    @Test fun classifyGoalDeterministic() {
        assertEquals(GoalType.HUNT, classifyGoal(NedimPlasticPreset.goal))
        assertEquals(GoalType.HUNT, classifyGoal("Find suppliers of ABS scrap in Poland"))
        assertEquals(GoalType.MATCH, classifyGoal("Match the looking claim with offering lots"))
        assertEquals(GoalType.RESEARCH, classifyGoal("Research PE scrap prices in Poland"))
        assertEquals(GoalType.RESEARCH, classifyGoal("What is Moplen PP"))
        assertEquals(GoalType.DRAFT, classifyGoal("Draft a message to a supplier about PE bales"))
        assertEquals(GoalType.GENERAL, classifyGoal("hello there"))
        assertEquals(GoalType.GENERAL, classifyGoal("   "))
        assertEquals(classifyGoal("Find buyers"), classifyGoal("Find buyers"))
    }

    @Test fun planForOrderedStepsAndApprovalFlags() {
        val hunt = planFor(NedimPlasticPreset.goal)
        assertEquals(
            listOf(StepKind.PLAN, StepKind.SEARCH, StepKind.REVIEW_EVIDENCE,
                StepKind.FRONTIER_PACKET, StepKind.PROPOSE_RECORDS, StepKind.APPROVAL_GATE),
            hunt.map { it.kind })
        assertEquals("search.web", hunt[1].tool)
        assertTrue(hunt.last().requiresApproval)
        assertTrue(hunt.filter { it.kind == StepKind.FRONTIER_PACKET }.all { it.requiresApproval })
        assertTrue(hunt.filter { it.kind !in listOf(StepKind.FRONTIER_PACKET, StepKind.APPROVAL_GATE) }.none { it.requiresApproval })
        assertTrue(hunt.all { it.title.isNotBlank() && it.outputSchema.isNotBlank() })

        val research = planFor("Research Moplen grades")
        assertTrue(research.any { it.kind == StepKind.FRONTIER_PACKET && it.requiresApproval })

        val draft = planFor("Draft a reply to the seller")
        assertEquals(StepKind.APPROVAL_GATE, draft.last().kind)
        assertTrue(draft.none { it.kind == StepKind.SEARCH })
    }

    @Test fun nedimPresetUnknownsNamedNotFilled() {
        assertTrue(NedimPlasticPreset.goal.contains("Moplen"))
        assertTrue(NedimPlasticPreset.standingUnknowns.any { it.contains("photo") })
        val unknowns = NedimPlasticPreset.unknownsFor(emptyMap())
        assertTrue(unknowns.contains("polymer unknown"))
        assertTrue(unknowns.contains("photo of actual stock unknown"))
        val full = mapOf("polymer" to "PE", "form" to "baled scrap", "quantity" to "20 t",
            "location" to "Poland", "priceBasis" to "ex location")
        assertTrue(NedimPlasticPreset.unknownsFor(full, listOf("photo of actual stock"))
            .contains("video of actual stock unknown"))
        assertTrue(NedimPlasticPreset.unknownsFor(full,
            listOf("photo of actual stock", "video of actual stock")).isEmpty())
    }

    // ------------------------------------------------------------ lifecycle

    @Test fun lifecycleTransitionsValidated() {
        assertTrue(OperatorLifecycle.canTransition(OperatorRunState.QUEUED, OperatorRunState.RUNNING))
        assertTrue(OperatorLifecycle.canTransition(OperatorRunState.RUNNING, OperatorRunState.WAITING_APPROVAL))
        assertTrue(OperatorLifecycle.canTransition(OperatorRunState.WAITING_APPROVAL, OperatorRunState.RUNNING))
        assertFalse(OperatorLifecycle.canTransition(OperatorRunState.QUEUED, OperatorRunState.DONE))
        assertFalse(OperatorLifecycle.canTransition(OperatorRunState.DONE, OperatorRunState.RUNNING))
        assertFalse(OperatorLifecycle.canTransition(OperatorRunState.STOPPED, OperatorRunState.QUEUED))
        assertFalse(OperatorLifecycle.canTransition(OperatorRunState.RUNNING, OperatorRunState.RUNNING))

        val bad = OperatorLifecycle.transition(run(), OperatorRunState.DONE, nowMs = 10)
        assertFalse(bad.ok); assertNotNull(bad.error); assertNull(bad.run)

        val blockedNoReason = OperatorLifecycle.transition(
            run(OperatorRunState.RUNNING), OperatorRunState.BLOCKED, nowMs = 10)
        assertFalse(blockedNoReason.ok)
        val blocked = OperatorLifecycle.transition(
            run(OperatorRunState.RUNNING), OperatorRunState.BLOCKED,
            reason = "search source returned HTTP 403", nowMs = 10)
        assertTrue(blocked.ok)
        assertEquals("search source returned HTTP 403", blocked.run!!.blockedReason)
        val unblocked = OperatorLifecycle.transition(blocked.run, OperatorRunState.QUEUED, nowMs = 11)
        assertTrue(unblocked.ok); assertNull(unblocked.run!!.blockedReason)
    }

    @Test fun pauseResumeStopSemantics() {
        val paused = OperatorLifecycle.pause(run(OperatorRunState.RUNNING), nowMs = 1)
        assertTrue(paused.ok); assertEquals(OperatorRunState.PAUSED, paused.run!!.state)
        val resumed = OperatorLifecycle.resume(paused.run, nowMs = 2)
        assertTrue(resumed.ok); assertEquals(OperatorRunState.QUEUED, resumed.run!!.state)
        assertFalse(OperatorLifecycle.resume(run(OperatorRunState.RUNNING), nowMs = 2).ok)
        assertFalse(OperatorLifecycle.pause(run(OperatorRunState.DONE), nowMs = 2).ok)

        val stopped = OperatorLifecycle.stop(run(OperatorRunState.WAITING_YUSUF), nowMs = 3)
        assertTrue(stopped.ok); assertEquals(OperatorRunState.STOPPED, stopped.run!!.state)
        assertFalse(OperatorLifecycle.stop(stopped.run, nowMs = 4).ok)
        assertFalse(OperatorLifecycle.stop(run(OperatorRunState.DONE), nowMs = 4).ok)
        // Failed can be retried through the queue, done cannot.
        assertTrue(OperatorLifecycle.transition(run(OperatorRunState.FAILED),
            OperatorRunState.QUEUED, nowMs = 5).ok)
    }

    @Test fun steerRecordedAppliedNextStepRejectedWhenFinished() {
        val running = run(OperatorRunState.RUNNING).copy(stepIndex = 1)
        val steered = OperatorLifecycle.steer(running, "only lots with photos", nowMs = 100)
        assertTrue(steered.ok)
        assertEquals(OperatorRunState.RUNNING, steered.run!!.state)
        assertEquals(1, steered.run.pendingSteer().size)
        assertNull(steered.run.pendingSteer()[0].appliedAtStep)
        assertTrue(steered.run.history.any { it.contains("steer recorded") })

        val advanced = OperatorLifecycle.advanceStep(steered.run, nowMs = 101)
        assertTrue(advanced.ok)
        assertEquals(2, advanced.run!!.stepIndex)
        assertTrue(advanced.run.pendingSteer().isEmpty())
        assertEquals(2, advanced.run.steerInstructions[0].appliedAtStep)

        assertFalse(OperatorLifecycle.steer(run(OperatorRunState.DONE), "more", nowMs = 1).ok)
        assertFalse(OperatorLifecycle.steer(run(OperatorRunState.STOPPED), "more", nowMs = 1).ok)
        assertFalse(OperatorLifecycle.steer(run(OperatorRunState.FAILED), "more", nowMs = 1).ok)
        assertFalse(OperatorLifecycle.steer(running, "  ", nowMs = 1).ok)
        // Steer while paused or waiting is fine, it applies when work resumes.
        assertTrue(OperatorLifecycle.steer(run(OperatorRunState.PAUSED), "wait for photos", nowMs = 1).ok)
        assertFalse(OperatorLifecycle.advanceStep(run(OperatorRunState.PAUSED), nowMs = 1).ok)
    }

    @Test fun recoveryRequeuesOrBlocksOnUncertainSideEffect() {
        val running = run(OperatorRunState.RUNNING)
        val stale = RunLease("r1", heartbeatAtMs = 0, leaseMs = 1000)
        val recovered = OperatorLifecycle.recover(running, stale, nowMs = 5000)
        assertTrue(recovered.ok)
        assertEquals(OperatorRunState.QUEUED, recovered.run!!.state)
        assertEquals(2, recovered.run.attempt)
        assertTrue(recovered.run.history.any { it.contains("recovered") })

        val uncertain = OperatorLifecycle.recover(running, stale.copy(sideEffectUncertain = true), nowMs = 5000)
        assertTrue(uncertain.ok)
        assertEquals(OperatorRunState.BLOCKED, uncertain.run!!.state)
        assertTrue(uncertain.run.blockedReason!!.contains("check live state"))

        assertFalse(OperatorLifecycle.recover(running, stale, nowMs = 500).ok)
        assertFalse(OperatorLifecycle.recover(run(OperatorRunState.PAUSED), stale, nowMs = 5000).ok)
    }

    // ------------------------------------------------------------ egress

    @Test fun egressSearchAllowlistOnly() {
        assertTrue(EgressPolicy.isAllowedSearchUrl("https://html.duckduckgo.com/html/?q=pe+scrap"))
        assertTrue(EgressPolicy.isAllowedSearchUrl("https://lite.duckduckgo.com/lite/?q=pe"))
        assertFalse(EgressPolicy.isAllowedSearchUrl("https://duckduckgo.com/html/?q=pe"))
        assertFalse(EgressPolicy.isAllowedSearchUrl("https://evil-html.duckduckgo.com/html/?q=pe"))
        assertFalse(EgressPolicy.isAllowedSearchUrl("https://example.com/search?q=pe"))
        assertFalse(EgressPolicy.isAllowedSearchUrl("http://html.duckduckgo.com/html/?q=pe"))
        assertFalse(EgressPolicy.isAllowedSearchUrl("https://user:pass@html.duckduckgo.com/html/?q=pe"))
        assertFalse(EgressPolicy.isAllowedSearchUrl("https://html.duckduckgo.com:8443/html/?q=pe"))
    }

    @Test fun egressResultBlocksPrivateLoopbackLinkLocal() {
        assertTrue(EgressPolicy.isAllowedResultUrl("https://example.com/lots"))
        assertTrue(EgressPolicy.isAllowedResultUrl("https://8.8.8.8/lots"))
        val blocked = listOf(
            "http://example.com/lots",
            "https://user:pass@example.com/lots",
            "https://localhost/admin",
            "https://printer.local/status",
            "https://127.0.0.1/admin",
            "https://10.0.0.5/admin",
            "https://172.16.4.2/admin",
            "https://172.31.255.1/admin",
            "https://192.168.1.1/admin",
            "https://169.254.169.254/latest/meta-data",
            "https://0.0.0.0/admin",
            "https://100.64.1.1/admin",
            "https://[::1]/admin",
            "https://[fe80::1]/admin",
            "https://[fd00::1]/admin",
            "https://[::ffff:127.0.0.1]/admin",
            "https://2130706433/admin",
            "https://0x7f000001/admin",
            "https://0177.0.0.1/admin",
            "javascript:alert(1)",
            "not a url",
        )
        for (url in blocked) {
            assertFalse("should block $url: ${EgressPolicy.validateResultUrl(url)}",
                EgressPolicy.isAllowedResultUrl(url))
        }
        // Public neighbours of private ranges stay allowed.
        assertTrue(EgressPolicy.isAllowedResultUrl("https://172.32.0.1/lots"))
        assertTrue(EgressPolicy.isAllowedResultUrl("https://192.169.0.1/lots"))
    }

    // ------------------------------------------------------------ evidence and proposals

    @Test fun evidenceCardValidationAndDistilled() {
        assertTrue(card().isValid())
        assertTrue(card(source = "").validationErrors().any { it.contains("provenance") })
        assertTrue(card(snippet = "x".repeat(601)).validationErrors().any { it.contains("snippet over budget") })
        assertTrue(card(snippet = "").validationErrors().isNotEmpty())
        assertTrue(card(url = "https://127.0.0.1/x").validationErrors().any { it.contains("loopback") })
        assertTrue(card(retrievedAtMs = 0).validationErrors().isNotEmpty())
        val distilled = card().distilled(120)
        assertTrue(distilled.length <= 120)
        assertTrue(distilled.startsWith("[STATED]"))
        assertTrue(distilled.contains("duckduckgo_html"))
    }

    @Test fun searchParserFixtureToEvidenceCards() {
        val html = """
            <div class="result">
              <a class="result__a" href="https://duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.com%2Flots%2Fpe&amp;rut=9">
                PE <b>scrap</b> bales &amp; film
              </a>
              <a class="result__snippet">Baled PE scrap in Poland, photo of actual stock on the page.</a>
            </div>
            <div class="result">
              <a class="result__a" href="https://example.org/abs">ABS housing scrap</a>
              <div class="result__snippet">Computer housing scrap, quantity stated by seller.</div>
            </div>
            <div class="result">
              <a class="result__a" href="https://192.168.0.10/internal">Internal page</a>
              <div class="result__snippet">Should never become an evidence card.</div>
            </div>
        """.trimIndent()
        val results = DuckDuckGoHtmlSearch.parseHtml(html, 1_700_000_000_000)
        assertEquals(3, results.size)
        val cards = results.map {
            searchResultToEvidenceCard(it.title, it.url, it.snippet, it.sourceId, it.retrievedAt)
        }
        assertEquals("PE scrap bales & film", cards[0].title)
        assertTrue(cards[0].isValid()); assertTrue(cards[1].isValid())
        // Parser returns it, kernel egress refuses it as evidence.
        assertFalse(cards[2].isValid())
        assertTrue(cards[2].validationErrors().any { it.contains("private") })
        assertTrue(EgressPolicy.isAllowedSearchUrl(
            DuckDuckGoHtmlSearch.buildSearchUrl("PE scrap Poland").toString()))
    }

    @Test fun proposalValidationAndApprovalGate() {
        val looking = EvidenceProposal(ProposalType.LOOKING, Category.TRADE,
            title = "PE baled scrap wanted", source = "Nedim abi brief")
        assertTrue(looking.isValid())
        assertFalse(looking.canCreateRecord()) // valid is not approved
        assertTrue(looking.approve().canCreateRecord())

        val noApproval = looking.copy(requiresYusufApproval = false, approvedByYusuf = true)
        assertFalse(noApproval.isValid()); assertFalse(noApproval.canCreateRecord())

        assertTrue(looking.copy(category = null).validationErrors().any { it.contains("category") })
        assertTrue(looking.copy(title = "").validationErrors().isNotEmpty())
        assertTrue(looking.copy(source = "").validationErrors().any { it.contains("provenance") })
        assertTrue(looking.copy(category = Category.OTHER).validationErrors()
            .any { it.contains("custom label") })

        val evidence = EvidenceProposal(ProposalType.EVIDENCE, Category.TRADE,
            title = "Lot page", source = "duckduckgo_html", evidence = card())
        assertTrue(evidence.isValid())
        assertFalse(evidence.copy(evidence = null).isValid())
        assertFalse(evidence.copy(evidence = card(url = "https://10.1.1.1/x")).isValid())
    }

    @Test fun personalProposalFailsClosed() {
        val personal = EvidenceProposal(ProposalType.LOOKING, Category.RELATIONSHIPS,
            title = "Looking", source = "intake")
        assertFalse(personal.isValid())
        assertFalse(personal.approve().canCreateRecord())
        val consented = personal.copy(explicitIntent = true, consentToIntroduce = true)
        assertTrue(consented.isValid())
        val offering = EvidenceProposal(ProposalType.OFFERING, Category.RELATIONSHIPS,
            title = "Offering", source = "intake")
        assertFalse(personalProposalPairAllowed(consented, offering))
        assertTrue(personalProposalPairAllowed(consented,
            offering.copy(explicitIntent = true, consentToIntroduce = true)))
        // Trade pair is not gated by personal consent.
        val tradeLook = EvidenceProposal(ProposalType.LOOKING, Category.TRADE, title = "t", source = "s")
        val tradeOffer = EvidenceProposal(ProposalType.OFFERING, Category.TRADE, title = "t", source = "s")
        assertTrue(personalProposalPairAllowed(tradeLook, tradeOffer))
    }

    // ------------------------------------------------------------ frontier

    private fun packet() = FrontierPackets.build(
        goal = "Find PE lots for Acme Plastics Sp. z o.o. in Poland",
        facts = listOf(
            LabelledFact("Acme Plastics wants baled PE scrap", ClaimKind.STATED, "brief from the buyer side"),
            LabelledFact("Acme may take 20 t a month", ClaimKind.INFERRED_STRUCTURAL, "volume pattern"),
        ),
        unknowns = listOf("price unknown", "photo of actual stock unknown"),
        question = "Which of these lots fit, and what is still unknown?",
        provider = "frontier browser chat",
        counterpartyNames = listOf("Acme Plastics Sp. z o.o."),
    )

    @Test fun frontierRedactionSilentAndLabelled() {
        val p = packet()
        val text = p.render()
        assertFalse(text.contains("Acme", ignoreCase = true))
        for (word in listOf("anonymous", "anonymity", "withheld", "confidential", "undisclosed")) {
            assertFalse("packet must not say $word", text.contains(word, ignoreCase = true))
        }
        assertTrue(text.contains("the other party"))
        assertTrue(text.contains("[STATED source:"))
        assertTrue(text.contains("[INFERRED_STRUCTURAL source:"))
        assertTrue(text.contains("price unknown"))
        assertTrue(text.contains("Which of these lots fit"))
        assertTrue(text.contains("\"summary\""))
        assertTrue(p.approvalView().contains("frontier browser chat"))
        assertTrue(p.validationErrors(listOf("Acme Plastics Sp. z o.o.")).isEmpty())
        // A packet that explains itself fails the gate instead of going out.
        val explaining = p.copy(goal = "Our client is anonymous, find lots")
        assertTrue(explaining.validationErrors().isNotEmpty())
    }

    @Test fun frontierApprovalExactAndEditResets() {
        val p = packet()
        assertFalse(p.isApprovedAndUnchanged())
        val approved = p.approve()
        assertTrue(approved.isApprovedAndUnchanged())
        assertEquals(64, approved.packetHash().length)
        val edited = approved.edited(question = "A different exact question?")
        assertFalse(edited.isApprovedAndUnchanged())
        assertNull(edited.approvedHash)
        assertEquals(approved.version + 1, edited.version)
        assertNotEquals(approved.packetHash(), edited.packetHash())
        // Same content, same hash. Provider change is a different packet.
        assertEquals(p.packetHash(), packet().packetHash())
        assertNotEquals(p.packetHash(), p.copy(provider = "another provider").packetHash())
    }

    @Test fun frontierReplyUntrustedAndValidated() {
        val good = """
            {"summary":"Two lots may fit","unknowns":["price unknown"],
             "proposals":[{"type":"OFFERING","category":"TRADE","title":"PE bales 20 t",
                           "source":"seller page","fields":{"polymer":"PE","quantity":"20 t"},
                           "approvedByYusuf":true}]}
        """.trimIndent()
        val reply = validateFrontierReply(good)
        assertTrue(reply.errors.toString(), reply.valid)
        assertEquals("Two lots may fit", reply.summary)
        assertEquals(1, reply.proposals.size)
        val proposal = reply.proposals[0]
        assertTrue(proposal.untrustedOrigin)
        assertTrue(proposal.requiresYusufApproval)
        assertFalse(proposal.approvedByYusuf) // reply cannot approve itself
        assertFalse(proposal.canCreateRecord())
        assertEquals("PE", proposal.fields["polymer"])

        assertFalse(validateFrontierReply("not json").valid)
        assertFalse(validateFrontierReply("""{"summary":"x"}""").valid)
        assertFalse(validateFrontierReply(
            """{"summary":"x","proposals":[],"unknowns":[],"extra":1}""").valid)
        assertFalse(validateFrontierReply(
            """{"summary":"x","proposals":[{"type":"MAYBE","category":"TRADE","title":"t","source":"s"}],"unknowns":[]}""").valid)
        assertFalse(validateFrontierReply(
            """{"summary":"x","proposals":[{"type":"LOOKING","category":"RELATIONSHIPS","title":"t","source":"s"}],"unknowns":[]}""").valid)
        val fenced = validateFrontierReply("```json\n$good\n```")
        assertFalse(fenced.valid)
        assertTrue(fenced.errors.isNotEmpty())
    }

    // ------------------------------------------------------------ sensitive screens

    @Test fun sensitiveScreenStops() {
        assertNotNull(SensitiveScreen.stopReason(title = "Sign in to your account"))
        assertNotNull(SensitiveScreen.stopReason(url = "https://example.com/checkout"))
        assertNotNull(SensitiveScreen.stopReason(text = "Enter the verification code we sent"))
        assertNotNull(SensitiveScreen.stopReason(text = "Card number and CVV"))
        assertNotNull(SensitiveScreen.stopReason(text = "Please complete the captcha"))
        assertNotNull(SensitiveScreen.stopReason(title = "Reset your password"))
        assertTrue(SensitiveScreen.stopReason(title = "Reset your password")!!.contains("hand to Yusuf"))
        // Ordinary trade pages stay clear, cardboard is not a card.
        assertNull(SensitiveScreen.stopReason(
            url = "https://example.com/lots", title = "PE scrap and cardboard bales",
            text = "Baled scrap, ex location price, photo of actual stock."))
        assertTrue(SensitiveScreen.screen(title = "ABS housing scrap").isEmpty())
    }

    // ------------------------------------------------------------ stage labelling and retry

    @Test fun stageLabellingNeverClaimsLocalWhenUnavailable() {
        val local = decideStage(ModelJob.CLASSIFY, verifiedLocalAvailable = true)
        assertEquals(StageMode.LOCAL_MODEL, local.mode)
        assertEquals("Local model", local.label)

        for (job in ModelJob.entries) {
            val decision = decideStage(job, verifiedLocalAvailable = false)
            assertNotEquals("$job must not claim local", StageMode.LOCAL_MODEL, decision.mode)
            assertFalse(decision.label.contains("Local model"))
        }
        assertEquals(StageMode.DETERMINISTIC_FALLBACK,
            decideStage(ModelJob.CLASSIFY, verifiedLocalAvailable = false).mode)
        assertEquals(StageMode.DETERMINISTIC_FALLBACK,
            decideStage(ModelJob.SCORE_ASSIST, verifiedLocalAvailable = false).mode)
        val draft = decideStage(ModelJob.DRAFT, verifiedLocalAvailable = false)
        assertEquals(StageMode.BLOCKED, draft.mode)
        assertTrue(draft.reason.contains("never silent"))
        assertEquals(StageMode.LOCAL_MODEL,
            decideStage(ModelJob.DRAFT, verifiedLocalAvailable = true).mode)
    }

    @Test fun structuredRetryOneRepairThenFailHonestly() {
        val keys = listOf("summary", "proposals", "unknowns")
        val valid = StructuredRetry.evaluate(
            """{"summary":"x","proposals":[],"unknowns":[]}""", keys)
        assertTrue(valid.valid); assertEquals(1, valid.attempts); assertFalse(valid.repairUsed)

        var repairCalls = 0
        val repaired = StructuredRetry.evaluate("summary only", keys) { errors ->
            repairCalls++
            assertTrue(errors.isNotEmpty())
            """{"summary":"x","proposals":[],"unknowns":[]}"""
        }
        assertTrue(repaired.valid); assertEquals(2, repaired.attempts); assertTrue(repaired.repairUsed)
        assertEquals(1, repairCalls)

        val failed = StructuredRetry.evaluate("nope", keys) { "still nope" }
        assertFalse(failed.valid); assertNull(failed.text)
        assertEquals(2, failed.attempts); assertTrue(failed.errors.isNotEmpty())

        val noRepair = StructuredRetry.evaluate("nope", keys)
        assertFalse(noRepair.valid); assertEquals(1, noRepair.attempts)

        assertEquals(StructuredNextAction.ACCEPT, StructuredRetry.nextAction(emptyList(), 0))
        assertEquals(StructuredNextAction.REPAIR_ONCE, StructuredRetry.nextAction(listOf("e"), 0))
        assertEquals(StructuredNextAction.FAIL_HONESTLY, StructuredRetry.nextAction(listOf("e"), 1))
    }

    // ------------------------------------------------------------ context

    @Test fun contextManifestForStepWithinBudget() {
        val steered = OperatorLifecycle.steer(
            run(OperatorRunState.RUNNING), "only lots with photos of actual stock", nowMs = 7).run!!
        val step = planFor(NedimPlasticPreset.goal)[2]
        val evidence = List(10) { card(title = "Lot $it " + "x".repeat(200),
            snippet = "y".repeat(600)) }
        val observations = List(10) { "observation $it " + "z".repeat(500) }
        val manifest = contextManifestForStep(
            NedimPlasticPreset.goal, steered, step, evidence, observations, charBudget = 2000)
        assertTrue(manifest.withinBudget())
        assertTrue(manifest.totalChars <= 2000)
        assertEquals(listOf(step.tool), manifest.allowedTools)
        assertEquals(step.outputSchema, manifest.outputSchema)
        assertTrue(manifest.stateSummary.contains("steer: only lots with photos"))
        assertTrue(manifest.render().contains("BUDGET"))

        // Tight budget still holds, fixed parts shrink instead of busting.
        val tight = contextManifestForStep(
            NedimPlasticPreset.goal, steered, step, evidence, observations, charBudget = 600)
        assertTrue(tight.withinBudget())
        assertTrue(tight.totalChars <= 600)

        assertEquals(300, distillObservation("a  b\n" + "c".repeat(400)).length)
        assertEquals("a b c", distillObservation(" a\n b\t c "))
    }
}
