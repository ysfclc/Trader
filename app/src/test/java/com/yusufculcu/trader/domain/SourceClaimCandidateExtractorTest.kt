package com.yusufculcu.trader.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceClaimCandidateExtractorTest {
    @Test
    fun candidatesAreExactSourceSpansAndHaveNoInferredClassification() {
        val source = "Produces precision-machined components. Ships to 12 countries."
        val candidates = SourceClaimCandidateExtractor.extract("source-1", source)

        assertEquals(2, candidates.size)
        assertEquals("Produces precision-machined components.", candidates[0].statement)
        assertEquals(candidates[0].statement, candidates[0].evidenceExcerpt)
        assertEquals("Ships to 12 countries.", candidates[1].statement)
        assertTrue(candidates.all { it.sourceId == "source-1" })
        assertEquals(listOf(0, 1), candidates.map { it.ordinal })
    }

    @Test
    fun newlineAndSentenceBoundariesAreHandledWithoutRewritingText() {
        val source = "ISO 9001 certified supplier.\\nExports industrial valves\\nMaintains a service team."
        val candidates = SourceClaimCandidateExtractor.extract("source-1", source)

        assertEquals(3, candidates.size)
        candidates.forEach { assertTrue(source.contains(it.evidenceExcerpt)) }
    }

    @Test
    fun duplicateSpansAreRemovedDeterministically() {
        val source = "Produces steel parts.\\nProduces   steel parts."
        val candidates = SourceClaimCandidateExtractor.extract("source-1", source)
        assertEquals(1, candidates.size)
        assertEquals("Produces steel parts.", candidates.single().statement)
    }

    @Test
    fun groundingRequiresTheOriginalSourceAndUnmodifiedExcerpt() {
        val candidate = SourceClaimCandidateExtractor.extract(
            "source-1", "Provides CNC machining services."
        ).single()
        assertTrue(SourceClaimCandidateExtractor.isGrounded(candidate, "source-1", "Provides CNC machining services."))
        assertFalse(SourceClaimCandidateExtractor.isGrounded(candidate, "source-2", "Provides CNC machining services."))
        assertFalse(SourceClaimCandidateExtractor.isGrounded(candidate.copy(statement = "Offers CNC services"), "source-1", "Provides CNC machining services."))
        assertFalse(SourceClaimCandidateExtractor.isGrounded(candidate, "source-1", "Different source text."))
    }

    @Test
    fun inputAndOutputAreBoundedAndInvalidSourceIdsAreRejected() {
        assertTrue(SourceClaimCandidateExtractor.extract("source-1", " ").isEmpty())
        var invalidIdRejected = false
        try { SourceClaimCandidateExtractor.extract(" ", "Some source text.") }
        catch (_: IllegalArgumentException) { invalidIdRejected = true }
        assertTrue(invalidIdRejected)

        val many = (1..60).joinToString("\\n") { "Supplier capability number $it is documented." }
        assertEquals(SourceClaimCandidateExtractor.MAX_CANDIDATES,
            SourceClaimCandidateExtractor.extract("source-1", many).size)

        var oversizedRejected = false
        try { SourceClaimCandidateExtractor.extract("source-1", "x".repeat(8_001)) }
        catch (_: IllegalArgumentException) { oversizedRejected = true }
        assertTrue(oversizedRejected)
    }
}
