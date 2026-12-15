package devtools.linter.gradle

import devtools.linter.LinterDefaults
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.TaskProvider

// Instantiated reflectively by Gradle through the generated plugin descriptor.
@Suppress("unused")
class KotlinLinterPlugin : Plugin<Project> {
    companion object {
        const val EXTENSION_NAME: String = "kotlinLinter"
        const val LINT_TASK_NAME: String = "lintKotlin"
        const val COMPLEXITY_TASK_NAME: String = "checkComplexity"
        const val LINE_LENGTH_TASK_NAME: String = "checkLineLength"
        const val UNUSED_IMPORTS_TASK_NAME: String = "checkUnusedImports"
        const val UNUSED_FUNCTIONS_TASK_NAME: String = "checkUnusedFunctions"
        const val KDOC_TASK_NAME: String = "checkKDoc"
        const val CONSTANT_ORDER_TASK_NAME: String = "checkConstantOrder"
    }

    override fun apply(target: Project) {
        val extension = createExtension(target)
        registerComplexityTask(target, extension)
        registerLineLengthTask(target, extension)
        registerUnusedImportsTask(target, extension)
        registerUnusedFunctionsTask(target, extension)
        registerKDocTask(target, extension)
        registerConstantOrderTask(target, extension)
        registerCombinedLintTask(target, extension)
    }

    private fun createExtension(target: Project): KotlinLinterExtension {
        val extension = target.extensions.create(
            EXTENSION_NAME,
            KotlinLinterExtension::class.java
        )
        extension.excludedDirectories.convention(LinterDefaults.EXCLUDED_DIRECTORIES)
        extension.failOnViolation.convention(true)

        extension.complexity.enabled.convention(true)
        extension.complexity.maxComplexity.convention(LinterDefaults.MAX_COMPLEXITY)
        extension.complexity.suffixes.convention(LinterDefaults.COMPLEXITY_SUFFIXES)

        extension.lineLength.enabled.convention(true)
        extension.lineLength.maxLength.convention(LinterDefaults.MAX_LINE_LENGTH)
        extension.lineLength.suffixes.convention(LinterDefaults.LINE_LENGTH_SUFFIXES)

        extension.unusedImports.enabled.convention(true)
        extension.unusedImports.suffixes.convention(LinterDefaults.UNUSED_IMPORT_SUFFIXES)

        extension.unusedFunctions.enabled.convention(true)
        extension.unusedFunctions.checkPublic.convention(true)
        extension.unusedFunctions.suffixes.convention(LinterDefaults.UNUSED_FUNCTION_SUFFIXES)
        extension.unusedFunctions.excludedPaths.convention(emptySet())

        extension.kdoc.enabled.convention(true)
        extension.kdoc.includePrivate.convention(true)
        extension.kdoc.requireReturn.convention(true)
        extension.kdoc.requireSee.convention(true)
        extension.kdoc.excludeTestFiles.convention(true)
        extension.kdoc.suffixes.convention(LinterDefaults.KDOC_SUFFIXES)

        extension.constantOrder.enabled.convention(true)
        extension.constantOrder.suffixes.convention(LinterDefaults.CONSTANT_ORDER_SUFFIXES)

        return extension
    }

    private fun registerComplexityTask(
        target: Project,
        extension: KotlinLinterExtension
    ): TaskProvider<CheckComplexityTask> =
        target.tasks.register(COMPLEXITY_TASK_NAME, CheckComplexityTask::class.java) { task ->
            task.group = "verification"
            task.description = "Checks Kotlin cognitive complexity (Sonar S3776)."
            task.baseDirectory.set(target.layout.projectDirectory)
            task.sourcePaths.from(extension.sourcePaths)
            task.maxComplexity.convention(extension.complexity.maxComplexity)
            task.suffixes.convention(extension.complexity.suffixes)
            task.excludedDirectories.convention(extension.excludedDirectories)
            task.failOnViolation.convention(extension.failOnViolation)
            task.explain.convention(false)
            task.showAll.convention(false)
            task.jsonOutput.convention(false)
            task.noFail.convention(false)
            task.outputs.upToDateWhen { false }
        }

    private fun registerLineLengthTask(
        target: Project,
        extension: KotlinLinterExtension
    ): TaskProvider<CheckLineLengthTask> =
        target.tasks.register(LINE_LENGTH_TASK_NAME, CheckLineLengthTask::class.java) { task ->
            task.group = "verification"
            task.description = "Checks Kotlin code line length (leading indentation and comments excluded)."
            task.baseDirectory.set(target.layout.projectDirectory)
            task.sourcePaths.from(extension.sourcePaths)
            task.maxLength.convention(extension.lineLength.maxLength)
            task.suffixes.convention(extension.lineLength.suffixes)
            task.excludedDirectories.convention(extension.excludedDirectories)
            task.failOnViolation.convention(extension.failOnViolation)
            task.countOnly.convention(false)
            task.jsonOutput.convention(false)
            task.noFail.convention(false)
            task.outputs.upToDateWhen { false }
        }

    private fun registerUnusedImportsTask(
        target: Project,
        extension: KotlinLinterExtension
    ): TaskProvider<CheckUnusedImportsTask> =
        target.tasks.register(UNUSED_IMPORTS_TASK_NAME, CheckUnusedImportsTask::class.java) { task ->
            task.group = "verification"
            task.description = "Checks Kotlin files for unused or duplicate imports."
            task.baseDirectory.set(target.layout.projectDirectory)
            task.sourcePaths.from(extension.sourcePaths)
            task.suffixes.convention(extension.unusedImports.suffixes)
            task.excludedDirectories.convention(extension.excludedDirectories)
            task.failOnViolation.convention(extension.failOnViolation)
            task.jsonOutput.convention(false)
            task.noFail.convention(false)
            task.outputs.upToDateWhen { false }
        }

