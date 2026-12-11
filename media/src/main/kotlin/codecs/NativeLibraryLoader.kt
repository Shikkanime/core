package fr.shikkanime.media.codecs

import java.io.File
import java.lang.foreign.Arena
import java.lang.foreign.SymbolLookup
import java.nio.file.Files
import java.nio.file.Path

/**
 * Resolves native shared libraries across Linux, macOS and Windows naming conventions using the
 * JDK Foreign Function & Memory API.
 */
internal object NativeLibraryLoader {
    private val FALLBACK_DIRECTORIES = listOf("/opt/homebrew/lib", "/usr/local/lib")

    /**
     * Attempts to load the first resolvable library from [candidates] into the global arena.
     *
     * Tries the default OS dynamic-linker lookup first, then searches `java.library.path` and
     * [extraDirectories] (which on macOS allows resolving Homebrew libraries even when SIP strips
     * `DYLD_*` environment variables across Gradle or IDE child processes).
     *
     * @param candidates Ordered list of shared library file names or base names to try.
     * @param extraDirectories Additional directories searched when OS default lookup fails.
     * @return A [SymbolLookup] for the first loaded library, or `null` if none could be found.
     * @see [SymbolLookup]
     */
    fun load(
        candidates: List<String>,
        extraDirectories: List<String> = FALLBACK_DIRECTORIES
    ): SymbolLookup? =
        candidates.firstNotNullOfOrNull(::tryLoadByName)
            ?: candidates.firstNotNullOfOrNull { name ->
                tryLoadFromSearchPaths(name, extraDirectories)
            }

    /**
     * Searches `java.library.path` and [extraDirectories] for a file named [name] and loads it
     * by absolute path.
     *
     * @param name Shared library file name to resolve inside search directories.
     * @param extraDirectories Additional directories to inspect after `java.library.path`.
     * @return A [SymbolLookup] when a matching file loads successfully, or `null` otherwise.
     */
    private fun tryLoadFromSearchPaths(name: String, extraDirectories: List<String>): SymbolLookup? {
        val javaLibraryDirs = System.getProperty("java.library.path")
            .orEmpty()
            .split(File.pathSeparator)
            .filter(String::isNotBlank)

        val searchDirs = (javaLibraryDirs + extraDirectories).distinct()
        return searchDirs
            .map { dir -> Path.of(dir, name) }
            .filter(Files::isRegularFile)
            .firstNotNullOfOrNull(::tryLoadByPath)
    }

    /**
     * Attempts to load a single native library by name into the global arena.
     *
     * @param name Shared library file name or base name.
     * @return A [SymbolLookup] when resolved, or `null` when unavailable.
     */
    private fun tryLoadByName(name: String): SymbolLookup? =
        try {
            SymbolLookup.libraryLookup(name, Arena.global())
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: UnsatisfiedLinkError) {
            null
        }

    /**
     * Attempts to load a single native library by absolute [path] into the global arena.
     *
     * @param path Resolved regular file or symlink path pointing to a native library.
     * @return A [SymbolLookup] when resolved, or `null` when unavailable.
     */
    private fun tryLoadByPath(path: Path): SymbolLookup? =
        try {
            SymbolLookup.libraryLookup(path, Arena.global())
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: UnsatisfiedLinkError) {
            null
        }
}
