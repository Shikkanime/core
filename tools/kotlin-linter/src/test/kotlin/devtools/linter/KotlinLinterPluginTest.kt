package devtools.linter

import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class KotlinLinterPluginTest {
    @TempDir
    lateinit var projectDir: Path

    private fun setupProject(maxComplexity: Int = 15, maxLength: Int = 110) {
        projectDir.resolve("settings.gradle.kts").writeText(
            """
            rootProject.name = "sample"
            """.trimIndent()
        )
        projectDir.resolve("build.gradle.kts").writeText(
            """
            plugins {
                id("kotlin-linter")
            }

            kotlinLinter {
                complexity {
                    maxComplexity.set($maxComplexity)
                }
                lineLength {
                    maxLength.set($maxLength)
                }
            }
            """.trimIndent()
        )
    }

    @Test
    fun `lintKotlin passes on clean files and reuses configuration cache`() {
        setupProject(maxComplexity = 5, maxLength = 80)
        val srcDir = projectDir.resolve("src/main/kotlin").createDirectories()
        srcDir.resolve("Clean.kt").writeText(
            """
            /**
             * Classifies an integer as positive or non-positive.
             *
             * @param x Value to classify.
             * @return Classification label.
             * @see main
             */
            fun clean(x: Int): String =
                if (x > 0) "pos" else "non-pos"

            /**
             * Application entrypoint.
             *
             * @return Unit once the sample classification has been printed.
             * @see clean
             */
            fun main() {
                println(clean(1))
            }
            """.trimIndent()
        )

        val first = GradleRunner.create()
            .withProjectDir(projectDir.toFile())
            .withPluginClasspath()
            .withArguments("lintKotlin", "--all", "--configuration-cache")
            .build()

        assertEquals(TaskOutcome.SUCCESS, first.task(":lintKotlin")?.outcome)
        assertTrue(first.output.contains("clean = 2 [OK, limit 5]"))
        assertTrue(first.output.contains("0 code line(s) over 80 characters"))
        assertTrue(first.output.contains("0 unused import(s)"))
        assertTrue(first.output.contains("0 unused function(s)"))
        assertTrue(first.output.contains("0 KDoc violation(s)"))
        assertTrue(first.output.contains("0 constant order violation(s)"))

        val second = GradleRunner.create()
            .withProjectDir(projectDir.toFile())
            .withPluginClasspath()
            .withArguments("lintKotlin", "--all", "--configuration-cache")
            .build()

        assertEquals(TaskOutcome.SUCCESS, second.task(":lintKotlin")?.outcome)
        assertTrue(second.output.contains("Reusing configuration cache."))
    }

    @Test
    fun `checkComplexity fails on violation with explain output`() {
        setupProject(maxComplexity = 2)
        val srcDir = projectDir.resolve("src/main/kotlin").createDirectories()
        srcDir.resolve("Complex.kt").writeText(
            """
            fun nested(a: Boolean, b: Boolean): Int {
                if (a) {
                    if (b) return 1
                }
                return 0
            }
            """.trimIndent()
        )

        val result = GradleRunner.create()
            .withProjectDir(projectDir.toFile())
            .withPluginClasspath()
            .withArguments("checkComplexity", "--paths=src/main/kotlin/Complex.kt", "--explain")
            .buildAndFail()

        assertEquals(TaskOutcome.FAILED, result.task(":checkComplexity")?.outcome)
        assertTrue(result.output.contains("src/main/kotlin/Complex.kt:1: nested = 3 [OVER, limit 2]"))
        assertTrue(result.output.contains("L3: +2 if (+1 + 1 nesting)"))
    }

    @Test
    fun `checkLineLength flags long code lines and supports count-only and json`() {
        setupProject(maxLength = 30)
        val srcDir = projectDir.resolve("src/main/kotlin").createDirectories()
        srcDir.resolve("LongLine.kt").writeText(
            """
            // ${"c".repeat(80)}
            val tooLong = "${"x".repeat(40)}"
            """.trimIndent()
        )

        val failed = GradleRunner.create()
            .withProjectDir(projectDir.toFile())
            .withPluginClasspath()
            .withArguments("checkLineLength", "--paths=src/main/kotlin/LongLine.kt")
            .buildAndFail()

        assertEquals(TaskOutcome.FAILED, failed.task(":checkLineLength")?.outcome)
        assertTrue(failed.output.contains("src/main/kotlin/LongLine.kt:2:"))

        val jsonResult = GradleRunner.create()
            .withProjectDir(projectDir.toFile())
            .withPluginClasspath()
            .withArguments(
                "-q",
                "checkLineLength",
                "--paths=src/main/kotlin/LongLine.kt",
                "--json",
                "--no-fail"
            )
            .build()

        assertEquals(TaskOutcome.SUCCESS, jsonResult.task(":checkLineLength")?.outcome)
        assertTrue(jsonResult.output.contains("\"maxLength\": 30"))
        assertTrue(jsonResult.output.contains("\"violationCount\": 1"))
    }

    @Test
    fun `lintKotlin emits combined json with no-fail`() {
        setupProject(maxComplexity = 2, maxLength = 30)
        val srcDir = projectDir.resolve("src/main/kotlin").createDirectories()
        srcDir.resolve("Both.kt").writeText(
            """
            fun nested(a: Boolean, b: Boolean): String {
                if (a) {
                    if (b) return "${"x".repeat(35)}"
                }
                return "ok"
            }
            """.trimIndent()
        )

        val result = GradleRunner.create()
            .withProjectDir(projectDir.toFile())
            .withPluginClasspath()
            .withArguments(
                "-q",
                "lintKotlin",
                "--paths=src/main/kotlin/Both.kt",
                "--json",
                "--no-fail"
            )
            .build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":lintKotlin")?.outcome)
        assertTrue(result.output.contains("\"complexity\""))
        assertTrue(result.output.contains("\"lineLength\""))
        assertTrue(result.output.contains("\"unusedImports\""))
        assertTrue(result.output.contains("\"unusedFunctions\""))
        assertTrue(result.output.contains("\"kdoc\""))
        assertTrue(result.output.contains("\"constantOrder\""))
        assertTrue(result.output.contains("\"violationCount\": 1"))
    }

    @Test
    fun `checkUnusedImports and checkUnusedFunctions detect dead code`() {
        setupProject()
        val srcDir = projectDir.resolve("src/main/kotlin").createDirectories()
        srcDir.resolve("Dead.kt").writeText(
            """
            import java.util.UUID

            class Dead {
                private fun unusedHelper(): Int = 1
            }
            """.trimIndent()
        )

        val importsResult = GradleRunner.create()
            .withProjectDir(projectDir.toFile())
            .withPluginClasspath()
            .withArguments("checkUnusedImports", "--paths=src/main/kotlin/Dead.kt")
            .buildAndFail()

        assertEquals(TaskOutcome.FAILED, importsResult.task(":checkUnusedImports")?.outcome)
        assertTrue(importsResult.output.contains("unused import java.util.UUID"))

        val functionsResult = GradleRunner.create()
            .withProjectDir(projectDir.toFile())
            .withPluginClasspath()
            .withArguments("checkUnusedFunctions", "--paths=src/main/kotlin/Dead.kt")
            .buildAndFail()

        assertEquals(TaskOutcome.FAILED, functionsResult.task(":checkUnusedFunctions")?.outcome)
        assertTrue(functionsResult.output.contains("unused private function Dead.unusedHelper"))
    }

    @Test
    fun `checkKDoc and checkConstantOrder fail on guideline violations`() {
        setupProject()
        val srcDir = projectDir.resolve("src/main/kotlin").createDirectories()
        srcDir.resolve("Violations.kt").writeText(
            """
            class Violations {
                fun undocumented(x: Int): Int = x

                companion object {
                    const val LATE_CONST = 1
                }
            }
            """.trimIndent()
        )

        val kdocResult = GradleRunner.create()
            .withProjectDir(projectDir.toFile())
            .withPluginClasspath()
            .withArguments("checkKDoc", "--paths=src/main/kotlin/Violations.kt")
            .buildAndFail()

        assertEquals(TaskOutcome.FAILED, kdocResult.task(":checkKDoc")?.outcome)
        assertTrue(kdocResult.output.contains("Violations.undocumented (missing KDoc)"))

        val orderResult = GradleRunner.create()
            .withProjectDir(projectDir.toFile())
            .withPluginClasspath()
            .withArguments("checkConstantOrder", "--paths=src/main/kotlin/Violations.kt")
            .buildAndFail()

        assertEquals(TaskOutcome.FAILED, orderResult.task(":checkConstantOrder")?.outcome)
        assertTrue(
            orderResult.output.contains(
                "constant 'companion object' must be placed at the start of Violations"
            )
        )
    }
}
