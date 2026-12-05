package com.occaecat.hush.galaxybuds

import com.occaecat.hush.headset.*

/** One message of the Galaxy Buds control channel (docs/GALAXY_BUDS.md). */
data class BudsMessage(val id: Int, val payload: ByteArray = ByteArray(0), val response: Boolean = false) {
    fun encode(legacy: Boolean): ByteArray {
        val body = byteArrayOf(id.toByte()) + payload
        val crc = u16le(Checksums.crc16Ccitt(body))
        val size = body.size + 2
        return if (legacy) bytesOf(LEGACY_START, if (response) 1 else 0, size) + body + crc + bytesOf(LEGACY_END)
        else bytesOf(START) + u16le((size and 0x3ff) or if (response) RESPONSE else 0) + body + crc + bytesOf(END)
    }

    override fun equals(other: Any?) = other is BudsMessage && id == other.id && response == other.response && payload.contentEquals(other.payload)
    override fun hashCode() = 31 * id + payload.contentHashCode()

    companion object {
        const val LEGACY_START = 0xfe
        const val LEGACY_END = 0xee
        const val START = 0xfd
        const val END = 0xdd
        const val ALT_START = 0xfc
        const val ALT_END = 0xcc
        const val RESPONSE = 0x1000

        /** A whole frame as cut by [buffer]; null when the ends or the checksum are wrong. */
        fun decode(frame: ByteArray): BudsMessage? {
            if (frame.size < 7) return null
            val legacy = frame[0].u() == LEGACY_START
            val end = when (frame[0].u()) { LEGACY_START -> LEGACY_END; START -> END; ALT_START -> ALT_END; else -> return null }
            if (frame.last().u() != end) return null
            val response = if (legacy) frame[1].u() == 1 else frame.u16le(1) and RESPONSE != 0
            val body = frame.copyOfRange(3, frame.size - 3)
            if (body.isEmpty() || Checksums.crc16Ccitt(body) != frame.u16le(frame.size - 3)) return null
            return BudsMessage(body[0].u(), body.copyOfRange(1, body.size), response)
        }

        fun buffer() = FrameBuffer { held ->
            when (held[0].u()) {
                LEGACY_START -> if (held.size < 3) 0 else held[2].u().let { if (it < 3) -1 else 4 + it }
                START, ALT_START -> if (held.size < 3) 0 else (held.u16le(1) and 0x3ff).let { if (it < 3) -1 else 4 + it }
                else -> -1
            }
        }
    }
}

object BudsIds {
    const val STATUS = 0x60
    const val EXTENDED_STATUS = 0x61
    const val NOISE_CHANGED = 0x77
    const val DEBUG_DATA = 0x26
    const val SERIAL = 0x29
    const val MANAGER_INFO = 0x88
    const val NOISE_CONTROL = 0x78
    const val LIVE_ANC = 0x98
    const val AMBIENT = 0x80
    const val EQUALIZER = 0x86
    const val LOCK_TOUCH = 0x90
    const val SEAMLESS = 0xaf

    const val LEGACY_UUID = "00001102-0000-1000-8000-00805f9b34fd"
    const val MODERN_UUID = "2e73a4ad-332d-41fc-90e2-16bef06523f2"
    const val ALTERNATIVE_UUID = "f8620674-a1ed-41ab-a8b9-de9ad655729d"
}

/** How a model switches noise control. */
enum class BudsNoise { AMBIENT_ONLY, LIVE_ANC, MODES, MODES_ADAPTIVE }

/** Which extended-status layout a model sends. */
enum class BudsLayout { LEGACY, PLUS, LIVE }

