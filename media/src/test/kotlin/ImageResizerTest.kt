package fr.shikkanime.media

import fr.shikkanime.models.ImageType
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.awt.image.BufferedImage
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

@DisplayName("tests for ImageResizer")
class ImageResizerTest {
    @Test
    @DisplayName("should resize an image to exact target dimensions")
    fun `should resize an image to exact target dimensions`() {
        // Given
        val source = BufferedImage(800, 450, BufferedImage.TYPE_INT_RGB)

        // When
        val resized = ImageResizer.resize(source, ImageType.BANNER)

        // Then
        assertEquals(1920, resized.width)
        assertEquals(1080, resized.height)
    }

    @Test
    @DisplayName("should preserve aspect ratio when height is negative")
    fun `should preserve aspect ratio when height is negative`() {
        // Given
        val source = BufferedImage(960, 480, BufferedImage.TYPE_INT_ARGB)

        // When
        val resized = ImageResizer.resize(source, ImageType.TITLE)

        // Then
        assertEquals(1920, resized.width)
        assertEquals(960, resized.height)
        assertTrue(resized.colorModel.hasAlpha())
    }

    @Test
    @DisplayName("should preserve aspect ratio when width is negative")
    fun `should preserve aspect ratio when width is negative`() {
        // Given
        val source = BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB)

        // When
        val resized = ImageResizer.resize(source, -1, 500)

        // Then
        assertEquals(1000, resized.width)
        assertEquals(500, resized.height)
    }

    @Test
    @DisplayName("should return the same instance when dimensions already match or are unset")
    fun `should return the same instance when dimensions already match or are unset`() {
        // Given
        val source = BufferedImage(1560, 2340, BufferedImage.TYPE_INT_RGB)

        // When & Then
        assertSame(source, ImageResizer.resize(source, ImageType.THUMBNAIL))
        assertSame(source, ImageResizer.resize(source, -1, -1))
    }

    @Test
    @DisplayName("should perform progressive multi-step downscaling while preserving alpha")
    fun `should perform progressive multi-step downscaling while preserving alpha`() {
        // Given
        val source = BufferedImage(1600, 800, BufferedImage.TYPE_INT_ARGB)
        source.setRGB(800, 400, 0x80FF0000.toInt())

        // When
        val resized = ImageResizer.resize(source, 200, 100)

        // Then
        assertEquals(200, resized.width)
        assertEquals(100, resized.height)
        assertTrue(resized.colorModel.hasAlpha())
    }
}
