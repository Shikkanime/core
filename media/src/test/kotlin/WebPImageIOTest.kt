package fr.shikkanime.media

import fr.shikkanime.media.codecs.WebPNativeCodec
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@DisplayName("tests for WebP ImageIO integration")
class WebPImageIOTest {
    private fun sampleOpaqueImage(width: Int = 64, height: Int = 48): BufferedImage {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        try {
            graphics.color = Color(220, 60, 40)
            graphics.fillRect(0, 0, width / 2, height)
            graphics.color = Color(30, 120, 210)
            graphics.fillRect(width / 2, 0, width / 2, height)
        } finally {
            graphics.dispose()
        }
        return image
    }

    private fun sampleAlphaImage(width: Int = 32, height: Int = 32): BufferedImage {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val argb = if (x < width / 2)
                    0x00000000
                else
                    0xFF10B981.toInt()
                image.setRGB(x, y, argb)
            }
        }
        return image
    }

    private fun encodeToFormat(image: BufferedImage, format: String): ByteArray {
        val out = ByteArrayOutputStream()
        assertTrue(ImageIO.write(image, format, out))
        return out.toByteArray()
    }

    @Nested
    @DisplayName("SPI discovery")
    inner class SpiDiscoveryTests {
        @Test
        @DisplayName("should discover WebP reader and writer via ImageIO format name and MIME type")
        fun `should discover WebP reader and writer via ImageIO format name and MIME type`() {
            assertTrue(WebPNativeCodec.isAvailable())
            assertTrue(
                ImageIO.getImageReadersByFormatName("webp")
                    .hasNext()
            )
            assertTrue(
                ImageIO.getImageReadersByMIMEType("image/webp")
                    .hasNext()
            )
            assertTrue(
                ImageIO.getImageWritersByFormatName("webp")
                    .hasNext()
            )
            assertTrue(
                ImageIO.getImageWritersByMIMEType("image/webp")
                    .hasNext()
            )
        }
    }

    @Nested
    @DisplayName("ImageIO read and write round-trip")
    inner class RoundTripTests {
        @Test
        @DisplayName("should write and read an opaque WebP image natively with ImageIO")
        fun `should write and read an opaque WebP image natively with ImageIO`() {
            // Given
            val source = sampleOpaqueImage(64, 48)

            // When
            val webp = encodeToFormat(source, "webp")
            val decoded = ImageIO.read(ByteArrayInputStream(webp))

            // Then
            assertNotNull(decoded)
            assertEquals(64, decoded.width)
            assertEquals(48, decoded.height)
            assertTrue(WebPNativeCodec.matchesMagicBytes(webp, webp.size))
        }

        @Test
        @DisplayName("should preserve alpha transparency across WebP write and read")
        fun `should preserve alpha transparency across WebP write and read`() {
            // Given
            val source = sampleAlphaImage(32, 32)

            // When
            val webp = encodeToFormat(source, "webp")
            val decoded = ImageIO.read(ByteArrayInputStream(webp))

            // Then
            assertNotNull(decoded)
            val transparentPixel = decoded.getRGB(4, 16)
            val opaquePixel = decoded.getRGB(24, 16)
            assertEquals(0, (transparentPixel ushr 24) and 0xFF)
            assertEquals(255, (opaquePixel ushr 24) and 0xFF)
        }

        @Test
        @DisplayName("should support lossless encoding through ImageWriteParam")
        fun `should support lossless encoding through ImageWriteParam`() {
            // Given
            val source = sampleAlphaImage(24, 24)
            val writer = ImageIO.getImageWritersByFormatName("webp")
                .next()
            val out = ByteArrayOutputStream()

            // When
            try {
                ImageIO.createImageOutputStream(out)
                    .use { stream ->
                        writer.output = stream
                        val param = writer.defaultWriteParam
                        param.compressionMode = ImageWriteParam.MODE_EXPLICIT
                        param.compressionType = "Lossless"
                        writer.write(null, IIOImage(source, null, null), param)
                    }
            } finally {
                writer.dispose()
            }
            val decoded = ImageIO.read(ByteArrayInputStream(out.toByteArray()))

            // Then
            assertNotNull(decoded)
            for (y in 0 until source.height) {
                for (x in 0 until source.width)
                    assertEquals(source.getRGB(x, y), decoded.getRGB(x, y))
            }
        }

        @Test
        @DisplayName("should produce smaller output at lower lossy quality")
        fun `should produce smaller output at lower lossy quality`() {
            // Given
            val source = BufferedImage(128, 128, BufferedImage.TYPE_INT_RGB)
            for (y in 0 until 128) {
                for (x in 0 until 128) {
                    val rgb = ((x * 2) shl 16) or ((y * 2) shl 8) or ((x xor y) and 0xFF)
                    source.setRGB(x, y, rgb)
                }
            }

            // When
            val lowQuality = ImageConverter.encode(source, ImageFormat.WEBP, quality = 0.2f)
            val highQuality = ImageConverter.encode(source, ImageFormat.WEBP, quality = 0.95f)

            // Then
            assertTrue(lowQuality.size < highQuality.size)
        }

        @Test
        @DisplayName("should continue decoding standard PNG and JPEG streams")
        fun `should continue decoding standard PNG and JPEG streams`() {
            // Given
            val source = sampleOpaqueImage(40, 30)
            val pngBytes = encodeToFormat(source, "png")
            val jpegBytes = encodeToFormat(source, "jpeg")

            // When
            val decodedPng = ImageIO.read(ByteArrayInputStream(pngBytes))
            val decodedJpeg = ImageIO.read(ByteArrayInputStream(jpegBytes))

            // Then
            assertEquals(40, decodedPng.width)
            assertEquals(30, decodedPng.height)
            assertEquals(40, decodedJpeg.width)
            assertEquals(30, decodedJpeg.height)
        }
    }

    @Nested
    @DisplayName("validation and error handling")
    inner class ValidationTests {
        @Test
        @DisplayName("should reject corrupted WebP bytes")
        fun `should reject corrupted WebP bytes`() {
            // Given
            val corrupted = byteArrayOf(
                'R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte(),
                0x10, 0x00, 0x00, 0x00,
                'W'.code.toByte(), 'E'.code.toByte(), 'B'.code.toByte(), 'P'.code.toByte(),
                'V'.code.toByte(), 'P'.code.toByte(), '8'.code.toByte(), ' '.code.toByte(),
                0x00, 0x00, 0x00, 0x00
            )

            // When & Then
            assertThrows<IOException> {
                ImageIO.read(ByteArrayInputStream(corrupted))
            }
        }

        @Test
        @DisplayName("should reject animated WebP streams")
        fun `should reject animated WebP streams`() {
            // Given a synthetic RIFF....WEBPVP8X header with animation flag 0x02 at byte 20
            val animatedHeader = byteArrayOf(
                'R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte(),
                0x20, 0x00, 0x00, 0x00,
                'W'.code.toByte(), 'E'.code.toByte(), 'B'.code.toByte(), 'P'.code.toByte(),
                'V'.code.toByte(), 'P'.code.toByte(), '8'.code.toByte(), 'X'.code.toByte(),
                0x0A, 0x00, 0x00, 0x00,
                0x02, 0x00, 0x00, 0x00
            )

            // When & Then
            assertThrows<IOException> {
                WebPNativeCodec.probeDimensions(animatedHeader)
            }
        }

        @Test
        @DisplayName("should reject invalid or oversized dimensions")
        fun `should reject invalid or oversized dimensions`() {
            assertThrows<IOException> { validateDimensions(0, 100) }
            assertThrows<IOException> { validateDimensions(100, -1) }
            assertThrows<IOException> { validateDimensions(MAX_DIMENSION + 1, 10) }
            assertThrows<IOException> { validateDimensions(8_000, 8_000) }
        }
    }
}