enum class BudsModel(
    val id: String,
    val label: String,
    /** Lower-case name without spaces that a paired unit's Bluetooth name contains. */
    private val needle: String,
    val layout: BudsLayout,
    val noise: BudsNoise,
    private val uuid: String,
    val touchLock: Boolean = false,
    val seamless: Boolean = true,
) {
    // Most specific name first: "buds4pro" must win over "buds4", and every suffix over the plain "buds".
    BUDS4_PRO("buds4-pro", "Galaxy Buds4 Pro", "buds4pro", BudsLayout.LIVE, BudsNoise.MODES_ADAPTIVE, BudsIds.MODERN_UUID),
    BUDS4("buds4", "Galaxy Buds4", "buds4", BudsLayout.LIVE, BudsNoise.MODES, BudsIds.MODERN_UUID),
    BUDS3_FE("buds3-fe", "Galaxy Buds3 FE", "buds3fe", BudsLayout.LIVE, BudsNoise.MODES, BudsIds.MODERN_UUID),
    BUDS3_PRO("buds3-pro", "Galaxy Buds3 Pro", "buds3pro", BudsLayout.LIVE, BudsNoise.MODES_ADAPTIVE, BudsIds.MODERN_UUID),
    BUDS3("buds3", "Galaxy Buds3", "buds3", BudsLayout.LIVE, BudsNoise.MODES, BudsIds.MODERN_UUID),
    BUDS2_PRO("buds2-pro", "Galaxy Buds2 Pro", "buds2pro", BudsLayout.LIVE, BudsNoise.MODES, BudsIds.MODERN_UUID),
    BUDS2("buds2", "Galaxy Buds2", "buds2", BudsLayout.LIVE, BudsNoise.MODES, BudsIds.MODERN_UUID),
    BUDS_PRO("buds-pro", "Galaxy Buds Pro", "budspro", BudsLayout.LIVE, BudsNoise.MODES, Link.SPP, touchLock = true),
    BUDS_LIVE("buds-live", "Galaxy Buds Live", "budslive", BudsLayout.LIVE, BudsNoise.LIVE_ANC, Link.SPP, touchLock = true),
    BUDS_FE("buds-fe", "Galaxy Buds FE", "budsfe", BudsLayout.LIVE, BudsNoise.MODES, BudsIds.MODERN_UUID),
    BUDS_CORE("buds-core", "Galaxy Buds Core", "budscore", BudsLayout.LIVE, BudsNoise.MODES, BudsIds.MODERN_UUID),
    BUDS_PLUS("buds-plus", "Galaxy Buds+", "buds+", BudsLayout.PLUS, BudsNoise.AMBIENT_ONLY, Link.SPP, touchLock = true, seamless = false),
    BUDS("buds", "Galaxy Buds (2019)", "buds", BudsLayout.LEGACY, BudsNoise.AMBIENT_ONLY, BudsIds.LEGACY_UUID, seamless = false);

    val legacy get() = layout == BudsLayout.LEGACY

    /** Every record worth trying, the expected one first: some firmware publishes the channel under another. */
    val uuids: List<String> get() = (listOf(uuid) + listOf(BudsIds.MODERN_UUID, Link.SPP, BudsIds.ALTERNATIVE_UUID, BudsIds.LEGACY_UUID)).distinct()

    companion object {
        fun forName(name: String): BudsModel? {
            val n = name.lowercase().replace(" ", "").replace("plus", "+")
            if (!n.contains("galaxybuds")) return null
            return entries.firstOrNull { n.contains("galaxy" + it.needle) }
        }
    }
}

enum class BudsEq(val label: String) {
    NORMAL("Normal"), BASS_BOOST("Bass boost"), SOFT("Soft"), DYNAMIC("Dynamic"), CLEAR("Clear"), TREBLE_BOOST("Treble boost")
}

/** Galaxy Buds: the earbuds push their whole state as one status message; writes are single bytes. */
class GalaxyBudsDriver(private val model: BudsModel) : Driver() {
    override val link = Link.Rfcomm(model.uuids)
    private val buffer = BudsMessage.buffer()

    init {
        update { it.copy(
            product = model.label,
            noise = Noise(when (model.noise) {
                BudsNoise.AMBIENT_ONLY -> listOf(AMBIENT, OFF)
                BudsNoise.LIVE_ANC -> listOf(ANC, OFF)
                BudsNoise.MODES -> listOf(ANC, AMBIENT, OFF)
                BudsNoise.MODES_ADAPTIVE -> listOf(ANC, ADAPTIVE, AMBIENT, OFF)
            }),
            eq = Eq(BudsEq.entries.map { EqPreset(it.name, it.label) }),
            controls = buildList {
                if (model.seamless) add(Toggle(SEAMLESS, "Seamless connection", "Switch between your devices by itself"))
                if (model.touchLock) add(Toggle(TOUCH_LOCK, "Lock touch controls", section = Section.CONTROLS))
            },
        ) }
    }

    private fun message(id: Int, vararg payload: Int) = BudsMessage(id, bytesOf(*payload)).encode(model.legacy)

    override fun start() = listOf(message(BudsIds.MANAGER_INFO, 1, 1, 0, 1), message(BudsIds.EXTENDED_STATUS), message(BudsIds.DEBUG_DATA), message(BudsIds.SERIAL))

    override fun refresh() = listOf(message(BudsIds.EXTENDED_STATUS))

    override fun receive(bytes: ByteArray): List<ByteArray> {
        buffer.feed(bytes).mapNotNull(BudsMessage::decode).forEach(::read)
        return emptyList()
    }

