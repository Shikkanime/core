package devtools.linter.gradle

import devtools.linter.KotlinLinterEngine
import devtools.linter.LintRequest
import devtools.linter.formatting.LintReportFormatter
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.options.Option

abstract class CheckComplexityTask : DefaultTask() {
    @get:Internal
    abstract val baseDirectory: DirectoryProperty

    @get:Internal
    abstract val sourcePaths: ConfigurableFileCollection

    @get:Input
    abstract val maxComplexity: Property<Int>

    @get:Input
    abstract val suffixes: SetProperty<String>

    @get:Input
    abstract val excludedDirectories: SetProperty<String>

    @get:Input
    abstract val failOnViolation: Property<Boolean>

    @get:Input
    @get:Optional
    @get:Option(
        option = "paths",
        description = "Files or directories to scan (comma-separated or repeated)."
    )
    abstract val targetPaths: ListProperty<String>

    @get:Input
    @get:Optional
    @get:Option(
        option = "max-complexity",
        description = "Override the maximum cognitive complexity threshold."
    )
    abstract val maxComplexityOption: Property<String>

    @get:Input
    @get:Option(
        option = "explain",
        description = "Print line-by-line cognitive complexity increments."
    )
    abstract val explain: Property<Boolean>

    @get:Input
    @get:Option(
        option = "all",
        description = "Report every analyzed function, not only those over the limit."
    )
    abstract val showAll: Property<Boolean>

    @get:Input
    @get:Option(
        option = "json",
        description = "Emit machine-readable JSON output."
    )
    abstract val jsonOutput: Property<Boolean>

    @get:Input
    @get:Option(
        option = "no-fail",
        description = "Always succeed even when complexity violations are found."
    )
    abstract val noFail: Property<Boolean>

    /**
     * Runs Sonar S3776 cognitive complexity analysis directly in-process in a single streaming pass.
     *
     * @return Unit once the analysis output has been printed and thresholds verified.
     * @see KotlinLinterEngine
     */
    @TaskAction
    fun runCheck() {
        val threshold = TaskOptionSupport.resolveNonNegativeInt(
            rawOverride = maxComplexityOption.orNull,
            optionName = "--max-complexity",
            defaultValue = maxComplexity.get()
        )
        val baseDir = baseDirectory.get().asFile.toPath()
        val roots = TaskOptionSupport.resolveScanRoots(
            baseDir = baseDir,
            cliPaths = targetPaths.orElse(emptyList()).get(),
            configuredRoots = sourcePaths.files
        )

        val request = LintRequest(
            complexityEnabled = true,
            complexitySuffixes = suffixes.get(),
            lineLengthEnabled = false,
            excludedDirectories = excludedDirectories.get()
        )
        val reports = KotlinLinterEngine.lintPaths(roots, baseDir, request).complexityReports

        val rendered = if (jsonOutput.get())
            LintReportFormatter.formatComplexityJson(reports, threshold, showAll.get())
        else
            LintReportFormatter.formatComplexityText(
                reports = reports,
                maxComplexity = threshold,
                showAll = showAll.get(),
                explain = explain.get()
            )

        println(rendered)

        val violationCount = reports.count { it.complexity > threshold }
        val shouldFail = failOnViolation.get() && !noFail.get()
        if (violationCount > 0 && shouldFail) {
            throw GradleException(
                "$violationCount Kotlin function(s) exceeded cognitive complexity $threshold."
            )
        }
    }
}
