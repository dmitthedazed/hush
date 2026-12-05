package com.occaecat.hush.freebuds

import com.occaecat.hush.headset.*

/** One packet of the Huawei earbud channel: a two-byte command and typed parameters (docs/HUAWEI.md). */
class HuaweiPacket(val command: Int, val parameters: Map<Int, ByteArray> = emptyMap()) {
    fun parameter(vararg types: Int): ByteArray? = types.asList().firstNotNullOfOrNull { parameters[it] }

    fun encode(): ByteArray {
        val body = u16be(command) + parameters.entries.fold(ByteArray(0)) { all, (type, value) -> all + bytesOf(type, value.size) + value }
        val head = bytesOf(START) + u16be(body.size + 1) + bytesOf(0) + body
        return head + u16be(Checksums.crc16Ccitt(head))
    }

    companion object {
        const val START = 0x5a

        /** A read: the wanted parameter types, each with no value. */
        fun read(command: Int, vararg types: Int) = HuaweiPacket(command, types.associateWith { ByteArray(0) })
        fun write(command: Int, type: Int, vararg value: Int) = HuaweiPacket(command, mapOf(type to bytesOf(*value)))

        /** A whole frame as cut by [buffer]; null when it is malformed. The checksum is not enforced on what arrives. */
        fun decode(frame: ByteArray): HuaweiPacket? {
            if (frame.size < 8 || frame[0].u() != START || frame[3].u() != 0) return null
            val end = 3 + frame.u16be(1)
            if (end > frame.size - 2) return null
            val parameters = LinkedHashMap<Int, ByteArray>()
            var at = 6
            while (at + 1 < end) {
                val length = frame[at + 1].u()
                if (at + 2 + length > end) break
                parameters[frame[at].u()] = frame.copyOfRange(at + 2, at + 2 + length)
                at += 2 + length
            }
            return HuaweiPacket(frame.u16be(4), parameters)
        }

        fun buffer() = FrameBuffer { held ->
            when {
                held[0].u() != START -> -1
                held.size < 4 -> 0
                held[3].u() != 0 || held.u16be(1) < 3 -> -1
                else -> 3 + held.u16be(1) + 2
            }
        }
    }
}

object HuaweiCommands {
    const val INFO = 0x0107
    const val BATTERY = 0x0108
    const val BATTERY_PUSH = 0x0127
    const val NOISE = 0x2b2a
    const val SET_NOISE = 0x2b04
    const val WEARING = 0x2b03
    const val AUTO_PAUSE = 0x2b11
    const val SET_AUTO_PAUSE = 0x2b10
    const val LOW_LATENCY = 0x2b6c
    const val PREFERENCE = 0x2ba3
    const val SET_PREFERENCE = 0x2ba2
    const val EQ = 0x2b4a
    const val SET_EQ = 0x2b49
    const val DUAL = 0x2b2f
    const val SET_DUAL = 0x2b2e
}

/** How much of the noise control a model has. */
data class HuaweiNoise(val strength: Boolean = false, val dynamic: Boolean = false, val voiceBoost: Boolean = false)

enum class HuaweiEq(val label: String) { DEFAULT("Default"), BASS("Bass boost"), TREBLE("Treble boost"), VOICES("Voices") }

private val EQ_OLD = mapOf(1 to HuaweiEq.DEFAULT, 2 to HuaweiEq.BASS, 3 to HuaweiEq.TREBLE, 9 to HuaweiEq.VOICES)
private val EQ_THREE = mapOf(1 to HuaweiEq.DEFAULT, 2 to HuaweiEq.BASS, 3 to HuaweiEq.TREBLE)
private val EQ_NEW = mapOf(5 to HuaweiEq.DEFAULT, 1 to HuaweiEq.BASS, 2 to HuaweiEq.TREBLE, 9 to HuaweiEq.VOICES)
private val FULL = HuaweiNoise(strength = true, dynamic = true, voiceBoost = true)
private val DYNAMIC = HuaweiNoise(strength = true, dynamic = true)

