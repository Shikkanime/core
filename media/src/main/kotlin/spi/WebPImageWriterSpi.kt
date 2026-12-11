package fr.shikkanime.media.spi

import fr.shikkanime.media.codecs.WebPNativeCodec

/**
 * `ImageIO` [javax.imageio.spi.ImageWriterSpi] for static WebP streams backed by
 * [WebPNativeCodec].
 *
 * Registered automatically via `META-INF/services/javax.imageio.spi.ImageWriterSpi`.
 *
 * @see [WebPNativeCodec]
 * @see [WebPImageReaderSpi]
 */
class WebPImageWriterSpi : NativeImageWriterSpi(
    codec = WebPNativeCodec,
    writerClassName = NativeImageWriter::class.java.name,
    readerSpiNames = arrayOf(WebPImageReaderSpi::class.java.name)
)
