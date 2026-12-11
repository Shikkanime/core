package fr.shikkanime.media

import java.io.IOException

const val MAX_INPUT_BYTES: Int = 25 * 1024 * 1024
const val MAX_DIMENSION: Int = 10_000
const val MAX_PIXELS: Long = 50_000_000L

/**
 * Validates that an encoded payload size is positive and within [MAX_INPUT_BYTES].
 *
 * @param size The payload size in bytes.
 * @throws IOException If [size] is non-positive or exceeds [MAX_INPUT_BYTES].
 */
fun validateInputSize(size: Int) {
    if (size !in 1..MAX_INPUT_BYTES)
        throw IOException("Image input size $size bytes exceeds allowed bounds (1..$MAX_INPUT_BYTES)")
}

/**
 * Validates that raster dimensions are positive and bounded against decompression bombs.
 *
 * @param width The image width in pixels.
 * @param height The image height in pixels.
 * @throws IOException If either dimension is non-positive, exceeds [MAX_DIMENSION], or the pixel
 * count exceeds [MAX_PIXELS].
 * @see [ImageDimensions]
 */
fun validateDimensions(width: Int, height: Int) {
    if (width <= 0 || height <= 0)
        throw IOException("Image dimensions must be positive: ${width}x$height")

    if (width > MAX_DIMENSION || height > MAX_DIMENSION)
        throw IOException("Image dimensions ${width}x$height exceed maximum $MAX_DIMENSION")

    val pixels = width.toLong() * height.toLong()
    if (pixels > MAX_PIXELS)
        throw IOException("Image pixel count $pixels exceeds maximum $MAX_PIXELS")
}
