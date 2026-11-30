package com.yusufculcu.trader.ai

/**
 * A bounded, user-reviewed handoff for an organization dossier.
 * Unknowns are emitted before facts so excluded-state counts survive context truncation.
 * Each fact is an atomic block containing its full source and review provenance.
 */
data class OrganizationProfileContextPacket(
    val task: String,
    val facts: List<TraderContextFact> = emptyList(),
    val sections: Map<String, String> = emptyMap(),
    val unknowns: List<String> = emptyList(),
) {
    fun render(maxChars: Int = MAX_CHARS): String {
        require(maxChars in 256..MAX_CHARS) { "Context budget must be between 256 and " + MAX_CHARS + " characters." }
        val safetyRule = "Rule: Keep supported facts tied to their sources and review states; do not infer missing facts or invent sources."
        val segments = buildList {
            add("# Evidence-backed organization profile\nTask: " + task.take(2_000) + "\n" + safetyRule)
            if (unknowns.isNotEmpty()) add("## Unknowns\n" + unknowns.joinToString("\n") { "- " + it })
            sections.forEach { (title, content) -> add("## " + title.take(100) + "\n" + content) }
            if (facts.isNotEmpty()) add("## Source-supported facts")
            facts.forEach { add(it.render()) }
        }
        val full = segments.joinToString("\n\n").trim()
        if (full.length <= maxChars) return full

        val notice = "\n\n[Context budget reached; remaining material omitted.]"
        val contentBudget = (maxChars - notice.length).coerceAtLeast(0)
        val headerPrefix = "# Evidence-backed organization profile\nTask: "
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
