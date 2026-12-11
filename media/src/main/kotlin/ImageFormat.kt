package fr.shikkanime.media

/**
 * Supported target image formats for [ImageConverter] encoding and format negotiation.
 */
enum class ImageFormat(
    val formatName: String,
    val extension: String,
    val mimeType: String
) {
    WEBP("webp", "webp", "image/webp"),
    PNG("png", "png", "image/png"),
    JPEG("jpeg", "jpg", "image/jpeg")
}
