package devtools.linter.complexity

import devtools.linter.ConstantOrderViolation
import devtools.linter.FunctionReport
import devtools.linter.Increment
import devtools.linter.KDocViolation
import devtools.linter.UnusedFunctionViolation
import devtools.linter.UnusedImportViolation
import devtools.linter.kdoc.KDocBuffer
import devtools.linter.kdoc.KDocOptions
import devtools.linter.unused.DeclaredFunction
import devtools.linter.unused.FunctionUsageTracker
import devtools.linter.unused.UnusedImportTracker

internal data class ParsedFileResult(
    val complexityReports: List<FunctionReport>,
    val unusedImports: List<UnusedImportViolation>,
    val unusedPrivateFunctions: List<UnusedFunctionViolation>,
    val nonPrivateDeclarations: List<DeclaredFunction>,
    val calledNames: Set<String>,
    val kdocViolations: List<KDocViolation> = emptyList(),
    val constantOrderViolations: List<ConstantOrderViolation> = emptyList()
)

internal class KotlinComplexityParser(
    private val tokens: KotlinTokenStream,
    private val displayPath: String,
    private val scoreComplexity: Boolean = true,
    private val importTracker: UnusedImportTracker? = null,
    private val functionTracker: FunctionUsageTracker? = null,
    private val kdocOptions: KDocOptions = KDocOptions(enabled = false),
    private val checkConstantOrder: Boolean = false
) {
    private data class DeclarationState(
        var startTokenIndex: Int = -1,
        var pendingCompanion: Boolean = false,
        var pendingEnum: Boolean = false,
        var lastPropertyName: String? = null,
        var visibility: String = "public",
        var isOverride: Boolean = false,
        var isConst: Boolean = false,
        var isTestAnnotated: Boolean = false,
        var suppressed: Boolean = false,
        var excludedFromUnused: Boolean = false
    )

    private data class BlockOrderState(
        var seenNonConstantMember: Boolean = false,
        var foundConstant: Boolean = false
    )

    private data class ParamReadState(
        var parenDepth: Int = 1,
        var angleDepth: Int = 0,
        var bracketDepth: Int = 0,
        var inDefault: Boolean = false,
        var expectingName: Boolean = true,
        var prevKind: TokenKind? = null
    )

    companion object {
        private val REUSABLE_IDENT_SCRATCH: ThreadLocal<CharArray> = ThreadLocal.withInitial {
            CharArray(128)
        }

        private val REUSABLE_PARAM_NAMES: ThreadLocal<ArrayList<String>> = ThreadLocal.withInitial {
            ArrayList(8)
        }

        private val MODIFIER_WORDS: Set<String> = setOf(
            "private",
            "protected",
            "internal",
            "public",
            "inline",
            "external",
            "override",
            "open",
            "final",
            "abstract",
            "sealed",
            "data",
            "inner",
            "value",
            "annotation",
            "suspend",
            "tailrec",
            "operator",
            "infix",
            "const",
            "lateinit",
            "expect",
            "actual"
        )

        private val TEST_ANNOTATIONS: Set<String> = setOf(
            "Test",
            "ParameterizedTest",
            "RepeatedTest",
            "TestFactory",
            "BeforeEach",
            "AfterEach",
            "BeforeAll",
            "AfterAll"
        )

        private val ENTRYPOINT_ANNOTATIONS: Set<String> = setOf(
            "Test",
            "ParameterizedTest",
            "RepeatedTest",
            "TestFactory",
            "BeforeEach",
            "AfterEach",
            "BeforeAll",
            "AfterAll",
            "TaskAction",
            "Get",
            "Post",
            "Put",
            "Delete",
            "Patch",
            "RequestMapping",
            "GetMapping",
            "PostMapping",
            "PutMapping",
            "DeleteMapping",
            "PatchMapping",
            "Scheduled",
            "EventListener",
            "Bean",
            "Provides",
            "Single",
            "Factory",
            "Module"
        )
    }

    private val reports = ArrayList<FunctionReport>()
    private var kdocViolations: ArrayList<KDocViolation>? = null
    private var constantOrderViolations: ArrayList<ConstantOrderViolation>? = null
    private var preImportIdentifiers: ArrayList<String>? = null
    private val balancedScratch: CharArray = REUSABLE_IDENT_SCRATCH.get()
    private val paramNamesScratch: ArrayList<String> = REUSABLE_PARAM_NAMES.get().also(ArrayList<String>::clear)

    /**
     * Parses declarations from [tokens] in a single streaming pass and returns all enabled rule outputs.
     *
     * @return [ParsedFileResult] produced by the single-pass parse.
     * @see ParsedFileResult
     */
    fun parseAll(): ParsedFileResult {
        parseDeclarationBlock(scope = emptyList(), stopAtRBrace = false, isEnumBody = false)
        tokens.drainRemaining()
        flushPreImportIdentifiers()
        return ParsedFileResult(
            complexityReports = reports,
            unusedImports = importTracker?.finish() ?: emptyList(),
            unusedPrivateFunctions = functionTracker?.findUnusedPrivateFunctions() ?: emptyList(),
            nonPrivateDeclarations = functionTracker?.nonPrivateDeclarations() ?: emptyList(),
            calledNames = functionTracker?.referencedCallNames() ?: emptySet(),
            kdocViolations = kdocViolations ?: emptyList(),
            constantOrderViolations = constantOrderViolations ?: emptyList()
        )
    }

    private fun flushPreImportIdentifiers() {
        val tracker = importTracker ?: return
        val ids = preImportIdentifiers ?: return
        for (name in ids) {
            val chars = name.toCharArray()
            tracker.markUsedFromChars(chars, 0, chars.size)
        }
    }

    private fun addKDocViolation(violation: KDocViolation) {
        val target = kdocViolations ?: ArrayList<KDocViolation>(4).also { kdocViolations = it }
        target.add(violation)
    }

    private fun addConstantOrderViolation(violation: ConstantOrderViolation) {
        val target = constantOrderViolations
            ?: ArrayList<ConstantOrderViolation>(4).also { constantOrderViolations = it }
        target.add(violation)
    }

    private fun addPreImportIdentifier(name: String) {
        val target = preImportIdentifiers
            ?: ArrayList<String>(4).also { preImportIdentifiers = it }
        target.add(name)
    }

    private fun parseDeclarationBlock(
        scope: List<String>,
        stopAtRBrace: Boolean,
        isEnumBody: Boolean
    ): Boolean {
        if (isEnumBody)
            parseEnumEntries(scope)

        val state = DeclarationState()
        val orderState = BlockOrderState()
        while (tokens.kind != TokenKind.EOF) {
            if (stopAtRBrace && tokens.kind == TokenKind.RBRACE) {
                tokens.advance()
                return orderState.foundConstant
            }

            val before = tokens.tokenIndex
            stepDeclaration(scope, state, orderState)
            if (tokens.tokenIndex == before)
                tokens.advance()
        }
        return orderState.foundConstant
    }

    private fun stepDeclaration(
        scope: List<String>,
        state: DeclarationState,
        orderState: BlockOrderState
    ) {
        when (tokens.kind) {
            TokenKind.KW_PACKAGE -> parsePackageHeader()
            TokenKind.KW_IMPORT -> parseImportHeader()
            TokenKind.AT -> {
                markDeclarationStartIfUnset(state)
                skipAnnotation(state, isTopLevel = scope.isEmpty())
            }
            TokenKind.KW_COMPANION -> {
                markDeclarationStartIfUnset(state)
                state.pendingCompanion = true
                state.lastPropertyName = null
                tokens.advance()
            }
            TokenKind.KW_ENUM -> {
                markDeclarationStartIfUnset(state)
                state.pendingEnum = true
                state.lastPropertyName = null
                tokens.advance()
            }
            TokenKind.KW_CLASS,
            TokenKind.KW_INTERFACE,
            TokenKind.KW_OBJECT -> handleContainerDeclaration(scope, state, orderState)
            TokenKind.KW_FUN -> {
                markDeclarationStartIfUnset(state)
                orderState.seenNonConstantMember = true
                parseMemberFunction(scope, state)
                resetDeclarationState(state)
            }
            TokenKind.KW_VAL,
            TokenKind.KW_VAR -> handlePropertyDeclaration(scope, state, orderState)
            TokenKind.KW_CONSTRUCTOR -> {
                orderState.seenNonConstantMember = true
                parseSecondaryConstructor(scope)
                resetDeclarationState(state)
            }
            TokenKind.KW_INIT -> {
                orderState.seenNonConstantMember = true
                parseClassInitializer(scope)
                resetDeclarationState(state)
            }
            TokenKind.KW_TYPEALIAS -> {
                skipTypeAlias()
                resetDeclarationState(state)
            }
            TokenKind.LBRACE -> {
                skipBalanced(TokenKind.LBRACE, TokenKind.RBRACE)
                resetDeclarationState(state)
            }
            TokenKind.IDENTIFIER -> stepDeclarationIdentifier(scope, state)
            else -> {
                resetDeclarationState(state)
                tokens.advance()
            }
        }
    }

    private fun markDeclarationStartIfUnset(state: DeclarationState) {
        if (state.startTokenIndex < 0)
            state.startTokenIndex = tokens.tokenIndex
    }

    private fun handleContainerDeclaration(
        scope: List<String>,
        state: DeclarationState,
        orderState: BlockOrderState
    ) {
        val isCompanionObject = tokens.kind == TokenKind.KW_OBJECT && state.pendingCompanion
        val containerLine = tokens.line
        val wasAfterNonConstant = orderState.seenNonConstantMember
        val suppressed = state.suppressed

        val hadConstants = parseContainer(scope, state.pendingCompanion, state.pendingEnum)
        if (isCompanionObject && hadConstants) {
            orderState.foundConstant = true
            if (checkConstantOrder && scope.isNotEmpty() && wasAfterNonConstant && !suppressed) {
                addConstantOrderViolation(
                    ConstantOrderViolation(
                        path = displayPath,
                        containerName = scope.joinToString("."),
                        memberName = "companion object",
                        line = containerLine
                    )
                )
            }
        }
        resetDeclarationState(state)
    }

    private fun handlePropertyDeclaration(
        scope: List<String>,
        state: DeclarationState,
        orderState: BlockOrderState
    ) {
        val isVal = tokens.kind == TokenKind.KW_VAL
        val propLine = tokens.line
        val isConst = state.isConst
        val suppressed = state.suppressed

        val propName = parseProperty()
        val isConstant = isVal && (isConst || isConstantName(propName))
        if (isConstant) {
            orderState.foundConstant = true
            if (checkConstantOrder && scope.isNotEmpty() && orderState.seenNonConstantMember && !suppressed) {
                addConstantOrderViolation(
                    ConstantOrderViolation(
                        path = displayPath,
                        containerName = scope.joinToString("."),
                        memberName = propName,
                        line = propLine
                    )
                )
            }
        } else {
            orderState.seenNonConstantMember = true
        }

        state.startTokenIndex = -1
        state.lastPropertyName = propName
        state.pendingCompanion = false
        state.pendingEnum = false
        state.visibility = "public"
        state.isOverride = false
        state.isConst = false
        state.isTestAnnotated = false
        state.suppressed = false
        state.excludedFromUnused = false
    }

    private fun isConstantName(name: String): Boolean {
        if (name.length < 2)
            return false
        if (name[0] !in 'A'..'Z')
            return false
        for (index in 1 until name.length) {
            val ch = name[index]
            if (ch !in 'A'..'Z' && ch !in '0'..'9' && ch != '_')
                return false
        }
        return true
    }

    private fun parsePackageHeader() {
        tokens.recordIdentifierUsage = false
        try {
            tokens.advance()
            while (tokens.kind == TokenKind.IDENTIFIER || tokens.kind == TokenKind.DOT) {
                if (tokens.hadNewlineBefore)
                    break
                tokens.advance()
            }
            if (tokens.kind == TokenKind.SEMICOLON)
                tokens.advance()
        } finally {
            tokens.recordIdentifierUsage = true
        }
    }

    private fun parseImportHeader() {
        val importLine = tokens.line
        tokens.recordIdentifierUsage = false
        try {
            tokens.advance()
            val parsed = readImportPathAndName()
            if (parsed != null && importTracker != null)
                importTracker.addImport(importLine, parsed.first, parsed.second)
            if (tokens.kind == TokenKind.SEMICOLON)
                tokens.advance()
        } finally {
            tokens.recordIdentifierUsage = true
        }
    }

    private fun readImportPathAndName(): Pair<String, String>? {
        val pathBuilder = StringBuilder()
        var lastSegment = ""

        while (tokens.kind != TokenKind.EOF && !tokens.hadNewlineBefore) {
            when (tokens.kind) {
                TokenKind.SEMICOLON, TokenKind.KW_AS -> break
                TokenKind.DOT -> {
                    pathBuilder.append('.')
                    tokens.advance()
                }
                TokenKind.OPERATOR -> {
                    tokens.advance()
                    return null
                }
                else -> {
                    if (!isImportNameToken(tokens.kind))
                        break
                    lastSegment = tokens.text
                    pathBuilder.append(lastSegment)
                    tokens.advance()
                }
            }
        }

        if (lastSegment.isEmpty())
            return null

        val alias = readOptionalImportAlias(pathBuilder)
        return pathBuilder.toString() to (alias ?: lastSegment)
    }

    private fun isImportNameToken(kind: TokenKind): Boolean =
        kind == TokenKind.IDENTIFIER || isSoftKeywordToken(kind)

    private fun readOptionalImportAlias(pathBuilder: StringBuilder): String? {
        if (tokens.kind != TokenKind.KW_AS || tokens.hadNewlineBefore)
            return null
        tokens.advance()
        if (tokens.kind != TokenKind.IDENTIFIER || tokens.hadNewlineBefore)
            return null
        val alias = tokens.text
        pathBuilder.append(" as ").append(alias)
        tokens.advance()
        return alias
    }

    private fun isSoftKeywordToken(kind: TokenKind): Boolean =
        kind == TokenKind.KW_INIT ||
            kind == TokenKind.KW_ENUM ||
            kind == TokenKind.KW_COMPANION ||
            kind == TokenKind.KW_CONSTRUCTOR ||
            kind == TokenKind.KW_WHERE ||
            kind == TokenKind.KW_BY

    private fun stepDeclarationIdentifier(scope: List<String>, state: DeclarationState) {
        val propertyName = state.lastPropertyName
        if (propertyName != null && isPropertyAccessorToken()) {
            parsePropertyAccessor(scope, propertyName)
            state.startTokenIndex = -1
            state.visibility = "public"
            state.isOverride = false
            state.isTestAnnotated = false
            state.suppressed = false
            state.excludedFromUnused = false
            return
        }
        applyModifierIfPresent(state)
        tokens.advance()
    }

    private fun applyModifierIfPresent(state: DeclarationState) {
        if (!isModifierWord(tokens.text)) {
            state.lastPropertyName = null
            state.startTokenIndex = -1
            return
        }
        markDeclarationStartIfUnset(state)
        when {
            tokens.textEquals("private") -> state.visibility = "private"
            tokens.textEquals("internal") -> state.visibility = "internal"
            tokens.textEquals("protected") -> state.visibility = "protected"
            tokens.textEquals("public") -> state.visibility = "public"
            tokens.textEquals("const") -> state.isConst = true
            tokens.textEquals("override") -> {
                state.isOverride = true
                state.excludedFromUnused = true
            }
            isExclusionModifier() -> state.excludedFromUnused = true
        }
    }

    private fun isExclusionModifier(): Boolean =
        tokens.textEquals("operator") ||
            tokens.textEquals("abstract") ||
            tokens.textEquals("expect") ||
            tokens.textEquals("actual") ||
            tokens.textEquals("external")

    private fun resetDeclarationState(state: DeclarationState) {
        state.startTokenIndex = -1
        state.pendingCompanion = false
        state.pendingEnum = false
        state.lastPropertyName = null
        state.visibility = "public"
        state.isOverride = false
        state.isConst = false
        state.isTestAnnotated = false
        state.suppressed = false
        state.excludedFromUnused = false
    }

    private fun isPropertyAccessorToken(): Boolean =
        tokens.text == "get" || tokens.text == "set"

    private fun isModifierWord(word: String): Boolean =
        word in MODIFIER_WORDS

    private fun parseEnumEntries(scope: List<String>) {
        while (tokens.kind != TokenKind.EOF && tokens.kind != TokenKind.RBRACE) {
            if (tokens.kind == TokenKind.SEMICOLON) {
                tokens.advance()
                return
            }
            if (tokens.kind == TokenKind.AT) {
                skipAnnotation()
                continue
            }
            if (tokens.kind != TokenKind.IDENTIFIER)
                return

            val entryName = tokens.text
            tokens.advance()
            if (tokens.kind == TokenKind.LPAREN)
                skipBalanced(TokenKind.LPAREN, TokenKind.RPAREN)
            if (tokens.kind == TokenKind.LBRACE) {
                tokens.advance()
                parseDeclarationBlock(scope + entryName, stopAtRBrace = true, isEnumBody = false)
            }
            if (tokens.kind == TokenKind.COMMA)
                tokens.advance()
        }
    }

    private fun parseContainer(
        scope: List<String>,
        isCompanion: Boolean,
        isEnum: Boolean
    ): Boolean {
        val containerKind = tokens.kind
        tokens.advance()

        val declaredName = if (tokens.kind == TokenKind.IDENTIFIER) {
            val id = tokens.text
            tokens.advance()
            id
        } else {
            null
        }

        val name = resolveContainerName(containerKind, isCompanion, declaredName)
        skipContainerHeader()
        if (tokens.kind == TokenKind.LBRACE) {
            tokens.advance()
            return parseDeclarationBlock(scope + name, stopAtRBrace = true, isEnumBody = isEnum)
        }
        return false
    }

    private fun resolveContainerName(
        containerKind: TokenKind,
        isCompanion: Boolean,
        declaredName: String?
    ): String {
        if (containerKind == TokenKind.KW_OBJECT && isCompanion)
            return declaredName ?: "Companion"
        return declaredName ?: "<anonymous>"
    }

    private fun skipContainerHeader() {
        if (tokens.kind == TokenKind.LT)
            skipAngleBrackets()

        skipOptionalPrimaryConstructor()

        if (tokens.kind == TokenKind.COLON) {
            tokens.advance()
            skipSuperTypeList()
        }

        if (tokens.kind == TokenKind.KW_WHERE) {
            tokens.advance()
            skipWhereClause()
        }
    }

    private fun skipOptionalPrimaryConstructor() {
        if (tokens.kind == TokenKind.LPAREN) {
            skipBalanced(TokenKind.LPAREN, TokenKind.RPAREN)
            return
        }
        if (tokens.hadNewlineBefore)
            return

        while (tokens.kind == TokenKind.AT || (tokens.kind == TokenKind.IDENTIFIER && isModifierWord(tokens.text))) {
            if (tokens.hadNewlineBefore)
                return
            if (tokens.kind == TokenKind.AT)
                skipAnnotation()
            else
                tokens.advance()
        }
        if (tokens.kind == TokenKind.KW_CONSTRUCTOR) {
            tokens.advance()
            if (tokens.kind == TokenKind.LPAREN)
                skipBalanced(TokenKind.LPAREN, TokenKind.RPAREN)
        }
    }

    private fun skipSuperTypeList() {
        var expectType = true
        while (tokens.kind != TokenKind.EOF) {
            if (isSuperTypeTerminator(expectType))
                return
            val nextExpect = stepSuperTypeToken(expectType) ?: return
            expectType = nextExpect
        }
    }

    private fun isSuperTypeTerminator(expectType: Boolean): Boolean {
        val kind = tokens.kind
        if (kind == TokenKind.LBRACE || kind == TokenKind.KW_WHERE)
            return true
        if (kind == TokenKind.RBRACE || kind == TokenKind.SEMICOLON)
            return true
        return tokens.hadNewlineBefore && !expectType && kind != TokenKind.COMMA
    }

    private fun stepSuperTypeToken(expectType: Boolean): Boolean? =
        when (tokens.kind) {
            TokenKind.COMMA, TokenKind.DOT -> {
                tokens.advance()
                true
            }
            TokenKind.KW_BY -> {
                tokens.advance()
                BodyComplexityScorer(
                    tokens = tokens,
                    functionName = null,
                    functionTracker = functionTracker,
                    identScratch = balancedScratch
                ).skipSingleExpression(stopAtAccessor = false)
                false
            }
            TokenKind.LPAREN -> {
                skipBalanced(TokenKind.LPAREN, TokenKind.RPAREN)
                false
            }
            TokenKind.LT -> {
                skipAngleBrackets()
                false
            }
            TokenKind.IDENTIFIER -> stepSuperTypeIdentifier(expectType)
            else -> null
        }

    private fun stepSuperTypeIdentifier(expectType: Boolean): Boolean? {
        if (!expectType)
            return null
        tokens.advance()
        return false
    }

    private fun skipWhereClause() {
        while (tokens.kind != TokenKind.EOF) {
            if (tokens.kind == TokenKind.LBRACE || tokens.kind == TokenKind.RBRACE || tokens.kind == TokenKind.SEMICOLON)
                return
            if (tokens.kind == TokenKind.LT)
                skipAngleBrackets()
            else
                tokens.advance()
        }
    }

    private fun parseMemberFunction(scope: List<String>, state: DeclarationState) {
        val funLine = tokens.line
        tokens.advance()
        if (tokens.kind == TokenKind.KW_INTERFACE) {
            parseContainer(scope, isCompanion = false, isEnum = false)
            return
        }

        val fnName = readFunctionNameBeforeParams()
        val needsKDocCheck = shouldValidateKDoc(state, fnName)
        val hasAttachedKDoc = needsKDocCheck &&
            tokens.kdocBuffer?.isAttachedTo(state.startTokenIndex) == true

        paramNamesScratch.clear()
        if (tokens.kind == TokenKind.LPAREN) {
            if (hasAttachedKDoc)
                readParameterNames(paramNamesScratch)
            else
                skipBalanced(TokenKind.LPAREN, TokenKind.RPAREN)
        }

        val qualifiedName = qualify(scope, fnName ?: "<anonymous>")
        if (needsKDocCheck)
            validateFunctionKDoc(hasAttachedKDoc, qualifiedName, funLine)

        val bodyStart = seekFunctionBodyStart()
        val hasBody = bodyStart == TokenKind.LBRACE || bodyStart == TokenKind.EQ
        if (hasBody && fnName != null && !state.excludedFromUnused && fnName != "main")
            registerDeclaredFunction(qualifiedName, fnName, funLine, state.visibility)

        scoreMemberFunctionBody(bodyStart, fnName, qualifiedName, funLine)
    }

    private fun scoreMemberFunctionBody(
        bodyStart: TokenKind,
        fnName: String?,
        qualifiedName: String,
        funLine: Int
    ) {
        val increments = when (bodyStart) {
            TokenKind.LBRACE -> scoreFunctionBody(fnName, isBlock = true)
            TokenKind.EQ -> {
                tokens.advance()
                scoreFunctionBody(fnName, isBlock = false)
            }
            else -> return
        }
        if (scoreComplexity)
            recordQualifiedReport(qualifiedName, funLine, increments)
    }

    private fun validateFunctionKDoc(
        hasAttachedKDoc: Boolean,
        qualifiedName: String,
        funLine: Int
    ) {
        if (!hasAttachedKDoc) {
            addKDocViolation(KDocViolation(displayPath, qualifiedName, funLine, KDocBuffer.MISSING_KDOC))
            return
        }
        val violation = tokens.kdocBuffer?.validate(
            path = displayPath,
            qualifiedName = qualifiedName,
            line = funLine,
            parameterNames = paramNamesScratch,
            options = kdocOptions
        )
        if (violation != null)
            addKDocViolation(violation)
    }

    private fun shouldValidateKDoc(state: DeclarationState, fnName: String?): Boolean {
        if (!kdocOptions.enabled || fnName == null)
            return false
        if (state.isOverride || state.isTestAnnotated || state.suppressed)
            return false
        if (state.visibility == "private" && !kdocOptions.includePrivate)
            return false
        return true
    }

    private fun readParameterNames(target: MutableList<String>) {
        tokens.advance()
        val state = ParamReadState()
        while (tokens.kind != TokenKind.EOF && state.parenDepth > 0)
            stepParameterToken(state, target)
    }

    private fun stepParameterToken(state: ParamReadState, target: MutableList<String>) {
        val current = tokens.kind
        if (current == TokenKind.LPAREN || current == TokenKind.RPAREN) {
            state.parenDepth += if (current == TokenKind.LPAREN)
                1
            else
                -1
            tokens.advance()
            state.prevKind = current
            return
        }
        val atTopLevel = state.parenDepth == 1 && state.angleDepth == 0 && state.bracketDepth == 0
        if (atTopLevel && stepTopLevelParamToken(current, state, target))
            return

        state.angleDepth = updateBracketDepth(current, TokenKind.LT, TokenKind.GT, state.angleDepth)
        state.bracketDepth = updateBracketDepth(
            current,
            TokenKind.LBRACKET,
            TokenKind.RBRACKET,
            state.bracketDepth
        )
        if (current == TokenKind.IDENTIFIER && functionTracker != null) {
            recordBalancedIdentifierIfCallable(state.prevKind)
            state.prevKind = TokenKind.IDENTIFIER
            return
        }
        tokens.advance()
        state.prevKind = current
    }

    private fun stepTopLevelParamToken(
        current: TokenKind,
        state: ParamReadState,
        target: MutableList<String>
    ): Boolean {
        when (current) {
            TokenKind.AT -> {
                skipAnnotation()
                state.prevKind = null
                return true
            }
            TokenKind.COMMA -> {
                state.inDefault = false
                state.expectingName = true
                tokens.advance()
                state.prevKind = current
                return true
            }
            TokenKind.COLON -> {
                state.expectingName = false
                tokens.advance()
                state.prevKind = current
                return true
            }
            TokenKind.EQ -> {
                state.inDefault = true
                state.expectingName = false
                tokens.advance()
                state.prevKind = current
                return true
            }
            TokenKind.IDENTIFIER -> return captureParamNameIfExpected(state, target)
            else -> return false
        }
    }

    private fun captureParamNameIfExpected(
        state: ParamReadState,
        target: MutableList<String>
    ): Boolean {
        if (!state.expectingName || state.inDefault || isParamModifier())
            return false
        target.add(tokens.text)
        state.expectingName = false
        tokens.advance()
        state.prevKind = TokenKind.IDENTIFIER
        return true
    }

    private fun isParamModifier(): Boolean =
        tokens.textEquals("vararg") ||
            tokens.textEquals("noinline") ||
            tokens.textEquals("crossinline")

    private fun updateBracketDepth(
        current: TokenKind,
        open: TokenKind,
        close: TokenKind,
        depth: Int
    ): Int {
        if (current == open)
            return depth + 1
        if (current == close && depth > 0)
            return depth - 1
        return depth
    }

    private fun registerDeclaredFunction(
        qualifiedName: String,
        fnName: String,
        line: Int,
        visibility: String
    ) {
        val tracker = functionTracker ?: return
        tracker.addDeclaration(
            DeclaredFunction(
                path = displayPath,
                qualifiedName = qualifiedName,
                simpleName = fnName,
                line = line,
                visibility = visibility,
                isPrivate = visibility == "private"
            )
        )
    }

    private fun readFunctionNameBeforeParams(): String? {
        if (tokens.kind == TokenKind.LT)
            skipAngleBrackets()

        var lastName: String? = null
        while (tokens.kind != TokenKind.EOF) {
            when (tokens.kind) {
                TokenKind.LPAREN -> return lastName
                TokenKind.LBRACE, TokenKind.EQ, TokenKind.SEMICOLON, TokenKind.RBRACE -> return lastName
                TokenKind.LT -> skipAngleBrackets()
                TokenKind.IDENTIFIER -> {
                    lastName = tokens.text
                    tokens.advance()
                }
                TokenKind.KW_INIT, TokenKind.KW_ENUM, TokenKind.KW_COMPANION,
                TokenKind.KW_CONSTRUCTOR, TokenKind.KW_WHERE, TokenKind.KW_BY -> {
                    lastName = tokens.text
                    tokens.advance()
                }
                else -> tokens.advance()
            }
        }
        return lastName
    }

    private fun seekFunctionBodyStart(): TokenKind {
        while (tokens.kind != TokenKind.EOF) {
            when (tokens.kind) {
                TokenKind.LBRACE -> return TokenKind.LBRACE
                TokenKind.EQ -> return TokenKind.EQ
                TokenKind.SEMICOLON, TokenKind.RBRACE -> return TokenKind.EOF
                TokenKind.LPAREN -> skipBalanced(TokenKind.LPAREN, TokenKind.RPAREN)
                TokenKind.LT -> skipAngleBrackets()
                TokenKind.AT -> {
                    if (tokens.hadNewlineBefore)
                        return TokenKind.EOF
                    skipAnnotation()
                }
                TokenKind.KW_FUN,
                TokenKind.KW_VAL,
                TokenKind.KW_VAR,
                TokenKind.KW_CLASS,
                TokenKind.KW_INTERFACE,
                TokenKind.KW_OBJECT,
                TokenKind.KW_CONSTRUCTOR,
                TokenKind.KW_INIT,
                TokenKind.KW_ENUM,
                TokenKind.KW_COMPANION,
                TokenKind.KW_TYPEALIAS -> {
                    if (tokens.hadNewlineBefore)
                        return TokenKind.EOF
                    tokens.advance()
                }
                else -> tokens.advance()
            }
        }
        return TokenKind.EOF
    }

    private fun parseProperty(): String {
        tokens.advance()
        if (tokens.kind == TokenKind.LT)
            skipAngleBrackets()

        val propName = readPropertyName()
        skipPropertyTypeAndInitializer()
        return propName
    }

    private fun readPropertyName(): String {
        if (tokens.kind == TokenKind.LPAREN) {
            skipBalanced(TokenKind.LPAREN, TokenKind.RPAREN)
            return "(destructured)"
        }
        var lastName: String? = null
        while (tokens.kind != TokenKind.EOF) {
            when (tokens.kind) {
                TokenKind.COLON, TokenKind.EQ, TokenKind.KW_BY,
                TokenKind.SEMICOLON, TokenKind.RBRACE -> return lastName ?: "<property>"
                TokenKind.LT -> skipAngleBrackets()
                TokenKind.LPAREN -> {
                    if (tokens.hadNewlineBefore)
                        return lastName ?: "<property>"
                    skipBalanced(TokenKind.LPAREN, TokenKind.RPAREN)
                }
                TokenKind.IDENTIFIER -> {
                    if (tokens.hadNewlineBefore && lastName != null)
                        return lastName
                    lastName = tokens.text
                    tokens.advance()
                }
                TokenKind.DOT -> tokens.advance()
                else -> {
                    if (tokens.hadNewlineBefore && lastName != null)
                        return lastName
                    tokens.advance()
                }
            }
        }
        return lastName ?: "<property>"
    }

    private fun skipPropertyTypeAndInitializer() {
        if (tokens.kind == TokenKind.COLON) {
            tokens.advance()
            skipTypeReference()
        }
        if (tokens.kind == TokenKind.EQ || tokens.kind == TokenKind.KW_BY) {
            tokens.advance()
            skipPropertyInitializerExpression()
        }
        if (tokens.kind == TokenKind.SEMICOLON)
            tokens.advance()
    }

    private fun skipTypeReference() {
        var expectMore = true
        while (tokens.kind != TokenKind.EOF) {
            if (tokens.hadNewlineBefore && !expectMore && !isTypeContinuation(tokens.kind))
                return
            when (tokens.kind) {
                TokenKind.EQ, TokenKind.KW_BY, TokenKind.SEMICOLON, TokenKind.RBRACE -> return
                TokenKind.LPAREN -> {
                    skipBalanced(TokenKind.LPAREN, TokenKind.RPAREN)
                    expectMore = false
                }
                TokenKind.LT -> {
                    skipAngleBrackets()
                    expectMore = false
                }
                TokenKind.DOT, TokenKind.ARROW -> {
                    tokens.advance()
                    expectMore = true
                }
                TokenKind.AT -> skipAnnotation()
                TokenKind.IDENTIFIER -> {
                    if (tokens.hadNewlineBefore && !expectMore)
                        return
                    tokens.advance()
                    expectMore = false
                }
                TokenKind.LITERAL, TokenKind.OPERATOR -> {
                    tokens.advance()
                    expectMore = false
                }
                else -> return
            }
        }
    }

    private fun isTypeContinuation(kind: TokenKind): Boolean =
        kind == TokenKind.DOT || kind == TokenKind.ARROW

    private fun skipPropertyInitializerExpression() {
        val scorer = BodyComplexityScorer(
            tokens = tokens,
            functionName = null,
            functionTracker = functionTracker,
            identScratch = balancedScratch
        )
        scorer.skipSingleExpression(stopAtAccessor = true)
    }

    private fun parsePropertyAccessor(scope: List<String>, propName: String) {
        val accessorWord = tokens.text
        val accessorLine = tokens.line
        tokens.advance()
        if (tokens.kind != TokenKind.LPAREN)
            return
        skipBalanced(TokenKind.LPAREN, TokenKind.RPAREN)

        val bodyStart = seekFunctionBodyStart()
        if (bodyStart == TokenKind.LBRACE) {
            val increments = scoreFunctionBody(functionName = null, isBlock = true)
            if (scoreComplexity)
                recordReport(scope, "$propName.$accessorWord", accessorLine, increments)
        } else if (bodyStart == TokenKind.EQ) {
            tokens.advance()
            val increments = scoreFunctionBody(
                functionName = null,
                isBlock = false,
                stopAtAccessor = true
            )
            if (scoreComplexity)
                recordReport(scope, "$propName.$accessorWord", accessorLine, increments)
        }
    }

    private fun parseSecondaryConstructor(scope: List<String>) {
        val ctorLine = tokens.line
        tokens.advance()
        if (tokens.kind == TokenKind.LPAREN)
            skipBalanced(TokenKind.LPAREN, TokenKind.RPAREN)

        if (tokens.kind == TokenKind.COLON) {
            tokens.advance()
            while (tokens.kind != TokenKind.EOF && tokens.kind != TokenKind.LBRACE) {
                if (tokens.kind == TokenKind.LPAREN)
                    skipBalanced(TokenKind.LPAREN, TokenKind.RPAREN)
                else if (tokens.hadNewlineBefore || tokens.kind == TokenKind.RBRACE)
                    return
                else
                    tokens.advance()
            }
        }

        if (tokens.kind == TokenKind.LBRACE) {
            val increments = scoreFunctionBody(functionName = null, isBlock = true)
            if (scoreComplexity)
                recordReport(scope, "<init>", ctorLine, increments)
        }
    }

    private fun parseClassInitializer(scope: List<String>) {
        val initLine = tokens.line
        tokens.advance()
        if (tokens.kind == TokenKind.LBRACE) {
            val increments = scoreFunctionBody(functionName = null, isBlock = true)
            if (scoreComplexity)
                recordReport(scope, "init", initLine, increments)
        }
    }

    private fun skipTypeAlias() {
        tokens.advance()
        while (tokens.kind != TokenKind.EOF && tokens.kind != TokenKind.EQ)
            tokens.advance()
        if (tokens.kind == TokenKind.EQ) {
            tokens.advance()
            skipTypeReference()
        }
    }

    private fun skipAnnotation(state: DeclarationState? = null, isTopLevel: Boolean = false) {
        tokens.advance()
        if (tokens.kind == TokenKind.LBRACKET) {
            skipBalanced(TokenKind.LBRACKET, TokenKind.RBRACKET)
            return
        }
        val annotationName = readAnnotationName(isTopLevel) ?: return
        if (state != null) {
            if (annotationName in ENTRYPOINT_ANNOTATIONS)
                state.excludedFromUnused = true
            if (annotationName in TEST_ANNOTATIONS)
                state.isTestAnnotated = true
        }
        if (tokens.kind == TokenKind.LT)
            skipAngleBrackets()
        if (tokens.kind == TokenKind.LPAREN)
            skipAnnotationArguments(annotationName, state, isTopLevel)
    }

    private fun readAnnotationName(isTopLevel: Boolean): String? {
        var name = consumeAnnotationSegment(isTopLevel)
        while (tokens.kind == TokenKind.DOT || tokens.kind == TokenKind.COLON) {
            tokens.advance()
            if (tokens.kind == TokenKind.LBRACKET) {
                skipBalanced(TokenKind.LBRACKET, TokenKind.RBRACKET)
                return null
            }
            val next = consumeAnnotationSegment(isTopLevel)
            if (next.isNotEmpty())
                name = next
        }
        return name
    }

    private fun consumeAnnotationSegment(isTopLevel: Boolean): String {
        if (tokens.kind != TokenKind.IDENTIFIER)
            return ""
        val segment = tokens.text
        if (isTopLevel && importTracker != null)
            addPreImportIdentifier(segment)
        tokens.advance()
        return segment
    }

    private fun skipAnnotationArguments(
        annotationName: String,
        state: DeclarationState?,
        isTopLevel: Boolean
    ) {
        if (annotationName == "Suppress" && state != null) {
            state.excludedFromUnused = true
            state.suppressed = true
        }
        if (!isTopLevel || importTracker == null) {
            skipBalanced(TokenKind.LPAREN, TokenKind.RPAREN)
            return
        }
        tokens.advance()
        var depth = 1
        while (tokens.kind != TokenKind.EOF && depth > 0) {
            if (tokens.kind == TokenKind.LPAREN)
                depth++
            else if (tokens.kind == TokenKind.RPAREN)
                depth--
            else if (tokens.kind == TokenKind.IDENTIFIER)
                addPreImportIdentifier(tokens.text)
            tokens.advance()
        }
    }

    private fun skipBalanced(open: TokenKind, close: TokenKind) {
        if (tokens.kind != open)
            return
        tokens.advance()
        var depth = 1
        var prevKind: TokenKind? = null
        while (tokens.kind != TokenKind.EOF && depth > 0) {
            val currentKind = tokens.kind
            if (currentKind == open) {
                depth++
                tokens.advance()
                prevKind = currentKind
                continue
            }
            if (currentKind == close) {
                depth--
                tokens.advance()
                prevKind = currentKind
                continue
            }
            if (currentKind == TokenKind.IDENTIFIER && functionTracker != null) {
                recordBalancedIdentifierIfCallable(prevKind)
                prevKind = TokenKind.IDENTIFIER
                continue
            }
            tokens.advance()
            prevKind = currentKind
        }
    }

    private fun recordBalancedIdentifierIfCallable(prevKind: TokenKind?) {
        val copied = tokens.copyCurrentText(balancedScratch)
        val fallback = if (copied < 0)
            tokens.text
        else
            null
        tokens.advance()
        if (!isBalancedCallableSite(prevKind, tokens.kind))
            return
        val name = fallback ?: String(balancedScratch, 0, copied)
        functionTracker?.recordCall(name)
    }

    private fun isBalancedCallableSite(prevKind: TokenKind?, nextKind: TokenKind): Boolean =
        prevKind == TokenKind.DOUBLE_COLON ||
            nextKind == TokenKind.LPAREN ||
            nextKind == TokenKind.LT ||
            nextKind == TokenKind.LBRACE

    private fun skipAngleBrackets() {
        if (tokens.kind != TokenKind.LT)
            return
        tokens.advance()
        var depth = 1
        while (tokens.kind != TokenKind.EOF && depth > 0) {
            if (tokens.kind == TokenKind.LT)
                depth++
            else if (tokens.kind == TokenKind.GT)
                depth--
            else if (tokens.kind == TokenKind.LBRACE || tokens.kind == TokenKind.SEMICOLON)
                return
            tokens.advance()
        }
    }

    private fun scoreFunctionBody(
        functionName: String?,
        isBlock: Boolean,
        stopAtAccessor: Boolean = false
    ): List<Increment> {
        val scorer = BodyComplexityScorer(
            tokens = tokens,
            functionName = functionName,
            functionTracker = functionTracker,
            identScratch = balancedScratch
        )
        if (isBlock)
            scorer.scoreBlock(nesting = 0)
        else
            scorer.scoreExpression(
                nesting = 0,
                allowComma = false,
                stopAtAccessor = stopAtAccessor
            )
        return scorer.increments
    }

    private fun recordReport(
        scope: List<String>,
        name: String,
        line: Int,
        increments: List<Increment>
    ) {
        recordQualifiedReport(qualify(scope, name), line, increments)
    }

    private fun recordQualifiedReport(
        qualifiedName: String,
        line: Int,
        increments: List<Increment>
    ) {
        reports.add(
            FunctionReport(
                path = displayPath,
                name = qualifiedName,
                line = line,
                complexity = increments.sumOf(Increment::total),
                increments = increments
            )
        )
    }

    private fun qualify(scope: List<String>, name: String): String =
        when (scope.size) {
            0 -> name
            1 -> "${scope[0]}.$name"
            else -> "${scope.joinToString(".")}.$name"
        }
}

