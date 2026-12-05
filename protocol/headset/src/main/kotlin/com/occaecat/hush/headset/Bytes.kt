package com.occaecat.hush.headset

fun Byte.u(): Int = toInt() and 0xff

fun bytesOf(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

/** "55 20 01" or "552001" to bytes, for fixtures. */
fun hex(text: String): ByteArray {
    val digits = text.filterNot { it.isWhitespace() }
    require(digits.length % 2 == 0) { "odd number of hex digits" }
    return ByteArray(digits.length / 2) { digits.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}

fun ByteArray.toHex(): String = joinToString(" ") { "%02x".format(it.u()) }

fun ByteArray.u16le(at: Int): Int = this[at].u() or (this[at + 1].u() shl 8)
fun ByteArray.u16be(at: Int): Int = (this[at].u() shl 8) or this[at + 1].u()

fun u16le(value: Int): ByteArray = bytesOf(value and 0xff, (value shr 8) and 0xff)
fun u16be(value: Int): ByteArray = bytesOf((value shr 8) and 0xff, value and 0xff)

/** Printable ASCII of a payload, trimmed at the first NUL; for version and name strings. */
fun ByteArray.ascii(from: Int = 0, until: Int = size): String =
    String(copyOfRange(from.coerceIn(0, size), until.coerceIn(from.coerceIn(0, size), size)), Charsets.US_ASCII)
        .substringBefore('\u0000').filter { it in ' '..'~' }.trim()

/**
 * Collects a byte stream and cuts it into frames. [frameLength] looks at the buffered bytes from a frame's first
 * byte and returns the whole frame's length, 0 when more bytes are needed to tell, or -1 when the first byte cannot
 * start a frame (it is dropped and the search goes on).
 */
class FrameBuffer(private val limit: Int = 4096, private val frameLength: (ByteArray) -> Int) {
    private var held = ByteArray(0)

    fun feed(bytes: ByteArray): List<ByteArray> {
        held += bytes
        val frames = mutableListOf<ByteArray>()
        while (held.isNotEmpty()) {
            val length = frameLength(held)
            when {
                length < 0 || length > limit -> held = held.copyOfRange(1, held.size)
                length == 0 || length > held.size -> break
                else -> { frames += held.copyOfRange(0, length); held = held.copyOfRange(length, held.size) }
            }
        }
        if (held.size > limit) held = ByteArray(0)
        return frames
    }
}

object Checksums {
    /** CRC-16/ARC family with a chosen start: reflected polynomial 0xA001. */
    fun crc16Reflected(data: ByteArray, initial: Int = 0xffff, from: Int = 0, until: Int = data.size): Int {
        var crc = initial
        for (i in from until until) {
            crc = crc xor data[i].u()
            repeat(8) { crc = if (crc and 1 != 0) (crc ushr 1) xor 0xa001 else crc ushr 1 }
        }
        return crc and 0xffff
    }

    /** CRC-16/CCITT family (XMODEM with [initial] 0, CCITT-FALSE with 0xFFFF): polynomial 0x1021, not reflected. */
    fun crc16Ccitt(data: ByteArray, initial: Int = 0, from: Int = 0, until: Int = data.size): Int {
        var crc = initial
        for (i in from until until) {
            crc = crc xor (data[i].u() shl 8)
            repeat(8) { crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1 }
            crc = crc and 0xffff
        }
        return crc
    }

    /** The low byte of the sum of the bytes. */
    fun sum8(data: ByteArray, from: Int = 0, until: Int = data.size): Int {
        var sum = 0
        for (i in from until until) sum += data[i].u()
        return sum and 0xff
    }

    fun xor8(data: ByteArray, from: Int = 0, until: Int = data.size): Int {
        var x = 0
        for (i in from until until) x = x xor data[i].u()
        return x
    }

    /** CRC-8 with polynomial 0x07, not reflected. */
    fun crc8(data: ByteArray, initial: Int = 0, from: Int = 0, until: Int = data.size): Int {
        var crc = initial
        for (i in from until until) {
            crc = crc xor data[i].u()
            repeat(8) { crc = if (crc and 0x80 != 0) (crc shl 1) xor 0x07 else crc shl 1 }
            crc = crc and 0xff
        }
        return crc
    }
}
