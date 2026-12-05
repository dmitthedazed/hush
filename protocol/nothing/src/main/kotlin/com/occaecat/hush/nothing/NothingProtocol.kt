package com.occaecat.hush.nothing

import com.occaecat.hush.headset.Checksums
import com.occaecat.hush.headset.FrameBuffer
import com.occaecat.hush.headset.u
import com.occaecat.hush.headset.u16le

/** One frame of the Nothing / CMF control channel (docs/NOTHING.md). */
data class NothingFrame(val control: Int, val command: Int, val sequence: Int, val payload: ByteArray) {
    /** Response code 0 and device type 1 (TWS earbuds): anything else is not for us. */
    val accepted: Boolean get() = control and RESPONSE_CODE == 0 && (control shr 8) and 0x0f == EARBUDS

    /** The command with the request bit forced on, so a reply and a notification of one message compare equal. */
    val message: Int get() = command or 0x8000

    fun encode(): ByteArray {
        val body = byteArrayOf(SOF.toByte()) + u16le(control) + u16le(command) + u16le(payload.size) + byteArrayOf(sequence.toByte()) + payload
        return if (control and CRC != 0) body + u16le(Checksums.crc16Reflected(body)) else body
    }

    override fun equals(other: Any?) = other is NothingFrame && control == other.control && command == other.command &&
        sequence == other.sequence && payload.contentEquals(other.payload)
    override fun hashCode() = 31 * (31 * control + command) + payload.contentHashCode()

    companion object {
        const val SOF = 0x55
        const val CRC = 0x20
        const val COUNTED = 0x40
        const val RESPONSE_CODE = 0x1f
        const val EARBUDS = 1
        const val HEADER = 8

        /** A whole frame as cut by [buffer]; null when it is too short to be one. */
        fun decode(frame: ByteArray): NothingFrame? {
            if (frame.size < HEADER || frame[0].u() != SOF) return null
            val length = frame.u16le(5)
            if (frame.size < HEADER + length) return null
            return NothingFrame(frame.u16le(1), frame.u16le(3), frame[7].u(), frame.copyOfRange(HEADER, HEADER + length))
        }

        fun buffer() = FrameBuffer { held ->
            when {
                held[0].u() != SOF -> -1
                held.size < HEADER -> 0
                else -> HEADER + held.u16le(5) + if (held[1].u() and CRC != 0) 2 else 0
            }
        }
    }
}

object NothingCommands {
    const val SERVICE = "aeac4a03-dff5-498f-843a-34487cf133eb"

    const val REQUEST = 0x0120
    const val BATTERY_REQUEST = 0x5120

    // Reads; the earbuds answer with the same number (top bit as they please).
    const val FIRMWARE = 0xc042
    const val BATTERY = 0xc007
    const val IN_EAR = 0xc00e
    const val NOISE = 0xc01e
    const val EQ = 0xc050
    const val ULTRA_BASS = 0xc04e
    const val SPATIAL = 0xc04f
    const val LOW_LATENCY = 0xc041
    const val GESTURES = 0xc018

    // Pushes.
    const val BATTERY_PUSH = 0xe001
    const val NOISE_PUSH = 0xe003

    // Writes.
    const val SET_GESTURE = 0xf003
    const val SET_IN_EAR = 0xf004
    const val SET_NOISE = 0xf00f
    const val SET_EQ = 0xf01d
    const val SET_LOW_LATENCY = 0xf040
    const val SET_ULTRA_BASS = 0xf051
    const val SET_SPATIAL = 0xf052

    const val LEFT = 2
    const val RIGHT = 3
    const val CASE = 4
}

/** Noise modes by wire value. */
enum class NothingNoise(val code: Int) {
    HIGH(1), MEDIUM(2), LIGHT(3), ADAPTIVE(4), OFF(5), TRANSPARENCY(7);

    companion object { fun of(code: Int) = entries.firstOrNull { it.code == code } }
}

enum class NothingEq(val code: Int, val label: String) {
    ROCK(1, "Rock"), ELECTRONIC(2, "Electronic"), POP(3, "Pop"), VOCALS(4, "Enhance vocals"),
    CLASSICAL(5, "Classical"), CUSTOM(6, "Custom"), DIRAC(7, "Dirac OPTEO");

    companion object { fun of(code: Int) = entries.firstOrNull { it.code == code } }
}

enum class NothingGesture(val code: Int, val label: String) {
    DOUBLE_TAP(2, "Double tap"), TRIPLE_TAP(3, "Triple tap"), HOLD(7, "Tap and hold"), DOUBLE_HOLD(9, "Double tap and hold")
}

