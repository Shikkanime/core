package fr.shikkanime.media

import fr.shikkanime.models.ImageType
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

private const val SUBSAMPLING_OVERSAMPLE_MARGIN = 3
private const val MAX_SUBSAMPLING_FACTOR = 4

/**
 * High-level image transcoding facade built on top of standard `javax.imageio.ImageIO` and
 * [ImageResizer].
 *
 * Decoding and encoding both resolve codecs dynamically through registered `ImageIO` SPIs
 * (including native WebP and future AVIF), so switching target formats requires changing only the
 * [ImageFormat] parameter.
 *
 * @see [ImageFormat]
 * @see [ImageResizer]
 */
object ImageConverter {
    const val DEFAULT_QUALITY: Float = 0.75f

    /**
     * Decodes [sourceBytes], resizes to [type] dimensions, and encodes into [targetFormat].
     *
     * @param sourceBytes Encoded source image bytes (JPEG, PNG, WebP, or any registered format).
     * @param type Target [ImageType] defining canonical width and height.
     * @param targetFormat Target [ImageFormat] to encode into (defaults to [ImageFormat.WEBP]).
     * @param quality Normalized compression quality in `0f..1f` (defaults to [DEFAULT_QUALITY]).
     * @param lossless Whether to request lossless compression when the writer supports it.
     * @return The encoded image bytes in [targetFormat].
     * @see [ImageType]
     * @see [ImageFormat]
     */
    fun convert(
        sourceBytes: ByteArray,
        type: ImageType,
        targetFormat: ImageFormat = ImageFormat.WEBP,
        quality: Float = DEFAULT_QUALITY,
        lossless: Boolean = false
    ): ByteArray =
        convert(
            sourceBytes = sourceBytes,
            targetFormat = targetFormat,
            width = type.width,
            height = type.height,
            quality = quality,
            lossless = lossless
        )

    /**
     * Decodes [sourceBytes], optionally resizes to `width x height`, and encodes into
     * [targetFormat].
     *
     * @param sourceBytes Encoded source image bytes.
     * @param targetFormat Target [ImageFormat] to encode into (defaults to [ImageFormat.WEBP]).
     * @param width Target width in pixels (`<= 0` keeps aspect ratio or original width).
     * @param height Target height in pixels (`<= 0` keeps aspect ratio or original height).
     * @param quality Normalized compression quality in `0f..1f` (defaults to [DEFAULT_QUALITY]).
     * @param lossless Whether to request lossless compression when the writer supports it.
     * @return The encoded image bytes in [targetFormat].
     * @throws IOException If [sourceBytes] cannot be decoded or encoding fails.
     * @see [ImageResizer.resize]
     */
    fun convert(
        sourceBytes: ByteArray,
        targetFormat: ImageFormat = ImageFormat.WEBP,
        width: Int = -1,
        height: Int = -1,
        quality: Float = DEFAULT_QUALITY,
        lossless: Boolean = false
    ): ByteArray {
        validateInputSize(sourceBytes.size)
        val decoded = decodeForTarget(sourceBytes, width, height)
        val resized = ImageResizer.resize(decoded, width, height)
        return encode(resized, targetFormat, quality, lossless)
    }

    /**
     * Decodes [sourceBytes], applying safe uniform `ImageIO` source subsampling when the encoded
     * image is much larger than `targetWidth x targetHeight`.
     *
     * Leaving at least a [SUBSAMPLING_OVERSAMPLE_MARGIN]x margin above the target keeps high-frequency
     * lineart crisp for the final [ImageResizer] downscale while cutting decode memory and CPU.
     *
     * @param sourceBytes Encoded source image bytes.
     * @param targetWidth Target width in pixels (`<= 0` when proportional or original).
     * @param targetHeight Target height in pixels (`<= 0` when proportional or original).
     * @return Decoded [BufferedImage].
     * @throws IOException If no `ImageIO` reader accepts [sourceBytes] or decoding fails.
     */
    private fun decodeForTarget(
        sourceBytes: ByteArray,
        targetWidth: Int,
        targetHeight: Int
    ): BufferedImage {
        val stream = ImageIO.createImageInputStream(ByteArrayInputStream(sourceBytes))
            ?: throw IOException("Unsupported or unreadable image input")

        return stream.use { input ->
            val readers = ImageIO.getImageReaders(input)
            if (!readers.hasNext())
                throw IOException("Unsupported or unreadable image input")

            val reader = readers.next()
            try {
                reader.setInput(input, true, true)
                val srcWidth = reader.getWidth(0)
                val srcHeight = reader.getHeight(0)
                validateDimensions(srcWidth, srcHeight)

                val factor = computeSubsamplingFactor(srcWidth, srcHeight, targetWidth, targetHeight)
                val param = reader.defaultReadParam
                if (factor > 1)
                    param.setSourceSubsampling(factor, factor, 0, 0)

                reader.read(0, param) ?: throw IOException("Unsupported or unreadable image input")
            } catch (e: IOException) {
                throw e
            } catch (e: Exception) {
                throw IOException("Unsupported or unreadable image input", e)
            } finally {
                reader.dispose()
            }
        }
    }

