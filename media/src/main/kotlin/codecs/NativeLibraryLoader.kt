package fr.shikkanime.media.codecs

import java.lang.foreign.Arena
import java.lang.foreign.SymbolLookup

/**
 * Resolves native shared libraries across Linux, macOS and Windows naming conventions using the
 * JDK Foreign Function & Memory API.
 */
internal object NativeLibraryLoader {
    /**
     * Attempts to load the first resolvable library from [candidates] into the global arena.
     *
     * @param candidates Ordered list of shared library file names or base names to try.
     * @return A [SymbolLookup] for the first loaded library, or `null` if none could be found.
     * @see [SymbolLookup]
     */
    fun load(candidates: List<String>): SymbolLookup? {
        for (candidate in candidates) {
            val lookup = tryLoad(candidate)
            if (lookup != null)
                return lookup
        }
        return null
    }

    /**
     * Attempts to load a single native library by name into the global arena.
     *
     * @param name Shared library file name or base name.
     * @return A [SymbolLookup] when resolved, or `null` when unavailable.
     */
    private fun tryLoad(name: String): SymbolLookup? =
        try {
            SymbolLookup.libraryLookup(name, Arena.global())
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: UnsatisfiedLinkError) {
            null
        }
}
