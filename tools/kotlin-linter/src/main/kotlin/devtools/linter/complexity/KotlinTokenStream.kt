package devtools.linter.complexity

import devtools.linter.kdoc.KDocBuffer
import devtools.linter.unused.UnusedImportTracker
import java.io.Reader

internal enum class TokenKind {
    EOF,
    IDENTIFIER,
    KW_PACKAGE,
    KW_IMPORT,
    KW_AS,
    KW_CLASS,
    KW_INTERFACE,
    KW_OBJECT,
    KW_ENUM,
    KW_COMPANION,
    KW_FUN,
    KW_VAL,
    KW_VAR,
    KW_CONSTRUCTOR,
    KW_INIT,
    KW_IF,
    KW_ELSE,
    KW_WHEN,
    KW_FOR,
    KW_WHILE,
    KW_DO,
    KW_TRY,
    KW_CATCH,
    KW_FINALLY,
    KW_BREAK,
    KW_CONTINUE,
    KW_RETURN,
    KW_THROW,
    KW_THIS,
    KW_WHERE,
    KW_BY,
    KW_TYPEALIAS,
    LBRACE,
    RBRACE,
    LPAREN,
    RPAREN,
    LBRACKET,
    RBRACKET,
    LT,
    GT,
    SEMICOLON,
    COMMA,
    COLON,
    EQ,
    ARROW,
    ANDAND,
    OROR,
    DOT,
    SAFE_DOT,
    DOUBLE_COLON,
    AT,
    BANG,
    TEMPLATE_START,
    LITERAL,
    OPERATOR
}

