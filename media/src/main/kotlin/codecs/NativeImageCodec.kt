package fr.shikkanime.media.codecs

import fr.shikkanime.media.ImageDimensions
import fr.shikkanime.media.ImageFormat
import java.awt.image.BufferedImage

/**
 * Contract for a native image codec plugged into `javax.imageio` via
 * [fr.shikkanime.media.spi.NativeImageReaderSpi] and
 * [fr.shikkanime.media.spi.NativeImageWriterSpi].
 *
 * Adding a new image format (such as AVIF) only requires implementing this interface and wiring a
 * thin `ImageReaderSpi` / `ImageWriterSpi` pair in `META-INF/services/`.
 *
 * @see [WebPNativeCodec]
 * @see [ImageFormat]
 */
interface NativeImageCodec {
    val format: ImageFormat
    val formatNames: Array<String>
    val suffixes: Array<String>
    val mimeTypes: Array<String>
    val minHeaderLength: Int
    val supportsLossless: Boolean

    /**
     * Checks whether the backing native shared library is loaded and callable on this host.
     *
     * @return `true` when native encode and decode calls can be executed.
     */
    fun isAvailable(): Boolean

    /**
     * Inspects the leading magic bytes of an input stream to detect whether it belongs to [format].
     *
     * @param header Buffer containing the first bytes of the stream.
     * @param length Number of valid bytes available in [header].
     * @return `true` when [header] matches the signature of [format].
     */
    fun matchesMagicBytes(header: ByteArray, length: Int): Boolean

    /**
     * Parses image dimensions from the encoded header without allocating a full pixel buffer.
     *
     * @param bytes The complete encoded image payload.
     * @return Validated [ImageDimensions] of the image.
     * @see [ImageDimensions]
     */
    fun probeDimensions(bytes: ByteArray): ImageDimensions

    /**
     * Decodes an encoded image payload into an in-memory [BufferedImage].
     *
     * @param bytes The complete encoded image payload.
     * @return The decoded [BufferedImage].
     */
    fun decode(bytes: ByteArray): BufferedImage

    /**
     * Encodes a [BufferedImage] into the target [format].
     *
     * @param image The source raster image to encode.
     * @param quality Normalized compression quality in `0f..1f` (`0f` smallest, `1f` highest).
     * @param lossless Whether to use lossless compression when [supportsLossless] is `true`.
     * @return The encoded image bytes.
     */
    fun encode(image: BufferedImage, quality: Float, lossless: Boolean = false): ByteArray
}
