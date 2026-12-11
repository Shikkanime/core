package fr.shikkanime.media.cache

import fr.shikkanime.media.ImageDimensions
import fr.shikkanime.media.ImageFormat
import fr.shikkanime.models.Image
import fr.shikkanime.models.ImageType
import java.security.MessageDigest

private const val VERSION_HASH_LENGTH = 16

private val THUMBNAIL_WIDTH_TIERS = listOf(200, 400, 780, 1560)
private val WIDE_ARTWORK_WIDTH_TIERS = listOf(320, 640, 1280, 1920)
private val TITLE_WIDTH_TIERS = listOf(240, 480, 960, 1920)

/**
 * Returns the sorted responsive width tiers allowed for [type], ordered ascending up to its
 * canonical width.
 *
 * Bucketing requests onto a small, role-specific ladder avoids cache fragmentation and prevents
 * arbitrary `?w=` abuse while letting small slots fetch lightweight rasters.
 *
 * @param type Target [ImageType] whose aspect ratio and UI usage determine the ladder.
 * @return Ascending list of positive pixel widths capped at [ImageType.width].
 */
fun imageWidthTiers(type: ImageType): List<Int> =
    when (type) {
        ImageType.THUMBNAIL -> THUMBNAIL_WIDTH_TIERS
        ImageType.BANNER -> WIDE_ARTWORK_WIDTH_TIERS
        ImageType.CAROUSEL -> WIDE_ARTWORK_WIDTH_TIERS
        ImageType.TITLE -> TITLE_WIDTH_TIERS
    }

/**
 * Resolves the target pixel dimensions for [type] and an optional [requestedWidth].
 *
 * When [requestedWidth] is `null`, canonical dimensions `(type.width, type.height)` are returned.
 * Positive widths snap up to the smallest tier in [imageWidthTiers] `>= requestedWidth`, clamped
 * at [ImageType.width], with height scaled proportionally whenever `type.height > 0`.
 *
 * @param type Canonical [ImageType] defining ratio and maximum width.
 * @param requestedWidth Optional desired display width in physical pixels (`> 0`).
 * @return Resolved [ImageDimensions] to resize and encode into.
 * @throws IllegalArgumentException If [requestedWidth] is non-null and `<= 0`.
 */
fun targetImageDimensions(type: ImageType, requestedWidth: Int? = null): ImageDimensions {
    if (requestedWidth == null)
        return ImageDimensions(type.width, type.height)

    require(requestedWidth > 0) { "Requested width must be positive" }

    val targetWidth = imageWidthTiers(type).firstOrNull { it >= requestedWidth } ?: type.width
    val targetHeight = if (type.height > 0)
        (targetWidth.toLong() * type.height / type.width).toInt().coerceAtLeast(1)
    else
        type.height

    return ImageDimensions(targetWidth, targetHeight)
}

/**
 * Computes the deterministic SHA-256 disk cache key for an artwork variant.
 *
 * Including source [url], snapped [type] dimensions (from [requestedWidth]), and target [format]
 * ensures that any URL update, width tier change, or format switch invalidates entries cleanly.
 *
 * @param url Upstream source URL of the artwork.
 * @param type Canonical [ImageType] carrying aspect ratio and maximum dimensions.
 * @param format Target [ImageFormat] to encode into.
 * @param requestedWidth Optional display width snapped through [targetImageDimensions].
 * @return 64-character lowercase hexadecimal SHA-256 digest.
 * @see [imageVersionHash]
 */
fun imageCacheKey(
    url: String,
    type: ImageType,
    format: ImageFormat = ImageFormat.WEBP,
    requestedWidth: Int? = null
): String {
    val dimensions = targetImageDimensions(type, requestedWidth)
    val payload = "$url|${dimensions.width}x${dimensions.height}|${format.formatName}"
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(payload.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { byte -> "%02x".format(byte) }
}

/**
 * Computes the short version hash appended as `?v=...` on proxied image URLs for immutable caching.
 *
 * @param url Upstream source URL of the artwork.
 * @param type Canonical [ImageType] carrying aspect ratio and maximum dimensions.
 * @param format Target [ImageFormat] served by the endpoint.
 * @param requestedWidth Optional display width snapped through [targetImageDimensions].
 * @return 16-character lowercase hexadecimal prefix of [imageCacheKey].
 * @see [imageCacheKey]
 */
fun imageVersionHash(
    url: String,
    type: ImageType,
    format: ImageFormat = ImageFormat.WEBP,
    requestedWidth: Int? = null
): String =
    imageCacheKey(url, type, format, requestedWidth).take(VERSION_HASH_LENGTH)

/**
 * Builds the proxied relative endpoint URL for this [Image], or `null` when its [Image.id] is unset.
 *
 * @receiver Stored artwork metadata.
 * @param format Target [ImageFormat] served by the proxy (defaults to [ImageFormat.WEBP]).
 * @return Relative `/v1/images/{id}?v={hash}` path, or `null` if [Image.id] is `null`.
 * @see [imageVersionHash]
 */
fun Image.proxyPath(format: ImageFormat = ImageFormat.WEBP): String? =
    id?.let { "/v1/images/$it?v=${imageVersionHash(url, type, format)}" }
