package fr.shikkanime.media.spi

import fr.shikkanime.media.ImageConverter
import fr.shikkanime.media.codecs.NativeImageCodec
import java.awt.image.BufferedImage
import java.awt.image.RenderedImage
import java.util.Locale
import javax.imageio.IIOImage
import javax.imageio.ImageTypeSpecifier
import javax.imageio.ImageWriteParam
import javax.imageio.ImageWriter
import javax.imageio.metadata.IIOMetadata
import javax.imageio.spi.ImageWriterSpi
import javax.imageio.stream.ImageOutputStream

private const val COMPRESSION_LOSSY = "Lossy"
private const val COMPRESSION_LOSSLESS = "Lossless"

/**
 * Base [ImageWriterSpi] bridging a [NativeImageCodec] into `javax.imageio.ImageIO`.
 *
 * Subclasses declare a public zero-argument constructor for `ServiceLoader` discovery and supply
 * their [NativeImageCodec] instance.
 *
 * @param codec The native codec used to encode images.
 * @param writerClassName Fully-qualified [ImageWriter] implementation class name.
 * @param readerSpiNames Optional matching [javax.imageio.spi.ImageReaderSpi] class names.
 * @see [NativeImageCodec]
 * @see [WebPImageWriterSpi]
 */
abstract class NativeImageWriterSpi(
    private val codec: NativeImageCodec,
    writerClassName: String,
    readerSpiNames: Array<String>?
) : ImageWriterSpi(
    "Shikkanime",
    "1.0",
    codec.formatNames,
    codec.suffixes,
    codec.mimeTypes,
    writerClassName,
    arrayOf(ImageOutputStream::class.java),
    readerSpiNames,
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
        "Shikkanime native ${codec.format.formatName.uppercase()} image writer"

    override fun canEncodeImage(type: ImageTypeSpecifier?): Boolean =
        type != null && codec.isAvailable()

    override fun createWriterInstance(extension: Any?): ImageWriter =
        NativeImageWriter(this, codec)
}

/**
 * [ImageWriteParam] exposing quality and optional lossless compression selection for native codecs.
 *
 * @param supportsLossless Whether the underlying codec exposes a lossless compression mode.
 * @see [NativeImageWriter]
 */
internal class NativeImageWriteParam(
    supportsLossless: Boolean
) : ImageWriteParam(Locale.getDefault()) {
    init {
        canWriteCompressed = true
        compressionTypes = if (supportsLossless)
            arrayOf(COMPRESSION_LOSSY, COMPRESSION_LOSSLESS)
        else
            arrayOf(COMPRESSION_LOSSY)
        compressionMode = MODE_EXPLICIT
        compressionType = COMPRESSION_LOSSY
        compressionQuality = ImageConverter.DEFAULT_QUALITY
    }
}

/**
 * [ImageWriter] implementation delegating encoding to a [NativeImageCodec].
 *
 * @param originatingProvider The [ImageWriterSpi] that instantiated this writer.
 * @param codec The native codec backing encoding operations.
 * @see [NativeImageWriterSpi]
 * @see [NativeImageCodec]
 */
internal class NativeImageWriter(
    originatingProvider: ImageWriterSpi,
    private val codec: NativeImageCodec
) : ImageWriter(originatingProvider) {
    override fun getDefaultWriteParam(): ImageWriteParam =
        NativeImageWriteParam(codec.supportsLossless)

    override fun getDefaultStreamMetadata(param: ImageWriteParam?): IIOMetadata? =
        null

    override fun getDefaultImageMetadata(
        imageType: ImageTypeSpecifier?,
        param: ImageWriteParam?
    ): IIOMetadata? =
        null

    override fun convertStreamMetadata(
        inData: IIOMetadata?,
        param: ImageWriteParam?
    ): IIOMetadata? =
        null

    override fun convertImageMetadata(
        inData: IIOMetadata?,
        imageType: ImageTypeSpecifier?,
        param: ImageWriteParam?
    ): IIOMetadata? =
        null

    override fun write(
        streamMetadata: IIOMetadata?,
        image: IIOImage,
        param: ImageWriteParam?
    ) {
        val stream = output as? ImageOutputStream
            ?: throw IllegalStateException("Output must be an ImageOutputStream")

        val explicitCompression = param != null &&
            param.compressionMode == ImageWriteParam.MODE_EXPLICIT
        val quality = if (explicitCompression)
            param.compressionQuality
        else
            ImageConverter.DEFAULT_QUALITY
        val lossless = codec.supportsLossless &&
            explicitCompression &&
            param.compressionType == COMPRESSION_LOSSLESS

        val buffered = toBufferedImage(image.renderedImage)
        val encoded = codec.encode(buffered, quality, lossless)
        stream.write(encoded)
    }

    /**
     * Converts any [RenderedImage] into a [BufferedImage] without copying if it already is one.
     *
     * @param source The rendered image supplied by `ImageIO.write`.
     * @return A [BufferedImage] carrying the raster pixels of [source].
     * @see [BufferedImage]
     */
    private fun toBufferedImage(source: RenderedImage): BufferedImage {
        if (source is BufferedImage)
            return source

        val imageType = if (source.colorModel?.hasAlpha() == true)
            BufferedImage.TYPE_INT_ARGB
        else
            BufferedImage.TYPE_INT_RGB
        val copy = BufferedImage(source.width, source.height, imageType)
        val graphics = copy.createGraphics()
        try {
            graphics.drawRenderedImage(source, null)
        } finally {
            graphics.dispose()
        }
        return copy
    }
}
