package com.yusufculcu.trader.rebuild

import com.yusufculcu.trader.rebuild.kernel.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class KernelTest {
    private fun claim(side: Side, cat: Category = Category.TRADE, fields: Map<String, String> = emptyMap(),
                      first: Boolean = false, consent: Boolean = false, intent: Boolean = false) =
        TypedClaim(side, cat, title = "t", fields = fields, source = "test source",
            firstSource = first, consentToIntroduce = consent, explicitIntent = intent)

    @Test fun matcherBreakdownAndConfidenceSeparate() {
        val look = claim(Side.LOOKING, fields = mapOf("polymer" to "PE", "location" to "Poland"))
        val offer = claim(Side.OFFERING, fields = mapOf("polymer" to "PE", "location" to "Poland"), first = true)
        val s = Matcher.score(look, offer, sharedEvidenceCount = 2)
        assertEquals(30, s.categoryFit); assertEquals(30, s.fieldFit); assertEquals(10, s.firstSourceBonus)
        assertTrue(s.total in 80..100); assertTrue(s.confidence in 0..100)
        assertTrue(Matcher.matchable(look, offer))
    }
    @Test fun categoryMismatchNotMatchable() {
        assertFalse(Matcher.matchable(claim(Side.LOOKING), claim(Side.OFFERING, Category.SERVICES)))
    }
    @Test fun personalCategoryFailsClosedWithoutConsent() {
        val a = claim(Side.LOOKING, Category.RELATIONSHIPS)
        val b = claim(Side.OFFERING, Category.RELATIONSHIPS)
        assertFalse(personalMatchAllowed(a, b)); assertFalse(Matcher.matchable(a, b))
        val a2 = claim(Side.LOOKING, Category.RELATIONSHIPS, consent = true, intent = true)
        val b2 = claim(Side.OFFERING, Category.RELATIONSHIPS, consent = true, intent = true)
        assertTrue(Matcher.matchable(a2, b2))
    }
    @Test fun otherNeedsCustomLabelAndProvenance() {
        assertTrue(TypedClaim(Side.LOOKING, Category.OTHER, title = "x", source = "").validationErrors().size >= 2)
    }
    @Test fun silentAnonymityBlocksLeakAndExplanation() {
        assertTrue(AnonymityGate.violations("Hello from Acme Plastics", listOf("Acme Plastics"), false).isNotEmpty())
        assertTrue(AnonymityGate.violations("Our client is anonymous", emptyList(), false).isNotEmpty())
        assertTrue(AnonymityGate.violations("I work with a buyer for PE scrap", listOf("Acme"), false).isEmpty())
        assertTrue(AnonymityGate.violations("Acme Plastics agreed", listOf("Acme Plastics"), true).isEmpty())
    }
    @Test fun copyGateBasics() {
        assertTrue(CopyGate.violations("Hello — excited to leverage this").size >= 3)
        assertTrue(CopyGate.violations("- one\n- two").isNotEmpty())
        assertTrue(CopyGate.violations("Dzien dobry, mam pytanie", language = "pl").isNotEmpty())
        assertTrue(CopyGate.violations("Dzien dobry, mam pytanie", language = "pl",
            englishTranslation = "Hello, I have a question").isEmpty())
        assertTrue(CopyGate.violations("I buy PE scrap. What quantity do you have?").isEmpty())
        assertTrue(CopyGate.violations("Hello team, I apply", isFormField = true).isNotEmpty())
    }
    @Test fun approvalChangeResets() {
        val env = ApprovalEnvelope("a@b.c", "email", "yusuf", body = "hi", timingChoice = "SCHEDULE").approve()
        assertTrue(env.isApprovedAndUnchanged())
        val edited = env.edited("hi there")
        assertFalse(edited.isApprovedAndUnchanged()); assertEquals(2, edited.version)
    }
    @Test fun timingOnlyDirectPersonGated() {
        val sat = Instant.parse("2026-12-12T10:00:00Z") // Saturday
        val zone = ZoneId.of("Europe/Warsaw")
        assertNull(TimingGate.resolve(ContactKind.COMMENT, TimingChoice.SCHEDULE_NEXT_WORK_WINDOW, sat, zone))
        assertNull(TimingGate.resolve(ContactKind.JOB_APPLICATION, TimingChoice.SCHEDULE_NEXT_WORK_WINDOW, sat, zone))
        assertNull(TimingGate.resolve(ContactKind.POST, TimingChoice.SCHEDULE_NEXT_WORK_WINDOW, sat, zone))
        assertNotNull(TimingGate.resolve(ContactKind.DIRECT_PERSON, TimingChoice.SCHEDULE_NEXT_WORK_WINDOW, sat, zone))
        assertNull(TimingGate.resolve(ContactKind.DIRECT_PERSON, TimingChoice.SEND_NOW_ANYWAY, sat, zone))
        val mon = Instant.parse("2026-12-14T09:00:00Z") // Mon 10:00 Warsaw
        assertNull(TimingGate.resolve(ContactKind.DIRECT_PERSON, TimingChoice.SCHEDULE_NEXT_WORK_WINDOW, mon, zone))
    }
    @Test fun duplicateGuard() {
        val h = setOf(DuplicateGuard.key("e1", "email", "intro"))
        assertTrue(DuplicateGuard.alreadyTouched(h, "E1", "Email", "intro"))
        assertFalse(DuplicateGuard.alreadyTouched(h, "e1", "whatsapp", "intro"))
    }
    @Test fun needsYouLaw() {
        val items = listOf(
            QueueItem("1", "decide", QueueOwner.YUSUF),
            QueueItem("2", "done", QueueOwner.YUSUF, decided = true),
            QueueItem("3", "granted", QueueOwner.GRANTED_QUEUED),
            QueueItem("4", "dup", QueueOwner.YUSUF, duplicateOf = "1"),
            QueueItem("5", "blocked", QueueOwner.BLOCKED_ZARA),
        )
        assertEquals(listOf("1"), NeedsYouQueue.forYusuf(items).map { it.id })
    }
    @Test fun contextManifestBudget() {
        val m = ContextCompiler.compile("goal", "state", List(20) { "x".repeat(800) },
            listOf("graph.read"), "{}", charBudget = 2000)
        assertTrue(m.withinBudget()); assertTrue(m.evidenceCards.size <= 5)
        assertTrue(m.render().contains("BUDGET"))
    }
    @Test fun capabilityFailClosed() {
        assertEquals("graph.read", CapabilityRegistry.require("graph.read").id)
        try { CapabilityRegistry.require("apps.control"); fail("should fail closed") }
        catch (e: IllegalStateException) { assertTrue(e.message!!.contains("Play Protect")) }
        try { CapabilityRegistry.require("send.external"); fail("pause") }
        catch (e: IllegalStateException) { assertTrue(e.message!!.contains("Outbound pause")) }
    }
    @Test fun runRecovery() {
        val stale = RunLease("r", heartbeatAtMs = 0, leaseMs = 1000)
        assertEquals("requeue with attempt history", RunRecovery.recoveryAction(stale, 5000))
        assertTrue(RunRecovery.recoveryAction(stale.copy(sideEffectUncertain = true), 5000).contains("check live state"))
        assertEquals("leave running", RunRecovery.recoveryAction(stale, 500))
    }
    @Test fun plasticTemplate() {
        assertEquals(5, PlasticTemplate.missingFields(emptyMap()).size)
        val full = mapOf("polymer" to "PE", "form" to "baled scrap", "quantity" to "20 t",
            "location" to "Poland", "priceBasis" to "ex location")
        assertFalse(PlasticTemplate.readyForMatch(full, emptyList()))
        assertTrue(PlasticTemplate.readyForMatch(full, listOf("photo of actual stock")))
    }
    @Test fun modelRoutingNoSilentCloud() {
        assertNull(ModelCatalogue.route(ModelJob.CLASSIFY, deviceRamMb = 8000))
        assertNotNull(ModelCatalogue.route(ModelJob.PLAN_NEXT_STEP, 8000, allowFrontierEscalation = true))
        val small = ModelCatalogue.forJob(ModelJob.DRAFT, deviceRamMb = 3000)
        assertTrue(small.any { it.readiness == ModelReadiness.TOO_BIG_FOR_DEVICE })
        assertTrue(ModelCatalogue.profiles.none { it.readiness == ModelReadiness.VERIFIED_RUNNABLE })
    }
    @Test fun structuredValidator() {
        assertTrue(StructuredOutputValidator.isValid("{\"a\":1}", listOf("a")))
        assertFalse(StructuredOutputValidator.isValid("hello", listOf("a")))
        assertFalse(StructuredOutputValidator.isValid("```json {\"a\":1}```", listOf("a")))
    }
    @Test fun postconditionExact() {
        assertTrue(ExactPostcondition.verify("sent", " sent "))
        assertFalse(ExactPostcondition.verify("sent", null))
    }
}
