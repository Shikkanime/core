package devtools.linter

import devtools.linter.complexity.CognitiveComplexityRule
import devtools.linter.complexity.ParsedFileResult
import devtools.linter.kdoc.KDocOptions
import devtools.linter.linelength.LineLengthStreamScanner
import devtools.linter.unused.DeclaredFunction
import java.io.File
import java.io.FileInputStream
import java.io.Reader
import java.nio.file.Path

data class LintRequest(
    val complexityEnabled: Boolean = true,
    val complexitySuffixes: Set<String> = LinterDefaults.COMPLEXITY_SUFFIXES,
    val lineLengthEnabled: Boolean = true,
    val lineLengthSuffixes: Set<String> = LinterDefaults.LINE_LENGTH_SUFFIXES,
    val maxLineLength: Int = LinterDefaults.MAX_LINE_LENGTH,
    val unusedImportsEnabled: Boolean = true,
    val unusedImportsSuffixes: Set<String> = LinterDefaults.UNUSED_IMPORT_SUFFIXES,
    val unusedFunctionsEnabled: Boolean = true,
    val unusedFunctionsSuffixes: Set<String> = LinterDefaults.UNUSED_FUNCTION_SUFFIXES,
    val checkPublicFunctions: Boolean = true,
    val unusedFunctionExcludedPaths: Set<String> = emptySet(),
    val kdocEnabled: Boolean = true,
    val kdocIncludePrivate: Boolean = true,
    val kdocRequireReturn: Boolean = true,
    val kdocRequireSee: Boolean = true,
    val kdocExcludeTestFiles: Boolean = true,
    val kdocSuffixes: Set<String> = LinterDefaults.KDOC_SUFFIXES,
    val constantOrderEnabled: Boolean = true,
    val constantOrderSuffixes: Set<String> = LinterDefaults.CONSTANT_ORDER_SUFFIXES,
    val excludedDirectories: Set<String> = LinterDefaults.EXCLUDED_DIRECTORIES
)

object KotlinLinterEngine {
    private data class FileLintResult(
        val complexityReports: List<FunctionReport>,
        val lineLengthViolations: List<LineLengthViolation>,
        val unusedImports: List<UnusedImportViolation>,
        val unusedPrivateFunctions: List<UnusedFunctionViolation>,
        val nonPrivateDeclarations: List<DeclaredFunction>,
        val calledNames: Set<String>,
        val kdocViolations: List<KDocViolation>,
        val constantOrderViolations: List<ConstantOrderViolation>
    )

    private const val PARALLEL_THRESHOLD: Int = 8

    private val EMPTY_PARSED_RESULT = ParsedFileResult(
        complexityReports = emptyList(),
        unusedImports = emptyList(),
        unusedPrivateFunctions = emptyList(),
        nonPrivateDeclarations = emptyList(),
        calledNames = emptySet(),
        kdocViolations = emptyList(),
        constantOrderViolations = emptyList()
    )

    private val DISABLED_KDOC_OPTIONS = KDocOptions(enabled = false)

    private val REUSABLE_LINE_BUFFER: ThreadLocal<CharArray> = ThreadLocal.withInitial {
        CharArray(16_384)
    }

    /**
     * Discovers matching project files once and executes all enabled lint rules in a single
     * parallel buffered pass, reading each file from disk strictly once.
     *
     * @param roots Files or directories to scan.
     * @param baseDirectory Optional base directory used to render relative display paths.
     * @param request Rule selection, suffixes, thresholds, and directory exclusions.
     * @param readerFactory Optional strategy used to open a [Reader] once per discovered file.
     * @return Aggregated [LintSummary] across all analyzed files and enabled rules.
     * @see LintRequest
     * @see LintSummary
     */
    fun lintPaths(
        roots: List<Path>,
        baseDirectory: Path? = null,
        request: LintRequest = LintRequest(),
        readerFactory: ((Path) -> Reader)? = null
    ): LintSummary {
        val startNanos = System.nanoTime()
        val unionSuffixes = collectActiveSuffixes(request)
        if (unionSuffixes.isEmpty())
            return emptySummary(startNanos)

        val files = FileScanner.discoverRawFiles(roots, unionSuffixes, request.excludedDirectories)
        if (files.isEmpty())
            return emptySummary(startNanos)

        val basePrefix = FileScanner.buildBasePrefix(baseDirectory)
        val activeKDocOptions = if (request.kdocEnabled) {
            KDocOptions(
                enabled = true,
                includePrivate = request.kdocIncludePrivate,
                requireReturn = request.kdocRequireReturn,
                requireSee = request.kdocRequireSee
            )
        } else {
            DISABLED_KDOC_OPTIONS
        }
        val perFileResults = analyzeAll(files, basePrefix, request, activeKDocOptions, readerFactory)
        return aggregateResults(files.size, perFileResults, request, startNanos)
    }

