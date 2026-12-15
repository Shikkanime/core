package devtools.linter.formatting

import devtools.linter.ConstantOrderViolation
import devtools.linter.FunctionReport
import devtools.linter.Increment
import devtools.linter.KDocViolation
import devtools.linter.LineLengthViolation
import devtools.linter.LintSummary
import devtools.linter.UnusedFunctionViolation
import devtools.linter.UnusedImportViolation

object LintReportFormatter {
    /**
     * Formats a cognitive complexity report as human-readable text.
     *
     * @param reports Every analyzed function report.
     * @param maxComplexity Configured maximum cognitive complexity threshold.
     * @param showAll When true, includes functions within [maxComplexity] as well as violations.
     * @param explain When true, prints line-by-line complexity increments.
     * @return Rendered multi-line text report.
     * @see FunctionReport
     */
    fun formatComplexityText(
        reports: List<FunctionReport>,
        maxComplexity: Int,
        showAll: Boolean,
        explain: Boolean
    ): String {
        val violations = reports.filter { it.complexity > maxComplexity }
        val shown = if (showAll)
            reports
        else
            violations

        val builder = StringBuilder()
        for (report in shown) {
            val status = if (report.complexity > maxComplexity)
                "OVER"
            else
                "OK"
            builder.append(
                "${report.path}:${report.line}: ${report.name} = ${report.complexity} " +
                    "[$status, limit $maxComplexity]\n"
            )
            if (explain)
                appendExplainLines(builder, report)
        }

        if (builder.isNotEmpty())
            builder.append('\n')
        builder.append(
            "${violations.size} function(s) over cognitive complexity $maxComplexity " +
                "(out of ${reports.size} analyzed)."
        )
        return builder.toString()
    }

    /**
     * Formats a cognitive complexity report as pretty-printed JSON.
     *
     * @param reports Every analyzed function report.
     * @param maxComplexity Configured maximum cognitive complexity threshold.
     * @param showAll When true, includes functions within [maxComplexity] as well as violations.
     * @return Indented JSON payload.
     * @see FunctionReport
     */
    fun formatComplexityJson(
        reports: List<FunctionReport>,
        maxComplexity: Int,
        showAll: Boolean
    ): String {
        val violations = reports.filter { it.complexity > maxComplexity }
        val shown = if (showAll)
            reports
        else
            violations

        val builder = StringBuilder()
        builder.append("{\n")
        builder.append("  \"maxComplexity\": $maxComplexity,\n")
        builder.append("  \"totalFunctions\": ${reports.size},\n")
        builder.append("  \"violationCount\": ${violations.size},\n")
        builder.append("  \"functions\": [")
        appendFunctionsJson(builder, shown, maxComplexity, "  ")
        builder.append("]\n}")
        return builder.toString()
    }

    /**
     * Formats line length violations as human-readable text.
     *
     * @param violations All detected line length violations.
     * @param maxLength Configured maximum characters per code line.
     * @param countOnly When true, prints one `count path` line per file instead of individual lines.
     * @return Rendered multi-line text report.
     * @see LineLengthViolation
     */
    fun formatLineLengthText(
        violations: List<LineLengthViolation>,
        maxLength: Int,
        countOnly: Boolean
    ): String {
        val builder = StringBuilder()
        if (countOnly) {
            appendLineLengthCounts(builder, violations)
        } else {
            for (violation in violations) {
                builder.append("${violation.path}:${violation.line}: ${violation.length} chars\n")
                builder.append("    ${violation.content}\n")
            }
        }

        val affectedFiles = violations.mapTo(HashSet(), LineLengthViolation::path).size
        if (builder.isNotEmpty())
            builder.append('\n')
        builder.append(
            "${violations.size} code line(s) over $maxLength characters in $affectedFiles file(s)."
        )
        return builder.toString()
    }

