package devtools.linter

import java.io.InputStream
import java.io.Reader

internal class FastUtf8Reader(private val input: InputStream) : Reader() {
    companion object {
        private const val BUFFER_SIZE: Int = 16_384
        private const val REPLACEMENT_CHAR: Char = '\uFFFD'

        private val REUSABLE_BYTES: ThreadLocal<ByteArray> = ThreadLocal.withInitial {
            ByteArray(BUFFER_SIZE)
        }
    }

    private val byteBuffer: ByteArray = REUSABLE_BYTES.get()
    private var bytePos: Int = 0
    private var byteLimit: Int = 0
    private var eof: Boolean = false
    private var pendingLowSurrogate: Char = '\u0000'

    override fun read(cbuf: CharArray, off: Int, len: Int): Int {
        if (len <= 0)
            return 0

        var out = off
        val maxOut = off + len

        if (pendingLowSurrogate != '\u0000') {
            cbuf[out++] = pendingLowSurrogate
            pendingLowSurrogate = '\u0000'
        }

        while (out < maxOut) {
            if (bytePos >= byteLimit) {
                if (out > off)
                    break
                if (!refill())
                    break
            }
            out = decodeAvailableBytes(cbuf, out, maxOut)
        }

        val produced = out - off
        return if (produced == 0 && eof)
            -1
        else
            produced
    }

    override fun close() {
        input.close()
    }

    private fun decodeAvailableBytes(cbuf: CharArray, startOut: Int, maxOut: Int): Int {
        var out = startOut
        while (out < maxOut && bytePos < byteLimit) {
            val b0 = byteBuffer[bytePos].toInt()
            if (b0 >= 0) {
                cbuf[out++] = b0.toChar()
                bytePos++
            } else {
                out = decodeMultiByte(b0, cbuf, out, maxOut)
            }
        }
        return out
    }

    private fun decodeMultiByte(firstByte: Int, cbuf: CharArray, out: Int, maxOut: Int): Int {
        val masked = firstByte and 0xFF
        val sequenceLength = utf8Length(masked)
        if (!ensureBytes(sequenceLength)) {
            bytePos++
            cbuf[out] = REPLACEMENT_CHAR
            return out + 1
        }
        return emitDecodedCodePoint(masked, sequenceLength, cbuf, out, maxOut)
    }

    private fun emitDecodedCodePoint(
        b0: Int,
        length: Int,
        cbuf: CharArray,
        out: Int,
        maxOut: Int
    ): Int {
        val codePoint = readCodePoint(b0, length)
        if (codePoint <= 0xFFFF) {
            cbuf[out] = codePoint.toChar()
            return out + 1
        }
        val adjusted = codePoint - 0x10000
        val high = ((adjusted ushr 10) + 0xD800).toChar()
        val low = ((adjusted and 0x3FF) + 0xDC00).toChar()
        cbuf[out] = high
        if (out + 1 < maxOut) {
            cbuf[out + 1] = low
            return out + 2
        }
        pendingLowSurrogate = low
        return out + 1
    }

    private fun readCodePoint(b0: Int, length: Int): Int =
        when (length) {
            2 -> {
                val b1 = byteBuffer[bytePos + 1].toInt() and 0x3F
                bytePos += 2
                ((b0 and 0x1F) shl 6) or b1
            }
            3 -> {
                val b1 = byteBuffer[bytePos + 1].toInt() and 0x3F
                val b2 = byteBuffer[bytePos + 2].toInt() and 0x3F
                bytePos += 3
                ((b0 and 0x0F) shl 12) or (b1 shl 6) or b2
            }
            4 -> {
                val b1 = byteBuffer[bytePos + 1].toInt() and 0x3F
                val b2 = byteBuffer[bytePos + 2].toInt() and 0x3F
                val b3 = byteBuffer[bytePos + 3].toInt() and 0x3F
                bytePos += 4
                ((b0 and 0x07) shl 18) or (b1 shl 12) or (b2 shl 6) or b3
            }
            else -> {
                bytePos++
                REPLACEMENT_CHAR.code
            }
        }

    private fun utf8Length(firstUnsigned: Int): Int =
        when {
            (firstUnsigned and 0xE0) == 0xC0 -> 2
            (firstUnsigned and 0xF0) == 0xE0 -> 3
            (firstUnsigned and 0xF8) == 0xF0 -> 4
            else -> 1
        }

    private fun ensureBytes(needed: Int): Boolean {
        while (byteLimit - bytePos < needed) {
            if (!refill())
                return false
        }
        return true
    }

    private fun refill(): Boolean {
        if (eof)
            return false

        val unread = byteLimit - bytePos
        if (unread > 0 && bytePos > 0)
            System.arraycopy(byteBuffer, bytePos, byteBuffer, 0, unread)
        bytePos = 0
        byteLimit = unread

        val readCount = input.read(byteBuffer, byteLimit, byteBuffer.size - byteLimit)
        if (readCount <= 0) {
            eof = true
            return false
        }
        byteLimit += readCount
        return true
    }
}
