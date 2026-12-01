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
        val safetyRule = "Rule: Keep supported facts tied to source and review state; do not infer missing facts."
        val title = "# Evidence-backed organization profile"
        val unknownBlock = unknowns.takeIf { it.isNotEmpty() }?.let {
            "## Unknowns\n" + it.joinToString("\n") { item -> "- " + item }
        }
        val sectionBlocks = sections.map { (sectionTitle, content) ->
            "## " + sectionTitle.take(100) + "\n" + content
        }
        val factBlocks = facts.map { it.render() }
        val fullSegments = buildList {
            add(title + "\nTask: " + task.take(2_000) + "\n" + safetyRule)
            unknownBlock?.let(::add)
            addAll(sectionBlocks)
            if (factBlocks.isNotEmpty()) add("## Source-supported facts")
            addAll(factBlocks)
        }
        val full = fullSegments.joinToString("\n\n").trim()
        if (full.length <= maxChars) return full

        val notice = "\n\n[Context budget reached; remaining material omitted.]"
        val contentBudget = maxChars - notice.length
        val headerPrefix = title + "\nTask: "
        val ruleSuffix = "\n" + safetyRule
        // Reserve room for exclusion counts before allocating characters to task text.
        val reservedUnknown = unknownBlock?.let { "\n\n" + it }.orEmpty()
        val taskBudget = (
            contentBudget - headerPrefix.length - ruleSuffix.length - reservedUnknown.length
        ).coerceAtLeast(0)
        val header = if (taskBudget > 0) {
            headerPrefix + task.take(taskBudget) + ruleSuffix
        } else {
            title + "\n" + safetyRule
        }
        val output = StringBuilder(header)
        fun appendWhole(segment: String): Boolean {
            val addition = "\n\n" + segment
            if (output.length + addition.length > contentBudget) return false
            output.append(addition)
            return true
        }

        var omitted = false
        if (unknownBlock != null && !appendWhole(unknownBlock)) omitted = true
        if (!omitted) {
            for (section in sectionBlocks) {
                if (!appendWhole(section)) {
                    omitted = true
                    break
                }
            }
        }
        if (!omitted && factBlocks.isNotEmpty()) {
            if (!appendWhole("## Source-supported facts")) {
                omitted = true
            } else {
                for (fact in factBlocks) {
                    if (!appendWhole(fact)) {
                        omitted = true
                        break
                    }
                }
            }
        }
        return output.append(notice).toString().take(maxChars)
    }

    companion object { const val MAX_CHARS = 24_000 }
}
