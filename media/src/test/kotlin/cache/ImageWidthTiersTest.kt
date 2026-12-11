package fr.shikkanime.media.cache

import fr.shikkanime.media.ImageDimensions
import fr.shikkanime.models.ImageType
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

@DisplayName("tests for per-ImageType width tiers")
class ImageWidthTiersTest {
    @Test
    @DisplayName("should snap THUMBNAIL widths onto 2:3 tiers and clamp at canonical width")
    fun `should snap THUMBNAIL widths onto 2-3 tiers and clamp at canonical width`() {
        assertEquals(ImageDimensions(1560, 2340), targetImageDimensions(ImageType.THUMBNAIL, null))
        assertEquals(ImageDimensions(200, 300), targetImageDimensions(ImageType.THUMBNAIL, 80))
        assertEquals(ImageDimensions(200, 300), targetImageDimensions(ImageType.THUMBNAIL, 200))
        assertEquals(ImageDimensions(400, 600), targetImageDimensions(ImageType.THUMBNAIL, 201))
        assertEquals(ImageDimensions(780, 1170), targetImageDimensions(ImageType.THUMBNAIL, 780))
        assertEquals(ImageDimensions(1560, 2340), targetImageDimensions(ImageType.THUMBNAIL, 4000))
    }

    @Test
    @DisplayName("should snap BANNER, CAROUSEL, and TITLE onto role-specific tiers")
    fun `should snap BANNER, CAROUSEL, and TITLE onto role-specific tiers`() {
        assertEquals(ImageDimensions(320, 180), targetImageDimensions(ImageType.BANNER, 160))
        assertEquals(ImageDimensions(640, 360), targetImageDimensions(ImageType.BANNER, 500))
        assertEquals(ImageDimensions(1280, 720), targetImageDimensions(ImageType.BANNER, 1000))
        assertEquals(ImageDimensions(1920, 1080), targetImageDimensions(ImageType.BANNER, 2560))

        assertEquals(ImageDimensions(320, -1), targetImageDimensions(ImageType.CAROUSEL, 300))
        assertEquals(ImageDimensions(1920, -1), targetImageDimensions(ImageType.CAROUSEL, 1920))

        assertEquals(ImageDimensions(240, -1), targetImageDimensions(ImageType.TITLE, 120))
        assertEquals(ImageDimensions(480, -1), targetImageDimensions(ImageType.TITLE, 300))
        assertEquals(ImageDimensions(960, -1), targetImageDimensions(ImageType.TITLE, 700))
        assertEquals(ImageDimensions(1920, -1), targetImageDimensions(ImageType.TITLE, 3000))
    }

    @Test
    @DisplayName("should reject non-positive requested widths")
    fun `should reject non-positive requested widths`() {
        assertThrows<IllegalArgumentException> { targetImageDimensions(ImageType.BANNER, 0) }
        assertThrows<IllegalArgumentException> { targetImageDimensions(ImageType.THUMBNAIL, -50) }
    }

    @Test
    @DisplayName("should produce identical cache keys within the same tier and distinct across tiers")
    fun `should produce identical cache keys within the same tier and distinct across tiers`() {
        val url = "https://cdn.example.test/art.png"
        assertEquals(
            imageCacheKey(url, ImageType.THUMBNAIL, requestedWidth = 80),
            imageCacheKey(url, ImageType.THUMBNAIL, requestedWidth = 200)
        )
        assertNotEquals(
            imageCacheKey(url, ImageType.THUMBNAIL, requestedWidth = 200),
            imageCacheKey(url, ImageType.THUMBNAIL, requestedWidth = 400)
        )
        assertEquals(
            imageCacheKey(url, ImageType.BANNER, requestedWidth = 1920),
            imageCacheKey(url, ImageType.BANNER, requestedWidth = null)
        )
    }
}
