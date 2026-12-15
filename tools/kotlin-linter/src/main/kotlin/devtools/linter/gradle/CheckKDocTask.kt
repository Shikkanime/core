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

abstract class CheckKDocTask : DefaultTask() {
    @get:Internal
    abstract val baseDirectory: DirectoryProperty

    @get:Internal
    abstract val sourcePaths: ConfigurableFileCollection

    @get:Input
    abstract val suffixes: SetProperty<String>

    @get:Input
    abstract val includePrivate: Property<Boolean>

    @get:Input
    abstract val requireReturn: Property<Boolean>

    @get:Input
    abstract val requireSee: Property<Boolean>

    @get:Input
    abstract val excludeTestFiles: Property<Boolean>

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
    @get:Option(
        option = "json",
        description = "Emit machine-readable JSON output."
    )
    abstract val jsonOutput: Property<Boolean>

    @get:Input
    @get:Option(
        option = "no-fail",
        description = "Always succeed even when KDoc violations are found."
    )
    abstract val noFail: Property<Boolean>

    /**
     * Scans non-override, non-test Kotlin functions for complete KDoc documentation.
     *
     * @return Unit once findings have been reported and threshold checks completed.
     * @see KotlinLinterEngine
     */
    @TaskAction
    fun runCheck() {
        val baseDir = baseDirectory.get().asFile.toPath()
        val roots = TaskOptionSupport.resolveScanRoots(
            baseDir = baseDir,
            cliPaths = targetPaths.orElse(emptyList()).get(),
            configuredRoots = sourcePaths.files
        )

        val request = LintRequest(
            complexityEnabled = false,
            lineLengthEnabled = false,
            unusedImportsEnabled = false,
            unusedFunctionsEnabled = false,
            kdocEnabled = true,
            kdocIncludePrivate = includePrivate.get(),
            kdocRequireReturn = requireReturn.get(),
            kdocRequireSee = requireSee.get(),
            kdocExcludeTestFiles = excludeTestFiles.get(),
            kdocSuffixes = suffixes.get(),
            constantOrderEnabled = false,
            excludedDirectories = excludedDirectories.get()
        )
        val violations = KotlinLinterEngine.lintPaths(roots, baseDir, request).kdocViolations

        val rendered = if (jsonOutput.get())
            LintReportFormatter.formatKDocJson(violations)
        else
            LintReportFormatter.formatKDocText(violations)

        println(rendered)

        val shouldFail = failOnViolation.get() && !noFail.get()
        if (violations.isNotEmpty() && shouldFail)
            throw GradleException("${violations.size} Kotlin KDoc violation(s) found.")
    }
}
