package fr.shikkanime.media

import fr.shikkanime.media.codecs.WebPNativeCodec
import fr.shikkanime.models.ImageType
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/**
 * Self-contained runtime verification for `:media` inside production containers.
 *
 * Exercises native library loading via FFM, `ImageIO` SPI discovery, `java.desktop` headless AWT
 * rendering, PNG/JPEG/WebP round-trips, alpha preservation, lossless WebP, and [ImageConverter]
 * resizing without requiring JUnit on the runtime classpath.
 */
object MediaSelfCheck {
    /**
     * Executes every runtime verification check and throws on the first failure.
     *
     * @throws IllegalStateException If any codec, `ImageIO` SPI, or conversion check fails.
     */
    fun run() {
        verifySpiRegistration()
        verifyFormatRoundTrips()
        verifyAlphaAndConverter()
    }

    /**
     * Verifies that `libwebp` is loaded and registered through `ImageIO` SPI.
     */
    private fun verifySpiRegistration() {
        check(WebPNativeCodec.isAvailable()) { "WebPNativeCodec is not available" }
        check(
            ImageIO.getImageReadersByFormatName("webp")
                .hasNext()
        ) {
            "No ImageIO reader registered for webp"
        }
        check(
            ImageIO.getImageWritersByFormatName("webp")
                .hasNext()
        ) {
            "No ImageIO writer registered for webp"
        }
    }

    /**
     * Verifies native `ImageIO.write` and `ImageIO.read` round-trips for PNG, JPEG, and WebP.
     */
    private fun verifyFormatRoundTrips() {
        val sample = createOpaqueImage(64, 48)
        for (format in listOf("png", "jpeg", "webp")) {
            val encoded = writeWithImageIO(sample, format)
            val decoded = ImageIO.read(ByteArrayInputStream(encoded))
            check(decoded != null) { "ImageIO.read returned null for $format" }
            check(decoded.width == 64 && decoded.height == 48) {
                "Unexpected $format dimensions: ${decoded.width}x${decoded.height}"
            }
        }
    }

    /**
     * Verifies [ImageConverter] resizing, alpha channel preservation, and lossless WebP encoding.
     */
    private fun verifyAlphaAndConverter() {
        val alphaSource = createAlphaImage(64, 32)
        val pngBytes = writeWithImageIO(alphaSource, "png")
        val titleWebp = ImageConverter.convert(pngBytes, ImageType.TITLE, ImageFormat.WEBP)
        val decodedTitle = ImageIO.read(ByteArrayInputStream(titleWebp))
        check(decodedTitle != null && decodedTitle.width == 1920 && decodedTitle.height == 960) {
            "TITLE conversion failed"
        }

        val transparentAlpha = (decodedTitle.getRGB(10, 10) ushr 24) and 0xFF
        val opaqueAlpha = (decodedTitle.getRGB(1900, 10) ushr 24) and 0xFF
        check(transparentAlpha == 0 && opaqueAlpha == 255) {
            "Alpha channel lost during WebP conversion ($transparentAlpha / $opaqueAlpha)"
        }

        val jpegBytes = writeWithImageIO(createOpaqueImage(64, 36), "jpeg")
        val bannerWebp = ImageConverter.convert(jpegBytes, ImageType.BANNER, ImageFormat.WEBP)
        val decodedBanner = ImageIO.read(ByteArrayInputStream(bannerWebp))
        check(decodedBanner != null && decodedBanner.width == 1920 && decodedBanner.height == 1080) {
            "BANNER conversion failed"
        }

        val losslessWebp = ImageConverter.encode(alphaSource, ImageFormat.WEBP, lossless = true)
        val decodedLossless = ImageIO.read(ByteArrayInputStream(losslessWebp))
        check(decodedLossless != null && decodedLossless.getRGB(48, 16) == alphaSource.getRGB(48, 16)) {
            "Lossless WebP round-trip mismatch"
        }
    }

    /**
     * Builds an opaque RGB image rendered through Java2D `Graphics2D`.
     *
     * @param width Image width in pixels.
     * @param height Image height in pixels.
     * @return The rendered [BufferedImage].
     */
    private fun createOpaqueImage(width: Int, height: Int): BufferedImage {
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

    /**
     * Builds an ARGB image with a transparent left half and an opaque right half.
     *
     * @param width Image width in pixels.
     * @param height Image height in pixels.
     * @return The ARGB [BufferedImage].
     */
    private fun createAlphaImage(width: Int, height: Int): BufferedImage {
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

    /**
     * Encodes [image] into [format] using standard `ImageIO.write`.
     *
     * @param image Source raster image.
     * @param format Target `ImageIO` format name.
     * @return Encoded bytes produced by `ImageIO.write`.
     */
    private fun writeWithImageIO(image: BufferedImage, format: String): ByteArray {
        val out = ByteArrayOutputStream()
        check(ImageIO.write(image, format, out)) { "ImageIO.write returned false for $format" }
        return out.toByteArray()
    }
}

/**
 * CLI entrypoint executed inside the `media-check` Docker stage and CI runtime checks.
 */
fun main() {
    MediaSelfCheck.run()
    println("MediaSelfCheck passed: native WebP ImageIO read/write and ImageConverter OK")
}