    private fun read(m: BudsMessage) {
        val p = m.payload
        when (m.id) {
            BudsIds.STATUS -> status(p)
            BudsIds.EXTENDED_STATUS -> extended(p)
            BudsIds.NOISE_CHANGED -> if (p.isNotEmpty() && model.noise in setOf(BudsNoise.MODES, BudsNoise.MODES_ADAPTIVE)) noise(mode(p[0].u()))
            BudsIds.DEBUG_DATA -> {
                val text = String(CharArray(p.size) { i -> p[i].u().let { if (it in 0x20..0x7e) it.toChar() else ' ' } })
                BUILD.find(text)?.let { found -> update { it.copy(firmware = found.value) } }
            }
            BudsIds.SERIAL -> if (p.size >= 22) {
                val serials = listOf(p.ascii(0, 11), p.ascii(11, 22)).filter { it.isNotEmpty() }.distinct()
                if (serials.isNotEmpty()) update { it.copy(serial = serials.joinToString(" / ")) }
            }
        }
    }

    private fun mode(value: Int) = when (value) { 0 -> OFF.id; 1 -> ANC.id; 2 -> AMBIENT.id; 3 -> ADAPTIVE.id; else -> null }

    private fun noise(id: String?) {
        if (id == null) return
        update { s -> if (s.noise?.options?.any { it.id == id } == true) s.copy(noise = s.noise?.copy(active = id)) else s }
    }

    private fun batteries(left: Int, right: Int, case: Int?, placement: Int?) {
        fun inCase(nibble: Int) = nibble == 3 || nibble == 4
        var next = state.value
        // 0 means the earbud is not there to ask.
        if (left in 1..100) next = next.withBattery(Battery(Part.LEFT, left, placement?.let { inCase(it shr 4) } ?: false))
        if (right in 1..100) next = next.withBattery(Battery(Part.RIGHT, right, placement?.let { inCase(it and 0x0f) } ?: false))
        if (case != null && case in 1..100) next = next.withBattery(Battery(Part.CASE, case))
        if (placement != null) {
            next = next.withFact("Left earbud", placed(placement shr 4)).withFact("Right earbud", placed(placement and 0x0f))
        }
        live.value = next
    }

    /** revision, left, right, coupled, main side, placement, case. */
    private fun status(p: ByteArray) {
        if (p.size < 3) return
        if (model.legacy) batteries(p[1].u(), p[2].u(), null, null)
        else batteries(p[1].u(), p[2].u(), p.getOrNull(6)?.u(), p.getOrNull(5)?.u())
    }

    private fun extended(p: ByteArray) {
        if (p.size < 13) return
        fun flag(at: Int): Boolean? = p.getOrNull(at)?.u()?.let { it == 1 }
        when (model.layout) {
            BudsLayout.LEGACY -> {
                batteries(p[2].u(), p[3].u(), null, null)
                noise(if (p[7].u() != 0) AMBIENT.id else OFF.id)
                // Presets 5-9 are the plain ones, 0-4 the same with Dolby; off is a separate flag.
                eq(if (p[10].u() == 0) BudsEq.NORMAL else BudsEq.entries.getOrNull(1 + p[11].u() % 5))
            }
            BudsLayout.PLUS -> {
                batteries(p[2].u(), p[3].u(), p[7].u(), p[6].u())
                noise(if (p[8].u() != 0) AMBIENT.id else OFF.id)
                eq(BudsEq.entries.getOrNull(p[11].u()))
                flag(12)?.let { toggled(TOUCH_LOCK, it) }
            }
            BudsLayout.LIVE -> {
                batteries(p[2].u(), p[3].u(), p[7].u(), p[6].u())
                eq(BudsEq.entries.getOrNull(p[9].u()))
                if (model.touchLock) flag(10)?.let { toggled(TOUCH_LOCK, it) }
                if (model.noise == BudsNoise.LIVE_ANC) noise(if (p[12].u() == 1) ANC.id else OFF.id) else noise(mode(p[12].u()))
                // Seamless connection is stored inverted.
                p.getOrNull(19)?.u()?.let { toggled(SEAMLESS, it == 0) }
            }
        }
    }

    private fun eq(preset: BudsEq?) {
        // An unknown number is the custom curve of the newest models: shown as no preset.
        update { it.copy(eq = it.eq?.copy(active = preset?.name)) }
    }

    override fun setNoise(mode: String): List<ByteArray> {
        if (state.value.noise?.options?.none { it.id == mode } != false) return emptyList()
        val frame = when (model.noise) {
            BudsNoise.AMBIENT_ONLY -> message(BudsIds.AMBIENT, if (mode == AMBIENT.id) 1 else 0)
            BudsNoise.LIVE_ANC -> message(BudsIds.LIVE_ANC, if (mode == ANC.id) 1 else 0)
            else -> message(BudsIds.NOISE_CONTROL, when (mode) { ANC.id -> 1; AMBIENT.id -> 2; ADAPTIVE.id -> 3; else -> 0 })
        }
        noise(mode)
        return listOf(frame)
    }

