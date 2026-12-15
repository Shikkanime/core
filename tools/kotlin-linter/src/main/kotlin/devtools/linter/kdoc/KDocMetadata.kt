package devtools.linter.kdoc

import devtools.linter.KDocViolation

internal data class KDocOptions(
    val enabled: Boolean = true,
    val includePrivate: Boolean = true,
    val requireReturn: Boolean = true,
    val requireSee: Boolean = true
)

internal class KDocBuffer {
    companion object {
        private const val MAX_LINE_CAPTURE: Int = 256
        val MISSING_KDOC: List<String> = listOf("missing KDoc")
    }

    private val lineScratch = StringBuilder(128)
    private val documentedParams = ArrayList<String>(8)
    private var seenAnyTag: Boolean = false

    var present: Boolean = false
        private set

    var attachedTokenIndex: Int = -1
        private set

    var hasSummary: Boolean = false
        private set

    var hasReturn: Boolean = false
        private set

    var hasSee: Boolean = false
        private set

    /**
     * Resets the buffer between files when reused via a thread-local pool.
     *
     * @return Unit once the buffer is ready for a new file.
     * @see KDocBuffer
     */
    fun resetForNewFile() {
        present = false
        attachedTokenIndex = -1
        hasSummary = false
        hasReturn = false
        hasSee = false
        seenAnyTag = false
        documentedParams.clear()
        lineScratch.setLength(0)
    }

    /**
     * Resets the buffer before streaming a new KDoc block comment attached to [tokenIndex].
     *
     * @param tokenIndex Monotonic index of the token immediately following this KDoc comment.
     * @return Unit once all previous KDoc metadata has been cleared.
     * @see KDocBuffer
     */
    fun beginKDoc(tokenIndex: Int) {
        present = true
        attachedTokenIndex = tokenIndex
        hasSummary = false
        hasReturn = false
        hasSee = false
        seenAnyTag = false
        documentedParams.clear()
        lineScratch.setLength(0)
    }

    /**
     * Checks whether a KDoc block comment immediately precedes the declaration at [tokenIndex].
     *
     * @param tokenIndex Monotonic index of the first token of a declaration.
     * @return True when the last captured KDoc belongs to [tokenIndex].
     * @see beginKDoc
     */
    fun isAttachedTo(tokenIndex: Int): Boolean =
        present && attachedTokenIndex == tokenIndex

    /**
     * Appends one character belonging to the current KDoc line.
     *
     * @param ch Character inside the `/** ... */` block.
     * @return Unit once appended.
     * @see flushLine
     */
    fun appendChar(ch: Char) {
        if (lineScratch.length < MAX_LINE_CAPTURE)
            lineScratch.append(ch)
    }

    /**
     * Inspects the accumulated KDoc line for summary text or `@param` / `@return` / `@see` tags.
     *
     * @return Unit once the line buffer has been processed and reset.
     * @see validate
     */
    fun flushLine() {
        if (lineScratch.isEmpty())
            return
        inspectAccumulatedLine()
        lineScratch.setLength(0)
    }

    /**
     * Validates that the captured KDoc satisfies all completeness rules for a function signature.
     *
     * @param path Display path of the source file.
     * @param qualifiedName Qualified function name for reporting.
     * @param line One-based line number of the `fun` keyword.
     * @param parameterNames Parameter names declared in the function signature.
     * @param options Active KDoc rule options.
     * @return [KDocViolation] describing missing sections, or null when the KDoc is complete.
     * @see KDocViolation
     */
    fun validate(
        path: String,
        qualifiedName: String,
        line: Int,
        parameterNames: List<String>,
        options: KDocOptions
    ): KDocViolation? {
        var missing: ArrayList<String>? = null
        if (!hasSummary)
            missing = appendMissing(missing, "missing summary")
        for (paramName in parameterNames) {
            if (paramName !in documentedParams)
                missing = appendMissing(missing, "missing @param $paramName")
        }
        if (options.requireReturn && !hasReturn)
            missing = appendMissing(missing, "missing @return")
        if (options.requireSee && !hasSee)
            missing = appendMissing(missing, "missing @see")

        return if (missing == null)
            null
        else
            KDocViolation(path, qualifiedName, line, missing)
    }

    private fun appendMissing(existing: ArrayList<String>?, message: String): ArrayList<String> {
        val list = existing ?: ArrayList(4)
        list.add(message)
        return list
    }

    private fun inspectAccumulatedLine() {
        val start = skipDecorators(lineScratch)
        val end = trimTrailingWhitespace(lineScratch, start)
        if (start >= end)
            return

        if (lineScratch[start] == '@') {
            seenAnyTag = true
            parseTag(start + 1, end)
            return
        }
        if (!seenAnyTag)
            hasSummary = true
    }

    private fun parseTag(tagStart: Int, end: Int) {
        var tagEnd = tagStart
        while (tagEnd < end && !lineScratch[tagEnd].isWhitespace())
            tagEnd++
        val tagLen = tagEnd - tagStart

        when {
            tagLen == 5 && matchesAt(tagStart, "param") -> captureParamName(tagEnd, end)
            tagLen == 6 && matchesAt(tagStart, "return") -> hasReturn = true
            tagLen == 3 && matchesAt(tagStart, "see") -> hasSee = true
        }
    }

    private fun captureParamName(afterTag: Int, end: Int) {
        var index = afterTag
        while (index < end && lineScratch[index].isWhitespace())
            index++
        if (index < end && lineScratch[index] == '[')
            index++
        val nameStart = index
        while (index < end && isParamNameChar(lineScratch[index]))
            index++
        if (index > nameStart)
            documentedParams.add(lineScratch.substring(nameStart, index))
    }

    private fun skipDecorators(text: StringBuilder): Int {
        var index = 0
        val len = text.length
        while (index < len && text[index].isWhitespace())
            index++
        while (index < len && text[index] == '*')
            index++
        while (index < len && text[index].isWhitespace())
            index++
        return index
    }

    private fun trimTrailingWhitespace(text: StringBuilder, start: Int): Int {
        var end = text.length
        while (end > start && text[end - 1].isWhitespace())
            end--
        return end
    }

    private fun matchesAt(offset: Int, expected: String): Boolean {
        for (i in expected.indices) {
            if (lineScratch[offset + i] != expected[i])
                return false
        }
        return true
    }

    private fun isParamNameChar(ch: Char): Boolean =
        ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '_'
}
