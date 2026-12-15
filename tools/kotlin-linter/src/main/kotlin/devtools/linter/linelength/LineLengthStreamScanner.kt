package devtools.linter.linelength

import devtools.linter.LineLengthViolation

internal class LineLengthStreamScanner(
    private val displayPath: String,
    private val maxLength: Int
) {
    companion object {
        private val REUSABLE_PENDING_LINE: ThreadLocal<StringBuilder> = ThreadLocal.withInitial {
            StringBuilder(256)
        }
    }

    private var collected: ArrayList<LineLengthViolation>? = null
    private val pendingLine: StringBuilder = REUSABLE_PENDING_LINE.get().also { it.setLength(0) }
    private var inBlockComment: Boolean = false
    private var lineNumber: Int = 1
    private var skipLeadingLineFeed: Boolean = false

    /**
     * Feeds the next buffered chunk `buffer[offset until offset + count]` and evaluates completed lines.
     *
     * @param buffer Character buffer containing freshly read source data.
     * @param offset Inclusive starting index inside [buffer].
     * @param count Number of valid characters starting at [offset].
     * @return Unit once all characters in the slice have been processed.
     * @see LineLengthRule
     */
    fun feed(buffer: CharArray, offset: Int, count: Int) {
        if (count <= 0)
            return

        val limit = offset + count
        var cursor = offset + consumePendingLineFeed(buffer, offset)
        while (cursor < limit) {
            val lineEnd = findLineBreak(buffer, cursor, limit)
            if (lineEnd == limit) {
                pendingLine.append(buffer, cursor, limit - cursor)
                return
            }

            emitLine(buffer, cursor, lineEnd)
            cursor = advancePastLineBreak(buffer, lineEnd, limit)
        }
    }

    /**
     * Convenience overload feeding `buffer[0 until count]`.
     *
     * @param buffer Character buffer containing freshly read source data.
     * @param count Number of valid characters in [buffer].
     * @return Unit once all characters have been processed.
     * @see LineLengthStreamScanner
     */
    fun feed(buffer: CharArray, count: Int) {
        feed(buffer, offset = 0, count = count)
    }

    /**
     * Flushes any trailing line not terminated by a newline character at EOF.
     *
     * @return Final ordered list of [LineLengthViolation] entries collected across the stream.
     * @see LineLengthViolation
     */
    fun finish(): List<LineLengthViolation> {
        if (pendingLine.isNotEmpty()) {
            inspectLine(pendingLine, 0, pendingLine.length)
            pendingLine.setLength(0)
        }
        return collected ?: emptyList()
    }

    private fun consumePendingLineFeed(buffer: CharArray, offset: Int): Int {
        if (!skipLeadingLineFeed)
            return 0
        skipLeadingLineFeed = false
        return if (buffer[offset] == '\n')
            1
        else
            0
    }

    private fun findLineBreak(buffer: CharArray, start: Int, count: Int): Int {
        var index = start
        while (index < count && buffer[index] != '\n' && buffer[index] != '\r')
            index++
        return index
    }

    private fun advancePastLineBreak(buffer: CharArray, breakIndex: Int, count: Int): Int {
        if (buffer[breakIndex] != '\r')
            return breakIndex + 1

        if (breakIndex + 1 < count) {
            return if (buffer[breakIndex + 1] == '\n')
                breakIndex + 2
            else
                breakIndex + 1
        }
        skipLeadingLineFeed = true
        return count
    }

    private fun emitLine(buffer: CharArray, start: Int, end: Int) {
        if (pendingLine.isEmpty()) {
            inspectCharArrayLine(buffer, start, end)
        } else {
            pendingLine.append(buffer, start, end - start)
            inspectLine(pendingLine, 0, pendingLine.length)
            pendingLine.setLength(0)
        }
        lineNumber++
    }

    private fun inspectCharArrayLine(buffer: CharArray, rawStart: Int, rawEnd: Int) {
        val state = LineLengthRule.inspectCharRange(
            buffer = buffer,
            rawStart = rawStart,
            rawEnd = rawEnd,
            currentlyInBlockComment = inBlockComment
        )
        inBlockComment = state.inBlockComment
        val codeLength = state.codeEnd - state.codeStart
        if (codeLength > maxLength) {
            recordViolation(
                LineLengthViolation(
                    path = displayPath,
                    line = lineNumber,
                    length = codeLength,
                    content = String(buffer, state.codeStart, codeLength)
                )
            )
        }
    }

    private fun inspectLine(source: CharSequence, rawStart: Int, rawEnd: Int) {
        val state = LineLengthRule.inspectSequenceRange(
            source = source,
            rawStart = rawStart,
            rawEnd = rawEnd,
            currentlyInBlockComment = inBlockComment
        )
        inBlockComment = state.inBlockComment
        val codeLength = state.codeEnd - state.codeStart
        if (codeLength > maxLength) {
            recordViolation(
                LineLengthViolation(
                    path = displayPath,
                    line = lineNumber,
                    length = codeLength,
                    content = source.subSequence(state.codeStart, state.codeEnd).toString()
                )
            )
        }
    }

    private fun recordViolation(violation: LineLengthViolation) {
        val target = collected ?: ArrayList<LineLengthViolation>(4).also { collected = it }
        target.add(violation)
    }
}
