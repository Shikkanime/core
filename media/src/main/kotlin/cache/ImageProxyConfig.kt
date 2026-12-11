package fr.shikkanime.media.cache

import fr.shikkanime.media.ImageConverter
import fr.shikkanime.media.ImageFormat
import java.nio.file.Path

private const val DEFAULT_CACHE_DIR = "/app/data/images"
private const val DEFAULT_TTL_DAYS = 14L
private const val DEFAULT_MAX_MB = 512L
private const val BYTES_PER_MIB = 1024L * 1024L

/**
 * Configuration of the on-demand image proxy and its bounded TTL/LRU disk cache.
 *
 * @see [ImageProxyService]
 * @see [ImageDiskCache]
 */
data class ImageProxyConfig(
    val cacheDir: Path = Path.of(DEFAULT_CACHE_DIR),
    val ttlDays: Long = DEFAULT_TTL_DAYS,
    val maxCacheBytes: Long = DEFAULT_MAX_MB * BYTES_PER_MIB,
    val targetFormat: ImageFormat = ImageFormat.WEBP,
    val quality: Float = ImageConverter.DEFAULT_QUALITY,
    val maxConcurrentEncodes: Int = Runtime.getRuntime().availableProcessors().coerceIn(2, 4),
    val touchIntervalMillis: Long = 3_600_000L,
    val negativeCacheMillis: Long = 120_000L,
    val cleanupIntervalMinutes: Long = 60L
) {
    companion object {
        /**
         * Builds an [ImageProxyConfig] from process environment variables with safe defaults.
         *
         * Reads `IMAGE_CACHE_DIR`, `IMAGE_CACHE_TTL_DAYS`, `IMAGE_CACHE_MAX_MB`, and `IMAGE_FORMAT`.
         *
         * @return Resolved [ImageProxyConfig].
         * @see [ImageFormat]
         */
        fun fromEnv(): ImageProxyConfig {
            val dir = System.getenv("IMAGE_CACHE_DIR")
                ?.takeIf(String::isNotBlank)
                ?: DEFAULT_CACHE_DIR
            val ttlDays = System.getenv("IMAGE_CACHE_TTL_DAYS")
                ?.toLongOrNull()
                ?.coerceAtLeast(1L)
                ?: DEFAULT_TTL_DAYS
            val maxMb = System.getenv("IMAGE_CACHE_MAX_MB")
                ?.toLongOrNull()
                ?.coerceAtLeast(1L)
                ?: DEFAULT_MAX_MB
            val format = parseFormat(System.getenv("IMAGE_FORMAT"))

            return ImageProxyConfig(
                cacheDir = Path.of(dir),
                ttlDays = ttlDays,
                maxCacheBytes = maxMb * BYTES_PER_MIB,
                targetFormat = format
            )
        }

        /**
         * Parses an [ImageFormat] name from configuration, falling back to [ImageFormat.WEBP].
         *
         * @param raw Raw environment variable value, or `null` when unset.
         * @return Matching [ImageFormat], defaulting to [ImageFormat.WEBP].
         */
        private fun parseFormat(raw: String?): ImageFormat =
            ImageFormat.entries.firstOrNull {
                it.name.equals(raw?.trim(), ignoreCase = true) ||
                    it.formatName.equals(raw?.trim(), ignoreCase = true)
            } ?: ImageFormat.WEBP
    }
}
