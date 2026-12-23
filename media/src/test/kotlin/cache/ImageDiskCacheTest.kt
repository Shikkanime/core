package fr.shikkanime.media.cache

import fr.shikkanime.media.ImageFormat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.util.concurrent.TimeUnit
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@DisplayName("tests for ImageDiskCache")
class ImageDiskCacheTest {
    @TempDir
    lateinit var tempDir: Path

    private fun key(suffix: String): String =
        suffix.padEnd(64, '0')

    @Test
    @DisplayName("should write atomically and read cached bytes")
    fun `should write atomically and read cached bytes`() {
        // Given
        val cache = ImageDiskCache(tempDir, ttlDays = 14L, maxCacheBytes = 10_000L)
        val cacheKey = key("a1")
        val payload = byteArrayOf(1, 2, 3, 4, 5)

        // When
        cache.put(cacheKey, ImageFormat.WEBP, payload)
        val loaded = cache.get(cacheKey, ImageFormat.WEBP)

        // Then
        assertNotNull(loaded)
        assertContentEquals(payload, loaded)
    }

    @Test
    @DisplayName("should throttle mtime updates within touchIntervalMillis and refresh after")
    fun `should throttle mtime updates within touchIntervalMillis and refresh after`() {
        // Given
        val cache = ImageDiskCache(
            tempDir,
            ttlDays = 14L,
            maxCacheBytes = 10_000L,
            touchIntervalMillis = 1_000L
        )
        val cacheKey = key("b2")
        cache.put(cacheKey, ImageFormat.WEBP, byteArrayOf(1, 2, 3))
        val path = tempDir.resolve("$cacheKey.webp")
        val baseTime = 1_000_000L
        Files.setLastModifiedTime(path, FileTime.fromMillis(baseTime))

        // When read within throttle window
        cache.get(cacheKey, ImageFormat.WEBP, nowMillis = baseTime + 500L)
        val unchangedTime = Files.getLastModifiedTime(path)
            .toMillis()

        // When read after throttle window
        cache.get(cacheKey, ImageFormat.WEBP, nowMillis = baseTime + 2_000L)
        val refreshedTime = Files.getLastModifiedTime(path)
            .toMillis()

        // Then
        assertEquals(baseTime, unchangedTime)
        assertEquals(baseTime + 2_000L, refreshedTime)
    }

    @Test
    @DisplayName("should evict entries older than ttlDays and stale temporary files")
    fun `should evict entries older than ttlDays and stale temporary files`() {
        // Given
        val cache = ImageDiskCache(tempDir, ttlDays = 7L, maxCacheBytes = 100_000L)
        val expiredKey = key("c3")
        val freshKey = key("d4")
        cache.put(expiredKey, ImageFormat.WEBP, byteArrayOf(1, 2))
        cache.put(freshKey, ImageFormat.WEBP, byteArrayOf(3, 4))

        val now = 2_000_000_000L
        val eightDaysAgo = now - TimeUnit.DAYS.toMillis(8L)
        Files.setLastModifiedTime(tempDir.resolve("$expiredKey.webp"), FileTime.fromMillis(eightDaysAgo))
        Files.setLastModifiedTime(tempDir.resolve("$freshKey.webp"), FileTime.fromMillis(now - 1_000L))

        val staleTmp = tempDir.resolve("$freshKey.webp.tmp.orphan")
        Files.write(staleTmp, byteArrayOf(9, 9))
        Files.setLastModifiedTime(staleTmp, FileTime.fromMillis(now - 400_000L))

        // When
        val deleted = cache.evictExpiredAndOverQuota(nowMillis = now)

        // Then
        assertEquals(2, deleted)
        assertNull(cache.get(expiredKey, ImageFormat.WEBP, nowMillis = now))
        assertNotNull(cache.get(freshKey, ImageFormat.WEBP, nowMillis = now))
        assertFalse(Files.exists(staleTmp))
    }

    @Test
    @DisplayName("should evict least recently accessed entries when total size exceeds maxCacheBytes")
    fun `should evict least recently accessed entries when total size exceeds maxCacheBytes`() {
        // Given max 100 bytes -> high water target 80 bytes
        val cache = ImageDiskCache(tempDir, ttlDays = 30L, maxCacheBytes = 100L)
        val k1 = key("1")
        val k2 = key("2")
        val k3 = key("3")
        cache.put(k1, ImageFormat.WEBP, ByteArray(45) { 1 })
        cache.put(k2, ImageFormat.WEBP, ByteArray(45) { 2 })
        cache.put(k3, ImageFormat.WEBP, ByteArray(45) { 3 })

        val now = 5_000_000L
        Files.setLastModifiedTime(tempDir.resolve("$k1.webp"), FileTime.fromMillis(now - 3_000L))
        Files.setLastModifiedTime(tempDir.resolve("$k2.webp"), FileTime.fromMillis(now - 2_000L))
        Files.setLastModifiedTime(tempDir.resolve("$k3.webp"), FileTime.fromMillis(now - 1_000L))

        // When (135 bytes > 100 -> must drop oldest until <= 80 bytes, leaving k3 = 45 bytes)
        val deleted = cache.evictExpiredAndOverQuota(nowMillis = now)

        // Then
        assertEquals(2, deleted)
        assertFalse(Files.exists(tempDir.resolve("$k1.webp")))
        assertFalse(Files.exists(tempDir.resolve("$k2.webp")))
        assertTrue(Files.exists(tempDir.resolve("$k3.webp")))
    }
}