enum class NothingAction(val code: Int, val label: String) {
    NONE(1, "No action"), PLAY_PAUSE(2, "Play or pause"), PREVIOUS(8, "Previous track"), NEXT(9, "Next track"),
    ASSISTANT(0x0b, "Voice assistant"), VOLUME_UP(0x12, "Volume up"), VOLUME_DOWN(0x13, "Volume down"),
    NOISE_ALL(0x0a, "Noise control: all modes"), NOISE_ANC_TRANSPARENCY(0x16, "Noise control: cancelling and transparency"),
    NOISE_ANC_OFF(0x14, "Noise control: cancelling and off"), NOISE_TRANSPARENCY_OFF(0x15, "Noise control: transparency and off"),
}

/** A remappable gesture of one earbud and what it may be set to. */
data class NothingSlot(val side: Int, val gesture: NothingGesture, val actions: List<NothingAction> = NothingAction.entries) {
    val id get() = "gesture-$side-${gesture.code}"
    val title get() = "${if (side == NothingCommands.LEFT) "Left" else "Right"}: ${gesture.label.lowercase()}"
}

/** What one model has, as the source project lists it. */
enum class NothingModel(
    val id: String,
    val label: String,
    /** The Bluetooth name the earbuds pair under. */
    val bluetoothName: Regex,
    /** Sends control | 0x40 and a rising sequence number. */
    val counted: Boolean,
    val noise: List<NothingNoise>,
    val presets: List<NothingEq> = emptyList(),
    val inEar: Boolean = true,
    val ultraBass: Boolean = false,
    val spatial: Boolean = false,
    val lowLatency: Boolean = false,
    val slots: List<NothingSlot> = emptyList(),
) {
    EAR_1("ear-1", "Nothing Ear (1)", Regex("Nothing ear \\(1\\)", RegexOption.IGNORE_CASE), false, FOUR,
        slots = listOf(
            NothingSlot(NothingCommands.LEFT, NothingGesture.TRIPLE_TAP, listOf(NothingAction.NONE, NothingAction.PREVIOUS)),
            NothingSlot(NothingCommands.LEFT, NothingGesture.HOLD, listOf(NothingAction.NONE, NothingAction.NOISE_ALL)),
            NothingSlot(NothingCommands.RIGHT, NothingGesture.TRIPLE_TAP, listOf(NothingAction.NONE, NothingAction.NEXT)),
        )),
    EAR_2("ear-2", "Nothing Ear (2)", Regex("Ear \\(2\\)", RegexOption.IGNORE_CASE), false, FOUR),
    EAR_STICK("ear-stick", "Nothing Ear (stick)", Regex("Ear \\(stick\\)", RegexOption.IGNORE_CASE), true, emptyList()),
    EAR_A("ear-a", "Nothing Ear (a)", Regex("Nothing ear \\(a\\)", RegexOption.IGNORE_CASE), true,
        listOf(NothingNoise.HIGH, NothingNoise.MEDIUM, NothingNoise.ADAPTIVE, NothingNoise.OFF), lowLatency = true),
    CMF_BUDS_PRO_2("cmf-buds-pro-2", "CMF Buds Pro 2", Regex("CMF Buds Pro 2"), false, FOUR, NothingEq.entries, ultraBass = true),
    CMF_BUDS_2("cmf-buds-2", "CMF Buds 2", Regex("CMF Buds 2"), false, FOUR, NothingEq.entries, ultraBass = true, spatial = true),
    CMF_BUDS_2_PLUS("cmf-buds-2-plus", "CMF Buds 2 Plus", Regex("CMF Buds 2 Plus.*"), false,
        listOf(NothingNoise.HIGH, NothingNoise.MEDIUM, NothingNoise.LIGHT, NothingNoise.ADAPTIVE, NothingNoise.TRANSPARENCY, NothingNoise.OFF),
        NothingEq.entries - NothingEq.DIRAC, ultraBass = true, spatial = true, lowLatency = true, slots = ALL_SLOTS),
    CMF_BUDS_2A("cmf-buds-2a", "CMF Buds 2a", Regex("CMF Buds 2a"), true,
        listOf(NothingNoise.HIGH, NothingNoise.TRANSPARENCY, NothingNoise.OFF),
        NothingEq.entries - NothingEq.CUSTOM, inEar = false, ultraBass = true, lowLatency = true, slots = ALL_SLOTS);

    companion object {
        /** The model a paired unit's Bluetooth name belongs to; the whole name must match. */
        fun forName(name: String) = entries.firstOrNull { it.bluetoothName.matches(name.trim()) }
        fun byId(id: String?) = entries.firstOrNull { it.id == id }
    }
}

private val FOUR get() = listOf(NothingNoise.HIGH, NothingNoise.LIGHT, NothingNoise.TRANSPARENCY, NothingNoise.OFF)
private val ALL_SLOTS get() = listOf(NothingCommands.LEFT, NothingCommands.RIGHT).flatMap { side -> NothingGesture.entries.map { NothingSlot(side, it) } }
