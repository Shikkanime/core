package devtools.linter

import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class KDocAndConstantOrderRuleTest {
    @TempDir
    lateinit var workspaceDir: Path

    @Test
    fun `validates complete KDoc on non-override functions and exempts overrides and tests`() {
        val dir = workspaceDir.resolve("kdoc-check").createDirectories()
        dir.resolve("Service.kt").writeText(
            """
            interface Contract {
                /**
                 * Contract method.
                 *
                 * @param value Input value.
                 * @return Transformed value.
                 * @see Service
                 */
                fun run(value: Int): Int
            }

            class Service : Contract {
                override fun run(value: Int): Int = value

                /**
                 * Complete helper documentation.
                 *
                 * @param a First operand.
                 * @param b Second operand.
                 * @return Sum of operands.
                 * @see Contract
                 */
                private fun documented(a: Int, b: Int = 1): Int = a + b

                fun missingAll(x: Int): Int = x

                /**
                 * Partial documentation missing one param and see tag.
                 *
                 * @param a First value.
                 * @return Computed result.
                 */
                fun partial(a: Int, b: String): Int = a + b.length

                @Test
                fun testFunctionsAreExempt() {}

                @Suppress("MissingKDoc")
                fun suppressedFunction() {}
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
                unusedFunctionsEnabled = false,
                kdocEnabled = true,
                constantOrderEnabled = false
            )
        )

        assertEquals(2, summary.kdocViolations.size)
        val byName = summary.kdocViolations.associate { it.name to it.missing }
        assertEquals(listOf("missing KDoc"), byName["Service.missingAll"])
        assertEquals(listOf("missing @param b", "missing @see"), byName["Service.partial"])
    }

    @Test
    fun `skips test source directories when kdocExcludeTestFiles is enabled`() {
        val root = workspaceDir.resolve("test-paths").createDirectories()
        val testDir = root.resolve("src/test/kotlin").createDirectories()
        testDir.resolve("HelperTest.kt").writeText(
            """
            class HelperTest {
                fun undocumentedTestHelper(): Int = 1
            }
            """.trimIndent()
        )

        val summary = KotlinLinterEngine.lintPaths(
            roots = listOf(root),
            baseDirectory = root,
            request = LintRequest(
                complexityEnabled = false,
                lineLengthEnabled = false,
                unusedImportsEnabled = false,
                unusedFunctionsEnabled = false,
                kdocEnabled = true,
                kdocExcludeTestFiles = true,
                constantOrderEnabled = false
            )
        )

        assertTrue(summary.kdocViolations.isEmpty())
    }

    @Test
    fun `enforces constants and constant-bearing companion objects at start of class`() {
        val dir = workspaceDir.resolve("const-order").createDirectories()
        dir.resolve("Ordering.kt").writeText(
            """
            class GoodClass {
                data class NestedState(val count: Int)

                companion object {
                    const val MAX_COUNT = 10
                    private val PATTERN = Regex("[a-z]+")
                }

                private val state = NestedState(0)

                fun work(): Int = state.count
            }

            class BadCompanionOrder {
                private val name = "bad"

                fun greet(): String = name

                companion object {
                    const val DEFAULT_NAME = "fallback"
                }
            }

            object BadObjectOrder {
                fun compute(): Int = LIMIT

                const val LIMIT = 42
                private val EXTRA_TAG = "tag"
            }

            class FactoryOnlyCompanionAtEnd {
                fun run() {}

                companion object {
                    fun create(): FactoryOnlyCompanionAtEnd = FactoryOnlyCompanionAtEnd()
                }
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
                unusedFunctionsEnabled = false,
                kdocEnabled = false,
                constantOrderEnabled = true
            )
        )

        val findings = summary.constantOrderViolations.map { "${it.containerName}:${it.memberName}" }
        assertEquals(
            listOf(
                "BadCompanionOrder:companion object",
                "BadObjectOrder:LIMIT",
                "BadObjectOrder:EXTRA_TAG"
            ),
            findings
        )
    }
}
