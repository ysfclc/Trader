package com.yusufculcu.trader.domain

import java.util.Locale

/**
 * Deterministic, non-semantic sentence candidates from a saved organization source.
 *
 * A candidate is only a grounded text span. It has no inferred field, truth value,
 * confidence score or review state. Callers must let an operator choose the field
 * and explicitly save/review the resulting claim.
 */
data class SourceClaimCandidate(
    val sourceId: String,
    val ordinal: Int,
    val statement: String,
    val evidenceExcerpt: String
)

object SourceClaimCandidateExtractor {
    const val MAX_SOURCE_CHARS = 8_000
    const val MAX_CANDIDATES = 40
    const val MAX_CANDIDATE_CHARS = 2_000

    private val boundary = Regex("(?<=[.!?])\\s+(?=\\p{Lu}|\\d)|[\\r\\n]+")
    private val whitespace = Regex("\\s+")

    /**
     * Splits only on explicit punctuation/newline boundaries, preserves each exact
     * source substring as evidence, removes duplicate spans deterministically and
     * applies fixed bounds. It deliberately does not infer a company/person field.
     */
    fun extract(sourceId: String, sourceExcerpt: String): List<SourceClaimCandidate> {
        require(sourceId.isNotBlank() && sourceId.length <= 128) { "Source identifier is invalid." }
        require(sourceExcerpt.length <= MAX_SOURCE_CHARS) { "Source excerpt exceeds the extraction limit." }
        if (sourceExcerpt.isBlank()) return emptyList()

        val seen = HashSet<String>()
        val candidates = ArrayList<SourceClaimCandidate>()
        sourceExcerpt.split(boundary).forEach { raw ->
            if (candidates.size >= MAX_CANDIDATES) return@forEach
            val span = raw.trim()
            if (span.isBlank() || span.length > MAX_CANDIDATE_CHARS) return@forEach
            val normalized = whitespace.replace(span, " ").trim().lowercase(Locale.ROOT)
            if (!seen.add(normalized)) return@forEach
            // Exact source text is retained; no rewritten or inferred statement is emitted.
            if (!sourceExcerpt.contains(span)) return@forEach
            candidates += SourceClaimCandidate(
                sourceId = sourceId,
                ordinal = candidates.size,
                statement = span,
                evidenceExcerpt = span
            )
        }
        return candidates
    }

    fun isGrounded(candidate: SourceClaimCandidate, sourceId: String, sourceExcerpt: String): Boolean {
        if (candidate.sourceId != sourceId || sourceId.isBlank()) return false
        if (candidate.statement.isBlank() || candidate.statement != candidate.evidenceExcerpt) return false
        if (candidate.statement.length > MAX_CANDIDATE_CHARS || sourceExcerpt.length > MAX_SOURCE_CHARS) return false
        return sourceExcerpt.contains(candidate.evidenceExcerpt)
    }
}