    private fun aggregateResults(
        fileCount: Int,
        perFileResults: List<FileLintResult>,
        request: LintRequest,
        startNanos: Long
    ): LintSummary {
        var totalComplexity = 0
        var totalLineLength = 0
        var totalUnusedImports = 0
        var totalKDoc = 0
        var totalConstantOrder = 0
        for (result in perFileResults) {
            totalComplexity += result.complexityReports.size
            totalLineLength += result.lineLengthViolations.size
            totalUnusedImports += result.unusedImports.size
            totalKDoc += result.kdocViolations.size
            totalConstantOrder += result.constantOrderViolations.size
        }

        val complexityReports = ArrayList<FunctionReport>(totalComplexity)
        val lineLengthViolations = ArrayList<LineLengthViolation>(totalLineLength)
        val unusedImports = ArrayList<UnusedImportViolation>(totalUnusedImports)
        val unusedFunctions = ArrayList<UnusedFunctionViolation>()
        val kdocViolations = ArrayList<KDocViolation>(totalKDoc)
        val constantOrderViolations = ArrayList<ConstantOrderViolation>(totalConstantOrder)

        for (result in perFileResults) {
            complexityReports.addAll(result.complexityReports)
            lineLengthViolations.addAll(result.lineLengthViolations)
            unusedImports.addAll(result.unusedImports)
            appendFilteredPrivateUnused(result.unusedPrivateFunctions, request, unusedFunctions)
            kdocViolations.addAll(result.kdocViolations)
            constantOrderViolations.addAll(result.constantOrderViolations)
        }

        if (request.unusedFunctionsEnabled)
            appendCrossFileUnusedFunctions(perFileResults, request, unusedFunctions)

        val elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000L
        return LintSummary(
            analyzedFiles = fileCount,
            complexityReports = complexityReports,
            lineLengthViolations = lineLengthViolations,
            unusedImports = unusedImports,
            unusedFunctions = unusedFunctions,
            kdocViolations = kdocViolations,
            constantOrderViolations = constantOrderViolations,
            durationMillis = elapsedMillis
        )
    }

    private fun appendFilteredPrivateUnused(
        candidates: List<UnusedFunctionViolation>,
        request: LintRequest,
        target: MutableList<UnusedFunctionViolation>
    ) {
        if (request.unusedFunctionExcludedPaths.isEmpty()) {
            target.addAll(candidates)
            return
        }
        for (violation in candidates) {
            if (!isExcludedPath(violation.path, request.unusedFunctionExcludedPaths))
                target.add(violation)
        }
    }