    private fun registerUnusedFunctionsTask(
        target: Project,
        extension: KotlinLinterExtension
    ): TaskProvider<CheckUnusedFunctionsTask> =
        target.tasks.register(UNUSED_FUNCTIONS_TASK_NAME, CheckUnusedFunctionsTask::class.java) { task ->
            task.group = "verification"
            task.description = "Checks Kotlin files for unused functions."
            task.baseDirectory.set(target.layout.projectDirectory)
            task.sourcePaths.from(extension.sourcePaths)
            task.suffixes.convention(extension.unusedFunctions.suffixes)
            task.checkPublic.convention(extension.unusedFunctions.checkPublic)
            task.excludedPaths.convention(extension.unusedFunctions.excludedPaths)
            task.excludedDirectories.convention(extension.excludedDirectories)
            task.failOnViolation.convention(extension.failOnViolation)
            task.privateOnly.convention(false)
            task.jsonOutput.convention(false)
            task.noFail.convention(false)
            task.outputs.upToDateWhen { false }
        }

    private fun registerKDocTask(
        target: Project,
        extension: KotlinLinterExtension
    ): TaskProvider<CheckKDocTask> =
        target.tasks.register(KDOC_TASK_NAME, CheckKDocTask::class.java) { task ->
            task.group = "verification"
            task.description = "Checks non-override, non-test Kotlin functions for complete KDoc."
            task.baseDirectory.set(target.layout.projectDirectory)
            task.sourcePaths.from(extension.sourcePaths)
            task.suffixes.convention(extension.kdoc.suffixes)
            task.includePrivate.convention(extension.kdoc.includePrivate)
            task.requireReturn.convention(extension.kdoc.requireReturn)
            task.requireSee.convention(extension.kdoc.requireSee)
            task.excludeTestFiles.convention(extension.kdoc.excludeTestFiles)
            task.excludedDirectories.convention(extension.excludedDirectories)
            task.failOnViolation.convention(extension.failOnViolation)
            task.jsonOutput.convention(false)
            task.noFail.convention(false)
            task.outputs.upToDateWhen { false }
        }

    private fun registerConstantOrderTask(
        target: Project,
        extension: KotlinLinterExtension
    ): TaskProvider<CheckConstantOrderTask> =
        target.tasks.register(CONSTANT_ORDER_TASK_NAME, CheckConstantOrderTask::class.java) { task ->
            task.group = "verification"
            task.description = "Checks that constants are declared at the start of Kotlin classes."
            task.baseDirectory.set(target.layout.projectDirectory)
            task.sourcePaths.from(extension.sourcePaths)
            task.suffixes.convention(extension.constantOrder.suffixes)
            task.excludedDirectories.convention(extension.excludedDirectories)
            task.failOnViolation.convention(extension.failOnViolation)
            task.jsonOutput.convention(false)
            task.noFail.convention(false)
            task.outputs.upToDateWhen { false }
        }

    private fun registerCombinedLintTask(
        target: Project,
        extension: KotlinLinterExtension
    ): TaskProvider<LintKotlinTask> =
        target.tasks.register(LINT_TASK_NAME, LintKotlinTask::class.java) { task ->
            task.group = "verification"
            task.description = "Runs all enabled Kotlin lint rules in a single parallel streaming pass."
            task.baseDirectory.set(target.layout.projectDirectory)
            task.sourcePaths.from(extension.sourcePaths)
            task.excludedDirectories.convention(extension.excludedDirectories)
            task.failOnViolation.convention(extension.failOnViolation)
            task.complexityEnabled.convention(extension.complexity.enabled)
            task.maxComplexity.convention(extension.complexity.maxComplexity)
            task.complexitySuffixes.convention(extension.complexity.suffixes)
            task.lineLengthEnabled.convention(extension.lineLength.enabled)
            task.maxLength.convention(extension.lineLength.maxLength)
            task.lineLengthSuffixes.convention(extension.lineLength.suffixes)
            task.unusedImportsEnabled.convention(extension.unusedImports.enabled)
            task.unusedImportsSuffixes.convention(extension.unusedImports.suffixes)
            task.unusedFunctionsEnabled.convention(extension.unusedFunctions.enabled)
            task.unusedFunctionsSuffixes.convention(extension.unusedFunctions.suffixes)
            task.checkPublicFunctions.convention(extension.unusedFunctions.checkPublic)
            task.unusedFunctionExcludedPaths.convention(extension.unusedFunctions.excludedPaths)
            task.kdocEnabled.convention(extension.kdoc.enabled)
            task.kdocIncludePrivate.convention(extension.kdoc.includePrivate)
            task.kdocRequireReturn.convention(extension.kdoc.requireReturn)
            task.kdocRequireSee.convention(extension.kdoc.requireSee)
            task.kdocExcludeTestFiles.convention(extension.kdoc.excludeTestFiles)
            task.kdocSuffixes.convention(extension.kdoc.suffixes)
            task.constantOrderEnabled.convention(extension.constantOrder.enabled)
            task.constantOrderSuffixes.convention(extension.constantOrder.suffixes)
            task.explain.convention(false)
            task.showAll.convention(false)
            task.jsonOutput.convention(false)
            task.noFail.convention(false)
            task.outputs.upToDateWhen { false }
        }
}