    /**
     * Formats line length violations as pretty-printed JSON.
     *
     * @param violations All detected line length violations.
     * @param maxLength Configured maximum characters per code line.
     * @return Indented JSON payload.
     * @see LineLengthViolation
     */
    fun formatLineLengthJson(
        violations: List<LineLengthViolation>,
        maxLength: Int
    ): String {
        val affectedFiles = violations.mapTo(HashSet(), LineLengthViolation::path).size
        val builder = StringBuilder()
        builder.append("{\n")
        builder.append("  \"maxLength\": $maxLength,\n")
        builder.append("  \"violationCount\": ${violations.size},\n")
        builder.append("  \"fileCount\": $affectedFiles,\n")
        builder.append("  \"violations\": [")
        appendLineLengthViolationsJson(builder, violations, "  ")
        builder.append("]\n}")
        return builder.toString()
    }

    /**
     * Formats unused import violations as human-readable text.
     *
     * @param violations All detected unused imports.
     * @return Rendered multi-line text report.
     * @see UnusedImportViolation
     */
    fun formatUnusedImportsText(violations: List<UnusedImportViolation>): String {
        val builder = StringBuilder()
        for (violation in violations)
            builder.append("${violation.path}:${violation.line}: unused import ${violation.importPath}\n")

        val affectedFiles = violations.mapTo(HashSet(), UnusedImportViolation::path).size
        if (builder.isNotEmpty())
            builder.append('\n')
        builder.append("${violations.size} unused import(s) in $affectedFiles file(s).")
        return builder.toString()
    }

    /**
     * Formats unused import violations as pretty-printed JSON.
     *
     * @param violations All detected unused imports.
     * @return Indented JSON payload.
     * @see UnusedImportViolation
     */
    fun formatUnusedImportsJson(violations: List<UnusedImportViolation>): String {
        val affectedFiles = violations.mapTo(HashSet(), UnusedImportViolation::path).size
        val builder = StringBuilder()
        builder.append("{\n")
        builder.append("  \"violationCount\": ${violations.size},\n")
        builder.append("  \"fileCount\": $affectedFiles,\n")
        builder.append("  \"violations\": [")
        appendUnusedImportsJson(builder, violations, "  ")
        builder.append("]\n}")
        return builder.toString()
    }

    /**
     * Formats unused function violations as human-readable text.
     *
     * @param violations All detected unused functions.
     * @return Rendered multi-line text report.
     * @see UnusedFunctionViolation
     */
    fun formatUnusedFunctionsText(violations: List<UnusedFunctionViolation>): String {
        val builder = StringBuilder()
        for (violation in violations) {
            builder.append(
                "${violation.path}:${violation.line}: unused ${violation.visibility} " +
                    "function ${violation.name}\n"
            )
        }

        val affectedFiles = violations.mapTo(HashSet(), UnusedFunctionViolation::path).size
        if (builder.isNotEmpty())
            builder.append('\n')
        builder.append("${violations.size} unused function(s) in $affectedFiles file(s).")
        return builder.toString()
    }

    /**
     * Formats unused function violations as pretty-printed JSON.
     *
     * @param violations All detected unused functions.
     * @return Indented JSON payload.
     * @see UnusedFunctionViolation
     */
    fun formatUnusedFunctionsJson(violations: List<UnusedFunctionViolation>): String {
        val affectedFiles = violations.mapTo(HashSet(), UnusedFunctionViolation::path).size
        val builder = StringBuilder()
        builder.append("{\n")
        builder.append("  \"violationCount\": ${violations.size},\n")
        builder.append("  \"fileCount\": $affectedFiles,\n")
        builder.append("  \"violations\": [")
        appendUnusedFunctionsJson(builder, violations, "  ")
        builder.append("]\n}")
        return builder.toString()
    }

    /**
     * Formats KDoc completeness violations as human-readable text.
     *
     * @param violations All detected KDoc violations.
     * @return Rendered multi-line text report.
     * @see KDocViolation
     */
    fun formatKDocText(violations: List<KDocViolation>): String {
        val builder = StringBuilder()
        for (violation in violations) {
            val details = violation.missing.joinToString(", ")
            builder.append("${violation.path}:${violation.line}: ${violation.name} ($details)\n")
        }

        val affectedFiles = violations.mapTo(HashSet(), KDocViolation::path).size
        if (builder.isNotEmpty())
            builder.append('\n')
        builder.append("${violations.size} KDoc violation(s) in $affectedFiles file(s).")
        return builder.toString()
    }