internal class KotlinTokenStream(
    private val reader: Reader,
    private val onChunk: ((CharArray, Int, Int) -> Unit)? = null,
    private val importTracker: UnusedImportTracker? = null,
    val kdocBuffer: KDocBuffer? = null
) {
    companion object {
        private const val BUFFER_SIZE: Int = 16_384

        private val EMPTY_BOOLEANS: BooleanArray = BooleanArray(0)
        private val EMPTY_INTS: IntArray = IntArray(0)

        private val REUSABLE_BUFFER: ThreadLocal<CharArray> = ThreadLocal.withInitial {
            CharArray(BUFFER_SIZE)
        }

        private val REUSABLE_TEXT_BUILDER: ThreadLocal<StringBuilder> = ThreadLocal.withInitial {
            StringBuilder(64)
        }
    }

    private val buffer: CharArray = REUSABLE_BUFFER.get()
    private var bufferPos: Int = 0
    private var bufferLimit: Int = 0
    private var eofReached: Boolean = false

    private var currentLine: Int = 1
    private var templateDepth: Int = 0
    private var templateTripleQuoted: BooleanArray = EMPTY_BOOLEANS
    private var templateDollarCount: IntArray = EMPTY_INTS
    private var templateBraceDepth: IntArray = EMPTY_INTS
    private var pendingResumeString: Boolean = false
    private var pendingResumeTriple: Boolean = false
    private var pendingResumeDollars: Int = 1

    private val textBuilder: StringBuilder = REUSABLE_TEXT_BUILDER.get()
    private var inlineTextStart: Int = -1
    private var inlineTextLength: Int = 0
    private var materializedText: String? = ""

    var kind: TokenKind = TokenKind.EOF
        private set

    val text: String
        get() {
            val cached = materializedText
            if (cached != null)
                return cached
            val built = String(buffer, inlineTextStart, inlineTextLength)
            materializedText = built
            return built
        }

    val currentTextLength: Int
        get() =
            materializedText?.length ?: inlineTextLength

    var line: Int = 1
        private set

    var hadNewlineBefore: Boolean = false
        private set

    var hadSpaceBefore: Boolean = false
        private set

    var tokenIndex: Int = 0
        private set

    var recordIdentifierUsage: Boolean = true

    init {
        advance()
    }

    /**
     * Copies the current token's characters into [dest] without allocating a [String].
     *
     * @param dest Reusable destination buffer.
     * @return Number of characters copied, or `-1` if the token exceeds [dest].
     * @see KotlinTokenStream
     */
    fun copyCurrentText(dest: CharArray): Int {
        val cached = materializedText
        if (cached != null) {
            val len = cached.length
            if (len > dest.size)
                return -1
            cached.toCharArray(dest, 0, 0, len)
            return len
        }
        val len = inlineTextLength
        if (len > dest.size)
            return -1
        System.arraycopy(buffer, inlineTextStart, dest, 0, len)
        return len
    }

    /**
     * Checks whether the current token's text equals [expected] without allocating a [String].
     *
     * @param expected Target string to compare against the current token text.
     * @return True if the current token text matches [expected] exactly.
     * @see KotlinTokenStream
     */
    fun textEquals(expected: String): Boolean {
        val cached = materializedText
        if (cached != null)
            return cached == expected
        if (inlineTextLength != expected.length)
            return false
        return matches(buffer, inlineTextStart, expected)
    }

    /**
     * Advances the stream to the next non-trivia Kotlin token.
     *
     * @return The new current [TokenKind].
     * @see TokenKind
     */
    fun advance(): TokenKind {
        tokenIndex++
        hadNewlineBefore = false
        hadSpaceBefore = false

        if (pendingResumeString) {
            pendingResumeString = false
            line = currentLine
            scanStringBody(pendingResumeTriple, pendingResumeDollars)
            return kind
        }

        skipWhitespaceAndComments()

        val ch = peekChar()
        if (ch < 0) {
            setToken(TokenKind.EOF, "")
            line = currentLine
            return kind
        }

        line = currentLine
        if (ch == '}'.code && tryCloseTemplateExpression()) {
            setToken(TokenKind.RBRACE, "}")
            return kind
        }

        if (dispatchToken(ch.toChar())) {
            val tracker = importTracker
            if (tracker != null && tracker.hasPendingUnused && recordIdentifierUsage && kind == TokenKind.IDENTIFIER)
                tracker.markUsedFromToken(this)
            return kind
        }

        consumeChar()
        setToken(TokenKind.OPERATOR, "")
        return kind
    }

    private fun setToken(tokenKind: TokenKind, tokenText: String) {
        kind = tokenKind
        materializedText = tokenText
        inlineTextStart = -1
        inlineTextLength = 0
    }

    /**
     * Drains any remaining unread chunks from [reader] so [onChunk] observes the entire file.
     *
     * @return Unit once EOF has been reached.
     * @see KotlinTokenStream
     */
    fun drainRemaining() {
        while (!eofReached) {
            if (bufferPos < bufferLimit) {
                bufferPos = bufferLimit
            } else {
                refillBuffer()
            }
        }
    }

    private fun dispatchToken(ch: Char): Boolean {
        if (isIdentifierStart(ch)) {
            readIdentifierOrKeyword()
            return true
        }
        if (ch == '`') {
            readBacktickIdentifier()
            return true
        }
        if (ch == '"') {
            readStringLiteral(dollarCount = 1)
            return true
        }
        if (ch == '\'') {
            readCharLiteral()
            return true
        }
        if (ch == '$') {
            return readDollarOrMultiDollarString()
        }
        if (ch in '0'..'9') {
            readNumberLiteral()
            return true
        }
        return readPunctuationOrOperator(ch)
    }

    private fun skipWhitespaceAndComments() {
        while (true) {
            skipInlineWhitespace()
            val ch = peekChar()
            if (ch < 0 || !trySkipTriviaChar(ch))
                return
        }
    }

    private fun skipInlineWhitespace() {
        while (bufferPos < bufferLimit) {
            val ch = buffer[bufferPos]
            if (ch == ' ' || ch == '\t' || ch == '\u000C') {
                hadSpaceBefore = true
                bufferPos++
            } else if (ch == '\n') {
                hadNewlineBefore = true
                hadSpaceBefore = true
                bufferPos++
                currentLine++
            } else {
                return
            }
        }
    }

    private fun trySkipTriviaChar(ch: Int): Boolean {
        if (ch == ' '.code || ch == '\t'.code || ch == '\u000C'.code) {
            hadSpaceBefore = true
            consumeChar()
            return true
        }
        if (ch == '\n'.code || ch == '\r'.code) {
            skipNewlineTrivia(ch)
            return true
        }
        if (ch == '/'.code && trySkipComment()) {
            hadSpaceBefore = true
            return true
        }
        return false
    }

    private fun skipNewlineTrivia(ch: Int) {
        hadNewlineBefore = true
        hadSpaceBefore = true
        consumeChar()
        if (ch == '\r'.code && peekChar() == '\n'.code)
            consumeChar()
        currentLine++
    }

    private fun trySkipComment(): Boolean {
        val next = peekCharAt(1)
        if (next == '/'.code) {
            consumeChar()
            consumeChar()
            skipLineComment()
            return true
        }
        if (next == '*'.code) {
            consumeChar()
            consumeChar()
            val isKDoc = peekChar() == '*'.code && peekCharAt(1) != '/'.code
            skipNestedBlockComment(isKDoc)
            return true
        }
        return false
    }

    private fun skipLineComment() {
        while (true) {
            while (bufferPos < bufferLimit) {
                val ch = buffer[bufferPos]
                if (ch == '\n' || ch == '\r')
                    return
                bufferPos++
            }
            if (!refillBuffer())
                return
        }
    }

    private fun skipNestedBlockComment(isKDoc: Boolean) {
        val tracker = importTracker
        val trackKDocRefs = isKDoc && tracker != null && tracker.hasPendingUnused
        val captureKDoc = isKDoc && kdocBuffer != null
        if (captureKDoc) {
            consumeChar()
            kdocBuffer.beginKDoc(tokenIndex)
        }

        var depth = 1
        while (depth > 0) {
            val ch = consumeChar()
            if (ch < 0)
                break
            depth = stepBlockCommentChar(ch, depth, captureKDoc, trackKDocRefs)
        }
        if (captureKDoc)
            kdocBuffer.flushLine()
    }

    private fun stepBlockCommentChar(
        ch: Int,
        depth: Int,
        captureKDoc: Boolean,
        trackKDocRefs: Boolean
    ): Int {
        if (ch == '\n'.code || ch == '\r'.code) {
            handleCommentNewline(ch)
            if (captureKDoc)
                kdocBuffer?.flushLine()
            return depth
        }
        if (ch == '/'.code && peekChar() == '*'.code) {
            consumeChar()
            return depth + 1
        }
        if (ch == '*'.code && peekChar() == '/'.code) {
            consumeChar()
            return depth - 1
        }
        if (captureKDoc)
            kdocBuffer?.appendChar(ch.toChar())
        if (trackKDocRefs && (ch == '['.code || ch == '@'.code))
            scanKDocReference(ch, captureKDoc)
        return depth
    }

    private fun handleCommentNewline(ch: Int) {
        hadNewlineBefore = true
        if (ch == '\r'.code && peekChar() == '\n'.code)
            consumeChar()
        currentLine++
    }

    private fun scanKDocReference(trigger: Int, captureKDoc: Boolean) {
        if (trigger == '@'.code) {
            val tagStart = bufferPos
            if (bufferPos + 3 >= bufferLimit || !matches(buffer, tagStart, "see"))
                return
            advanceKDocChars(3, captureKDoc)
            skipKDocSpaces(captureKDoc)
            if (peekChar() == '['.code) {
                consumeChar()
                if (captureKDoc)
                    kdocBuffer?.appendChar('[')
            }
            emitAuxiliaryIdentifier(captureKDoc)
            return
        }
        emitAuxiliaryIdentifier(captureKDoc)
    }

    private fun advanceKDocChars(count: Int, captureKDoc: Boolean) {
        repeat(count) {
            val ch = consumeChar()
            if (captureKDoc && ch >= 0)
                kdocBuffer?.appendChar(ch.toChar())
        }
    }

    private fun skipKDocSpaces(captureKDoc: Boolean) {
        while (bufferPos < bufferLimit && (buffer[bufferPos] == ' ' || buffer[bufferPos] == '\t')) {
            val ch = buffer[bufferPos++]
            if (captureKDoc)
                kdocBuffer?.appendChar(ch)
        }
    }

    private fun emitAuxiliaryIdentifier(captureKDoc: Boolean) {
        val tracker = importTracker ?: return
        if (!tracker.hasPendingUnused)
            return
        val first = peekChar()
        if (first < 0 || !isIdentifierStart(first.toChar()))
            return
        val start = bufferPos
        while (bufferPos < bufferLimit && isIdentifierPart(buffer[bufferPos])) {
            val ch = buffer[bufferPos++]
            if (captureKDoc)
                kdocBuffer?.appendChar(ch)
        }
        if (bufferPos > start)
            tracker.markUsedFromChars(buffer, start, bufferPos - start)
    }

    private fun readIdentifierOrKeyword() {
        val fastStart = bufferPos
        while (bufferPos < bufferLimit && isIdentifierPart(buffer[bufferPos]))
            bufferPos++

        if (bufferPos < bufferLimit || eofReached) {
            emitInlineIdentifier(fastStart, bufferPos - fastStart)
            return
        }
        emitSpanningIdentifier(fastStart)
    }

    private fun emitInlineIdentifier(start: Int, length: Int) {
        val matched = classifyKeywordChars(buffer, start, length)
        kind = matched
        if (matched == TokenKind.IDENTIFIER || isSoftKeyword(matched)) {
            inlineTextStart = start
            inlineTextLength = length
            materializedText = null
        } else {
            inlineTextStart = -1
            inlineTextLength = 0
            materializedText = ""
        }
    }

    private fun emitSpanningIdentifier(fastStart: Int) {
        textBuilder.setLength(0)
        textBuilder.append(buffer, fastStart, bufferPos - fastStart)
        while (true) {
            val ch = peekChar()
            if (ch < 0 || !isIdentifierPart(ch.toChar()))
                break
            textBuilder.append(consumeChar().toChar())
        }
        val word = textBuilder.toString()
        val matched = classifyKeyword(word)
        val tokenText = if (matched == TokenKind.IDENTIFIER || isSoftKeyword(matched))
            word
        else
            ""
        setToken(matched, tokenText)
    }

    private fun isSoftKeyword(tokenKind: TokenKind): Boolean =
        tokenKind == TokenKind.KW_INIT ||
            tokenKind == TokenKind.KW_ENUM ||
            tokenKind == TokenKind.KW_COMPANION ||
            tokenKind == TokenKind.KW_CONSTRUCTOR ||
            tokenKind == TokenKind.KW_WHERE ||
            tokenKind == TokenKind.KW_BY

    private fun readBacktickIdentifier() {
        consumeChar()
        textBuilder.setLength(0)
        while (true) {
            val ch = consumeChar()
            if (ch < 0 || ch == '`'.code)
                break
            if (ch == '\n'.code)
                currentLine++
            textBuilder.append(ch.toChar())
        }
        setToken(TokenKind.IDENTIFIER, textBuilder.toString())
    }

    private fun readCharLiteral() {
        consumeChar()
        while (true) {
            val ch = consumeChar()
            if (ch < 0 || ch == '\''.code || ch == '\n'.code)
                break
            if (ch == '\\'.code)
                consumeChar()
        }
        setToken(TokenKind.LITERAL, "")
    }

    private fun readDollarOrMultiDollarString(): Boolean {
        var dollars = 0
        while (peekCharAt(dollars) == '$'.code)
            dollars++
        if (peekCharAt(dollars) != '"'.code) {
            consumeChar()
            setToken(TokenKind.OPERATOR, "")
            return true
        }
        repeat(dollars) { consumeChar() }
        readStringLiteral(dollarCount = dollars)
        return true
    }

    private fun readStringLiteral(dollarCount: Int) {
        val isTriple = peekCharAt(1) == '"'.code && peekCharAt(2) == '"'.code
        consumeChar()
        if (isTriple) {
            consumeChar()
            consumeChar()
        }
        scanStringBody(isTriple, dollarCount)
    }

    private fun scanStringBody(isTriple: Boolean, dollarCount: Int) {
        while (true) {
            val ch = peekChar()
            if (ch < 0) {
                finishLiteralToken()
                return
            }
            if (ch == '$'.code) {
                if (tryEnterTemplateExpression(isTriple, dollarCount)) {
                    setToken(TokenKind.TEMPLATE_START, "\${")
                    return
                }
                if (tryRecordSimpleTemplateIdentifier(dollarCount))
                    continue
            }
            if (stepStringChar(ch, isTriple))
                return
        }
    }

    private fun stepStringChar(ch: Int, isTriple: Boolean): Boolean {
        if (isTriple) {
            if (tryCloseTripleString()) {
                finishLiteralToken()
                return true
            }
            consumeNewlineAware()
            return false
        }
        if (ch == '"'.code) {
            consumeChar()
            finishLiteralToken()
            return true
        }
        if (ch == '\\'.code) {
            consumeChar()
            if (peekChar() >= 0)
                consumeNewlineAware()
            return false
        }
        consumeNewlineAware()
        return false
    }

    private fun finishLiteralToken() {
        setToken(TokenKind.LITERAL, "")
    }

    private fun tryEnterTemplateExpression(isTriple: Boolean, dollarCount: Int): Boolean {
        var matched = 0
        while (matched < dollarCount && peekCharAt(matched) == '$'.code)
            matched++
        if (matched != dollarCount || peekCharAt(dollarCount) != '{'.code)
            return false

        repeat(dollarCount + 1) { consumeChar() }
        pushTemplateFrame(isTriple, dollarCount)
        return true
    }

    private fun tryRecordSimpleTemplateIdentifier(dollarCount: Int): Boolean {
        val tracker = importTracker ?: return false
        if (!tracker.hasPendingUnused)
            return false
        var matched = 0
        while (matched < dollarCount && peekCharAt(matched) == '$'.code)
            matched++
        if (matched != dollarCount)
            return false

        val next = peekCharAt(dollarCount)
        if (next < 0 || !isIdentifierStart(next.toChar()))
            return false

        repeat(dollarCount) { consumeChar() }
        val start = bufferPos
        while (bufferPos < bufferLimit && isIdentifierPart(buffer[bufferPos]))
            bufferPos++
        if (bufferPos > start)
            tracker.markUsedFromChars(buffer, start, bufferPos - start)
        return true
    }

    private fun tryCloseTripleString(): Boolean {
        if (peekChar() != '"'.code || peekCharAt(1) != '"'.code || peekCharAt(2) != '"'.code)
            return false
        var quotes = 0
        while (peekChar() == '"'.code) {
            consumeChar()
            quotes++
        }
        return quotes >= 3
    }

    private fun tryCloseTemplateExpression(): Boolean {
        if (templateDepth == 0)
            return false

        val top = templateDepth - 1
        if (templateBraceDepth[top] > 0)
            return false

        consumeChar()
        pendingResumeTriple = templateTripleQuoted[top]
        pendingResumeDollars = templateDollarCount[top]
        pendingResumeString = true
        templateDepth--
        return true
    }

    private fun pushTemplateFrame(isTriple: Boolean, dollarCount: Int) {
        if (templateDepth == templateBraceDepth.size) {
            val newSize = if (templateBraceDepth.isEmpty())
                8
            else
                templateBraceDepth.size * 2
            templateTripleQuoted = templateTripleQuoted.copyOf(newSize)
            templateDollarCount = templateDollarCount.copyOf(newSize)
            templateBraceDepth = templateBraceDepth.copyOf(newSize)
        }
        templateTripleQuoted[templateDepth] = isTriple
        templateDollarCount[templateDepth] = dollarCount
        templateBraceDepth[templateDepth] = 0
        templateDepth++
    }

    private fun readNumberLiteral() {
        while (true) {
            val ch = peekChar()
            if (ch < 0)
                break
            val c = ch.toChar()
            if (c in '0'..'9' || c in 'a'..'z' || c in 'A'..'Z' || c == '_') {
                consumeChar()
            } else {
                break
            }
        }
        setToken(TokenKind.LITERAL, "")
    }

    private fun readPunctuationOrOperator(ch: Char): Boolean {
        return when (ch) {
            '{' -> emitBraceOpen()
            '}' -> emitBraceClose()
            '(' -> emitSingle(TokenKind.LPAREN)
            ')' -> emitSingle(TokenKind.RPAREN)
            '[' -> emitSingle(TokenKind.LBRACKET)
            ']' -> emitSingle(TokenKind.RBRACKET)
            ';' -> emitSingle(TokenKind.SEMICOLON)
            ',' -> emitSingle(TokenKind.COMMA)
            '@' -> emitSingle(TokenKind.AT)
            '<' -> emitRelational(TokenKind.LT)
            '>' -> emitRelational(TokenKind.GT)
            ':' -> emitColon()
            '=' -> emitEquals()
            '-' -> emitDash()
            '&' -> emitLogical('&', TokenKind.ANDAND)
            '|' -> emitLogical('|', TokenKind.OROR)
            '.' -> emitDot()
            '?' -> emitQuestion()
            '!' -> emitBang()
            else -> false
        }
    }

    private fun emitBraceOpen(): Boolean {
        consumeChar()
        if (templateDepth > 0)
            templateBraceDepth[templateDepth - 1]++
        setToken(TokenKind.LBRACE, "{")
        return true
    }

    private fun emitBraceClose(): Boolean {
        consumeChar()
        if (templateDepth > 0 && templateBraceDepth[templateDepth - 1] > 0)
            templateBraceDepth[templateDepth - 1]--
        setToken(TokenKind.RBRACE, "}")
        return true
    }

    private fun emitSingle(tokenKind: TokenKind): Boolean {
        consumeChar()
        setToken(tokenKind, "")
        return true
    }

    private fun emitRelational(singleKind: TokenKind): Boolean {
        consumeChar()
        if (peekChar() == '='.code) {
            consumeChar()
            setToken(TokenKind.OPERATOR, "")
            return true
        }
        setToken(singleKind, "")
        return true
    }

    private fun emitColon(): Boolean {
        consumeChar()
        val resolved = if (peekChar() == ':'.code) {
            consumeChar()
            TokenKind.DOUBLE_COLON
        } else {
            TokenKind.COLON
        }
        setToken(resolved, "")
        return true
    }

    private fun emitEquals(): Boolean {
        consumeChar()
        val resolved = if (peekChar() == '='.code) {
            consumeChar()
            if (peekChar() == '='.code)
                consumeChar()
            TokenKind.OPERATOR
        } else {
            TokenKind.EQ
        }
        setToken(resolved, "")
        return true
    }

    private fun emitDash(): Boolean {
        consumeChar()
        val resolved = if (peekChar() == '>'.code) {
            consumeChar()
            TokenKind.ARROW
        } else {
            TokenKind.OPERATOR
        }
        setToken(resolved, "")
        return true
    }

    private fun emitLogical(expected: Char, doubleKind: TokenKind): Boolean {
        consumeChar()
        val resolved = if (peekChar() == expected.code) {
            consumeChar()
            doubleKind
        } else {
            TokenKind.OPERATOR
        }
        setToken(resolved, "")
        return true
    }

    private fun emitDot(): Boolean {
        consumeChar()
        val resolved = if (peekChar() == '.'.code) {
            consumeChar()
            TokenKind.OPERATOR
        } else {
            TokenKind.DOT
        }
        setToken(resolved, "")
        return true
    }

    private fun emitQuestion(): Boolean {
        consumeChar()
        val resolved = if (peekChar() == '.'.code) {
            consumeChar()
            TokenKind.SAFE_DOT
        } else if (peekChar() == ':'.code) {
            consumeChar()
            TokenKind.OPERATOR
        } else {
            TokenKind.LITERAL
        }
        setToken(resolved, "")
        return true
    }

    private fun emitBang(): Boolean {
        consumeChar()
        val resolved = if (peekChar() == '='.code) {
            consumeChar()
            if (peekChar() == '='.code)
                consumeChar()
            TokenKind.OPERATOR
        } else if (peekChar() == '!'.code) {
            consumeChar()
            TokenKind.LITERAL
        } else {
            TokenKind.BANG
        }
        setToken(resolved, "")
        return true
    }

    private fun consumeNewlineAware() {
        val ch = consumeChar()
        if (ch == '\n'.code) {
            currentLine++
        } else if (ch == '\r'.code) {
            if (peekChar() == '\n'.code)
                consumeChar()
            currentLine++
        }
    }

    private fun peekChar(): Int {
        if (bufferPos >= bufferLimit && !refillBuffer())
            return -1
        return buffer[bufferPos].code
    }

    private fun peekCharAt(lookahead: Int): Int {
        ensureAvailable(lookahead + 1)
        val target = bufferPos + lookahead
        return if (target < bufferLimit)
            buffer[target].code
        else
            -1
    }

    private fun consumeChar(): Int {
        if (bufferPos >= bufferLimit && !refillBuffer())
            return -1
        return buffer[bufferPos++].code
    }

    private fun ensureAvailable(needed: Int) {
        if (bufferLimit - bufferPos >= needed || eofReached)
            return
        refillBuffer()
    }

    private fun refillBuffer(): Boolean {
        if (eofReached)
            return false

        val unread = bufferLimit - bufferPos
        if (unread > 0 && bufferPos > 0)
            System.arraycopy(buffer, bufferPos, buffer, 0, unread)
        bufferPos = 0
        bufferLimit = unread

        val space = buffer.size - bufferLimit
        if (space <= 0)
            return true

        val readCount = reader.read(buffer, bufferLimit, space)
        if (readCount <= 0) {
            eofReached = true
            return bufferLimit > 0
        }

        onChunk?.invoke(buffer, bufferLimit, readCount)
        bufferLimit += readCount
        return true
    }

    private fun isIdentifierStart(ch: Char): Boolean =
        ch in 'a'..'z' || ch in 'A'..'Z' || ch == '_' || (ch.code >= 128 && Character.isLetter(ch))

    private fun isIdentifierPart(ch: Char): Boolean =
        ch in 'a'..'z' ||
            ch in 'A'..'Z' ||
            ch in '0'..'9' ||
            ch == '_' ||
            (ch.code >= 128 && Character.isLetterOrDigit(ch))

    private fun classifyKeywordChars(buf: CharArray, start: Int, len: Int): TokenKind =
        when (len) {
            2 -> classifyLen2(buf, start)
            3 -> classifyLen3(buf, start)
            4 -> classifyLen4(buf, start)
            5 -> classifyLen5(buf, start)
            6 -> classifyLen6(buf, start)
            7 -> classifyLen7(buf, start)
            8 -> classifyLen8(buf, start)
            9 -> classifyLen9(buf, start)
            11 -> if (matches(buf, start, "constructor"))
                TokenKind.KW_CONSTRUCTOR
            else
                TokenKind.IDENTIFIER
            else -> TokenKind.IDENTIFIER
        }

    private fun classifyLen2(buf: CharArray, s: Int): TokenKind {
        val c0 = buf[s]
        val c1 = buf[s + 1]
        if (c0 == 'i' && c1 == 'f')
            return TokenKind.KW_IF
        if (c0 == 'd' && c1 == 'o')
            return TokenKind.KW_DO
        if (c0 == 'b' && c1 == 'y')
            return TokenKind.KW_BY
        if (c0 == 'a' && c1 == 's')
            return TokenKind.KW_AS
        return TokenKind.IDENTIFIER
    }

    private fun classifyLen3(buf: CharArray, s: Int): TokenKind =
        when (buf[s]) {
            'f' -> when {
                buf[s + 1] == 'u' && buf[s + 2] == 'n' -> TokenKind.KW_FUN
                buf[s + 1] == 'o' && buf[s + 2] == 'r' -> TokenKind.KW_FOR
                else -> TokenKind.IDENTIFIER
            }
            'v' -> when {
                buf[s + 1] == 'a' && buf[s + 2] == 'l' -> TokenKind.KW_VAL
                buf[s + 1] == 'a' && buf[s + 2] == 'r' -> TokenKind.KW_VAR
                else -> TokenKind.IDENTIFIER
            }
            't' -> if (buf[s + 1] == 'r' && buf[s + 2] == 'y')
                TokenKind.KW_TRY
            else
                TokenKind.IDENTIFIER
            else -> TokenKind.IDENTIFIER
        }

    private fun classifyLen4(buf: CharArray, s: Int): TokenKind =
        when (buf[s]) {
            'e' -> when {
                matches(buf, s, "else") -> TokenKind.KW_ELSE
                matches(buf, s, "enum") -> TokenKind.KW_ENUM
                else -> TokenKind.IDENTIFIER
            }
            'w' -> if (matches(buf, s, "when"))
                TokenKind.KW_WHEN
            else
                TokenKind.IDENTIFIER
            't' -> if (matches(buf, s, "this"))
                TokenKind.KW_THIS
            else
                TokenKind.IDENTIFIER
            'i' -> if (matches(buf, s, "init"))
                TokenKind.KW_INIT
            else
                TokenKind.IDENTIFIER
            else -> TokenKind.IDENTIFIER
        }

    private fun classifyLen5(buf: CharArray, s: Int): TokenKind =
        when (buf[s]) {
            'c' -> when {
                matches(buf, s, "class") -> TokenKind.KW_CLASS
                matches(buf, s, "catch") -> TokenKind.KW_CATCH
                else -> TokenKind.IDENTIFIER
            }
            'w' -> when {
                matches(buf, s, "while") -> TokenKind.KW_WHILE
                matches(buf, s, "where") -> TokenKind.KW_WHERE
                else -> TokenKind.IDENTIFIER
            }
            'b' -> if (matches(buf, s, "break"))
                TokenKind.KW_BREAK
            else
                TokenKind.IDENTIFIER
            't' -> if (matches(buf, s, "throw"))
                TokenKind.KW_THROW
            else
                TokenKind.IDENTIFIER
            else -> TokenKind.IDENTIFIER
        }

    private fun classifyLen6(buf: CharArray, s: Int): TokenKind =
        when (buf[s]) {
            'r' -> if (matches(buf, s, "return"))
                TokenKind.KW_RETURN
            else
                TokenKind.IDENTIFIER
            'o' -> if (matches(buf, s, "object"))
                TokenKind.KW_OBJECT
            else
                TokenKind.IDENTIFIER
            'i' -> if (matches(buf, s, "import"))
                TokenKind.KW_IMPORT
            else
                TokenKind.IDENTIFIER
            else -> TokenKind.IDENTIFIER
        }

    private fun classifyLen7(buf: CharArray, s: Int): TokenKind =
        when (buf[s]) {
            'f' -> if (matches(buf, s, "finally"))
                TokenKind.KW_FINALLY
            else
                TokenKind.IDENTIFIER
            'p' -> if (matches(buf, s, "package"))
                TokenKind.KW_PACKAGE
            else
                TokenKind.IDENTIFIER
            else -> TokenKind.IDENTIFIER
        }

    private fun classifyLen8(buf: CharArray, s: Int): TokenKind =
        if (matches(buf, s, "continue"))
            TokenKind.KW_CONTINUE
        else
            TokenKind.IDENTIFIER

    private fun classifyLen9(buf: CharArray, s: Int): TokenKind =
        when (buf[s]) {
            'i' -> if (matches(buf, s, "interface"))
                TokenKind.KW_INTERFACE
            else
                TokenKind.IDENTIFIER
            'c' -> if (matches(buf, s, "companion"))
                TokenKind.KW_COMPANION
            else
                TokenKind.IDENTIFIER
            't' -> if (matches(buf, s, "typealias"))
                TokenKind.KW_TYPEALIAS
            else
                TokenKind.IDENTIFIER
            else -> TokenKind.IDENTIFIER
        }

    private fun matches(buf: CharArray, start: Int, expected: String): Boolean {
        for (i in expected.indices) {
            if (buf[start + i] != expected[i])
                return false
        }
        return true
    }

    private fun classifyKeyword(word: String): TokenKind =
        when (word) {
            "package" -> TokenKind.KW_PACKAGE
            "import" -> TokenKind.KW_IMPORT
            "as" -> TokenKind.KW_AS
            "class" -> TokenKind.KW_CLASS
            "interface" -> TokenKind.KW_INTERFACE
            "object" -> TokenKind.KW_OBJECT
            "enum" -> TokenKind.KW_ENUM
            "companion" -> TokenKind.KW_COMPANION
            "fun" -> TokenKind.KW_FUN
            "val" -> TokenKind.KW_VAL
            "var" -> TokenKind.KW_VAR
            "constructor" -> TokenKind.KW_CONSTRUCTOR
            "init" -> TokenKind.KW_INIT
            "if" -> TokenKind.KW_IF
            "else" -> TokenKind.KW_ELSE
            "when" -> TokenKind.KW_WHEN
            "for" -> TokenKind.KW_FOR
            "while" -> TokenKind.KW_WHILE
            "do" -> TokenKind.KW_DO
            "try" -> TokenKind.KW_TRY
            "catch" -> TokenKind.KW_CATCH
            "finally" -> TokenKind.KW_FINALLY
            "break" -> TokenKind.KW_BREAK
            "continue" -> TokenKind.KW_CONTINUE
            "return" -> TokenKind.KW_RETURN
            "throw" -> TokenKind.KW_THROW
            "this" -> TokenKind.KW_THIS
            "where" -> TokenKind.KW_WHERE
            "by" -> TokenKind.KW_BY
            "typealias" -> TokenKind.KW_TYPEALIAS
            else -> TokenKind.IDENTIFIER
        }
}