enum class HuaweiModel(
    val id: String,
    val label: String,
    /** The Bluetooth names this model pairs under. */
    val names: List<String>,
    /** The RFCOMM channel to dial when the Serial Port record does not answer. */
    val channel: Int,
    val noise: HuaweiNoise? = null,
    val autoPause: Boolean = false,
    val preference: Boolean = false,
    val lowLatency: Boolean = false,
    /** Wire id to preset, in display order. */
    val presets: Map<Int, HuaweiEq> = emptyMap(),
    /** The active preset cannot be read back. */
    val presetsWriteOnly: Boolean = false,
    val dual: Boolean = false,
    /** One battery instead of left, right and case. */
    val single: Boolean = false,
) {
    FREEBUDS_3("freebuds-3", "FreeBuds 3", listOf("HUAWEI FreeBuds 3", "FreeBuds 3"), 1),
    FREEBUDS_4I("freebuds-4i", "FreeBuds 4i", listOf("HUAWEI FreeBuds 4i"), 16, HuaweiNoise(), autoPause = true),
    HONOR_EARBUDS_2("honor-earbuds-2", "HONOR Earbuds 2", listOf("HONOR Earbuds 2", "HONOR Earbuds 2 SE", "HONOR Earbuds 2 Lite"), 16, HuaweiNoise(), autoPause = true),
    FREEBUDS_5I("freebuds-5i", "FreeBuds 5i", listOf("HUAWEI FreeBuds 5i"), 16, DYNAMIC, autoPause = true, preference = true, lowLatency = true, presets = EQ_OLD),
    FREEBUDS_6I("freebuds-6i", "FreeBuds 6i", listOf("HUAWEI FreeBuds 6i"), 1, DYNAMIC, autoPause = true, preference = true, lowLatency = true, presets = EQ_OLD),
    FREEBUDS_PRO("freebuds-pro", "FreeBuds Pro", listOf("HUAWEI FreeBuds Pro"), 1, FULL, dual = true),
    FREEBUDS_PRO_2("freebuds-pro-2", "FreeBuds Pro 2", listOf("HUAWEI FreeBuds Pro 2"), 1, HuaweiNoise(strength = true), autoPause = true, preference = true, presets = EQ_THREE, dual = true),
    FREEBUDS_PRO_3("freebuds-pro-3", "FreeBuds Pro 3", listOf("HUAWEI FreeBuds Pro 3"), 1, FULL, autoPause = true, preference = true, presets = EQ_NEW, dual = true),
    FREEBUDS_PRO_4("freebuds-pro-4", "FreeBuds Pro 4", listOf("HUAWEI FreeBuds Pro 4"), 1, FULL, autoPause = true, preference = true, presets = EQ_NEW, dual = true),
    FREEBUDS_PRO_5("freebuds-pro-5", "FreeBuds Pro 5", listOf("HUAWEI FreeBuds Pro 5"), 1, FULL, autoPause = true, preference = true, lowLatency = true, presets = EQ_NEW, dual = true),
    FREECLIP("freeclip", "FreeClip", listOf("HUAWEI FreeClip"), 1, autoPause = true, preference = true, presets = EQ_NEW, dual = true),
    FREECLIP_2("freeclip-2", "FreeClip 2", listOf("HUAWEI FreeClip 2"), 1, autoPause = true, presets = EQ_OLD),
    FREEBUDS_SE("freebuds-se", "FreeBuds SE", listOf("HUAWEI FreeBuds SE"), 16),
    FREEBUDS_SE_2("freebuds-se-2", "FreeBuds SE 2", listOf("HUAWEI FreeBuds SE 2"), 1, lowLatency = true, presets = EQ_OLD),
    FREEBUDS_SE_4("freebuds-se-4-anc", "FreeBuds SE 4 ANC", listOf("HUAWEI FreeBuds SE 4 ANC"), 1, DYNAMIC, lowLatency = true, presets = EQ_OLD),
    FREEBUDS_STUDIO("freebuds-studio", "FreeBuds Studio", listOf("HUAWEI FreeBuds Studio"), 1, FULL, autoPause = true, presets = EQ_THREE, presetsWriteOnly = true, single = true),
    FREELACE_PRO("freelace-pro", "FreeLace Pro", listOf("HUAWEI FreeLace Pro"), 16, HuaweiNoise(strength = true)),
    FREELACE_PRO_2("freelace-pro-2", "FreeLace Pro 2", listOf("HUAWEI FreeLace Pro 2"), 1, FULL, preference = true, lowLatency = true, dual = true, single = true);

    companion object {
        /** The whole name must match: "HUAWEI FreeBuds Pro" is not a "HUAWEI FreeBuds Pro 3". */
        fun forName(name: String) = entries.firstOrNull { m -> m.names.any { it.equals(name.trim(), ignoreCase = true) } }
    }
}