    /**
     * Formats KDoc completeness violations as pretty-printed JSON.
     *
     * @param violations All detected KDoc violations.
     * @return Indented JSON payload.
     * @see KDocViolation
     */
    fun formatKDocJson(violations: List<KDocViolation>): String {
        val affectedFiles = violations.mapTo(HashSet(), KDocViolation::path).size
        val builder = StringBuilder()
        builder.append("{\n")
        builder.append("  \"violationCount\": ${violations.size},\n")
        builder.append("  \"fileCount\": $affectedFiles,\n")
        builder.append("  \"violations\": [")
        appendKDocViolationsJson(builder, violations, "  ")
        builder.append("]\n}")
        return builder.toString()
    }

    /**
     * Formats constant-ordering violations as human-readable text.
     *
     * @param violations All detected constant-order violations.
     * @return Rendered multi-line text report.
     * @see ConstantOrderViolation
     */
    fun formatConstantOrderText(violations: List<ConstantOrderViolation>): String {
        val builder = StringBuilder()
        for (violation in violations) {
            builder.append(
                "${violation.path}:${violation.line}: constant '${violation.memberName}' " +
                    "must be placed at the start of ${violation.containerName}\n"
            )
        }

        val affectedFiles = violations.mapTo(HashSet(), ConstantOrderViolation::path).size
        if (builder.isNotEmpty())
            builder.append('\n')
        builder.append("${violations.size} constant order violation(s) in $affectedFiles file(s).")
        return builder.toString()
    }

    /**
     * Formats constant-ordering violations as pretty-printed JSON.
     *
     * @param violations All detected constant-order violations.
     * @return Indented JSON payload.
     * @see ConstantOrderViolation
     */
    fun formatConstantOrderJson(violations: List<ConstantOrderViolation>): String {
        val affectedFiles = violations.mapTo(HashSet(), ConstantOrderViolation::path).size
        val builder = StringBuilder()
        builder.append("{\n")
        builder.append("  \"violationCount\": ${violations.size},\n")
        builder.append("  \"fileCount\": $affectedFiles,\n")
        builder.append("  \"violations\": [")
        appendConstantOrderViolationsJson(builder, violations, "  ")
        builder.append("]\n}")
        return builder.toString()
    }

    /**
     * Formats a combined unified lint run as human-readable text.
     *
     * @param summary Combined analysis summary across enabled rules.
     * @param complexityEnabled Whether cognitive complexity was executed.
     * @param maxComplexity Configured maximum cognitive complexity threshold.
     * @param lineLengthEnabled Whether line length was executed.
     * @param maxLength Configured maximum code line length.
     * @param unusedImportsEnabled Whether unused imports were checked.
     * @param unusedFunctionsEnabled Whether unused functions were checked.
     * @param kdocEnabled Whether KDoc completeness was checked.
     * @param constantOrderEnabled Whether constant placement at class start was checked.
     * @param showAll When true, prints all analyzed functions for complexity.
     * @param explain When true, prints line-by-line complexity increments.
     * @return Rendered multi-section lint report.
     * @see LintSummary
     */
    fun formatCombinedText(
        summary: LintSummary,
        complexityEnabled: Boolean,
        maxComplexity: Int,
        lineLengthEnabled: Boolean,
        maxLength: Int,
        unusedImportsEnabled: Boolean = false,
        unusedFunctionsEnabled: Boolean = false,
        kdocEnabled: Boolean = false,
        constantOrderEnabled: Boolean = false,
        showAll: Boolean,
        explain: Boolean
    ): String {
        val sections = mutableListOf<String>()
        if (complexityEnabled) {
            sections.add(
                formatComplexityText(summary.complexityReports, maxComplexity, showAll, explain)
            )
        }
        if (lineLengthEnabled) {
            sections.add(
                formatLineLengthText(summary.lineLengthViolations, maxLength, countOnly = false)
            )
        }
        if (unusedImportsEnabled)
            sections.add(formatUnusedImportsText(summary.unusedImports))
        if (unusedFunctionsEnabled)
            sections.add(formatUnusedFunctionsText(summary.unusedFunctions))
        if (kdocEnabled)
            sections.add(formatKDocText(summary.kdocViolations))
        if (constantOrderEnabled)
            sections.add(formatConstantOrderText(summary.constantOrderViolations))

        sections.add(
            "Linted ${summary.analyzedFiles} file(s) in ${summary.durationMillis} ms."
        )
        return sections.joinToString("\n\n")
    }

