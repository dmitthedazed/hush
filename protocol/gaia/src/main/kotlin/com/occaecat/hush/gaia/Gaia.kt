package com.occaecat.hush.gaia

import com.occaecat.hush.headset.*

/**
 * One Qualcomm GAIA frame over RFCOMM (v3 header, shared by v1 and v2):
 * `FF version flags length [length] vendor(BE) command(BE) payload [xor]`. Flags bit 0 adds a trailing XOR of every
 * byte before it, bit 1 makes the length two bytes (big-endian). The length counts the payload only.
 * Layout as published by earshot (MIT) from momentum4-control's captures (MIT).
 */
class GaiaFrame(val vendor: Int, val command: Int, val payload: ByteArray = ByteArray(0), val version: Int = 3, val checksum: Boolean = false) {
    val type: Int get() = (command ushr 7) and 3
    /** The request a response (type 2), notification (1) or error (3) belongs to. */
    val request: Int get() = command and 0x0180.inv() and 0xffff
    val isResponse get() = type == RESPONSE
    val isNotification get() = type == NOTIFICATION
    val isError get() = type == ERROR

    fun encode(): ByteArray {
        val long = payload.size > 254
        val flags = (if (long) 2 else 0) or (if (checksum) 1 else 0)
        val head = bytesOf(0xff, if (long) 4 else version, flags) + (if (long) u16be(payload.size) else bytesOf(payload.size)) + u16be(vendor) + u16be(command) + payload
        return if (checksum) head + bytesOf(Checksums.xor8(head)) else head
    }

    companion object {
        const val NOTIFICATION = 1
        const val RESPONSE = 2
        const val ERROR = 3

        fun response(request: Int) = request or 0x0100
        fun notification(request: Int) = request or 0x0080
        fun error(request: Int) = request or 0x0180

        /** A frame cut by [buffer]; null when the XOR does not match. */
        fun decode(frame: ByteArray): GaiaFrame? {
            if (frame.size < 8 || frame[0].u() != 0xff) return null
            val flags = frame[2].u()
            val lengthBytes = if (flags and 2 != 0) 2 else 1
            val length = if (lengthBytes == 2) frame.u16be(3) else frame[3].u()
            val at = 3 + lengthBytes
            if (frame.size < at + 4 + length) return null
            if (flags and 1 != 0 && Checksums.xor8(frame, until = frame.size - 1) != frame.last().u()) return null
            return GaiaFrame(frame.u16be(at), frame.u16be(at + 2), frame.copyOfRange(at + 4, at + 4 + length), frame[1].u(), flags and 1 != 0)
        }

        fun buffer() = FrameBuffer(limit = 4096) { held ->
            when {
                held[0].u() != 0xff -> -1
                held.size < 5 -> 0
                else -> {
                    val flags = held[2].u()
                    val long = flags and 2 != 0
                    if (long && held.size < 5) 0 else {
                        val length = if (long) held.u16be(3) else held[3].u()
                        3 + (if (long) 2 else 1) + 4 + length + (flags and 1)
                    }
                }
            }
        }
    }
}
