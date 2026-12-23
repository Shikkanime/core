package fr.shikkanime.media

import fr.shikkanime.models.ImageType
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@DisplayName("tests for ImageConverter")
class ImageConverterTest {
    private fun encodeSample(
        width: Int,
        height: Int,
        format: String,
        withAlpha: Boolean = false
    ): ByteArray {
        val imageType = if (withAlpha)
            BufferedImage.TYPE_INT_ARGB
        else
            BufferedImage.TYPE_INT_RGB
        val image = BufferedImage(width, height, imageType)
        val graphics = image.createGraphics()
        try {
            if (withAlpha) {
                graphics.color = Color(0, 0, 0, 0)
                graphics.fillRect(0, 0, width / 2, height)
                graphics.color = Color(255, 200, 0, 255)
                graphics.fillRect(width / 2, 0, width / 2, height)
            } else {
                graphics.color = Color(40, 100, 180)
                graphics.fillRect(0, 0, width, height)
            }
        } finally {
            graphics.dispose()
        }

        val out = ByteArrayOutputStream()
        assertTrue(ImageIO.write(image, format, out))
        return out.toByteArray()
    }

    @Test
    @DisplayName("should convert a transparent PNG to WebP at TITLE proportions")
    fun `should convert a transparent PNG to WebP at TITLE proportions`() {
        // Given
        val pngBytes = encodeSample(960, 240, "png", withAlpha = true)

        // When
        val webpBytes = ImageConverter.convert(pngBytes, ImageType.TITLE)
        val decoded = ImageIO.read(ByteArrayInputStream(webpBytes))

        // Then
        assertNotNull(decoded)
        assertEquals(1920, decoded.width)
        assertEquals(480, decoded.height)
        assertEquals(0, (decoded.getRGB(10, 10) ushr 24) and 0xFF)
        assertEquals(255, (decoded.getRGB(1900, 10) ushr 24) and 0xFF)
    }

    @Test
    @DisplayName("should convert a JPEG to WebP for BANNER and THUMBNAIL")
    fun `should convert a JPEG to WebP for BANNER and THUMBNAIL`() {
        // Given
        val jpegBytes = encodeSample(640, 360, "jpeg")

        // When
        val bannerWebp = ImageConverter.convert(jpegBytes, ImageType.BANNER)
        val thumbnailWebp = ImageConverter.convert(jpegBytes, ImageType.THUMBNAIL)
        val banner = ImageIO.read(ByteArrayInputStream(bannerWebp))
        val thumbnail = ImageIO.read(ByteArrayInputStream(thumbnailWebp))

        // Then
        assertEquals(1920, banner.width)
        assertEquals(1080, banner.height)
        assertEquals(1560, thumbnail.width)
        assertEquals(2340, thumbnail.height)
    }

    @Test
    @DisplayName("should transcode WebP to WebP and WebP to PNG using native ImageIO")
    fun `should transcode WebP to WebP and WebP to PNG using native ImageIO`() {
        // Given
        val webpSource = encodeSample(600, 300, "webp")

        // When
        val resizedWebp = ImageConverter.convert(webpSource, ImageType.CAROUSEL)
        val convertedPng = ImageConverter.convert(
            sourceBytes = resizedWebp,
            targetFormat = ImageFormat.PNG,
            width = 320,
            height = 180
        )
        val finalWebp = ImageIO.read(ByteArrayInputStream(resizedWebp))
        val finalPng = ImageIO.read(ByteArrayInputStream(convertedPng))

        // Then
        assertEquals(1920, finalWebp.width)
        assertEquals(960, finalWebp.height)
        assertEquals(320, finalPng.width)
        assertEquals(180, finalPng.height)
    }

    @Test
    @DisplayName("should subsample large JPEG and transparent PNG inputs to exact target dimensions")
    fun `should subsample large JPEG and transparent PNG inputs to exact target dimensions`() {
        // Given
        val largeJpeg = encodeSample(2400, 1350, "jpeg")
        val largePng = encodeSample(2400, 600, "png", withAlpha = true)

        // When
        val smallBannerWebp = ImageConverter.convert(
            sourceBytes = largeJpeg,
            targetFormat = ImageFormat.WEBP,
            width = 320,
            height = 180
        )
        val smallTitleWebp = ImageConverter.convert(
            sourceBytes = largePng,
            targetFormat = ImageFormat.WEBP,
            width = 240,
            height = -1
        )
        val bannerDecoded = ImageIO.read(ByteArrayInputStream(smallBannerWebp))
        val titleDecoded = ImageIO.read(ByteArrayInputStream(smallTitleWebp))

        // Then
        assertNotNull(bannerDecoded)
        assertEquals(320, bannerDecoded.width)
        assertEquals(180, bannerDecoded.height)
        assertNotNull(titleDecoded)
        assertEquals(240, titleDecoded.width)
        assertEquals(60, titleDecoded.height)
        assertEquals(0, (titleDecoded.getRGB(5, 5) ushr 24) and 0xFF)
        assertEquals(255, (titleDecoded.getRGB(235, 5) ushr 24) and 0xFF)
    }

    @Test
    @DisplayName("should reject empty or unreadable input bytes")
    fun `should reject empty or unreadable input bytes`() {
        assertThrows<IOException> { ImageConverter.convert(ByteArray(0)) }
        assertThrows<IOException> { ImageConverter.convert(byteArrayOf(1, 2, 3, 4)) }
    }
}