    /**
     * Formats a combined unified lint run as pretty-printed JSON.
     *
     * @param summary Combined analysis summary across enabled rules.
     * @param maxComplexity Configured maximum cognitive complexity threshold.
     * @param maxLength Configured maximum code line length.
     * @param showAll When true, includes non-violating functions in the complexity section.
     * @return Indented JSON payload.
     * @see LintSummary
     */
    fun formatCombinedJson(
        summary: LintSummary,
        maxComplexity: Int,
        maxLength: Int,
        showAll: Boolean
    ): String {
        val complexityViolations = summary.complexityReports.filter { it.complexity > maxComplexity }
        val shownFunctions = if (showAll)
            summary.complexityReports
        else
            complexityViolations
        val lineLengthFiles = summary.lineLengthViolations
            .mapTo(HashSet(), LineLengthViolation::path)
            .size
        val unusedImportFiles = summary.unusedImports
            .mapTo(HashSet(), UnusedImportViolation::path)
            .size
        val unusedFunctionFiles = summary.unusedFunctions
            .mapTo(HashSet(), UnusedFunctionViolation::path)
            .size
        val kdocFiles = summary.kdocViolations
            .mapTo(HashSet(), KDocViolation::path)
            .size
        val constantOrderFiles = summary.constantOrderViolations
            .mapTo(HashSet(), ConstantOrderViolation::path)
            .size

        val builder = StringBuilder()
        builder.append("{\n")
        builder.append("  \"analyzedFiles\": ${summary.analyzedFiles},\n")
        builder.append("  \"durationMillis\": ${summary.durationMillis},\n")
        builder.append("  \"complexity\": {\n")
        builder.append("    \"maxComplexity\": $maxComplexity,\n")
        builder.append("    \"totalFunctions\": ${summary.complexityReports.size},\n")
        builder.append("    \"violationCount\": ${complexityViolations.size},\n")
        builder.append("    \"functions\": [")
        appendFunctionsJson(builder, shownFunctions, maxComplexity, "    ")
        builder.append("]\n  },\n")
        builder.append("  \"lineLength\": {\n")
        builder.append("    \"maxLength\": $maxLength,\n")
        builder.append("    \"violationCount\": ${summary.lineLengthViolations.size},\n")
        builder.append("    \"fileCount\": $lineLengthFiles,\n")
        builder.append("    \"violations\": [")
        appendLineLengthViolationsJson(builder, summary.lineLengthViolations, "    ")
        builder.append("]\n  },\n")
        builder.append("  \"unusedImports\": {\n")
        builder.append("    \"violationCount\": ${summary.unusedImports.size},\n")
        builder.append("    \"fileCount\": $unusedImportFiles,\n")
        builder.append("    \"violations\": [")
        appendUnusedImportsJson(builder, summary.unusedImports, "    ")
        builder.append("]\n  },\n")
        builder.append("  \"unusedFunctions\": {\n")
        builder.append("    \"violationCount\": ${summary.unusedFunctions.size},\n")
        builder.append("    \"fileCount\": $unusedFunctionFiles,\n")
        builder.append("    \"violations\": [")
        appendUnusedFunctionsJson(builder, summary.unusedFunctions, "    ")
        builder.append("]\n  },\n")
        builder.append("  \"kdoc\": {\n")
        builder.append("    \"violationCount\": ${summary.kdocViolations.size},\n")
        builder.append("    \"fileCount\": $kdocFiles,\n")
        builder.append("    \"violations\": [")
        appendKDocViolationsJson(builder, summary.kdocViolations, "    ")
        builder.append("]\n  },\n")
        builder.append("  \"constantOrder\": {\n")
        builder.append("    \"violationCount\": ${summary.constantOrderViolations.size},\n")
        builder.append("    \"fileCount\": $constantOrderFiles,\n")
        builder.append("    \"violations\": [")
        appendConstantOrderViolationsJson(builder, summary.constantOrderViolations, "    ")
        builder.append("]\n  }\n}")
        return builder.toString()
    }

