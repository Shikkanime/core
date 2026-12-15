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

abstract class CheckLineLengthTask : DefaultTask() {
    @get:Internal
    abstract val baseDirectory: DirectoryProperty

    @get:Internal
    abstract val sourcePaths: ConfigurableFileCollection

    @get:Input
    abstract val maxLength: Property<Int>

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
        option = "max-length",
        description = "Override the maximum code characters per line."
    )
    abstract val maxLengthOption: Property<String>

    @get:Input
    @get:Option(
        option = "count-only",
        description = "Print one `count path` line per file instead of every violation."
    )
    abstract val countOnly: Property<Boolean>

    @get:Input
    @get:Option(
        option = "json",
        description = "Emit machine-readable JSON output."
    )
    abstract val jsonOutput: Property<Boolean>

    @get:Input
    @get:Option(
        option = "no-fail",
        description = "Always succeed even when line length violations are found."
    )
    abstract val noFail: Property<Boolean>

    /**
     * Checks all matching source files for code lines exceeding the configured limit.
     *
     * @return Unit once violations have been reported and threshold checks completed.
     * @see LineLengthRule
     */
    @TaskAction
    fun runCheck() {
        val threshold = TaskOptionSupport.resolveNonNegativeInt(
            rawOverride = maxLengthOption.orNull,
            optionName = "--max-length",
            defaultValue = maxLength.get()
        )
        val baseDir = baseDirectory.get().asFile.toPath()
        val roots = TaskOptionSupport.resolveScanRoots(
            baseDir = baseDir,
            cliPaths = targetPaths.orElse(emptyList()).get(),
            configuredRoots = sourcePaths.files
        )

        val request = LintRequest(
            complexityEnabled = false,
            lineLengthEnabled = true,
            lineLengthSuffixes = suffixes.get(),
            maxLineLength = threshold,
            excludedDirectories = excludedDirectories.get()
        )
        val violations = KotlinLinterEngine.lintPaths(roots, baseDir, request).lineLengthViolations

        val rendered = if (jsonOutput.get())
            LintReportFormatter.formatLineLengthJson(violations, threshold)
        else
            LintReportFormatter.formatLineLengthText(violations, threshold, countOnly.get())

        println(rendered)

        val shouldFail = failOnViolation.get() && !noFail.get()
        if (violations.isNotEmpty() && shouldFail) {
            throw GradleException(
                "${violations.size} code line(s) exceeded $threshold characters."
            )
        }
    }
}
