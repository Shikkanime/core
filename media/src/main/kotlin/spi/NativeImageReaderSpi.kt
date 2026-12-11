package fr.shikkanime.media.spi

import fr.shikkanime.media.ImageDimensions
import fr.shikkanime.media.MAX_INPUT_BYTES
import fr.shikkanime.media.codecs.NativeImageCodec
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Locale
import javax.imageio.ImageReadParam
import javax.imageio.ImageReader
import javax.imageio.ImageTypeSpecifier
import javax.imageio.metadata.IIOMetadata
import javax.imageio.spi.ImageReaderSpi
import javax.imageio.stream.ImageInputStream

/**
 * Base [ImageReaderSpi] bridging a [NativeImageCodec] into `javax.imageio.ImageIO`.
 *
 * Subclasses declare a public zero-argument constructor for `ServiceLoader` discovery and supply
 * their [NativeImageCodec] instance.
 *
 * @param codec The native codec used to probe and decode matching streams.
 * @param readerClassName Fully-qualified [ImageReader] implementation class name.
 * @param writerSpiNames Optional matching [javax.imageio.spi.ImageWriterSpi] class names.
 * @see [NativeImageCodec]
 * @see [WebPImageReaderSpi]
 */
abstract class NativeImageReaderSpi(
    private val codec: NativeImageCodec,
    readerClassName: String,
    writerSpiNames: Array<String>?
) : ImageReaderSpi(
    "Shikkanime",
    "1.0",
    codec.formatNames,
    codec.suffixes,
    codec.mimeTypes,
    readerClassName,
    arrayOf(ImageInputStream::class.java),
    writerSpiNames,
    false,
    null,
    null,
    null,
    null,
    false,
    null,
    null,
    null,
    null
) {
    override fun getDescription(locale: Locale?): String =
        "Shikkanime native ${codec.format.formatName.uppercase()} image reader"

    override fun canDecodeInput(source: Any?): Boolean {
        if (!codec.isAvailable() || source !is ImageInputStream)
            return false

        val header = ByteArray(codec.minHeaderLength)
        source.mark()
        val read = try {
            readUpTo(source, header)
        } finally {
            source.reset()
        }
        return codec.matchesMagicBytes(header, read)
    }

    override fun createReaderInstance(extension: Any?): ImageReader =
        NativeImageReader(this, codec)

    /**
     * Reads up to `buffer.size` bytes from [stream] without closing or rewinding it.
     *
     * @param stream Source [ImageInputStream] positioned at the stream start.
     * @param buffer Destination byte array to fill.
     * @return Total number of bytes read into [buffer].
     * @see [canDecodeInput]
     */
    private fun readUpTo(stream: ImageInputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val count = stream.read(buffer, total, buffer.size - total)
            if (count <= 0)
                break
            total += count
        }
        return total
    }
}

/**
 * [ImageReader] implementation delegating probing and decoding to a [NativeImageCodec].
 *
 * @param originatingProvider The [ImageReaderSpi] that instantiated this reader.
 * @param codec The native codec backing decoding operations.
 * @see [NativeImageReaderSpi]
 * @see [NativeImageCodec]
 */
internal class NativeImageReader(
    originatingProvider: ImageReaderSpi,
    private val codec: NativeImageCodec
) : ImageReader(originatingProvider) {
    private var cachedBytes: ByteArray? = null
    private var cachedDimensions: ImageDimensions? = null
    private var cachedImage: BufferedImage? = null

    override fun setInput(input: Any?, seekForwardOnly: Boolean, ignoreMetadata: Boolean) {
        super.setInput(input, seekForwardOnly, ignoreMetadata)
        cachedBytes = null
        cachedDimensions = null
        cachedImage = null
    }

    override fun getNumImages(allowSearch: Boolean): Int =
        1

    override fun getWidth(imageIndex: Int): Int {
        checkImageIndex(imageIndex)
        return probeCachedDimensions().width
    }

    override fun getHeight(imageIndex: Int): Int {
        checkImageIndex(imageIndex)
        return probeCachedDimensions().height
    }

    override fun getImageTypes(imageIndex: Int): MutableIterator<ImageTypeSpecifier> {
        checkImageIndex(imageIndex)
        return mutableListOf(
            ImageTypeSpecifier.createFromBufferedImageType(BufferedImage.TYPE_INT_ARGB)
        ).iterator()
    }

    override fun getStreamMetadata(): IIOMetadata? =
        null

    override fun getImageMetadata(imageIndex: Int): IIOMetadata? {
        checkImageIndex(imageIndex)
        return null
    }

    override fun read(imageIndex: Int, param: ImageReadParam?): BufferedImage {
        checkImageIndex(imageIndex)
        val decoded = cachedImage ?: codec.decode(readInputBytes()).also { cachedImage = it }
        val destination = param?.destination ?: return decoded

        val graphics = destination.createGraphics()
        try {
            graphics.drawImage(decoded, 0, 0, null)
        } finally {
            graphics.dispose()
        }
        return destination
    }

    /**
     * Ensures [imageIndex] addresses the single image carried by static containers.
     *
     * @param imageIndex Zero-based image index requested by the caller.
     * @throws IndexOutOfBoundsException If [imageIndex] is not `0`.
     */
    private fun checkImageIndex(imageIndex: Int) {
        if (imageIndex != 0)
            throw IndexOutOfBoundsException("Image index out of bounds: $imageIndex")
    }

    /**
     * Reads and caches the probed dimensions of the current input stream.
     *
     * @return The [ImageDimensions] reported by the native codec.
     * @see [NativeImageCodec.probeDimensions]
     */
    private fun probeCachedDimensions(): ImageDimensions =
        cachedDimensions ?: codec.probeDimensions(readInputBytes()).also { cachedDimensions = it }

    /**
     * Reads the current [ImageInputStream] into memory while enforcing [MAX_INPUT_BYTES].
     *
     * @return The complete encoded bytes of the input stream.
     * @throws IOException If the input exceeds [MAX_INPUT_BYTES] or fails to read.
     * @see [MAX_INPUT_BYTES]
     */
    private fun readInputBytes(): ByteArray {
        cachedBytes?.let { return it }

        val stream = input as? ImageInputStream
            ?: throw IllegalStateException("Input must be an ImageInputStream")
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0

        while (true) {
            val read = stream.read(buffer)
            if (read < 0)
                break
            total += read
            if (total > MAX_INPUT_BYTES)
                throw IOException("Image input exceeds maximum size of $MAX_INPUT_BYTES bytes")
            out.write(buffer, 0, read)
        }

        return out.toByteArray().also { cachedBytes = it }
    }
}
