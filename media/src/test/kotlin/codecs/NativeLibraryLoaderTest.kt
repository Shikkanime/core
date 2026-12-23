package fr.shikkanime.media.codecs

import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@DisplayName("tests for NativeLibraryLoader")
class NativeLibraryLoaderTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    @DisplayName("should return null when no candidate library exists")
    fun `should return null when no candidate library exists`() {
        // When
        val lookup = NativeLibraryLoader.load(
            candidates = listOf("libnonexistent_shikkanime_test.so"),
            extraDirectories = listOf(tempDir.toString())
        )

        // Then
        assertNull(lookup)
    }

    @Test
    @DisplayName("should fall back to extraDirectories symlink when OS bare-name lookup fails")
    fun `should fall back to extraDirectories symlink when OS bare-name lookup fails`() {
        // Given
        val systemLib = listOf(
            "/usr/lib/x86_64-linux-gnu/libwebp.so.7",
            "/usr/lib/aarch64-linux-gnu/libwebp.so.7",
            "/usr/lib/libwebp.so.7",
            "/usr/lib64/libwebp.so.7",
            "/lib/libwebp.so.7",
            "/opt/homebrew/lib/libwebp.dylib",
            "/usr/local/lib/libwebp.dylib"
        )
            .map(Path::of)
            .firstOrNull(Files::isRegularFile)

        assumeTrue(systemLib != null, "System libwebp shared library not located on host")

        val customName = "libshikkanime_fallback_webp_test.so"
        val symlink = tempDir.resolve(customName)
        Files.createSymbolicLink(symlink, systemLib!!)

        // When
        val lookup = NativeLibraryLoader.load(
            candidates = listOf(customName),
            extraDirectories = listOf(tempDir.toString())
        )

        // Then
        assertNotNull(lookup)
        assertTrue(lookup.find("WebPGetInfo").isPresent)
    }
}
