package fr.shikkanime.media.codecs

import fr.shikkanime.media.ImageDimensions
import fr.shikkanime.media.ImageFormat
import fr.shikkanime.media.validateDimensions
import fr.shikkanime.media.validateInputSize
import java.awt.image.BufferedImage
import java.io.IOException
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandle
import java.nio.ByteOrder

/**
 * Native WebP [NativeImageCodec] backed by the system `libwebp` shared library via JDK 25 FFM.
 *
 * Supports static lossy and lossless WebP images with full alpha transparency (`TYPE_INT_ARGB`),
 * rejecting animated WebP streams upfront and bounding dimensions before buffer allocation.
 *
 * @see [NativeImageCodec]
 * @see [NativeLibraryLoader]
 */
object WebPNativeCodec : NativeImageCodec {
    private class Bindings(lookup: SymbolLookup) {
        private val linker = Linker.nativeLinker()

        val webPGetInfo: MethodHandle = downcall(
            lookup,
            "WebPGetInfo",
            FunctionDescriptor.of(
                ValueLayout.JAVA_INT,
                ValueLayout.ADDRESS,
                ValueLayout.JAVA_LONG,
                ValueLayout.ADDRESS,
                ValueLayout.ADDRESS
            )
        )

        val webPDecodeBGRAInto: MethodHandle = downcall(
            lookup,
            "WebPDecodeBGRAInto",
            FunctionDescriptor.of(
                ValueLayout.ADDRESS,
                ValueLayout.ADDRESS,
                ValueLayout.JAVA_LONG,
                ValueLayout.ADDRESS,
                ValueLayout.JAVA_LONG,
                ValueLayout.JAVA_INT
            )
        )

        val webPEncodeBGRA: MethodHandle = downcall(
            lookup,
            "WebPEncodeBGRA",
            FunctionDescriptor.of(
                ValueLayout.JAVA_LONG,
                ValueLayout.ADDRESS,
                ValueLayout.JAVA_INT,
                ValueLayout.JAVA_INT,
                ValueLayout.JAVA_INT,
                ValueLayout.JAVA_FLOAT,
                ValueLayout.ADDRESS
            )
        )

        val webPEncodeLosslessBGRA: MethodHandle = downcall(
            lookup,
            "WebPEncodeLosslessBGRA",
            FunctionDescriptor.of(
                ValueLayout.JAVA_LONG,
                ValueLayout.ADDRESS,
                ValueLayout.JAVA_INT,
                ValueLayout.JAVA_INT,
                ValueLayout.JAVA_INT,
                ValueLayout.ADDRESS
            )
        )

        val webPFree: MethodHandle = downcall(
            lookup,
            "WebPFree",
            FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
        )

        /**
         * Resolves a native symbol from [lookup] and binds it as a downcall [MethodHandle].
         *
         * @param lookup Loaded shared library symbol lookup.
         * @param symbol Exact exported C function name.
         * @param descriptor FFM function descriptor matching the C signature.
         * @return The bound [MethodHandle].
         */
        private fun downcall(
            lookup: SymbolLookup,
            symbol: String,
            descriptor: FunctionDescriptor
        ): MethodHandle {
            val address = lookup.find(symbol)
                .orElseThrow { UnsatisfiedLinkError("Missing native symbol '$symbol' in libwebp") }
            return linker.downcallHandle(address, descriptor)
        }
    }

    private const val WEBP_HEADER_MIN_LENGTH = 12
    private const val VP8X_ANIMATION_FLAG = 0x02
    private const val VP8X_MIN_LENGTH = 21
    private const val QUALITY_SCALE = 100f

