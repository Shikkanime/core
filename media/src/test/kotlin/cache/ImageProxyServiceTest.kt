package fr.shikkanime.media.cache

import fr.shikkanime.media.ImageFormat
import fr.shikkanime.models.ImageType
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

@DisplayName("tests for ImageProxyService")
class ImageProxyServiceTest {
    @TempDir
    lateinit var tempDir: Path

    private fun samplePng(color: Color = Color(30, 140, 220)): ByteArray {
        val image = BufferedImage(120, 80, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        try {
            graphics.color = color
            graphics.fillRect(0, 0, 120, 80)
        } finally {
            graphics.dispose()
        }
        val out = ByteArrayOutputStream()
        ImageIO.write(image, "png", out)
        return out.toByteArray()
    }

    @Test
    @DisplayName("should fetch and transcode on miss, then serve from disk cache on hit")
    fun `should fetch and transcode on miss, then serve from disk cache on hit`() {
        // Given
        val fetchCount = AtomicInteger(0)
        val pngBytes = samplePng()
        val service = ImageProxyService(
            config = ImageProxyConfig(cacheDir = tempDir),
            fetcher = ImageSourceFetcher {
                fetchCount.incrementAndGet()
                pngBytes
            },
            startCleanupScheduler = false
        )
        val url = "https://cdn.example.test/show.png"

        // When
        val first = service.resolve(url, ImageType.BANNER)
        val second = service.resolve(url, ImageType.BANNER)
        val decoded = ImageIO.read(ByteArrayInputStream(first.bytes))

        // Then
        assertEquals(1, fetchCount.get())
        assertEquals(ImageFormat.WEBP, first.format)
        assertEquals(first.etag, second.etag)
        assertContentEquals(first.bytes, second.bytes)
        assertNotNull(decoded)
        assertEquals(1920, decoded.width)
        assertEquals(1080, decoded.height)
    }

    @Test
    @DisplayName("should coalesce concurrent misses for the same image via single-flight")
    fun `should coalesce concurrent misses for the same image via single-flight`() {
        // Given
        val fetchCount = AtomicInteger(0)
        val pngBytes = samplePng()
        val service = ImageProxyService(
            config = ImageProxyConfig(cacheDir = tempDir),
            fetcher = ImageSourceFetcher {
                fetchCount.incrementAndGet()
                Thread.sleep(50)
                pngBytes
            },
            startCleanupScheduler = false
        )
        val url = "https://cdn.example.test/concurrent.png"
        val threads = 6
        val latch = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(threads)

        // When
        val futures = (1..threads).map {
            pool.submit<ResolvedImage> {
                latch.await()
                service.resolve(url, ImageType.TITLE)
            }
        }
        latch.countDown()
        val results = futures.map(Future<ResolvedImage>::get)
        pool.shutdown()

        // Then
        assertEquals(1, fetchCount.get())
        for (result in results)
            assertContentEquals(results.first().bytes, result.bytes)
    }

    @Test
    @DisplayName("should short-circuit repeated requests using negative cache when upstream fails")
    fun `should short-circuit repeated requests using negative cache when upstream fails`() {
        // Given
        val fetchCount = AtomicInteger(0)
        val service = ImageProxyService(
            config = ImageProxyConfig(cacheDir = tempDir, negativeCacheMillis = 60_000L),
            fetcher = ImageSourceFetcher {
                fetchCount.incrementAndGet()
                throw IOException("Upstream 500")
            },
            startCleanupScheduler = false
        )
        val url = "https://cdn.example.test/broken.png"

        // When & Then
        assertThrows<IOException> { service.resolve(url, ImageType.BANNER) }
        assertThrows<IOException> { service.resolve(url, ImageType.BANNER) }
        assertEquals(1, fetchCount.get())
    }

    @Test
    @DisplayName("should automatically invalidate cache entry when source URL changes")
    fun `should automatically invalidate cache entry when source URL changes`() {
        // Given
        val fetchCount = AtomicInteger(0)
        val firstPng = samplePng(Color.RED)
        val secondPng = samplePng(Color.BLUE)
        val service = ImageProxyService(
            config = ImageProxyConfig(cacheDir = tempDir),
            fetcher = ImageSourceFetcher { url ->
                fetchCount.incrementAndGet()
                if (url.endsWith("v1.png"))
                    firstPng
                else
                    secondPng
            },
            startCleanupScheduler = false
        )

        // When
        val first = service.resolve("https://cdn.example.test/v1.png", ImageType.BANNER)
        val second = service.resolve("https://cdn.example.test/v2.png", ImageType.BANNER)

        // Then
        assertEquals(2, fetchCount.get())
        assertNotEquals(first.etag, second.etag)
    }

    @Test
    @DisplayName("should coalesce requests snapped to the same tier and separate distinct tiers")
    fun `should coalesce requests snapped to the same tier and separate distinct tiers`() {
        // Given
        val fetchCount = AtomicInteger(0)
        val pngBytes = samplePng()
        val service = ImageProxyService(
            config = ImageProxyConfig(cacheDir = tempDir),
            fetcher = ImageSourceFetcher {
                fetchCount.incrementAndGet()
                pngBytes
            },
            startCleanupScheduler = false
        )
        val url = "https://cdn.example.test/tiered.png"

        // When
        val small80 = service.resolve(url, ImageType.THUMBNAIL, requestedWidth = 80)
        val small200 = service.resolve(url, ImageType.THUMBNAIL, requestedWidth = 200)
        val medium400 = service.resolve(url, ImageType.THUMBNAIL, requestedWidth = 400)

        val decodedSmall = ImageIO.read(ByteArrayInputStream(small80.bytes))
        val decodedMedium = ImageIO.read(ByteArrayInputStream(medium400.bytes))

        // Then
        assertEquals(2, fetchCount.get())
        assertEquals(small80.etag, small200.etag)
        assertContentEquals(small80.bytes, small200.bytes)
        assertNotEquals(small80.etag, medium400.etag)
        assertNotNull(decodedSmall)
        assertEquals(200, decodedSmall.width)
        assertEquals(300, decodedSmall.height)
        assertNotNull(decodedMedium)
        assertEquals(400, decodedMedium.width)
        assertEquals(600, decodedMedium.height)
    }
}