/** Huawei earbuds: every setting is read with its own request when the channel opens, and re-read after a write. */
class FreeBudsDriver(private val model: HuaweiModel) : Driver() {
    override val link = Link.Rfcomm(listOf(Link.SPP), listOf(model.channel))
    override val gapMillis get() = 80L
    private val buffer = HuaweiPacket.buffer()
    private var mode = -1

    init {
        update { it.copy(
            product = model.label,
            noise = model.noise?.let { Noise(listOf(CANCELLING, AWARENESS, OFF)) },
            eq = if (model.presets.isEmpty()) null else Eq(model.presets.values.map { EqPreset(it.name, it.label) }),
            controls = buildList {
                model.noise?.let { n ->
                    if (n.strength) add(Choice(STRENGTH, "Noise cancelling strength",
                        listOfNotNull(1 to "Cosy", 0 to "General", 2 to "Ultra", (3 to "Dynamic").takeIf { n.dynamic }), Section.NOISE))
                    if (n.voiceBoost) add(Toggle(VOICE_BOOST, "Voice boost", "Bring voices forward in awareness mode", Section.NOISE))
                }
                if (model.preference) add(Choice(PREFERENCE, "Connection preference", listOf(0 to "Stable connection", 1 to "Sound quality"), Section.SOUND))
                if (model.lowLatency) add(Toggle(LOW_LATENCY, "Low latency", "Less delay for games and video"))
                if (model.autoPause) add(Toggle(AUTO_PAUSE, "Pause when taken out"))
                if (model.dual) add(Toggle(DUAL, "Dual connection", "Stay connected to two devices"))
            },
        ) }
    }

    private fun readNoise() = HuaweiPacket.read(HuaweiCommands.NOISE, 1, 2).encode()
    private fun readBattery() = HuaweiPacket.read(HuaweiCommands.BATTERY, 1, 2, 3).encode()

    override fun start(): List<ByteArray> = buildList {
        add(HuaweiPacket.read(HuaweiCommands.INFO, *IntArray(32) { it }).encode())
        add(readBattery())
        if (model.noise != null) add(readNoise())
        if (model.autoPause) add(HuaweiPacket.read(HuaweiCommands.AUTO_PAUSE, 1).encode())
        if (model.preference) add(HuaweiPacket.read(HuaweiCommands.PREFERENCE, 1).encode())
        if (model.lowLatency) add(HuaweiPacket.read(HuaweiCommands.LOW_LATENCY, 2).encode())
        if (model.presets.isNotEmpty() && !model.presetsWriteOnly) add(HuaweiPacket.read(HuaweiCommands.EQ, 1, 2, 3, 4, 5, 6, 7, 8).encode())
        if (model.dual) add(HuaweiPacket.read(HuaweiCommands.DUAL, 1).encode())
    }

    override fun refresh() = listOf(readBattery())

    override fun receive(bytes: ByteArray): List<ByteArray> {
        buffer.feed(bytes).mapNotNull(HuaweiPacket::decode).forEach(::read)
        return emptyList()
    }

