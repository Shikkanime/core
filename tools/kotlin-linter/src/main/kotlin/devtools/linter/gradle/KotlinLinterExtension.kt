package devtools.linter.gradle

import org.gradle.api.Action
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Nested

abstract class ComplexityRuleConfig {
    abstract val enabled: Property<Boolean>
    abstract val maxComplexity: Property<Int>
    abstract val suffixes: SetProperty<String>
}

abstract class LineLengthRuleConfig {
    abstract val enabled: Property<Boolean>
    abstract val maxLength: Property<Int>
    abstract val suffixes: SetProperty<String>
}

abstract class UnusedImportsRuleConfig {
    abstract val enabled: Property<Boolean>
    abstract val suffixes: SetProperty<String>
}

abstract class UnusedFunctionsRuleConfig {
    abstract val enabled: Property<Boolean>
    abstract val checkPublic: Property<Boolean>
    abstract val suffixes: SetProperty<String>
    abstract val excludedPaths: SetProperty<String>
}

abstract class KDocRuleConfig {
    abstract val enabled: Property<Boolean>
    abstract val includePrivate: Property<Boolean>
    abstract val requireReturn: Property<Boolean>
    abstract val requireSee: Property<Boolean>
    abstract val excludeTestFiles: Property<Boolean>
    abstract val suffixes: SetProperty<String>
}

abstract class ConstantOrderRuleConfig {
    abstract val enabled: Property<Boolean>
    abstract val suffixes: SetProperty<String>
}

abstract class KotlinLinterExtension {
    abstract val excludedDirectories: SetProperty<String>
    abstract val failOnViolation: Property<Boolean>
    abstract val sourcePaths: ConfigurableFileCollection

    @get:Nested
    abstract val complexity: ComplexityRuleConfig

    @get:Nested
    abstract val lineLength: LineLengthRuleConfig

    @get:Nested
    abstract val unusedImports: UnusedImportsRuleConfig

    @get:Nested
    abstract val unusedFunctions: UnusedFunctionsRuleConfig

    @get:Nested
    abstract val kdoc: KDocRuleConfig

    @get:Nested
    abstract val constantOrder: ConstantOrderRuleConfig

    /**
     * Configures the Sonar S3776 cognitive complexity rule.
     *
     * @param action Configuration action applied to [complexity].
     * @return Unit after applying [action].
     * @see ComplexityRuleConfig
     */
    @Suppress("unused")
    fun complexity(action: Action<in ComplexityRuleConfig>) {
        action.execute(complexity)
    }

    /**
     * Configures the code line length rule.
     *
     * @param action Configuration action applied to [lineLength].
     * @return Unit after applying [action].
     * @see LineLengthRuleConfig
     */
    @Suppress("unused")
    fun lineLength(action: Action<in LineLengthRuleConfig>) {
        action.execute(lineLength)
    }

    /**
     * Configures the unused imports rule.
     *
     * @param action Configuration action applied to [unusedImports].
     * @return Unit after applying [action].
     * @see UnusedImportsRuleConfig
     */
    @Suppress("unused")
    fun unusedImports(action: Action<in UnusedImportsRuleConfig>) {
        action.execute(unusedImports)
    }

    /**
     * Configures the unused functions rule.
     *
     * @param action Configuration action applied to [unusedFunctions].
     * @return Unit after applying [action].
     * @see UnusedFunctionsRuleConfig
     */
    @Suppress("unused")
    fun unusedFunctions(action: Action<in UnusedFunctionsRuleConfig>) {
        action.execute(unusedFunctions)
    }

    /**
     * Configures the function KDoc completeness rule.
     *
     * @param action Configuration action applied to [kdoc].
     * @return Unit after applying [action].
     * @see KDocRuleConfig
     */
    @Suppress("unused")
    fun kdoc(action: Action<in KDocRuleConfig>) {
        action.execute(kdoc)
    }

    /**
     * Configures the constant-placement rule requiring constants at the start of classes.
     *
     * @param action Configuration action applied to [constantOrder].
     * @return Unit after applying [action].
     * @see ConstantOrderRuleConfig
     */
    @Suppress("unused")
    fun constantOrder(action: Action<in ConstantOrderRuleConfig>) {
        action.execute(constantOrder)
    }
}