    private fun appendExplainLines(builder: StringBuilder, report: FunctionReport) {
        for (increment in report.increments) {
            val penalty = if (increment.nesting > 0)
                " (+${increment.base} + ${increment.nesting} nesting)"
            else
                " (+${increment.base})"
            builder.append("    L${increment.line}: +${increment.total} ${increment.reason}$penalty\n")
        }
    }

    private fun appendLineLengthCounts(
        builder: StringBuilder,
        violations: List<LineLengthViolation>
    ) {
        val counts = LinkedHashMap<String, Int>()
        for (violation in violations)
            counts[violation.path] = (counts[violation.path] ?: 0) + 1

        val sorted = counts.entries.sortedWith(
            compareByDescending<Map.Entry<String, Int>> { it.value }
                .thenBy { it.key }
        )
        for ((path, count) in sorted)
            builder.append("%4d  %s\n".format(count, path))
    }

    private fun appendFunctionsJson(
        builder: StringBuilder,
        functions: List<FunctionReport>,
        maxComplexity: Int,
        indent: String
    ) {
        if (functions.isEmpty())
            return

        val itemIndent = "$indent  "
        val fieldIndent = "$indent    "
        builder.append('\n')
        functions.forEachIndexed { index, report ->
            val exceeds = report.complexity > maxComplexity
            builder.append("$itemIndent{\n")
            builder.append("$fieldIndent\"path\": ${jsonString(report.path)},\n")
            builder.append("$fieldIndent\"name\": ${jsonString(report.name)},\n")
            builder.append("$fieldIndent\"line\": ${report.line},\n")
            builder.append("$fieldIndent\"complexity\": ${report.complexity},\n")
            builder.append("$fieldIndent\"exceedsLimit\": $exceeds,\n")
            builder.append("$fieldIndent\"increments\": [")
            appendIncrementsJson(builder, report.increments, fieldIndent)
            builder.append("]\n$itemIndent}")
            if (index < functions.lastIndex)
                builder.append(',')
            builder.append('\n')
        }
        builder.append(indent)
    }

    private fun appendIncrementsJson(
        builder: StringBuilder,
        increments: List<Increment>,
        indent: String
    ) {
        if (increments.isEmpty())
            return

        val itemIndent = "$indent  "
        val fieldIndent = "$indent    "
        builder.append('\n')
        increments.forEachIndexed { index, increment ->
            builder.append("$itemIndent{\n")
            builder.append("$fieldIndent\"line\": ${increment.line},\n")
            builder.append("$fieldIndent\"reason\": ${jsonString(increment.reason)},\n")
            builder.append("$fieldIndent\"base\": ${increment.base},\n")
            builder.append("$fieldIndent\"nesting\": ${increment.nesting},\n")
            builder.append("$fieldIndent\"total\": ${increment.total}\n")
            builder.append("$itemIndent}")
            if (index < increments.lastIndex)
                builder.append(',')
            builder.append('\n')
        }
        builder.append(indent)
    }

    private fun appendLineLengthViolationsJson(
        builder: StringBuilder,
        violations: List<LineLengthViolation>,
        indent: String
    ) {
        if (violations.isEmpty())
            return

        val itemIndent = "$indent  "
        val fieldIndent = "$indent    "
        builder.append('\n')
        violations.forEachIndexed { index, violation ->
            builder.append("$itemIndent{\n")
            builder.append("$fieldIndent\"path\": ${jsonString(violation.path)},\n")
            builder.append("$fieldIndent\"line\": ${violation.line},\n")
            builder.append("$fieldIndent\"length\": ${violation.length},\n")
            builder.append("$fieldIndent\"content\": ${jsonString(violation.content)}\n")
            builder.append("$itemIndent}")
            if (index < violations.lastIndex)
                builder.append(',')
            builder.append('\n')
        }
        builder.append(indent)
    }

