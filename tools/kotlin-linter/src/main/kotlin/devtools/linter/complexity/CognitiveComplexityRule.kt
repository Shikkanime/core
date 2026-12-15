package devtools.linter.complexity

import devtools.linter.FunctionReport
import devtools.linter.kdoc.KDocBuffer
import devtools.linter.kdoc.KDocOptions
import devtools.linter.unused.FunctionUsageTracker
import devtools.linter.unused.UnusedImportTracker
import java.io.Reader
import java.io.StringReader

object CognitiveComplexityRule {
    private val REUSABLE_KDOC_BUFFER: ThreadLocal<KDocBuffer> = ThreadLocal.withInitial(::KDocBuffer)

    /**
     * Analyzes a single Kotlin source string in memory using the streaming Kotlin lexer and parser.
     *
     * @param source Kotlin source code to analyze.
     * @param displayPath Logical path recorded in each resulting [FunctionReport].
     * @return Ordered list of [FunctionReport] entries discovered in [source].
     * @see FunctionReport
     */
    fun analyzeSource(source: CharSequence, displayPath: String = "<memory>"): List<FunctionReport> =
        analyzeReader(StringReader(source.toString()), displayPath)

    /**
     * Analyzes Kotlin source streamed from [reader] in a single buffered pass while optionally
     * forwarding every read chunk to [onChunk].
     *
     * @param reader Buffered character stream to read once until EOF.
     * @param displayPath Logical path recorded in each resulting [FunctionReport].
     * @param onChunk Optional callback invoked for every buffered chunk read from [reader].
     * @return Ordered list of [FunctionReport] entries discovered in the stream.
     * @see KotlinTokenStream
     * @see KotlinComplexityParser
     */
    fun analyzeReader(
        reader: Reader,
        displayPath: String,
        onChunk: ((CharArray, Int, Int) -> Unit)? = null
    ): List<FunctionReport> =
        analyzeAllRules(
            reader = reader,
            displayPath = displayPath,
            scoreComplexity = true,
            checkUnusedImports = false,
            checkUnusedFunctions = false,
            kdocOptions = KDocOptions(enabled = false),
            checkConstantOrder = false,
            onChunk = onChunk
        ).complexityReports

    /**
     * Executes complexity, unused-import, function-usage, KDoc, and constant-order analysis in one
     * single streaming pass.
     *
     * @param reader Character stream to consume once until EOF.
     * @param displayPath Logical display path for reported findings.
     * @param scoreComplexity Whether to compute Sonar S3776 complexity increments.
     * @param checkUnusedImports Whether to track unused imports in this file.
     * @param checkUnusedFunctions Whether to collect function declarations and call sites.
     * @param kdocOptions KDoc completeness validation options for this file.
     * @param checkConstantOrder Whether to verify constants appear at the start of classes.
     * @param onChunk Optional chunk listener (for example [LineLengthStreamScanner]).
     * @return [ParsedFileResult] containing all enabled rule outputs for this file.
     * @see ParsedFileResult
     */
    internal fun analyzeAllRules(
        reader: Reader,
        displayPath: String,
        scoreComplexity: Boolean,
        checkUnusedImports: Boolean,
        checkUnusedFunctions: Boolean,
        kdocOptions: KDocOptions = KDocOptions(enabled = false),
        checkConstantOrder: Boolean = false,
        onChunk: ((CharArray, Int, Int) -> Unit)? = null
    ): ParsedFileResult {
        val importTracker = if (checkUnusedImports)
            UnusedImportTracker(displayPath)
        else
            null
        val functionTracker = if (checkUnusedFunctions)
            FunctionUsageTracker()
        else
            null
        val kdocBuffer = if (kdocOptions.enabled) {
            REUSABLE_KDOC_BUFFER.get().also(KDocBuffer::resetForNewFile)
        } else {
            null
        }

        val stream = KotlinTokenStream(
            reader = reader,
            onChunk = onChunk,
            importTracker = importTracker,
            kdocBuffer = kdocBuffer
        )
        return KotlinComplexityParser(
            tokens = stream,
            displayPath = displayPath,
            scoreComplexity = scoreComplexity,
            importTracker = importTracker,
            functionTracker = functionTracker,
            kdocOptions = kdocOptions,
            checkConstantOrder = checkConstantOrder
        ).parseAll()
    }
}
