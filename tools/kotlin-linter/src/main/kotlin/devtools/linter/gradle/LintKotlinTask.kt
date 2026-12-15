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

abstract class LintKotlinTask : DefaultTask() {
    @get:Internal
    abstract val baseDirectory: DirectoryProperty

    @get:Internal
    abstract val sourcePaths: ConfigurableFileCollection

    @get:Input
    abstract val excludedDirectories: SetProperty<String>

    @get:Input
    abstract val failOnViolation: Property<Boolean>

    @get:Input
    abstract val complexityEnabled: Property<Boolean>

    @get:Input
    abstract val maxComplexity: Property<Int>

    @get:Input
    abstract val complexitySuffixes: SetProperty<String>

    @get:Input
    abstract val lineLengthEnabled: Property<Boolean>

    @get:Input
    abstract val maxLength: Property<Int>

    @get:Input
    abstract val lineLengthSuffixes: SetProperty<String>

    @get:Input
    abstract val unusedImportsEnabled: Property<Boolean>

    @get:Input
    abstract val unusedImportsSuffixes: SetProperty<String>

    @get:Input
    abstract val unusedFunctionsEnabled: Property<Boolean>

    @get:Input
    abstract val unusedFunctionsSuffixes: SetProperty<String>

    @get:Input
    abstract val checkPublicFunctions: Property<Boolean>

    @get:Input
    abstract val unusedFunctionExcludedPaths: SetProperty<String>

    @get:Input
    abstract val kdocEnabled: Property<Boolean>

    @get:Input
    abstract val kdocIncludePrivate: Property<Boolean>

    @get:Input
    abstract val kdocRequireReturn: Property<Boolean>

    @get:Input
    abstract val kdocRequireSee: Property<Boolean>

    @get:Input
    abstract val kdocExcludeTestFiles: Property<Boolean>

    @get:Input
    abstract val kdocSuffixes: SetProperty<String>

    @get:Input
    abstract val constantOrderEnabled: Property<Boolean>

    @get:Input
    abstract val constantOrderSuffixes: SetProperty<String>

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
    @get:Optional
    @get:Option(
        option = "max-length",
        description = "Override the maximum code characters per line."
    )
    abstract val maxLengthOption: Property<String>

    @get:Input
    @get:Option(
        option = "explain",
        description = "Print line-by-line cognitive complexity increments."
    )
    abstract val explain: Property<Boolean>

    @get:Input
    @get:Option(
        option = "all",
        description = "Report every analyzed function in the complexity section."
    )
    abstract val showAll: Property<Boolean>

    @get:Input
    @get:Option(
        option = "json",
        description = "Emit machine-readable combined JSON output."
    )
    abstract val jsonOutput: Property<Boolean>

    @get:Input
    @get:Option(
        option = "no-fail",
        description = "Always succeed even when lint violations are found."
    )
    abstract val noFail: Property<Boolean>

    /**
     * Runs all enabled lint rules directly in-process in a single parallel streaming pass.
     *
     * @return Unit once the combined report has been printed and threshold checks completed.
     * @see KotlinLinterEngine
     */
    @TaskAction
    fun runLint() {
        val resolvedComplexity = TaskOptionSupport.resolveNonNegativeInt(
            rawOverride = maxComplexityOption.orNull,
            optionName = "--max-complexity",
            defaultValue = maxComplexity.get()
        )
        val resolvedLength = TaskOptionSupport.resolveNonNegativeInt(
            rawOverride = maxLengthOption.orNull,
            optionName = "--max-length",
            defaultValue = maxLength.get()
        )
        val baseDir = baseDirectory.get().asFile.toPath()
        val cliPaths = targetPaths.orElse(emptyList()).get()
        val roots = TaskOptionSupport.resolveScanRoots(
            baseDir = baseDir,
            cliPaths = cliPaths,
            configuredRoots = sourcePaths.files
        )

        val request = LintRequest(
            complexityEnabled = complexityEnabled.get(),
            complexitySuffixes = complexitySuffixes.get(),
            lineLengthEnabled = lineLengthEnabled.get(),
            lineLengthSuffixes = lineLengthSuffixes.get(),
            maxLineLength = resolvedLength,
            unusedImportsEnabled = unusedImportsEnabled.get(),
            unusedImportsSuffixes = unusedImportsSuffixes.get(),
            unusedFunctionsEnabled = unusedFunctionsEnabled.get(),
            unusedFunctionsSuffixes = unusedFunctionsSuffixes.get(),
            checkPublicFunctions = checkPublicFunctions.get() && cliPaths.isEmpty(),
            unusedFunctionExcludedPaths = unusedFunctionExcludedPaths.get(),
            kdocEnabled = kdocEnabled.get(),
            kdocIncludePrivate = kdocIncludePrivate.get(),
            kdocRequireReturn = kdocRequireReturn.get(),
            kdocRequireSee = kdocRequireSee.get(),
            kdocExcludeTestFiles = kdocExcludeTestFiles.get(),
            kdocSuffixes = kdocSuffixes.get(),
            constantOrderEnabled = constantOrderEnabled.get(),
            constantOrderSuffixes = constantOrderSuffixes.get(),
            excludedDirectories = excludedDirectories.get()
        )
        val summary = KotlinLinterEngine.lintPaths(roots, baseDir, request)

        val rendered = if (jsonOutput.get()) {
            LintReportFormatter.formatCombinedJson(
                summary = summary,
                maxComplexity = resolvedComplexity,
                maxLength = resolvedLength,
                showAll = showAll.get()
            )
        } else {
            LintReportFormatter.formatCombinedText(
                summary = summary,
                complexityEnabled = complexityEnabled.get(),
                maxComplexity = resolvedComplexity,
                lineLengthEnabled = lineLengthEnabled.get(),
                maxLength = resolvedLength,
                unusedImportsEnabled = unusedImportsEnabled.get(),
                unusedFunctionsEnabled = unusedFunctionsEnabled.get(),
                kdocEnabled = kdocEnabled.get(),
                constantOrderEnabled = constantOrderEnabled.get(),
                showAll = showAll.get(),
                explain = explain.get()
            )
        }

        println(rendered)

        val complexityViolationCount = summary.complexityReports.count { it.complexity > resolvedComplexity }
        val totalViolations = complexityViolationCount +
            summary.lineLengthViolations.size +
            summary.unusedImports.size +
            summary.unusedFunctions.size +
            summary.kdocViolations.size +
            summary.constantOrderViolations.size
        val shouldFail = failOnViolation.get() && !noFail.get()
        if (totalViolations > 0 && shouldFail) {
            throw GradleException(
                "Kotlin lint failed: $complexityViolationCount complexity, " +
                    "${summary.lineLengthViolations.size} line length, " +
                    "${summary.unusedImports.size} unused import(s), " +
                    "${summary.unusedFunctions.size} unused function(s), " +
                    "${summary.kdocViolations.size} KDoc, " +
                    "${summary.constantOrderViolations.size} constant order."
            )
        }
    }
}
