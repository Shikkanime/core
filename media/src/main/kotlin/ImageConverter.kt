package fr.shikkanime.media

import fr.shikkanime.models.ImageType
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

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
        val decoded = ImageIO.read(ByteArrayInputStream(sourceBytes))
            ?: throw IOException("Unsupported or unreadable image input")
        val resized = ImageResizer.resize(decoded, width, height)
        return encode(resized, targetFormat, quality, lossless)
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
