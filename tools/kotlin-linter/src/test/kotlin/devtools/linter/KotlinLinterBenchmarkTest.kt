package devtools.linter

import java.io.Reader
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.path.createDirectories
import kotlin.io.path.fileSize
import kotlin.io.path.writeText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class KotlinLinterBenchmarkTest {
    companion object {
        private const val WARMUP_PASSES: Int = 3
        private const val MEASURED_PASSES: Int = 3
        private const val MAX_BENCHMARK_MILLIS: Long = 50L

        @BeforeAll
        @JvmStatic
        fun warmUpJvm(@TempDir warmupDir: Path) {
            val dir = warmupDir.resolve("warmup").createDirectories()
            for (index in 0 until 100) {
                dir.resolve("Warm$index.kt").writeText(
                    """
                    package warm

                    /**
                     * Warmup class exercising all six lint rules.
                     */
                    class Warm$index {
                        companion object {
                            const val LIMIT = 10
                        }

                        /**
                         * Sample documented function.
                         *
                         * @param x Value to check.
                         * @param flag Control flag.
                         * @return Result value.
                         * @see Warm$index
                         */
                        fun work(x: Int, flag: Boolean): Int =
                            if (x > 0 && flag) x else LIMIT
                    }
                    """.trimIndent()
                )
            }
            repeat(8) {
                KotlinLinterEngine.lintPaths(
                    roots = listOf(dir),
                    baseDirectory = dir,
                    request = LintRequest()
                )
            }
        }
    }

    @TempDir
    lateinit var workspaceDir: Path

    @Test
    fun `reads every file from disk strictly once across all enabled rules`() {
        val root = generateSyntheticProject(fileCount = 24)
        val scriptFile = root.resolve("build.gradle.kts")
        scriptFile.writeText("val ok = 1\n")

        val openCounts = ConcurrentHashMap<Path, AtomicInteger>()
        val countingReaderFactory: (Path) -> Reader = { path ->
            openCounts.computeIfAbsent(path) { AtomicInteger(0) }.incrementAndGet()
            Files.newBufferedReader(path, StandardCharsets.UTF_8)
        }

        val summary = KotlinLinterEngine.lintPaths(
            roots = listOf(root, scriptFile),
            baseDirectory = root,
            request = LintRequest(),
            readerFactory = countingReaderFactory
        )

        assertEquals(25, summary.analyzedFiles)
        assertEquals(25, openCounts.size)
        assertTrue(openCounts.values.all { it.get() == 1 })
        assertEquals(120, summary.complexityReports.size)
    }

    @Test
    fun `streams multi-megabyte Kotlin file above 2_5 MB without full-string read`() {
        val root = workspaceDir.resolve("large-file").createDirectories()
        val hugeFile = root.resolve("GeneratedHuge.kt")
        val functionCount = 16_000
        Files.newBufferedWriter(hugeFile, StandardCharsets.UTF_8).use { writer ->
            writer.write("package huge\n\n")
            for (index in 0 until functionCount) {
                writer.write("fun fn$index(a: Int, b: Boolean): Int {\n")
                writer.write("    if (a > 0 && b)\n")
                writer.write("        return a + 1\n")
                writer.write("    return 0\n")
                writer.write("}\n")
                writer.write("// padding comment for realistic file size line #$index 0123456789abcdef0123456789abcdef\n")
            }
            writer.write("val deliberateLongLine = \"${"x".repeat(120)}\"\n")
        }

        val sizeBytes = hugeFile.fileSize()
        assertTrue(sizeBytes > 2_600_000L, "Expected file > 2.5 MB, got $sizeBytes bytes")

        // Warmup runs to stabilize C2 JIT before measuring steady-state streaming latency.
        repeat(WARMUP_PASSES) {
            KotlinLinterEngine.lintPaths(
                roots = listOf(hugeFile),
                baseDirectory = root,
                request = LintRequest()
            )
        }

        val openCount = AtomicInteger(0)
        val startNanos = System.nanoTime()
        val summary = KotlinLinterEngine.lintPaths(
            roots = listOf(hugeFile),
            baseDirectory = root,
            request = LintRequest(),
            readerFactory = { path ->
                openCount.incrementAndGet()
                FastUtf8Reader(Files.newInputStream(path))
            }
        )
        val elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000L

        println(
            "[BENCHMARK >2.5MB file] size=${sizeBytes / 1024}KiB, " +
                "functions=${summary.complexityReports.size}, " +
                "lineViolations=${summary.lineLengthViolations.size}, " +
                "elapsed=${elapsedMillis}ms"
        )

        assertEquals(1, openCount.get())
        assertEquals(functionCount, summary.complexityReports.size)
        assertTrue(summary.complexityReports.all { it.complexity == 2 })
        assertEquals(1, summary.lineLengthViolations.size)
        assertTrue(
            elapsedMillis <= MAX_BENCHMARK_MILLIS,
            "Expected >2.5 MB file lint <= ${MAX_BENCHMARK_MILLIS}ms, but took ${elapsedMillis}ms"
        )
    }

    @Test
    fun `full lint over 500 Kotlin files completes under 50ms`() {
        val root = generateSyntheticProject(fileCount = 500)

        // Warmup runs to stabilize C2 JIT (mirrors warm Gradle daemon behavior).
        repeat(WARMUP_PASSES) {
            runFullPass(root)
        }

        val (summary, elapsedMillis) = measureMedian { runFullPass(root) }

        println(
            "[BENCHMARK 500 files] files=${summary.analyzedFiles}, " +
                "functions=${summary.complexityReports.size}, " +
                "lineViolations=${summary.lineLengthViolations.size}, " +
                "elapsed=${elapsedMillis}ms"
        )

        assertEquals(500, summary.analyzedFiles)
        assertEquals(2500, summary.complexityReports.size)
        assertEquals(0, summary.lineLengthViolations.size)
        assertTrue(
            elapsedMillis <= MAX_BENCHMARK_MILLIS,
            "Expected 500-file full lint <= ${MAX_BENCHMARK_MILLIS}ms, but took ${elapsedMillis}ms"
        )
    }

    @Test
    fun `full lint over 1000 Kotlin files completes under 50ms`() {
        val root = generateSyntheticProject(fileCount = 1_000)

        repeat(WARMUP_PASSES) {
            runFullPass(root)
        }

        val (summary, elapsedMillis) = measureMedian { runFullPass(root) }

        println(
            "[BENCHMARK 1000 files] files=${summary.analyzedFiles}, " +
                "functions=${summary.complexityReports.size}, " +
                "lineViolations=${summary.lineLengthViolations.size}, " +
                "elapsed=${elapsedMillis}ms"
        )

        assertEquals(1_000, summary.analyzedFiles)
        assertEquals(5_000, summary.complexityReports.size)
        assertEquals(0, summary.lineLengthViolations.size)
        assertTrue(
            elapsedMillis <= MAX_BENCHMARK_MILLIS,
            "Expected 1000-file full lint <= ${MAX_BENCHMARK_MILLIS}ms, but took ${elapsedMillis}ms"
        )
    }

    private fun measureMedian(block: () -> LintSummary): Pair<LintSummary, Long> {
        val timings = LongArray(MEASURED_PASSES)
        lateinit var lastSummary: LintSummary
        for (i in 0 until MEASURED_PASSES) {
            val start = System.nanoTime()
            lastSummary = block()
            timings[i] = (System.nanoTime() - start) / 1_000_000L
        }
        timings.sort()
        return lastSummary to timings[MEASURED_PASSES / 2]
    }

    private fun runFullPass(root: Path): LintSummary =
        KotlinLinterEngine.lintPaths(
            roots = listOf(root),
            baseDirectory = root,
            request = LintRequest()
        )

    private fun generateSyntheticProject(fileCount: Int): Path {
        val root = workspaceDir.resolve("project-$fileCount").createDirectories()
        val packageDirs = (0 until 10).map { moduleIndex ->
            root.resolve("module$moduleIndex/src/main/kotlin/pkg$moduleIndex").createDirectories()
        }

        for (index in 0 until fileCount) {
            val dir = packageDirs[index % packageDirs.size]
            dir.resolve("Service$index.kt").writeText(buildRealisticKotlinFile(index))
        }
        return root
    }

    private fun buildRealisticKotlinFile(index: Int): String =
        """
        package pkg${index % 10}

        /**
         * Synthetic service file #$index exercising control flow, lambdas, try/catch, and KDoc.
         */
        class Service$index(private val factor: Int) {
            fun classify(input: Int, enabled: Boolean): String {
                if (!enabled || input < 0)
                    return "skipped"
                return when {
                    input == 0 -> "zero"
                    input < factor -> "below"
                    else -> "above"
                }
            }

            fun aggregate(items: List<Int>): Int {
                var total = 0
                for (item in items) {
                    if (item > 0 && item % 2 == 0)
                        total += item
                }
                return total
            }

            fun safeTransform(raw: List<String?>): List<String> =
                raw.mapNotNull { entry ->
                    val cleaned = entry?.trim() ?: return@mapNotNull null
                    if (cleaned.isEmpty())
                        return@mapNotNull null
                    cleaned.uppercase()
                }

            fun guardedCall(value: String): Int {
                return try {
                    value.toInt()
                } catch (e: NumberFormatException) {
                    -1
                }
            }

            fun countDown(remaining: Int): Int =
                if (remaining <= 0)
                    0
                else
                    countDown(remaining - 1)
        }
        """.trimIndent()
}