    private val LITTLE_ENDIAN_INT = ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN)
    private val RIFF_SIGNATURE = byteArrayOf(
        'R'.code.toByte(),
        'I'.code.toByte(),
        'F'.code.toByte(),
        'F'.code.toByte()
    )
    private val WEBP_SIGNATURE = byteArrayOf(
        'W'.code.toByte(),
        'E'.code.toByte(),
        'B'.code.toByte(),
        'P'.code.toByte()
    )
    private val VP8X_CHUNK = byteArrayOf(
        'V'.code.toByte(),
        'P'.code.toByte(),
        '8'.code.toByte(),
        'X'.code.toByte()
    )
    private val LIBRARY_CANDIDATES = listOf(
        "libwebp.so.7",
        "libwebp.so",
        "libwebp.dylib",
        "libwebp.dll",
        "webp"
    )

    override val format: ImageFormat = ImageFormat.WEBP
    override val formatNames: Array<String> = arrayOf("webp", "WEBP")
    override val suffixes: Array<String> = arrayOf("webp")
    override val mimeTypes: Array<String> = arrayOf("image/webp")
    override val minHeaderLength: Int = WEBP_HEADER_MIN_LENGTH
    override val supportsLossless: Boolean = true

    private val bindings: Bindings? by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val lookup = NativeLibraryLoader.load(LIBRARY_CANDIDATES)
            ?: return@lazy null
        runCatching { Bindings(lookup) }.getOrNull()
    }

    override fun isAvailable(): Boolean =
        bindings != null

    override fun matchesMagicBytes(header: ByteArray, length: Int): Boolean =
        length >= WEBP_HEADER_MIN_LENGTH
            && header.size >= WEBP_HEADER_MIN_LENGTH
            && matchesAt(header, 0, RIFF_SIGNATURE)
            && matchesAt(header, 8, WEBP_SIGNATURE)

    override fun probeDimensions(bytes: ByteArray): ImageDimensions {
        val lib = requireBindings()
        validateWebPPayload(bytes)

        return Arena.ofConfined().use { arena ->
            val input = arena.allocateFrom(ValueLayout.JAVA_BYTE, *bytes)
            val widthSeg = arena.allocate(ValueLayout.JAVA_INT)
            val heightSeg = arena.allocate(ValueLayout.JAVA_INT)

            val ok = lib.webPGetInfo.invokeExact(
                input,
                bytes.size.toLong(),
                widthSeg,
                heightSeg
            ) as Int
            if (ok == 0)
                throw IOException("Invalid or corrupted WebP header")

            val width = widthSeg.get(ValueLayout.JAVA_INT, 0)
            val height = heightSeg.get(ValueLayout.JAVA_INT, 0)
            validateDimensions(width, height)
            ImageDimensions(width, height)
        }
    }

    override fun decode(bytes: ByteArray): BufferedImage {
        val lib = requireBindings()
        val dimensions = probeDimensions(bytes)
        val width = dimensions.width
        val height = dimensions.height
        val stride = width * 4
        val outputSize = stride.toLong() * height.toLong()

        val pixels = Arena.ofConfined().use { arena ->
            val input = arena.allocateFrom(ValueLayout.JAVA_BYTE, *bytes)
            val output = arena.allocate(outputSize)

            val decodedPtr = lib.webPDecodeBGRAInto.invokeExact(
                input,
                bytes.size.toLong(),
                output,
                outputSize,
                stride
            ) as MemorySegment
            if (decodedPtr == MemorySegment.NULL)
                throw IOException("Failed to decode WebP image")

            val result = IntArray(width * height)
            MemorySegment.copy(output, LITTLE_ENDIAN_INT, 0, result, 0, result.size)
            result
        }

        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        image.setRGB(0, 0, width, height, pixels, 0, width)
        return image
    }

    override fun encode(image: BufferedImage, quality: Float, lossless: Boolean): ByteArray {
        val lib = requireBindings()
        val width = image.width
        val height = image.height
        validateDimensions(width, height)

        val pixels = IntArray(width * height)
        image.getRGB(0, 0, width, height, pixels, 0, width)
        val stride = width * 4
        val scaledQuality = (quality.coerceIn(0f, 1f) * QUALITY_SCALE)

        return Arena.ofConfined().use { arena ->
            val input = arena.allocate(pixels.size.toLong() * 4L)
            MemorySegment.copy(pixels, 0, input, LITTLE_ENDIAN_INT, 0, pixels.size)
            val outputPtrSeg = arena.allocate(ValueLayout.ADDRESS)

            val encodedSize = if (lossless) {
                lib.webPEncodeLosslessBGRA.invokeExact(input, width, height, stride, outputPtrSeg) as Long
            } else {
                lib.webPEncodeBGRA.invokeExact(
                    input,
                    width,
                    height,
                    stride,
                    scaledQuality,
                    outputPtrSeg
                ) as Long
            }

            val rawPtr = outputPtrSeg.get(ValueLayout.ADDRESS, 0)
            try {
                if (encodedSize <= 0L || rawPtr == MemorySegment.NULL)
                    throw IOException("Failed to encode image as WebP")
                rawPtr.reinterpret(encodedSize).toArray(ValueLayout.JAVA_BYTE)
            } finally {
                if (rawPtr != MemorySegment.NULL)
                    lib.webPFree.invoke(rawPtr)
            }
        }
    }

    /**
     * Returns resolved native bindings or throws when `libwebp` could not be loaded.
     *
     * @return Loaded [Bindings] for `libwebp`.
     * @throws IOException If the native library is missing on this host.
     */
    private fun requireBindings(): Bindings =
        bindings ?: throw IOException("Native libwebp library is not available on this host")

    /**
     * Validates size, RIFF/WEBP magic bytes, and static-only constraint on [bytes].
     *
     * @param bytes Raw encoded WebP payload.
     * @throws IOException If [bytes] is oversized, not a WebP container, or animated.
     */
    private fun validateWebPPayload(bytes: ByteArray) {
        validateInputSize(bytes.size)
        if (!matchesMagicBytes(bytes, bytes.size))
            throw IOException("Input is not a valid WebP RIFF container")
        if (isAnimatedWebP(bytes))
            throw IOException("Animated WebP images are not supported")
    }

    /**
     * Checks whether [bytes] carries a `VP8X` extended header with the animation flag set.
     *
     * @param bytes Raw WebP payload.
     * @return `true` when the animation bit (`0x02`) is set in the `VP8X` flags byte.
     */
    private fun isAnimatedWebP(bytes: ByteArray): Boolean =
        bytes.size >= VP8X_MIN_LENGTH &&
            matchesAt(bytes, 12, VP8X_CHUNK) &&
            (bytes[20].toInt() and VP8X_ANIMATION_FLAG) != 0

    /**
     * Checks whether [bytes] matches [signature] starting at [offset].
     *
     * @param bytes Byte buffer to inspect.
     * @param offset Starting byte index in [bytes].
     * @param signature Expected byte sequence.
     * @return `true` when every byte matches.
     */
    private fun matchesAt(bytes: ByteArray, offset: Int, signature: ByteArray): Boolean {
        for (index in signature.indices) {
            if (bytes[offset + index] != signature[index])
                return false
        }
        return true
    }
}
