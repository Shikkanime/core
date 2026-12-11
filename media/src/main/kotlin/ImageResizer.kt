package fr.shikkanime.media

import fr.shikkanime.models.ImageType
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure Java2D image resizer supporting proportional scaling and progressive multi-step scaling.
 *
 * Preserves alpha transparency when present on the source image and computes proportional
 * dimensions whenever either target axis is non-positive (such as [ImageType.CAROUSEL] or
 * [ImageType.TITLE]).
 *
 * @see [ImageType]
 * @see [ImageConverter]
 */
object ImageResizer {
    /**
     * Resizes [image] to match the canonical dimensions of [type].
     *
     * @param image Source raster image.
     * @param type Target [ImageType] carrying canonical width and height (`<= 0` preserves ratio).
     * @return The resized [BufferedImage], or [image] unchanged when dimensions already match.
     * @see [ImageType]
     */
    fun resize(image: BufferedImage, type: ImageType): BufferedImage =
        resize(image, type.width, type.height)

    /**
     * Resizes [image] to [targetWidth] by [targetHeight], computing proportional axes when `<= 0`.
     *
     * @param image Source raster image.
     * @param targetWidth Target width in pixels, or `<= 0` to derive from [targetHeight].
     * @param targetHeight Target height in pixels, or `<= 0` to derive from [targetWidth].
     * @return The resized [BufferedImage], or [image] unchanged when no scaling is needed.
     * @see [validateDimensions]
     */
    fun resize(image: BufferedImage, targetWidth: Int, targetHeight: Int): BufferedImage {
        val (resolvedWidth, resolvedHeight) = resolveTargetDimensions(
            image.width,
            image.height,
            targetWidth,
            targetHeight
        )
        validateDimensions(resolvedWidth, resolvedHeight)

        if (resolvedWidth == image.width && resolvedHeight == image.height)
            return image

        val imageType = if (image.colorModel.hasAlpha())
            BufferedImage.TYPE_INT_ARGB
        else
            BufferedImage.TYPE_INT_RGB

        return progressiveScale(image, resolvedWidth, resolvedHeight, imageType)
    }

    /**
     * Resolves concrete target dimensions, filling non-positive axes proportionally.
     *
     * @param sourceWidth Current image width.
     * @param sourceHeight Current image height.
     * @param targetWidth Requested target width, or `<= 0`.
     * @param targetHeight Requested target height, or `<= 0`.
     * @return Pair of resolved `(width, height)`.
     */
    private fun resolveTargetDimensions(
        sourceWidth: Int,
        sourceHeight: Int,
        targetWidth: Int,
        targetHeight: Int
    ): Pair<Int, Int> {
        if (targetWidth <= 0 && targetHeight <= 0)
            return sourceWidth to sourceHeight

        if (targetWidth > 0 && targetHeight > 0)
            return targetWidth to targetHeight

        if (targetWidth > 0) {
            val scaledHeight = (sourceHeight.toDouble() * targetWidth / sourceWidth)
                .roundToInt()
                .coerceAtLeast(1)
            return targetWidth to scaledHeight
        }

        val scaledWidth = (sourceWidth.toDouble() * targetHeight / sourceHeight)
            .roundToInt()
            .coerceAtLeast(1)
        return scaledWidth to targetHeight
    }

    /**
     * Scales [source] toward `targetWidth x targetHeight` using halving steps for large
     * downscales so fine detail is preserved without aliasing.
     *
     * @param source Source raster image.
     * @param targetWidth Final width in pixels.
     * @param targetHeight Final height in pixels.
     * @param imageType Target [BufferedImage] pixel layout (`TYPE_INT_ARGB` or `TYPE_INT_RGB`).
     * @return The scaled [BufferedImage].
     */
    private fun progressiveScale(
        source: BufferedImage,
        targetWidth: Int,
        targetHeight: Int,
        imageType: Int
    ): BufferedImage {
        var current = source
        var width = source.width
        var height = source.height

        while (width > targetWidth * 2 || height > targetHeight * 2) {
            width = if (width > targetWidth * 2) max(targetWidth, width / 2) else targetWidth
            height = if (height > targetHeight * 2) max(targetHeight, height / 2) else targetHeight
            current = drawScaled(
                current,
                width,
                height,
                imageType,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR
            )
        }

        if (current.width == targetWidth && current.height == targetHeight)
            return current

        val finalInterpolation = if (current.width < targetWidth || current.height < targetHeight)
            RenderingHints.VALUE_INTERPOLATION_BICUBIC
        else
            RenderingHints.VALUE_INTERPOLATION_BILINEAR

        return drawScaled(current, targetWidth, targetHeight, imageType, finalInterpolation)
    }

    /**
     * Renders [source] once into a new [BufferedImage] of size `width x height` using
     * [interpolation].
     *
     * @param source Source raster image.
     * @param width Target width in pixels.
     * @param height Target height in pixels.
     * @param imageType Target [BufferedImage] pixel layout.
     * @param interpolation Java2D [RenderingHints.KEY_INTERPOLATION] hint value.
     * @return Newly rendered [BufferedImage].
     */
    private fun drawScaled(
        source: BufferedImage,
        width: Int,
        height: Int,
        imageType: Int,
        interpolation: Any
    ): BufferedImage {
        val output = BufferedImage(width, height, imageType)
        val graphics = output.createGraphics()
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, interpolation)
            graphics.drawImage(source, 0, 0, width, height, null)
        } finally {
            graphics.dispose()
        }
        return output
    }
}
