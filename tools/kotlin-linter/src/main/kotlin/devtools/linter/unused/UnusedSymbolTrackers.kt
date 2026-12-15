package devtools.linter.unused

import devtools.linter.UnusedFunctionViolation
import devtools.linter.UnusedImportViolation
import devtools.linter.complexity.KotlinTokenStream

internal data class DeclaredFunction(
    val path: String,
    val qualifiedName: String,
    val simpleName: String,
    val line: Int,
    val visibility: String,
    val isPrivate: Boolean
)

internal class UnusedImportTracker(private val displayPath: String) {
    private data class ImportEntry(
        val line: Int,
        val importPath: String,
        val simpleName: String,
        var used: Boolean = false
    )

    companion object {
        private val KOTLIN_OPERATOR_CONVENTIONS: Set<String> = setOf(
            "getValue",
            "setValue",
            "provideDelegate",
            "plus",
            "minus",
            "times",
            "div",
            "rem",
            "plusAssign",
            "minusAssign",
            "timesAssign",
            "divAssign",
            "remAssign",
            "unaryPlus",
            "unaryMinus",
            "not",
            "inc",
            "dec",
            "get",
            "set",
            "contains",
            "invoke",
            "iterator",
            "next",
            "hasNext",
            "compareTo",
            "rangeTo",
            "rangeUntil",
            "component1",
            "component2",
            "component3",
            "component4",
            "component5",
            "component6",
            "component7",
            "component8",
            "component9",
            "component10"
        )
    }

    private var entries: ArrayList<ImportEntry>? = null
    private var unusedLengthMask: Long = 0L
    private var remainingUnused: Int = 0

    val hasPendingUnused: Boolean
        get() =
            remainingUnused > 0

    /**
     * Registers a single non-wildcard import declaration for usage tracking.
     *
     * @param line One-based line number of the `import` keyword.
     * @param importPath Full dot-separated import path (plus alias if present).
     * @param simpleName Simple identifier name brought into scope (or alias).
     * @return Unit once the import has been registered.
     * @see UnusedImportViolation
     */
    fun addImport(line: Int, importPath: String, simpleName: String) {
        if (simpleName.isEmpty() || simpleName in KOTLIN_OPERATOR_CONVENTIONS)
            return

        val list = entries ?: ArrayList<ImportEntry>(8).also { entries = it }
        val duplicate = list.any { it.simpleName == simpleName }
        list.add(ImportEntry(line, importPath, simpleName, used = false))
        if (duplicate)
            return

        remainingUnused++
        unusedLengthMask = unusedLengthMask or lengthBit(simpleName.length)
    }

    /**
     * Marks any pending import matching the current token text as used without allocating a [String].
     *
     * @param tokens Token stream positioned on an identifier token.
     * @return Unit after updating usage flags if matched.
     * @see KotlinTokenStream
     */
    fun markUsedFromToken(tokens: KotlinTokenStream) {
        if (remainingUnused <= 0)
            return
        val list = entries ?: return

        val len = tokens.currentTextLength
        if ((unusedLengthMask and lengthBit(len)) == 0L)
            return

        var markedAny = false
        for (entry in list) {
            if (!entry.used && entry.simpleName.length == len && tokens.textEquals(entry.simpleName)) {
                entry.used = true
                remainingUnused--
                markedAny = true
                break
            }
        }
        if (markedAny && remainingUnused > 0)
            recomputeLengthMask(list)
    }

    /**
     * Marks any pending import matching `buffer[start until start + length]` as used (for
     * string templates `$ident` and KDoc `[Ident]` / `@see Ident` references).
     *
     * @param buffer Character array containing the referenced identifier.
     * @param start Inclusive start index in [buffer].
     * @param length Character count of the referenced identifier.
     * @return Unit after updating usage flags if matched.
     * @see UnusedImportTracker
     */
    fun markUsedFromChars(buffer: CharArray, start: Int, length: Int) {
        if (remainingUnused <= 0)
            return
        val list = entries ?: return
        if ((unusedLengthMask and lengthBit(length)) == 0L)
            return

        var markedAny = false
        for (entry in list) {
            if (!entry.used && matchesChars(entry.simpleName, buffer, start, length)) {
                entry.used = true
                remainingUnused--
                markedAny = true
                break
            }
        }
        if (markedAny && remainingUnused > 0)
            recomputeLengthMask(list)
    }

