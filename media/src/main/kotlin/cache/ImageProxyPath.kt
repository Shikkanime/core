package fr.shikkanime.media.cache

import fr.shikkanime.media.ImageFormat
import fr.shikkanime.models.Image
import fr.shikkanime.models.ImageType
import java.security.MessageDigest

private const val VERSION_HASH_LENGTH = 16

/**
 * Computes the deterministic SHA-256 disk cache key for an artwork variant.
 *
 * Including source [url], canonical [type] dimensions, and target [format] ensures that any
 * URL update or target format switch invalidates previous entries automatically.
 *
 * @param url Upstream source URL of the artwork.
 * @param type Canonical [ImageType] carrying the target dimensions.
 * @param format Target [ImageFormat] to encode into.
 * @return 64-character lowercase hexadecimal SHA-256 digest.
 * @see [imageVersionHash]
 */
fun imageCacheKey(
    url: String,
    type: ImageType,
    format: ImageFormat = ImageFormat.WEBP
): String {
    val payload = "$url|${type.width}x${type.height}|${format.formatName}"
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(payload.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { byte -> "%02x".format(byte) }
}

/**
 * Computes the short version hash appended as `?v=...` on proxied image URLs for immutable caching.
 *
 * @param url Upstream source URL of the artwork.
 * @param type Canonical [ImageType] carrying the target dimensions.
 * @param format Target [ImageFormat] served by the endpoint.
 * @return 16-character lowercase hexadecimal prefix of [imageCacheKey].
 * @see [imageCacheKey]
 */
fun imageVersionHash(
    url: String,
    type: ImageType,
    format: ImageFormat = ImageFormat.WEBP
): String =
    imageCacheKey(url, type, format).take(VERSION_HASH_LENGTH)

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