internal class BodyComplexityScorer(
    private val tokens: KotlinTokenStream,
    private var functionName: String?,
    private val functionTracker: FunctionUsageTracker? = null,
    private val identScratch: CharArray = CharArray(128)
) {
    private data class OperandState(
        var lastOp: TokenKind?,
        var prevKind: TokenKind? = null,
        var prevWasThis: Boolean = false,
        var consumedAny: Boolean = false
    )

    private var collected: ArrayList<Increment>? = null

    val increments: List<Increment>
        get() =
            collected ?: emptyList()

    /**
     * Scores a `{ ... }` block at [nesting] depth.
     *
     * @param nesting Current enclosing nesting level.
     * @return Unit once the closing `}` has been consumed.
     * @see KotlinComplexityParser
     */
    fun scoreBlock(nesting: Int) {
        if (tokens.kind != TokenKind.LBRACE)
            return
        tokens.advance()
        while (tokens.kind != TokenKind.EOF && tokens.kind != TokenKind.RBRACE) {
            val before = tokens.tokenIndex
            if (tokens.kind == TokenKind.SEMICOLON)
                tokens.advance()
            else
                scoreStatement(nesting)
            if (tokens.tokenIndex == before)
                tokens.advance()
        }
        if (tokens.kind == TokenKind.RBRACE)
            tokens.advance()
    }

    /**
     * Skips a single property initializer expression without recording complexity increments.
     *
     * @param stopAtAccessor When true, stops before a newline-starting `get` / `set` accessor.
     * @return Unit once the initializer expression ends.
     * @see KotlinComplexityParser
     */
    fun skipSingleExpression(stopAtAccessor: Boolean) {
        scoreExpression(nesting = 0, allowComma = false, stopAtAccessor = stopAtAccessor)
        collected?.clear()
    }

    /**
     * Scores a single expression (including logical chains, calls, lambdas, and control flow).
     *
     * @param nesting Current nesting depth.
     * @param allowComma Whether commas are consumed as part of the expression.
     * @param stopAtAccessor Whether to stop at a newline-starting `get`/`set` accessor.
     * @return Unit once the expression completes.
     * @see Increment
     */
    fun scoreExpression(
        nesting: Int,
        allowComma: Boolean,
        stopAtAccessor: Boolean = false
    ) {
        scoreLogicalChain(
            nesting = nesting,
            inheritedOp = null,
            allowComma = allowComma,
            stopAtAccessor = stopAtAccessor
        )
    }

    private fun scoreStatement(nesting: Int) {
        when (tokens.kind) {
            TokenKind.KW_IF -> scoreIf(nesting, isElseIf = false)
            TokenKind.KW_WHEN -> scoreWhen(nesting)
            TokenKind.KW_FOR -> scoreLoopWithHeader(nesting, "for")
            TokenKind.KW_WHILE -> scoreLoopWithHeader(nesting, "while")
            TokenKind.KW_DO -> scoreDoWhile(nesting)
            TokenKind.KW_TRY -> scoreTry(nesting)
            TokenKind.KW_FUN -> scoreNestedFunction(nesting)
            TokenKind.KW_VAL, TokenKind.KW_VAR -> scoreLocalProperty(nesting)
            TokenKind.KW_CLASS, TokenKind.KW_INTERFACE -> scoreLocalClass(nesting)
            else -> scoreExpression(nesting, allowComma = false)
        }
    }

    private fun scoreLocalProperty(nesting: Int) {
        tokens.advance()
        while (tokens.kind != TokenKind.EOF) {
            when (tokens.kind) {
                TokenKind.EQ, TokenKind.KW_BY -> {
                    tokens.advance()
                    scoreExpression(nesting, allowComma = false)
                    return
                }
                TokenKind.SEMICOLON, TokenKind.RBRACE -> return
                TokenKind.LPAREN -> scoreParenGroup(nesting, inheritedOp = null)
                TokenKind.LT -> skipTypeArgs()
                else -> {
                    if (tokens.hadNewlineBefore && isStatementStart(tokens.kind))
                        return
                    tokens.advance()
                }
            }
        }
    }

    private fun scoreLocalClass(nesting: Int) {
        val savedName = functionName
        functionName = null
        try {
            while (tokens.kind != TokenKind.EOF && tokens.kind != TokenKind.LBRACE) {
                if (tokens.kind == TokenKind.RBRACE || tokens.kind == TokenKind.SEMICOLON)
                    return
                tokens.advance()
            }
            if (tokens.kind == TokenKind.LBRACE)
                scoreBlock(nesting + 1)
        } finally {
            functionName = savedName
        }
    }

    private fun scoreIf(nesting: Int, isElseIf: Boolean) {
        val ifLine = tokens.line
        if (isElseIf)
            addIncrement(ifLine, "else if", nesting = 0)
        else
            addIncrement(ifLine, "if", nesting = nesting)

        tokens.advance()
        if (tokens.kind == TokenKind.LPAREN)
            scoreParenGroup(nesting, inheritedOp = null)

        scoreBranch(nesting + 1)

        if (tokens.kind == TokenKind.KW_ELSE) {
            val elseLine = tokens.line
            tokens.advance()
            if (tokens.kind == TokenKind.KW_IF) {
                scoreIf(nesting, isElseIf = true)
            } else {
                addIncrement(elseLine, "else", nesting = 0)
                scoreBranch(nesting + 1)
            }
        }
    }

    private fun scoreBranch(nesting: Int) {
        if (tokens.kind == TokenKind.LBRACE)
            scoreBlock(nesting)
        else if (tokens.kind == TokenKind.SEMICOLON)
            tokens.advance()
        else
            scoreStatement(nesting)
    }

    private fun scoreWhen(nesting: Int) {
        addIncrement(tokens.line, "when", nesting = nesting)
        tokens.advance()

        if (tokens.kind == TokenKind.LPAREN)
            scoreParenGroup(nesting, inheritedOp = null)

        if (tokens.kind != TokenKind.LBRACE)
            return

        tokens.advance()
        while (tokens.kind != TokenKind.EOF && tokens.kind != TokenKind.RBRACE) {
            val before = tokens.tokenIndex
            scoreWhenEntry(nesting + 1)
            if (tokens.tokenIndex == before)
                tokens.advance()
        }
        if (tokens.kind == TokenKind.RBRACE)
            tokens.advance()
    }

    private fun scoreWhenEntry(entryNesting: Int) {
        while (tokens.kind != TokenKind.EOF && tokens.kind != TokenKind.RBRACE) {
            val before = tokens.tokenIndex
            if (stepWhenEntry(entryNesting))
                return
            if (tokens.tokenIndex == before)
                tokens.advance()
        }
    }

    private fun stepWhenEntry(entryNesting: Int): Boolean {
        if (tokens.kind == TokenKind.ARROW) {
            tokens.advance()
            scoreBranch(entryNesting)
            if (tokens.kind == TokenKind.SEMICOLON)
                tokens.advance()
            return true
        }
        if (tokens.kind == TokenKind.KW_ELSE) {
            tokens.advance()
            return false
        }
        if (tokens.kind == TokenKind.KW_IF) {
            tokens.advance()
            scoreLogicalChain(entryNesting, inheritedOp = null, allowComma = false)
            return false
        }
        scoreLogicalChain(entryNesting, inheritedOp = null, allowComma = true)
        if (tokens.kind == TokenKind.COMMA) {
            tokens.advance()
            return false
        }
        return tokens.kind != TokenKind.ARROW && tokens.kind != TokenKind.KW_IF
    }

    private fun scoreLoopWithHeader(nesting: Int, reason: String) {
        addIncrement(tokens.line, reason, nesting = nesting)
        tokens.advance()

        if (tokens.kind == TokenKind.LPAREN)
            scoreParenGroup(nesting, inheritedOp = null)

        scoreBranch(nesting + 1)
    }

    private fun scoreDoWhile(nesting: Int) {
        addIncrement(tokens.line, "do-while", nesting = nesting)
        tokens.advance()

        scoreBranch(nesting + 1)

        if (tokens.kind == TokenKind.KW_WHILE) {
            tokens.advance()
            if (tokens.kind == TokenKind.LPAREN)
                scoreParenGroup(nesting, inheritedOp = null)
        }
    }

    private fun scoreTry(nesting: Int) {
        tokens.advance()
        if (tokens.kind == TokenKind.LBRACE)
            scoreBlock(nesting)

        while (tokens.kind == TokenKind.KW_CATCH) {
            addIncrement(tokens.line, "catch", nesting = nesting)
            tokens.advance()
            if (tokens.kind == TokenKind.LPAREN)
                scoreParenGroup(nesting, inheritedOp = null)
            if (tokens.kind == TokenKind.LBRACE)
                scoreBlock(nesting + 1)
        }

        if (tokens.kind == TokenKind.KW_FINALLY) {
            tokens.advance()
            if (tokens.kind == TokenKind.LBRACE)
                scoreBlock(nesting)
        }
    }

    private fun scoreNestedFunction(nesting: Int) {
        val savedName = functionName
        functionName = null
        try {
            tokens.advance()
            skipNestedFunctionHeader(nesting + 1)
            if (tokens.kind == TokenKind.LBRACE) {
                scoreBlock(nesting + 1)
            } else if (tokens.kind == TokenKind.EQ) {
                tokens.advance()
                scoreExpression(nesting + 1, allowComma = false)
            }
        } finally {
            functionName = savedName
        }
    }

    private fun skipNestedFunctionHeader(bodyNesting: Int) {
        while (tokens.kind != TokenKind.EOF) {
            if (tokens.kind == TokenKind.LBRACE || tokens.kind == TokenKind.EQ)
                return
            if (tokens.kind == TokenKind.RBRACE || tokens.kind == TokenKind.SEMICOLON)
                return
            if (tokens.kind == TokenKind.LPAREN)
                scoreParenGroup(bodyNesting, inheritedOp = null)
            else
                tokens.advance()
        }
    }

    private fun scoreObjectLiteral(nesting: Int) {
        val savedName = functionName
        functionName = null
        try {
            tokens.advance()
            while (tokens.kind != TokenKind.EOF && tokens.kind != TokenKind.LBRACE) {
                if (tokens.kind == TokenKind.LPAREN)
                    scoreParenGroup(nesting + 1, inheritedOp = null)
                else if (tokens.kind == TokenKind.RBRACE || tokens.kind == TokenKind.SEMICOLON)
                    return
                else
                    tokens.advance()
            }
            if (tokens.kind == TokenKind.LBRACE)
                scoreBlock(nesting + 1)
        } finally {
            functionName = savedName
        }
    }

    private fun scoreLogicalChain(
        nesting: Int,
        inheritedOp: TokenKind?,
        allowComma: Boolean,
        stopAtAccessor: Boolean = false
    ): TokenKind? {
        var lastOp = scoreOperandChain(
            nesting = nesting,
            inheritedOp = inheritedOp,
            allowComma = allowComma,
            stopAtAccessor = stopAtAccessor
        )

        while (tokens.kind == TokenKind.ANDAND || tokens.kind == TokenKind.OROR) {
            val opKind = tokens.kind
            val opLine = tokens.line
            if (opKind != lastOp) {
                val symbol = if (opKind == TokenKind.ANDAND)
                    "&&"
                else
                    "||"
                addIncrement(opLine, symbol, nesting = 0)
                lastOp = opKind
            }
            tokens.advance()
            val rightLast = scoreOperandChain(
                nesting = nesting,
                inheritedOp = lastOp,
                allowComma = allowComma,
                stopAtAccessor = stopAtAccessor
            )
            if (rightLast != null)
                lastOp = rightLast
        }
        return lastOp
    }

    private fun scoreOperandChain(
        nesting: Int,
        inheritedOp: TokenKind?,
        allowComma: Boolean,
        stopAtAccessor: Boolean
    ): TokenKind? {
        val state = OperandState(lastOp = inheritedOp)
        while (tokens.kind != TokenKind.EOF) {
            val shouldStop = shouldStopExpression(
                kind = tokens.kind,
                consumedAny = state.consumedAny,
                prevKind = state.prevKind,
                allowComma = allowComma,
                stopAtAccessor = stopAtAccessor
            )
            if (shouldStop)
                break
            if (stepOperandToken(nesting, state))
                return state.lastOp
        }
        return state.lastOp
    }

    private fun stepOperandToken(nesting: Int, state: OperandState): Boolean {
        if (stepControlOrScopedOperand(nesting, state))
            return false
        return stepPrimaryOperand(nesting, state)
    }

    private fun stepControlOrScopedOperand(nesting: Int, state: OperandState): Boolean {
        when (tokens.kind) {
            TokenKind.KW_IF -> scoreIf(nesting, isElseIf = false)
            TokenKind.KW_WHEN -> scoreWhen(nesting)
            TokenKind.KW_TRY -> scoreTry(nesting)
            TokenKind.KW_FUN -> scoreNestedFunction(nesting)
            TokenKind.KW_OBJECT -> scoreObjectLiteral(nesting)
            TokenKind.KW_BREAK -> scoreJump("break")
            TokenKind.KW_CONTINUE -> scoreJump("continue")
            TokenKind.TEMPLATE_START -> scoreTemplateExpression(nesting)
            else -> return false
        }
        state.prevKind = TokenKind.LITERAL
        state.prevWasThis = false
        state.consumedAny = true
        return true
    }

    private fun stepPrimaryOperand(nesting: Int, state: OperandState): Boolean {
        val kind = tokens.kind
        when (kind) {
            TokenKind.KW_RETURN -> scoreReturnOrLabel()
            TokenKind.BANG -> stepBangOperand(nesting)
            TokenKind.LPAREN -> stepParenOperand(nesting, state)
            TokenKind.LBRACE -> scoreBlock(nesting + 1)
            TokenKind.LBRACKET -> scoreBracketGroup(nesting)
            TokenKind.IDENTIFIER -> return stepIdentifierOperand(nesting, state)
            TokenKind.KW_THIS -> {
                tokens.advance()
                state.prevKind = TokenKind.KW_THIS
                state.prevWasThis = true
                state.consumedAny = true
                return false
            }
            TokenKind.DOT, TokenKind.SAFE_DOT -> {
                val keepThis = state.prevKind == TokenKind.KW_THIS
                tokens.advance()
                state.prevKind = kind
                state.prevWasThis = keepThis
                state.consumedAny = true
                return false
            }
            else -> tokens.advance()
        }
        state.prevKind = resolvedPrevKind(kind)
        state.prevWasThis = false
        state.consumedAny = true
        return false
    }

    private fun stepBangOperand(nesting: Int) {
        tokens.advance()
        if (tokens.kind == TokenKind.LPAREN)
            scoreParenGroup(nesting, inheritedOp = null)
    }

    private fun stepParenOperand(nesting: Int, state: OperandState) {
        val passInherited = if (state.prevKind == null || state.prevKind == TokenKind.EQ)
            state.lastOp
        else
            null
        val innerOp = scoreParenGroup(nesting, inheritedOp = passInherited)
        if (passInherited != null || !state.consumedAny)
            state.lastOp = innerOp ?: state.lastOp
    }

    private fun stepIdentifierOperand(nesting: Int, state: OperandState): Boolean {
        val handled = scoreIdentifierOrCall(nesting, state.prevKind, state.prevWasThis)
        state.prevKind = handled
        state.prevWasThis = false
        state.consumedAny = true
        return handled == TokenKind.KW_FOR || handled == TokenKind.KW_WHILE || handled == TokenKind.KW_DO
    }

    private fun resolvedPrevKind(kind: TokenKind): TokenKind =
        when (kind) {
            TokenKind.LPAREN -> TokenKind.RPAREN
            TokenKind.LBRACE -> TokenKind.RBRACE
            TokenKind.LBRACKET -> TokenKind.RBRACKET
            else -> kind
        }

    private fun shouldStopExpression(
        kind: TokenKind,
        consumedAny: Boolean,
        prevKind: TokenKind?,
        allowComma: Boolean,
        stopAtAccessor: Boolean
    ): Boolean {
        if (kind == TokenKind.ANDAND || kind == TokenKind.OROR)
            return true
        if (kind == TokenKind.RPAREN || kind == TokenKind.RBRACE || kind == TokenKind.RBRACKET)
            return true
        if (kind == TokenKind.SEMICOLON || kind == TokenKind.ARROW || kind == TokenKind.KW_ELSE)
            return true
        if (kind == TokenKind.COMMA && !allowComma)
            return true
        if (!consumedAny)
            return false

        if (stopAtAccessor && tokens.hadNewlineBefore && isAccessorKeyword())
            return true

        if (tokens.hadNewlineBefore && !continuesAcrossNewline(kind, prevKind))
            return true

        return false
    }

    private fun isAccessorKeyword(): Boolean =
        tokens.kind == TokenKind.IDENTIFIER && (tokens.textEquals("get") || tokens.textEquals("set"))

    private fun continuesAcrossNewline(kind: TokenKind, prevKind: TokenKind?): Boolean {
        if (kind == TokenKind.DOT || kind == TokenKind.SAFE_DOT || kind == TokenKind.OPERATOR)
            return true
        if (prevKind == null)
            return false
        return prevKind == TokenKind.EQ ||
            prevKind == TokenKind.DOT ||
            prevKind == TokenKind.SAFE_DOT ||
            prevKind == TokenKind.OPERATOR ||
            prevKind == TokenKind.LT ||
            prevKind == TokenKind.GT ||
            prevKind == TokenKind.COLON ||
            prevKind == TokenKind.DOUBLE_COLON ||
            prevKind == TokenKind.KW_RETURN ||
            prevKind == TokenKind.KW_THROW ||
            prevKind == TokenKind.BANG
    }

    private fun scoreIdentifierOrCall(
        nesting: Int,
        prevKind: TokenKind?,
        prevWasThis: Boolean
    ): TokenKind {
        val targetName = functionName
        val matchesSelfName = targetName != null && tokens.textEquals(targetName)
        val identLine = tokens.line
        val copiedLen = if (functionTracker != null)
            tokens.copyCurrentText(identScratch)
        else
            0
        val fallbackName = if (functionTracker != null && copiedLen < 0)
            tokens.text
        else
            null
        val hadNewline = tokens.hadNewlineBefore
        tokens.advance()

        if (tokens.kind == TokenKind.AT && !tokens.hadSpaceBefore)
            return scoreLabeledLoopIfPresent(nesting)

        val isQualified = prevKind == TokenKind.DOT || prevKind == TokenKind.SAFE_DOT
        val isCallableRef = prevKind == TokenKind.DOUBLE_COLON
        val isCall = isDirectCallFollower()
        val canBeSelfCall = matchesSelfName && !isCallableRef && (!isQualified || prevWasThis)

        if (canBeSelfCall && isCall) {
            addIncrement(identLine, "recursion", nesting = 0)
            return TokenKind.IDENTIFIER
        }

        if (functionTracker != null && isFunctionReferenceSite(prevKind, isCall, hadNewline)) {
            val name = fallbackName ?: String(identScratch, 0, copiedLen)
            functionTracker.recordCall(name)
        }

        return TokenKind.IDENTIFIER
    }

    private fun isDirectCallFollower(): Boolean =
        tokens.kind == TokenKind.LPAREN ||
            (tokens.kind == TokenKind.LBRACE && !tokens.hadNewlineBefore)

    private fun isFunctionReferenceSite(
        prevKind: TokenKind?,
        isCall: Boolean,
        hadNewline: Boolean
    ): Boolean {
        if (isCall || prevKind == TokenKind.DOUBLE_COLON || tokens.kind == TokenKind.LT)
            return true
        return !hadNewline && isValueToken(prevKind) && isInfixRhsToken(tokens.kind)
    }

    private fun isValueToken(kind: TokenKind?): Boolean =
        kind == TokenKind.IDENTIFIER ||
            kind == TokenKind.LITERAL ||
            kind == TokenKind.RPAREN ||
            kind == TokenKind.RBRACKET ||
            kind == TokenKind.KW_THIS

    private fun isInfixRhsToken(kind: TokenKind): Boolean =
        !tokens.hadNewlineBefore && (
            kind == TokenKind.IDENTIFIER ||
                kind == TokenKind.LITERAL ||
                kind == TokenKind.LPAREN ||
                kind == TokenKind.KW_THIS ||
                kind == TokenKind.BANG
            )

    private fun scoreLabeledLoopIfPresent(nesting: Int): TokenKind {
        tokens.advance()
        return when (tokens.kind) {
            TokenKind.KW_FOR -> {
                scoreLoopWithHeader(nesting, "for")
                TokenKind.KW_FOR
            }
            TokenKind.KW_WHILE -> {
                scoreLoopWithHeader(nesting, "while")
                TokenKind.KW_WHILE
            }
            TokenKind.KW_DO -> {
                scoreDoWhile(nesting)
                TokenKind.KW_DO
            }
            else -> TokenKind.IDENTIFIER
        }
    }

    private fun scoreJump(keyword: String) {
        val jumpLine = tokens.line
        tokens.advance()
        if (tokens.kind == TokenKind.AT && !tokens.hadSpaceBefore) {
            tokens.advance()
            if (tokens.kind == TokenKind.IDENTIFIER && !tokens.hadSpaceBefore) {
                addIncrement(jumpLine, "$keyword@${tokens.text}", nesting = 0)
                tokens.advance()
            }
        }
    }

    private fun scoreReturnOrLabel() {
        tokens.advance()
        if (tokens.kind == TokenKind.AT && !tokens.hadSpaceBefore) {
            tokens.advance()
            if (tokens.kind == TokenKind.IDENTIFIER && !tokens.hadSpaceBefore)
                tokens.advance()
        }
    }

    private fun scoreParenGroup(nesting: Int, inheritedOp: TokenKind?): TokenKind? {
        if (tokens.kind != TokenKind.LPAREN)
            return inheritedOp
        tokens.advance()
        var lastOp = inheritedOp
        var entryCount = 0
        while (tokens.kind != TokenKind.EOF && tokens.kind != TokenKind.RPAREN) {
            val op = scoreLogicalChain(
                nesting = nesting,
                inheritedOp = if (entryCount == 0)
                    lastOp
                else
                    null,
                allowComma = false
            )
            if (entryCount == 0)
                lastOp = op
            entryCount++
            if (tokens.kind == TokenKind.COMMA)
                tokens.advance()
            else if (tokens.kind != TokenKind.RPAREN)
                tokens.advance()
        }
        if (tokens.kind == TokenKind.RPAREN)
            tokens.advance()
        return if (entryCount == 1)
            lastOp
        else
            null
    }

    private fun scoreBracketGroup(nesting: Int) {
        if (tokens.kind != TokenKind.LBRACKET)
            return
        tokens.advance()
        while (tokens.kind != TokenKind.EOF && tokens.kind != TokenKind.RBRACKET) {
            scoreExpression(nesting, allowComma = false)
            if (tokens.kind == TokenKind.COMMA)
                tokens.advance()
            else if (tokens.kind != TokenKind.RBRACKET)
                tokens.advance()
        }
        if (tokens.kind == TokenKind.RBRACKET)
            tokens.advance()
    }

    private fun scoreTemplateExpression(nesting: Int) {
        tokens.advance()
        while (tokens.kind != TokenKind.EOF && tokens.kind != TokenKind.RBRACE) {
            val before = tokens.tokenIndex
            scoreStatement(nesting)
            if (tokens.kind == TokenKind.SEMICOLON)
                tokens.advance()
            if (tokens.tokenIndex == before)
                tokens.advance()
        }
        if (tokens.kind == TokenKind.RBRACE)
            tokens.advance()
    }

    private fun skipTypeArgs() {
        if (tokens.kind != TokenKind.LT)
            return
        tokens.advance()
        var depth = 1
        while (tokens.kind != TokenKind.EOF && depth > 0) {
            if (tokens.kind == TokenKind.LT)
                depth++
            else if (tokens.kind == TokenKind.GT)
                depth--
            else if (tokens.kind == TokenKind.LBRACE || tokens.kind == TokenKind.SEMICOLON)
                return
            tokens.advance()
        }
    }

    private fun isStatementStart(kind: TokenKind): Boolean =
        kind == TokenKind.KW_IF ||
            kind == TokenKind.KW_WHEN ||
            kind == TokenKind.KW_FOR ||
            kind == TokenKind.KW_WHILE ||
            kind == TokenKind.KW_DO ||
            kind == TokenKind.KW_TRY ||
            kind == TokenKind.KW_VAL ||
            kind == TokenKind.KW_VAR ||
            kind == TokenKind.KW_FUN ||
            kind == TokenKind.KW_RETURN ||
            kind == TokenKind.KW_THROW

    private fun addIncrement(line: Int, reason: String, nesting: Int) {
        val target = collected ?: ArrayList<Increment>(4).also { collected = it }
        target.add(Increment(line = line, reason = reason, base = 1, nesting = nesting))
    }
}