    private fun appendCrossFileUnusedFunctions(
        perFileResults: List<FileLintResult>,
        request: LintRequest,
        target: MutableList<UnusedFunctionViolation>
    ) {
        val globalCalledNames = HashSet<String>(256)
        for (result in perFileResults)
            globalCalledNames.addAll(result.calledNames)

        for (result in perFileResults) {
            for (decl in result.nonPrivateDeclarations) {
                if (!shouldReportNonPrivate(decl, request))
                    continue
                if (decl.simpleName !in globalCalledNames) {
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
        }
    }

    private fun shouldReportNonPrivate(decl: DeclaredFunction, request: LintRequest): Boolean {
        if (decl.visibility == "public" && !request.checkPublicFunctions)
            return false
        return !isExcludedPath(decl.path, request.unusedFunctionExcludedPaths)
    }

    private fun isExcludedPath(path: String, excludedPrefixes: Set<String>): Boolean {
        for (prefix in excludedPrefixes) {
            if (path.startsWith(prefix))
                return true
        }
        return false
    }

    private fun analyzeAll(
        files: List<File>,
        basePrefix: String?,
        request: LintRequest,
        activeKDocOptions: KDocOptions,
        readerFactory: ((Path) -> Reader)?
    ): List<FileLintResult> {
        if (files.size < PARALLEL_THRESHOLD) {
            return files.map { file ->
                lintSingleFile(file, basePrefix, request, activeKDocOptions, readerFactory)
            }
        }

        return files.parallelStream()
            .map { file ->
                lintSingleFile(file, basePrefix, request, activeKDocOptions, readerFactory)
            }
            .toList()
    }

    private fun lintSingleFile(
        file: File,
        basePrefix: String?,
        request: LintRequest,
        activeKDocOptions: KDocOptions,
        readerFactory: ((Path) -> Reader)?
    ): FileLintResult {
        val displayPath = FileScanner.formatDisplayPath(file, basePrefix)
        val runComplexity = shouldRunRule(request.complexityEnabled, displayPath, request.complexitySuffixes)
        val runLineLength = shouldRunRule(request.lineLengthEnabled, displayPath, request.lineLengthSuffixes)
        val runUnusedImports = shouldRunRule(request.unusedImportsEnabled, displayPath, request.unusedImportsSuffixes)
        val runUnusedFunctions = shouldRunRule(
            request.unusedFunctionsEnabled,
            displayPath,
            request.unusedFunctionsSuffixes
        )
        val runKDoc = shouldRunKDoc(displayPath, request)
        val runConstantOrder = shouldRunRule(
            request.constantOrderEnabled,
            displayPath,
            request.constantOrderSuffixes
        )
        val needsTokenParse = runComplexity ||
            runUnusedImports ||
            runUnusedFunctions ||
            runKDoc ||
            runConstantOrder

        val lineScanner = if (runLineLength)
            LineLengthStreamScanner(displayPath, request.maxLineLength)
        else
            null

        val kdocOptions = if (runKDoc)
            activeKDocOptions
        else
            DISABLED_KDOC_OPTIONS

        val parsed = openFileReader(file, readerFactory).use { activeReader ->
            if (needsTokenParse) {
                CognitiveComplexityRule.analyzeAllRules(
                    reader = activeReader,
                    displayPath = displayPath,
                    scoreComplexity = runComplexity,
                    checkUnusedImports = runUnusedImports,
                    checkUnusedFunctions = runUnusedFunctions,
                    kdocOptions = kdocOptions,
                    checkConstantOrder = runConstantOrder
                ) { chunk, offset, count ->
                    lineScanner?.feed(chunk, offset, count)
                }
            } else {
                streamChunks(activeReader) { chunk, count ->
                    lineScanner?.feed(chunk, count)
                }
                EMPTY_PARSED_RESULT
            }
        }

        val lineLengthViolations = lineScanner?.finish() ?: emptyList()
        return FileLintResult(
            complexityReports = parsed.complexityReports,
            lineLengthViolations = lineLengthViolations,
            unusedImports = parsed.unusedImports,
            unusedPrivateFunctions = parsed.unusedPrivateFunctions,
            nonPrivateDeclarations = parsed.nonPrivateDeclarations,
            calledNames = parsed.calledNames,
            kdocViolations = parsed.kdocViolations,
            constantOrderViolations = parsed.constantOrderViolations
        )
    }

    private fun shouldRunKDoc(displayPath: String, request: LintRequest): Boolean {
        if (!shouldRunRule(request.kdocEnabled, displayPath, request.kdocSuffixes))
            return false
        if (request.kdocExcludeTestFiles && isTestPath(displayPath))
            return false
        return true
    }

    private fun isTestPath(displayPath: String): Boolean =
        displayPath.contains("/test/") ||
            displayPath.startsWith("src/test/") ||
            displayPath.contains("/integrationTest/") ||
            displayPath.contains("/perfTest/")

    private fun openFileReader(file: File, readerFactory: ((Path) -> Reader)?): Reader =
        if (readerFactory != null)
            readerFactory(file.toPath())
        else
            FastUtf8Reader(FileInputStream(file))

    private fun streamChunks(reader: Reader, onChunk: (CharArray, Int) -> Unit) {
        val buffer = REUSABLE_LINE_BUFFER.get()
        while (true) {
            val readCount = reader.read(buffer, 0, buffer.size)
            if (readCount <= 0)
                break
            onChunk(buffer, readCount)
        }
    }

    private fun shouldRunRule(enabled: Boolean, displayPath: String, suffixes: Set<String>): Boolean =
        enabled && matchesAnySuffix(displayPath, suffixes)

    private fun matchesAnySuffix(path: String, suffixes: Set<String>): Boolean =
        suffixes.any { suffix -> path.endsWith(suffix) }

    private fun collectActiveSuffixes(request: LintRequest): Set<String> {
        val result = LinkedHashSet<String>()
        if (request.complexityEnabled)
            result.addAll(request.complexitySuffixes)
        if (request.lineLengthEnabled)
            result.addAll(request.lineLengthSuffixes)
        if (request.unusedImportsEnabled)
            result.addAll(request.unusedImportsSuffixes)
        if (request.unusedFunctionsEnabled)
            result.addAll(request.unusedFunctionsSuffixes)
        if (request.kdocEnabled)
            result.addAll(request.kdocSuffixes)
        if (request.constantOrderEnabled)
            result.addAll(request.constantOrderSuffixes)
        return result
    }

    private fun emptySummary(startNanos: Long): LintSummary =
        LintSummary(
            analyzedFiles = 0,
            complexityReports = emptyList(),
            lineLengthViolations = emptyList(),
            unusedImports = emptyList(),
            unusedFunctions = emptyList(),
            kdocViolations = emptyList(),
            constantOrderViolations = emptyList(),
            durationMillis = (System.nanoTime() - startNanos) / 1_000_000L
        )
}