    private fun read(p: HuaweiPacket) {
        fun flag(vararg types: Int): Boolean? = p.parameter(*types)?.takeIf { it.size == 1 }?.let { it[0].u() == 1 }
        when (p.command) {
            HuaweiCommands.INFO -> update { s -> s.copy(
                firmware = p.parameter(7)?.ascii()?.takeIf { it.isNotEmpty() } ?: s.firmware,
                serial = p.parameter(9)?.ascii()?.takeIf { it.isNotEmpty() } ?: s.serial,
            ).let { n -> p.parameter(3)?.ascii()?.takeIf { it.isNotEmpty() }?.let { n.withFact("Hardware", it) } ?: n } }
            HuaweiCommands.BATTERY, HuaweiCommands.BATTERY_PUSH -> battery(p)
            HuaweiCommands.NOISE -> p.parameter(1)?.takeIf { it.size == 2 }?.let { noise(it[1].u(), it[0].u()) }
            HuaweiCommands.WEARING -> flag(8, 9)?.let { worn -> update { it.withFact("Wearing", if (worn) "In the ear" else "Out of the ear") } }
            HuaweiCommands.AUTO_PAUSE -> flag(1)?.let { toggled(AUTO_PAUSE, it) }
            HuaweiCommands.LOW_LATENCY -> flag(2)?.let { toggled(LOW_LATENCY, it) }
            HuaweiCommands.PREFERENCE -> p.parameter(2)?.takeIf { it.size == 1 && it[0].u() in 0..1 }?.let { chosen(PREFERENCE, it[0].u()) }
            HuaweiCommands.EQ -> p.parameter(2)?.takeIf { it.size == 1 }?.let { v ->
                update { it.copy(eq = it.eq?.copy(active = model.presets[v[0].u()]?.name)) }
            }
            HuaweiCommands.DUAL -> flag(1)?.let { toggled(DUAL, it) }
        }
    }

    private fun battery(p: HuaweiPacket) {
        val charging = p.parameter(3)?.any { it.u() == 1 } ?: false
        var next = state.value
        val parts = p.parameter(2)
        if (!model.single && parts != null && parts.size == 3) {
            // Left, right, case; 0 is an earbud that is not there.
            listOf(Part.LEFT, Part.RIGHT, Part.CASE).forEachIndexed { i, part ->
                val level = parts[i].u()
                if (level in 1..100) next = next.withBattery(Battery(part, level, charging && part != Part.CASE))
            }
        } else p.parameter(1)?.takeIf { it.size == 1 && it[0].u() in 0..100 }?.let { next = next.withBattery(Battery(Part.MAIN, it[0].u(), charging)) }
        live.value = next
    }

    private fun noise(mode: Int, level: Int) {
        val id = when (mode) { 0 -> OFF.id; 1 -> CANCELLING.id; 2 -> AWARENESS.id; else -> return }
        this.mode = mode
        update { it.copy(noise = it.noise?.copy(active = id)) }
        // The level belongs to the mode in effect: the other mode's control is not known until it is switched to.
        chosen(STRENGTH, level.takeIf { mode == 1 })
        toggled(VOICE_BOOST, (level == 1).takeIf { mode == 2 })
    }

    override fun setNoise(mode: String): List<ByteArray> {
        if (model.noise == null) return emptyList()
        val value = when (mode) { OFF.id -> 0; CANCELLING.id -> 1; AWARENESS.id -> 2; else -> return emptyList() }
        update { it.copy(noise = it.noise?.copy(active = mode)) }
        return listOf(HuaweiPacket.write(HuaweiCommands.SET_NOISE, 1, value, 0xff).encode(), readNoise())
    }

    override fun setChoice(id: String, value: Int): List<ByteArray> = when (id) {
        // Strength is written for the mode in effect, so only while noise cancelling is on.
        STRENGTH -> if (mode == 1 && state.value.controls.any { it is Choice && it.id == id && it.options.any { o -> o.first == value } }) {
            chosen(id, value)
            listOf(HuaweiPacket.write(HuaweiCommands.SET_NOISE, 1, 1, value).encode(), readNoise())
        } else emptyList()
        PREFERENCE -> if (model.preference && value in 0..1) {
            chosen(id, value)
            listOf(HuaweiPacket.write(HuaweiCommands.SET_PREFERENCE, 1, value).encode(), HuaweiPacket.read(HuaweiCommands.PREFERENCE, 1).encode())
        } else emptyList()
        else -> emptyList()
    }