    override fun setEqPreset(id: String): List<ByteArray> {
        val preset = BudsEq.entries.firstOrNull { it.name == id } ?: return emptyList()
        eq(preset)
        return listOf(if (model.legacy) {
            if (preset == BudsEq.NORMAL) message(BudsIds.EQUALIZER, 0, 5) else message(BudsIds.EQUALIZER, 1, 5 + preset.ordinal - 1)
        } else message(BudsIds.EQUALIZER, preset.ordinal))
    }

    override fun setToggle(id: String, on: Boolean): List<ByteArray> {
        val frame = when {
            id == SEAMLESS && model.seamless -> message(BudsIds.SEAMLESS, if (on) 0 else 1)
            id == TOUCH_LOCK && model.touchLock -> message(BudsIds.LOCK_TOUCH, if (on) 1 else 0)
            else -> return emptyList()
        }
        toggled(id, on)
        return listOf(frame)
    }

    companion object {
        const val SEAMLESS = "seamless"
        const val TOUCH_LOCK = "touch-lock"
        val ANC = NoiseOption("ANC", "ANC", NoiseType.CANCELLING, "Noise cancelling")
        val AMBIENT = NoiseOption("AMBIENT", "Ambient", NoiseType.AMBIENT, "Ambient sound")
        val ADAPTIVE = NoiseOption("ADAPTIVE", "Adaptive", NoiseType.ADAPTIVE)
        val OFF = NoiseOption("OFF", "Off", NoiseType.OFF)
        private val BUILD = Regex("[A-Z][0-9]{3}[A-Z0-9]{8}")
        private fun placed(nibble: Int) = when (nibble) { 1 -> "Worn"; 2 -> "Out of the ear"; 3 -> "In the case"; 4 -> "In the closed case"; else -> null }
    }
}

/** A pair of [model] earbuds: left worn, right in the case, answering from memory. */
class GalaxyBudsDemo(private val model: BudsModel) : FakeHeadset {
    private val buffer = BudsMessage.buffer()
    private var noise = 0
    private var eq = 0
    private var locked = 0
    private var seamless = 0

    private fun push(id: Int, payload: ByteArray) = BudsMessage(id, payload, response = true).encode(model.legacy)

    private fun extended(): ByteArray {
        val p = IntArray(28)
        p[0] = 12; p[2] = 84; p[3] = 100; p[4] = 1
        when (model.layout) {
            BudsLayout.LEGACY -> { p[6] = 0x01; p[7] = noise; p[10] = if (eq == 0) 0 else 1; p[11] = if (eq == 0) 5 else 4 + eq }
            BudsLayout.PLUS -> { p[6] = 0x13; p[7] = 61; p[8] = noise; p[11] = eq; p[12] = locked }
            BudsLayout.LIVE -> { p[6] = 0x13; p[7] = 61; p[9] = eq; p[10] = locked; p[12] = noise; p[19] = seamless }
        }
        return push(BudsIds.EXTENDED_STATUS, p.map(Int::toByte).toByteArray())
    }

    override fun greeting() = listOf(extended())

    override fun receive(bytes: ByteArray): List<ByteArray> = buffer.feed(bytes).mapNotNull(BudsMessage::decode).flatMap { m ->
        val p = m.payload
        when (m.id) {
            BudsIds.EXTENDED_STATUS -> listOf(extended())
            BudsIds.DEBUG_DATA -> listOf(push(BudsIds.DEBUG_DATA, bytesOf(0, 2) + "R510XXU0AWA5".toByteArray() + bytesOf(0)))
            BudsIds.SERIAL -> listOf(push(BudsIds.SERIAL, "RFAT00DEMOL".toByteArray() + "RFAT00DEMOR".toByteArray()))
            BudsIds.NOISE_CONTROL, BudsIds.LIVE_ANC, BudsIds.AMBIENT -> { noise = p[0].u(); emptyList() }
            BudsIds.EQUALIZER -> { eq = if (model.legacy) (if (p[0].u() == 0) 0 else p[1].u() - 4) else p[0].u(); emptyList() }
            BudsIds.LOCK_TOUCH -> { locked = p[0].u(); emptyList() }
            BudsIds.SEAMLESS -> { seamless = p[0].u(); emptyList() }
            else -> emptyList()
        }
    }
}
