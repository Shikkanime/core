package devtools.linter.gradle

import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import org.gradle.api.GradleException

internal object TaskOptionSupport {
    /**
     * Parses a non-negative integer CLI override or falls back to [defaultValue].
     *
     * @param rawOverride Raw string supplied via CLI option, or null if omitted.
     * @param optionName Flag name included in error messages.
     * @param defaultValue Fallback value when [rawOverride] is absent.
     * @return Validated non-negative integer threshold.
     * @see CheckComplexityTask
     * @see CheckLineLengthTask
     */
    fun resolveNonNegativeInt(
        rawOverride: String?,
        optionName: String,
        defaultValue: Int
    ): Int {
        val trimmed = rawOverride?.trim() ?: return defaultValue
        val parsed = trimmed.toIntOrNull()
            ?: throw GradleException("Invalid $optionName value: '$trimmed'")
        if (parsed < 0)
            throw GradleException("$optionName must be non-negative, got $parsed")
        return parsed
    }

    /**
     * Resolves scan roots from CLI `--paths`, configured extension roots, or the project root.
     *
     * @param baseDir Project base directory used for resolving relative CLI paths.
     * @param cliPaths Raw `--paths` option values (comma-separated or repeated).
     * @param configuredRoots Files configured on the extension `sourcePaths`.
     * @return Non-empty list of normalized existing root paths.
     * @see LintKotlinTask
     */
    fun resolveScanRoots(
        baseDir: Path,
        cliPaths: List<String>,
        configuredRoots: Set<File>
    ): List<Path> {
        val entries = cliPaths.flatMap { raw -> raw.split(',') }
            .map(String::trim)
            .filter(String::isNotEmpty)

        if (entries.isNotEmpty())
            return resolveCliEntries(baseDir, entries)

        if (configuredRoots.isNotEmpty())
            return configuredRoots.map { it.toPath().toAbsolutePath().normalize() }

        return listOf(baseDir.toAbsolutePath().normalize())
    }

    private fun resolveCliEntries(baseDir: Path, entries: List<String>): List<Path> =
        entries.map { entry ->
            val candidate = Path.of(entry)
            val resolved = if (candidate.isAbsolute)
                candidate
            else
                baseDir.resolve(candidate)
            if (!Files.exists(resolved))
                throw GradleException("Path not found for lint check: '$entry'")
            resolved.toAbsolutePath().normalize()
        }
}