    override fun setToggle(id: String, on: Boolean): List<ByteArray> {
        val flag = if (on) 1 else 0
        val frames = when {
            id == VOICE_BOOST && model.noise?.voiceBoost == true && mode == 2 ->
                listOf(HuaweiPacket.write(HuaweiCommands.SET_NOISE, 1, 2, if (on) 1 else 2).encode(), readNoise())
            id == AUTO_PAUSE && model.autoPause -> listOf(HuaweiPacket.write(HuaweiCommands.SET_AUTO_PAUSE, 1, flag).encode())
            id == LOW_LATENCY && model.lowLatency -> listOf(HuaweiPacket.write(HuaweiCommands.LOW_LATENCY, 1, flag).encode())
            id == DUAL && model.dual -> listOf(HuaweiPacket.write(HuaweiCommands.SET_DUAL, 1, flag).encode())
            else -> return emptyList()
        }
        toggled(id, on)
        return frames
    }

    override fun setEqPreset(id: String): List<ByteArray> {
        val wire = model.presets.entries.firstOrNull { it.value.name == id }?.key ?: return emptyList()
        update { it.copy(eq = it.eq?.copy(active = id)) }
        return listOf(HuaweiPacket.write(HuaweiCommands.SET_EQ, 1, wire).encode())
    }

    companion object {
        const val STRENGTH = "anc-strength"
        const val VOICE_BOOST = "voice-boost"
        const val PREFERENCE = "preference"
        const val LOW_LATENCY = "low-latency"
        const val AUTO_PAUSE = "auto-pause"
        const val DUAL = "dual-connection"
        val CANCELLING = NoiseOption("CANCELLING", "ANC", NoiseType.CANCELLING, "Noise cancelling")
        val AWARENESS = NoiseOption("AWARENESS", "Awareness", NoiseType.AMBIENT)
        val OFF = NoiseOption("OFF", "Off", NoiseType.OFF)
    }
}

/** A [model] headset that answers reads from memory and keeps what is written. */
class FreeBudsDemo(private val model: HuaweiModel) : FakeHeadset {
    private val buffer = HuaweiPacket.buffer()
    private var mode = 1
    private val level = intArrayOf(0, 0, 2)
    private var autoPause = 1
    private var lowLatency = 0
    private var preference = 1
    private var eq = model.presets.keys.firstOrNull() ?: 0
    private var dual = 1

    override fun receive(bytes: ByteArray): List<ByteArray> = buffer.feed(bytes).mapNotNull(HuaweiPacket::decode).mapNotNull(::answer).map { it.encode() }

    private fun answer(p: HuaweiPacket): HuaweiPacket? {
        fun one(type: Int, value: Int) = HuaweiPacket(p.command, mapOf(type to bytesOf(value)))
        val ok = HuaweiPacket(p.command, mapOf(127 to bytesOf(0, 1, 0x86, 0xa0)))
        val written = p.parameter(1)
        return when (p.command) {
            HuaweiCommands.INFO -> HuaweiPacket(p.command, mapOf(3 to "A1".toByteArray(), 7 to "1.9.0.208".toByteArray(), 9 to "DEMO00000001".toByteArray()))
            HuaweiCommands.BATTERY -> HuaweiPacket(p.command, mapOf(1 to bytesOf(71), 2 to bytesOf(71, 84, 55), 3 to bytesOf(0, 0, 1)))
            HuaweiCommands.NOISE -> HuaweiPacket(p.command, mapOf(1 to bytesOf(level[mode], mode)))
            HuaweiCommands.SET_NOISE -> { written!!.let { if (it[1].u() == 0xff) mode = it[0].u() else level[it[0].u()] = it[1].u() }; ok }
            HuaweiCommands.AUTO_PAUSE -> one(1, autoPause)
            HuaweiCommands.SET_AUTO_PAUSE -> { autoPause = written!![0].u(); ok }
            HuaweiCommands.LOW_LATENCY -> if (written != null && written.isNotEmpty()) { lowLatency = written[0].u(); ok } else one(2, lowLatency)
            HuaweiCommands.PREFERENCE -> one(2, preference)
            HuaweiCommands.SET_PREFERENCE -> { preference = written!![0].u(); ok }
            HuaweiCommands.EQ -> HuaweiPacket(p.command, mapOf(2 to bytesOf(eq), 3 to model.presets.keys.map(Int::toByte).toByteArray()))
            HuaweiCommands.SET_EQ -> { eq = written!![0].u(); ok }
            HuaweiCommands.DUAL -> one(1, dual)
            HuaweiCommands.SET_DUAL -> { dual = written!![0].u(); ok }
            else -> null
        }
    }
}
