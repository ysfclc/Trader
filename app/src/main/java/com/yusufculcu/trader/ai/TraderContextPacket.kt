package com.yusufculcu.trader.ai

enum class TraderFactStatus { SOURCE_UNVERIFIED, USER_CONFIRMED, SOURCE_SUPPORTED, AI_HYPOTHESIS }

data class TraderContextFact(
    val label: String,
    val value: String,
    val status: TraderFactStatus,
    val sourceUri: String? = null,
    val capturedAt: Long? = null,
    val sourceTitle: String? = null,
    val sourceKind: String? = null,
    val evidenceExcerpt: String? = null,
    val reviewedAt: Long? = null,
    val extractionMethod: String? = null,
    val extractorId: String? = null,
    val extractorVersion: String? = null,
    val extractedAt: Long? = null,
) {
    init {
        if (status == TraderFactStatus.SOURCE_SUPPORTED) {
            require(!sourceTitle.isNullOrBlank() && !sourceUri.isNullOrBlank()) {
                "A source-supported context fact needs its source title and URL."
            }
            require(capturedAt != null && capturedAt >= 0L && !evidenceExcerpt.isNullOrBlank()) {
                "A source-supported context fact needs its captured timestamp and exact evidence excerpt."
            }
            require(reviewedAt != null && reviewedAt >= 0L) {
                "A source-supported context fact needs an explicit review timestamp."
            }
            require(
                !extractionMethod.isNullOrBlank() && !extractorId.isNullOrBlank() &&
                    !extractorVersion.isNullOrBlank() && extractedAt != null && extractedAt >= 0L
            ) {
                "A source-supported context fact needs extraction provenance."
            }
        }
    }

    fun render(): String = buildList {
        add("- [" + status.name + "] " + label + ": " + value)
        sourceTitle?.takeIf { it.isNotBlank() }?.let { add("  Source title: " + it) }
        sourceKind?.takeIf { it.isNotBlank() }?.let { add("  Source type: " + it) }
        sourceUri?.takeIf { it.isNotBlank() }?.let { add("  Source: " + it) }
        capturedAt?.let { add("  Source captured at: " + it) }
        evidenceExcerpt?.takeIf { it.isNotBlank() }?.let { add("  Exact source excerpt: " + it) }
        reviewedAt?.let { add("  Human reviewed at: " + it) }
        extractionMethod?.takeIf { it.isNotBlank() }?.let { add("  Extraction method: " + it) }
        if (!extractorId.isNullOrBlank() || !extractorVersion.isNullOrBlank()) {
            add("  Extractor: " + extractorId.orEmpty() + " · " + extractorVersion.orEmpty())
        }
        extractedAt?.let { add("  Extracted at: " + it) }
    }.joinToString("\n")
}

data class TraderContextPacket(
    val task: String,
    val facts: List<TraderContextFact> = emptyList(),
    val sections: Map<String, String> = emptyMap(),
    val unknowns: List<String> = emptyList(),
) {
    fun render(maxChars: Int = MAX_CHARS): String {
        require(maxChars in 256..MAX_CHARS) { "Context budget must be between 256 and " + MAX_CHARS + " characters." }
        val safetyRule = "Rule: Keep every supported fact tied to its source and review state. Treat hypotheses as unverified. Do not invent facts or source links."
        val segments = buildList {
            add("# Trader task context\nTask: " + task.take(2_000) + "\n" + safetyRule)
            sections.forEach { (title, content) -> add("## " + title.take(100) + "\n" + content) }
            if (facts.isNotEmpty()) {
                add("## Facts and evidence")
                facts.forEach { add(it.render()) }
            }
            if (unknowns.isNotEmpty()) {
                add("## Unknowns\n" + unknowns.joinToString("\n") { "- " + it })
            }
        }
        val full = segments.joinToString("\n\n").trim()
        if (full.length <= maxChars) return full

        val notice = "\n\n[Context budget reached; remaining context omitted. Use source records to retrieve omitted material.]"
        val contentBudget = (maxChars - notice.length).coerceAtLeast(0)
        val headerPrefix = "# Trader task context\nTask: "
        val ruleLine = "\n" + safetyRule
        val taskBudget = (contentBudget - headerPrefix.length - ruleLine.length).coerceAtLeast(0)
        val output = StringBuilder(headerPrefix).append(task.take(taskBudget)).append(ruleLine)
        for (segment in segments.drop(1)) {
            val separator = "\n\n"
            if (output.length + separator.length + segment.length > contentBudget) break
            output.append(separator).append(segment)
        }
        return output.append(notice).toString().take(maxChars)
    }

    companion object { const val MAX_CHARS = 24_000 }
}