    /**
     * Computes a uniform subsampling factor in `1..MAX_SUBSAMPLING_FACTOR` preserving aspect ratio.
     *
     * @param srcWidth Source image width.
     * @param srcHeight Source image height.
     * @param targetWidth Target width in pixels (`<= 0` when unspecified).
     * @param targetHeight Target height in pixels (`<= 0` when unspecified).
     * @return Subsampling factor (`1` skips subsampling).
     */
    private fun computeSubsamplingFactor(
        srcWidth: Int,
        srcHeight: Int,
        targetWidth: Int,
        targetHeight: Int
    ): Int {
        val raw = when {
            targetWidth > 0 && targetHeight > 0 -> minOf(
                srcWidth / (targetWidth * SUBSAMPLING_OVERSAMPLE_MARGIN),
                srcHeight / (targetHeight * SUBSAMPLING_OVERSAMPLE_MARGIN)
            )
            targetWidth > 0 -> srcWidth / (targetWidth * SUBSAMPLING_OVERSAMPLE_MARGIN)
            targetHeight > 0 -> srcHeight / (targetHeight * SUBSAMPLING_OVERSAMPLE_MARGIN)
            else -> 1
        }
        return raw.coerceIn(1, MAX_SUBSAMPLING_FACTOR)
    }

    /**
     * Encodes an in-memory [BufferedImage] into [targetFormat] using `ImageIO`.
     *
     * @param image Source raster image.
     * @param targetFormat Target [ImageFormat] to encode into (defaults to [ImageFormat.WEBP]).
     * @param quality Normalized compression quality in `0f..1f` (defaults to [DEFAULT_QUALITY]).
     * @param lossless Whether to request lossless compression when the writer supports it.
     * @return The encoded image bytes in [targetFormat].
     * @throws IOException If no writer is registered for [targetFormat] or encoding fails.
     * @see [ImageFormat]
     */
    fun encode(
        image: BufferedImage,
        targetFormat: ImageFormat = ImageFormat.WEBP,
        quality: Float = DEFAULT_QUALITY,
        lossless: Boolean = false
    ): ByteArray {
        val writers = ImageIO.getImageWritersByFormatName(targetFormat.formatName)
        if (!writers.hasNext())
            throw IOException("No ImageIO writer registered for format ${targetFormat.formatName}")

        val writer = writers.next()
        val out = ByteArrayOutputStream()
        try {
            val imageOut = ImageIO.createImageOutputStream(out)
                ?: throw IOException("Failed to create ImageOutputStream")
            imageOut.use { stream ->
                writer.output = stream
                val param = configureWriteParam(writer.defaultWriteParam, quality, lossless)
                writer.write(null, IIOImage(image, null, null), param)
            }
        } finally {
            writer.dispose()
        }
        return out.toByteArray()
    }

    /**
     * Applies [quality] and [lossless] settings to [param] when supported by the writer.
     *
     * @param param Default [ImageWriteParam] provided by the selected writer.
     * @param quality Normalized compression quality in `0f..1f`.
     * @param lossless Whether lossless compression is requested.
     * @return The configured [ImageWriteParam].
     */
    private fun configureWriteParam(
        param: ImageWriteParam,
        quality: Float,
        lossless: Boolean
    ): ImageWriteParam {
        if (!param.canWriteCompressed())
            return param

        param.compressionMode = ImageWriteParam.MODE_EXPLICIT
        if (lossless && param.compressionTypes?.contains("Lossless") == true)
            param.compressionType = "Lossless"
        else if (param.compressionTypes?.contains("Lossy") == true)
            param.compressionType = "Lossy"

        param.compressionQuality = quality.coerceIn(0f, 1f)
        return param
    }
}
