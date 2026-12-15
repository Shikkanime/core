package devtools.linter

import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class UnusedSymbolsRuleTest {
    @TempDir
    lateinit var workspaceDir: Path

    @Test
    fun `detects unused and duplicate imports while respecting aliases kdoc templates and operators`() {
        val dir = workspaceDir.resolve("imports").createDirectories()
        val file = dir.resolve("Sample.kt")
        file.writeText(
            """
            @file:Suppress("UnstableApiUsage")

            package demo

            import java.io.File
            import java.nio.file.Path as NioPath
            import java.util.UUID
            import java.util.Date as UnusedAlias
            import java.io.File
            import kotlin.collections.*
            import kotlinx.datetime.plus
            import demo.docs.DocTarget
            import demo.docs.SeeTarget
            import demo.tpl.TEMPLATE_CONST

            /**
             * Uses [DocTarget] in KDoc.
             *
             * @see SeeTarget
             */
            fun work(file: File, path: NioPath): String =
                "${"$"}TEMPLATE_CONST ${"$"}{file.name} ${"$"}{path}"
            """.trimIndent()
        )

        val summary = KotlinLinterEngine.lintPaths(
            roots = listOf(dir),
            baseDirectory = dir,
            request = LintRequest(
                complexityEnabled = false,
                lineLengthEnabled = false,
                unusedImportsEnabled = true,
                unusedFunctionsEnabled = false
            )
        )

        val paths = summary.unusedImports.map { it.importPath }
        assertEquals(listOf("java.util.UUID", "java.util.Date as UnusedAlias", "java.io.File"), paths)
    }

    @Test
    fun `detects unused private functions including self-recursive dead functions`() {
        val dir = workspaceDir.resolve("private-fns").createDirectories()
        dir.resolve("Service.kt").writeText(
            """
            class Service {
                val initVal = initHelper()

                fun mainEntry(items: List<Int>, x: Int = defaultArg()): Int {
                    val mapped = items.map(::usedByRef)
                    val combined = x myInfix 2
                    return usedDirectly(mapped.size + combined)
                }

                private fun initHelper(): Int = 1
                private fun defaultArg(): Int = 2
                private fun usedByRef(v: Int): Int = v + 1
                private infix fun Int.myInfix(other: Int): Int = this + other
                private fun usedDirectly(v: Int): Int = v * 2

                private fun deadHelper(): Int = 42
                private fun deadRecursive(n: Int): Int =
                    if (n <= 0) 0 else deadRecursive(n - 1)
            }
            """.trimIndent()
        )

        val summary = KotlinLinterEngine.lintPaths(
            roots = listOf(dir),
            baseDirectory = dir,
            request = LintRequest(
                complexityEnabled = false,
                lineLengthEnabled = false,
                unusedImportsEnabled = false,
                unusedFunctionsEnabled = true,
                checkPublicFunctions = false
            )
        )

        val names = summary.unusedFunctions.map { it.name }
        assertEquals(listOf("Service.deadHelper", "Service.deadRecursive"), names)
    }

    @Test
    fun `resolves cross-file function usage and excludes overrides operators tests and suppress`() {
        val dir = workspaceDir.resolve("cross-file").createDirectories()
        dir.resolve("Api.kt").writeText(
            """
            interface Contract {
                fun required()
            }

            class Impl : Contract {
                override fun required() {}
                operator fun plus(other: Int): Int = other

                @Test
                fun junitEntrypoint() {}

                @Suppress("unused")
                fun suppressedEntrypoint() {}

                fun calledCrossFile(): Int = 1
                internal fun unusedInternal(): Int = 2
                fun unusedPublic(): Int = 3
            }

            fun main() {
                Impl().required()
            }
            """.trimIndent()
        )
        dir.resolve("Consumer.kt").writeText(
            """
            fun consume(impl: Impl): Int = impl.calledCrossFile()
            """.trimIndent()
        )

        val summary = KotlinLinterEngine.lintPaths(
            roots = listOf(dir),
            baseDirectory = dir,
            request = LintRequest(
                complexityEnabled = false,
                lineLengthEnabled = false,
                unusedImportsEnabled = false,
                unusedFunctionsEnabled = true,
                checkPublicFunctions = true
            )
        )

        val names = summary.unusedFunctions.map { it.name }
        assertTrue("Impl.unusedInternal" in names)
        assertTrue("Impl.unusedPublic" in names)
        assertTrue("consume" in names)
        assertTrue("Impl.calledCrossFile" !in names)
        assertTrue("Impl.required" !in names)
        assertTrue("Impl.plus" !in names)
        assertTrue("Impl.junitEntrypoint" !in names)
        assertTrue("Impl.suppressedEntrypoint" !in names)
        assertTrue("main" !in names)
    }
}