    /**
     * Produces all unused (and duplicate) import violations recorded in this file.
     *
     * @return Ordered list of [UnusedImportViolation] entries.
     * @see UnusedImportViolation
     */
    fun finish(): List<UnusedImportViolation> {
        val list = entries ?: return emptyList()
        var result: ArrayList<UnusedImportViolation>? = null
        for (entry in list) {
            if (!entry.used) {
                val target = result ?: ArrayList<UnusedImportViolation>(4).also { result = it }
                target.add(UnusedImportViolation(displayPath, entry.line, entry.importPath))
            }
        }
        return result ?: emptyList()
    }

    private fun recomputeLengthMask(list: ArrayList<ImportEntry>) {
        var mask = 0L
        for (entry in list) {
            if (!entry.used)
                mask = mask or lengthBit(entry.simpleName.length)
        }
        unusedLengthMask = mask
    }

    private fun matchesChars(expected: String, buffer: CharArray, start: Int, length: Int): Boolean {
        if (expected.length != length)
            return false
        for (index in 0 until length) {
            if (expected[index] != buffer[start + index])
                return false
        }
        return true
    }

    private fun lengthBit(length: Int): Long =
        1L shl (length and 63)
}

internal class FunctionUsageTracker {
    private var privateDeclarations: ArrayList<DeclaredFunction>? = null
    private var sharedDeclarations: ArrayList<DeclaredFunction>? = null
    private var calledNames: HashSet<String>? = null

    /**
     * Records a declared function candidate for unused-function verification.
     *
     * @param declaration Metadata describing the declared function.
     * @return Unit once the declaration has been recorded.
     * @see DeclaredFunction
     */
    fun addDeclaration(declaration: DeclaredFunction) {
        if (declaration.isPrivate) {
            val target = privateDeclarations
                ?: ArrayList<DeclaredFunction>(4).also { privateDeclarations = it }
            target.add(declaration)
        } else {
            val target = sharedDeclarations
                ?: ArrayList<DeclaredFunction>(4).also { sharedDeclarations = it }
            target.add(declaration)
        }
    }

    /**
     * Records a function call, infix call, or callable-reference identifier observed in code.
     *
     * @param name Simple identifier name being invoked or referenced.
     * @return Unit once recorded.
     * @see FunctionUsageTracker
     */
    fun recordCall(name: String) {
        if (name.isEmpty())
            return
        val target = calledNames ?: HashSet<String>(16).also { calledNames = it }
        target.add(name)
    }

    /**
     * Resolves file-local unused `private` functions immediately within the declaring file.
     *
     * @return Ordered list of unused private [UnusedFunctionViolation] entries.
     * @see UnusedFunctionViolation
     */
    fun findUnusedPrivateFunctions(): List<UnusedFunctionViolation> {
        val privates = privateDeclarations ?: return emptyList()
        val calls = calledNames
        var unused: ArrayList<UnusedFunctionViolation>? = null
        for (decl in privates) {
            if (calls == null || decl.simpleName !in calls) {
                val target = unused ?: ArrayList<UnusedFunctionViolation>(4).also { unused = it }
                target.add(
                    UnusedFunctionViolation(
                        path = decl.path,
                        name = decl.qualifiedName,
                        line = decl.line,
                        visibility = decl.visibility
                    )
                )
            }
        }
        return unused ?: emptyList()
    }

    /**
     * Returns all non-private function declarations discovered in this file for cross-file resolution.
     *
     * @return List of non-private [DeclaredFunction] candidates.
     * @see DeclaredFunction
     */
    fun nonPrivateDeclarations(): List<DeclaredFunction> =
        sharedDeclarations ?: emptyList()

    /**
     * Returns all callable names referenced from this file for cross-file resolution.
     *
     * @return Set of called or referenced function names.
     * @see FunctionUsageTracker
     */
    fun referencedCallNames(): Set<String> =
        calledNames ?: emptySet()
}