    private fun appendUnusedImportsJson(
        builder: StringBuilder,
        violations: List<UnusedImportViolation>,
        indent: String
    ) {
        if (violations.isEmpty())
            return

        val itemIndent = "$indent  "
        val fieldIndent = "$indent    "
        builder.append('\n')
        violations.forEachIndexed { index, violation ->
            builder.append("$itemIndent{\n")
            builder.append("$fieldIndent\"path\": ${jsonString(violation.path)},\n")
            builder.append("$fieldIndent\"line\": ${violation.line},\n")
            builder.append("$fieldIndent\"importPath\": ${jsonString(violation.importPath)}\n")
            builder.append("$itemIndent}")
            if (index < violations.lastIndex)
                builder.append(',')
            builder.append('\n')
        }
        builder.append(indent)
    }

    private fun appendUnusedFunctionsJson(
        builder: StringBuilder,
        violations: List<UnusedFunctionViolation>,
        indent: String
    ) {
        if (violations.isEmpty())
            return

        val itemIndent = "$indent  "
        val fieldIndent = "$indent    "
        builder.append('\n')
        violations.forEachIndexed { index, violation ->
            builder.append("$itemIndent{\n")
            builder.append("$fieldIndent\"path\": ${jsonString(violation.path)},\n")
            builder.append("$fieldIndent\"name\": ${jsonString(violation.name)},\n")
            builder.append("$fieldIndent\"line\": ${violation.line},\n")
            builder.append("$fieldIndent\"visibility\": ${jsonString(violation.visibility)}\n")
            builder.append("$itemIndent}")
            if (index < violations.lastIndex)
                builder.append(',')
            builder.append('\n')
        }
        builder.append(indent)
    }

    private fun appendKDocViolationsJson(
        builder: StringBuilder,
        violations: List<KDocViolation>,
        indent: String
    ) {
        if (violations.isEmpty())
            return

        val itemIndent = "$indent  "
        val fieldIndent = "$indent    "
        builder.append('\n')
        violations.forEachIndexed { index, violation ->
            val missingJson = violation.missing.joinToString(", ", transform = ::jsonString)
            builder.append("$itemIndent{\n")
            builder.append("$fieldIndent\"path\": ${jsonString(violation.path)},\n")
            builder.append("$fieldIndent\"name\": ${jsonString(violation.name)},\n")
            builder.append("$fieldIndent\"line\": ${violation.line},\n")
            builder.append("$fieldIndent\"missing\": [$missingJson]\n")
            builder.append("$itemIndent}")
            if (index < violations.lastIndex)
                builder.append(',')
            builder.append('\n')
        }
        builder.append(indent)
    }

    private fun appendConstantOrderViolationsJson(
        builder: StringBuilder,
        violations: List<ConstantOrderViolation>,
        indent: String
    ) {
        if (violations.isEmpty())
            return

        val itemIndent = "$indent  "
        val fieldIndent = "$indent    "
        builder.append('\n')
        violations.forEachIndexed { index, violation ->
            builder.append("$itemIndent{\n")
            builder.append("$fieldIndent\"path\": ${jsonString(violation.path)},\n")
            builder.append("$fieldIndent\"container\": ${jsonString(violation.containerName)},\n")
            builder.append("$fieldIndent\"member\": ${jsonString(violation.memberName)},\n")
            builder.append("$fieldIndent\"line\": ${violation.line}\n")
            builder.append("$itemIndent}")
            if (index < violations.lastIndex)
                builder.append(',')
            builder.append('\n')
        }
        builder.append(indent)
    }

    private fun jsonString(value: String): String {
        val builder = StringBuilder(value.length + 2)
        builder.append('"')
        for (character in value)
            appendEscapedJsonChar(builder, character)
        builder.append('"')
        return builder.toString()
    }

    private fun appendEscapedJsonChar(builder: StringBuilder, character: Char) {
        when (character) {
            '"' -> builder.append("\\\"")
            '\\' -> builder.append("\\\\")
            '\b' -> builder.append("\\b")
            '\u000C' -> builder.append("\\f")
            '\n' -> builder.append("\\n")
            '\r' -> builder.append("\\r")
            '\t' -> builder.append("\\t")
            else -> appendControlOrLiteral(builder, character)
        }
    }

    private fun appendControlOrLiteral(builder: StringBuilder, character: Char) {
        if (character < ' ')
            builder.append("\\u%04x".format(character.code))
        else
            builder.append(character)
    }
}
