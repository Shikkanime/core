package devtools.linter

import com.sun.management.OperatingSystemMXBean
import com.sun.management.ThreadMXBean
import java.lang.management.GarbageCollectorMXBean
import java.lang.management.ManagementFactory
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.fileSize
import kotlin.io.path.writeText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class KotlinLinterResourceProfileTest {
    private data class ResourceSnapshot(
        val wallMillis: Long,
        val processCpuMillis: Long,
        val totalAllocatedBytes: Long,
        val heapDeltaBytes: Long,
        val retainedHeapAfterGcBytes: Long,
        val gcCountDelta: Long,
        val gcTimeDeltaMs: Long
    )

    companion object {
        private val threadMxBean: ThreadMXBean =
            (ManagementFactory.getThreadMXBean() as ThreadMXBean).apply {
                if (isThreadCpuTimeSupported && !isThreadCpuTimeEnabled)
                    isThreadCpuTimeEnabled = true
                if (isThreadAllocatedMemorySupported && !isThreadAllocatedMemoryEnabled)
                    isThreadAllocatedMemoryEnabled = true
            }

        private val osMxBean: OperatingSystemMXBean =
            ManagementFactory.getOperatingSystemMXBean() as OperatingSystemMXBean

        private val gcBeans: List<GarbageCollectorMXBean> =
            ManagementFactory.getGarbageCollectorMXBeans()
    }

    @TempDir
    lateinit var workspaceDir: Path

    @Test
    fun `profiles CPU allocations and GC on 1000 Kotlin files with all 6 rules`() {
        val root = generateProject(fileCount = 1_000)
        repeat(4) {
            KotlinLinterEngine.lintPaths(listOf(root), root, LintRequest())
        }

        lateinit var summary: LintSummary
        val stats = profileResources {
            summary = KotlinLinterEngine.lintPaths(listOf(root), root, LintRequest())
        }

        printReport("1000 files (5000 fns, 6 rules)", stats, summary.analyzedFiles)

        assertEquals(1_000, summary.analyzedFiles)
        assertEquals(5_000, summary.complexityReports.size)
        assertTrue(
            stats.totalAllocatedBytes < 40L * 1024L * 1024L,
            "Expected total allocations < 40 MiB, got ${formatMiB(stats.totalAllocatedBytes)}"
        )
        assertTrue(
            stats.retainedHeapAfterGcBytes < 10L * 1024L * 1024L,
            "Expected retained heap < 10 MiB, got ${formatMiB(stats.retainedHeapAfterGcBytes)}"
        )
    }

    @Test
    fun `profiles streaming CPU and memory on a 10 MB single Kotlin file`() {
        val root = workspaceDir.resolve("huge-10mb").createDirectories()
        val hugeFile = root.resolve("Generated10MB.kt")
        val functionCount = 70_000
        Files.newBufferedWriter(hugeFile, StandardCharsets.UTF_8).use { writer ->
            writer.write("package huge\n\n")
            for (index in 0 until functionCount) {
                writer.write("fun fn$index(a: Int, b: Boolean): Int {\n")
                writer.write("    if (a > 0 && b)\n")
                writer.write("        return a + 1\n")
                writer.write("    return 0\n")
                writer.write("}\n")
                writer.write(
                    "// padding comment #$index 0123456789abcdef0123456789abcdef0123456789\n"
                )
            }
        }
        val fileBytes = hugeFile.fileSize()
        assertTrue(fileBytes > 10L * 1024L * 1024L, "Expected > 10 MiB file, got $fileBytes bytes")

        repeat(2) {
            KotlinLinterEngine.lintPaths(listOf(hugeFile), root, LintRequest())
        }

        var analyzedFunctions = 0
        val stats = profileResources {
            val summary = KotlinLinterEngine.lintPaths(listOf(hugeFile), root, LintRequest())
            analyzedFunctions = summary.complexityReports.size
        }

        val throughputMbPerSec = if (stats.wallMillis > 0)
            (fileBytes.toDouble() / (1024.0 * 1024.0)) / (stats.wallMillis / 1000.0)
        else
            0.0

        printReport(
            label = "10 MiB file (${fileBytes / (1024 * 1024)} MiB, $functionCount fns, " +
                "%.1f MiB/s)".format(throughputMbPerSec),
            stats = stats,
            fileCount = 1
        )

        assertEquals(functionCount, analyzedFunctions)
        assertTrue(
            stats.wallMillis < 250L,
            "Expected 10 MiB single-core lint < 250ms, got ${stats.wallMillis}ms"
        )
        assertTrue(
            stats.retainedHeapAfterGcBytes < 5L * 1024L * 1024L,
            "Expected retained heap after GC < 5 MiB, got ${formatMiB(stats.retainedHeapAfterGcBytes)}"
        )
    }

    @Test
    fun `verifies zero ThreadLocal or heap leak across 50 consecutive full lint runs`() {
        val root = generateProject(fileCount = 200)
        repeat(5) {
            KotlinLinterEngine.lintPaths(listOf(root), root, LintRequest())
        }

        forceGc()
        val heapBefore = usedHeapBytes()
        val (gcCountBefore, gcTimeBefore) = gcStats()
        val cpuBefore = osMxBean.processCpuTime
        val startNanos = System.nanoTime()

        val iterations = 50
        repeat(iterations) {
            val summary = KotlinLinterEngine.lintPaths(listOf(root), root, LintRequest())
            assertEquals(200, summary.analyzedFiles)
        }

        val totalWallMs = (System.nanoTime() - startNanos) / 1_000_000L
        val totalCpuMs = (osMxBean.processCpuTime - cpuBefore) / 1_000_000L
        val (gcCountAfter, gcTimeAfter) = gcStats()

        forceGc()
        val retainedGrowth = usedHeapBytes() - heapBefore

        println(
            "[PROFILE 50x200 files (10000 lints)] totalWall=${totalWallMs}ms " +
                "(avg=%.1fms/run), processCpu=${totalCpuMs}ms, ".format(totalWallMs.toDouble() / iterations) +
                "gc=${gcCountAfter - gcCountBefore} (${gcTimeAfter - gcTimeBefore}ms), " +
                "retainedHeapGrowth=${formatMiB(retainedGrowth)}"
        )

        assertTrue(
            retainedGrowth < 4L * 1024L * 1024L,
            "Potential memory leak: retained heap grew by ${formatMiB(retainedGrowth)} over 50 runs"
        )
    }

    @Test
    fun `profiles CPU and memory on real parent repository when available`() {
        val repoRoot = Path.of("..", "..").toAbsolutePath().normalize()
        if (!Files.isRegularFile(repoRoot.resolve("settings.gradle.kts")))
            return

        repeat(3) {
            KotlinLinterEngine.lintPaths(listOf(repoRoot), repoRoot, LintRequest())
        }

        lateinit var summary: LintSummary
        val stats = profileResources {
            summary = KotlinLinterEngine.lintPaths(listOf(repoRoot), repoRoot, LintRequest())
        }

        printReport(
            label = "Real repo (${summary.analyzedFiles} files, " +
                "${summary.complexityReports.size} fns, 6 rules)",
            stats = stats,
            fileCount = summary.analyzedFiles
        )

        assertTrue(
            stats.totalAllocatedBytes < 15L * 1024L * 1024L,
            "Expected real repo allocations < 15 MiB, got ${formatMiB(stats.totalAllocatedBytes)}"
        )
        assertTrue(
            stats.retainedHeapAfterGcBytes < 2L * 1024L * 1024L,
            "Expected real repo retained heap < 2 MiB, got ${formatMiB(stats.retainedHeapAfterGcBytes)}"
        )
        assertTrue(
            stats.gcTimeDeltaMs <= 10L,
            "Expected real repo GC pause <= 10ms, got ${stats.gcTimeDeltaMs}ms"
        )
    }

    private fun profileResources(block: () -> Unit): ResourceSnapshot {
        forceGc()
        val heapBefore = usedHeapBytes()
        val allocBefore = totalAllocatedBytesAllThreads()
        val (gcCountBefore, gcTimeBefore) = gcStats()
        val cpuBefore = osMxBean.processCpuTime
        val startNanos = System.nanoTime()

        block()

        val wallMillis = (System.nanoTime() - startNanos) / 1_000_000L
        val processCpuMillis = (osMxBean.processCpuTime - cpuBefore) / 1_000_000L
        val allocDelta = (totalAllocatedBytesAllThreads() - allocBefore).coerceAtLeast(0L)
        val heapDelta = usedHeapBytes() - heapBefore
        val (gcCountAfter, gcTimeAfter) = gcStats()

        forceGc()
        val retainedAfterGc = (usedHeapBytes() - heapBefore).coerceAtLeast(0L)

        return ResourceSnapshot(
            wallMillis = wallMillis,
            processCpuMillis = processCpuMillis,
            totalAllocatedBytes = allocDelta,
            heapDeltaBytes = heapDelta,
            retainedHeapAfterGcBytes = retainedAfterGc,
            gcCountDelta = gcCountAfter - gcCountBefore,
            gcTimeDeltaMs = gcTimeAfter - gcTimeBefore
        )
    }

    private fun totalAllocatedBytesAllThreads(): Long {
        val ids = threadMxBean.allThreadIds
        val perThread = threadMxBean.getThreadAllocatedBytes(ids)
        var sum = 0L
        for (bytes in perThread) {
            if (bytes > 0L)
                sum += bytes
        }
        return sum
    }

    private fun usedHeapBytes(): Long {
        val runtime = Runtime.getRuntime()
        return runtime.totalMemory() - runtime.freeMemory()
    }

    private fun gcStats(): Pair<Long, Long> {
        var count = 0L
        var time = 0L
        for (bean in gcBeans) {
            if (bean.collectionCount > 0)
                count += bean.collectionCount
            if (bean.collectionTime > 0)
                time += bean.collectionTime
        }
        return count to time
    }

    private fun forceGc() {
        System.gc()
        Thread.sleep(40)
        System.gc()
        Thread.sleep(40)
    }

    private fun printReport(label: String, stats: ResourceSnapshot, fileCount: Int) {
        val parallelism = if (stats.wallMillis > 0)
            stats.processCpuMillis.toDouble() / stats.wallMillis
        else
            0.0
        val kbPerFile = if (fileCount > 0)
            (stats.totalAllocatedBytes.toDouble() / 1024.0) / fileCount
        else
            0.0

        println(
            "[PROFILE $label]\n" +
                "  wall=${stats.wallMillis}ms | processCpu=${stats.processCpuMillis}ms " +
                "(effectiveCores=%.2fx)\n".format(parallelism) +
                "  allocated=${formatMiB(stats.totalAllocatedBytes)} " +
                "(%.1f KiB/file) | heapDelta=${formatMiB(stats.heapDeltaBytes)} | ".format(kbPerFile) +
                "retainedAfterGC=${formatMiB(stats.retainedHeapAfterGcBytes)}\n" +
                "  gcCount=${stats.gcCountDelta} | gcPause=${stats.gcTimeDeltaMs}ms"
        )
    }

    private fun formatMiB(bytes: Long): String =
        "%.2f MiB".format(bytes.toDouble() / (1024.0 * 1024.0))

    private fun generateProject(fileCount: Int): Path {
        val root = workspaceDir.resolve("profile-$fileCount").createDirectories()
        val packageDirs = (0 until 10).map { moduleIndex ->
            root.resolve("module$moduleIndex/src/main/kotlin/pkg$moduleIndex").createDirectories()
        }
        for (index in 0 until fileCount) {
            val dir = packageDirs[index % packageDirs.size]
            dir.resolve("Service$index.kt").writeText(buildSampleFile(index))
        }
        return root
    }

    private fun buildSampleFile(index: Int): String =
        """
        package pkg${index % 10}

        /**
         * Sample service #$index for CPU and memory profiling.
         */
        class Service$index(private val factor: Int) {
            companion object {
                const val MAX_VALUE = 100
            }

            /**
             * Classifies an input value.
             *
             * @param input Value to classify.
             * @param enabled Flag enabling classification.
             * @return Classification label.
             * @see Service$index
             */
            fun classify(input: Int, enabled: Boolean): String {
                if (!enabled || input < 0)
                    return "skipped"
                return when {
                    input == 0 -> "zero"
                    input < factor -> "below"
                    else -> "above"
                }
            }

            /**
             * Aggregates even positive numbers.
             *
             * @param items Input integers.
             * @return Sum of matching items.
             * @see Service$index
             */
            fun aggregate(items: List<Int>): Int {
                var total = 0
                for (item in items) {
                    if (item > 0 && item % 2 == 0)
                        total += item
                }
                return total
            }

            /**
             * Cleans and uppercases non-blank strings.
             *
             * @param raw Nullable raw strings.
             * @return Cleaned uppercase strings.
             * @see Service$index
             */
            fun safeTransform(raw: List<String?>): List<String> =
                raw.mapNotNull { entry ->
                    val cleaned = entry?.trim() ?: return@mapNotNull null
                    if (cleaned.isEmpty())
                        return@mapNotNull null
                    cleaned.uppercase()
                }

            /**
             * Parses an integer safely.
             *
             * @param value Raw text.
             * @return Parsed integer or `-1`.
             * @see Service$index
             */
            fun guardedCall(value: String): Int {
                return try {
                    value.toInt()
                } catch (e: NumberFormatException) {
                    -1
                }
            }

            /**
             * Counts down recursively to zero.
             *
             * @param remaining Steps left.
             * @return Always zero.
             * @see Service$index
             */
            fun countDown(remaining: Int): Int =
                if (remaining <= 0)
                    0
                else
                    countDown(remaining - 1)
        }
        """.trimIndent()
}
