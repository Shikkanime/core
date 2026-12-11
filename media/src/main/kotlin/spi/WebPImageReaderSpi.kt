package fr.shikkanime.media.spi

import fr.shikkanime.media.codecs.WebPNativeCodec

/**
 * `ImageIO` [javax.imageio.spi.ImageReaderSpi] for static WebP streams backed by
 * [WebPNativeCodec].
 *
 * Registered automatically via `META-INF/services/javax.imageio.spi.ImageReaderSpi`.
 *
 * @see [WebPNativeCodec]
 * @see [WebPImageWriterSpi]
 */
class WebPImageReaderSpi : NativeImageReaderSpi(
    codec = WebPNativeCodec,
    readerClassName = NativeImageReader::class.java.name,
    writerSpiNames = arrayOf(WebPImageWriterSpi::class.java.name)
)
