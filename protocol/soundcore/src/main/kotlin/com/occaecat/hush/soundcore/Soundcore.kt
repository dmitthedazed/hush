package com.occaecat.hush.soundcore

import com.occaecat.hush.headset.*

/**
 * One Soundcore frame (docs/SOUNDCORE.md): `08 EE 00 00 00` from the phone or `09 FF 00 00 01` from the earbuds, then
 * category, code, the whole frame's length (u16 LE, checksum included), the body, and the low byte of the sum of all
 * earlier bytes. Layout as published by earshot (MIT).
 */
class SoundcorePacket(val command: Int, val body: ByteArray = ByteArray(0), val inbound: Boolean = false) {
    fun encode(): ByteArray {
        val total = body.size + 10
        val head = (if (inbound) IN else OUT) + bytesOf(command shr 8, command and 0xff) + u16le(total) + body
        return head + bytesOf(Checksums.sum8(head))
    }

    companion object {
        val OUT = bytesOf(0x08, 0xee, 0, 0, 0)
        val IN = bytesOf(0x09, 0xff, 0, 0, 1)

        fun decode(frame: ByteArray): SoundcorePacket? {
            if (frame.size < 10 || Checksums.sum8(frame, until = frame.size - 1) != frame.last().u()) return null
            val inbound = frame.copyOfRange(0, 5).contentEquals(IN)
            if (!inbound && !frame.copyOfRange(0, 5).contentEquals(OUT)) return null
            return SoundcorePacket((frame[5].u() shl 8) or frame[6].u(), frame.copyOfRange(9, frame.size - 1), inbound)
        }

        fun buffer() = FrameBuffer(limit = 2048) { held ->
            val prefix = held.copyOfRange(0, minOf(5, held.size))
            val plausible = IN.copyOfRange(0, prefix.size).contentEquals(prefix) || OUT.copyOfRange(0, prefix.size).contentEquals(prefix)
            when {
                !plausible -> -1
                held.size < 9 -> 0
                held.u16le(7) < 10 -> -1
                else -> held.u16le(7)
            }
        }
    }
}

object SoundcoreIds {
    const val SERVICE_PREFIX = "0cf12d31-fac3-4553-bd80-d6832e7"
    const val STATE = 0x0101
    const val MODES_PUSH = 0x0601
    const val SET_MODES = 0x0681
    const val SESSION_INFO = 0x0501
    const val SESSION_INIT = 0x0581
    const val WEAR_DETECTION = 0x0181
    const val TOUCH_TONE = 0x0183
    const val AUTO_OFF = 0x0186
    const val GAMING = 0x0187
    const val WEARING_TONE = 0x018c
    const val SURROUND = 0x0286
    const val GAMING_10 = 0x1085
    const val LEAK = 0x1086
    const val MULTIPOINT = 0x0b84
    const val LOW_BATTERY = 0x1082
}

/** How one model lays out its sound-mode block (`06 01` push, `06 81` write). Bytes past 4 are written back as read. */
class SoundcoreCodec(
    val size: Int,
    /** Manual cancelling level in the high nibble of byte 1. */
    val levels: IntRange?,
    /** Byte 2 repeats the ambient mode. */
    val mirror: Boolean = false,
    /** Byte 3 is the cancelling type, labelled. */
    val types: List<String> = emptyList(),
) {
    companion object {
        private val SCENE = listOf("Manual", "Adaptive", "Multi-scene")
        val V7_TRANSPORT = SoundcoreCodec(7, 1..5, types = listOf("Manual", "Adaptive", "Transportation"))
        val V7_SCENE = SoundcoreCodec(7, 1..5, types = SCENE)
        val V7_MIRROR = SoundcoreCodec(7, 1..5, mirror = true, types = SCENE)
        val V8 = SoundcoreCodec(8, 1..5, types = SCENE)
        val V6_TWS = SoundcoreCodec(6, 1..3, types = listOf("Manual", "Adaptive"))
        val V6_SPACE = SoundcoreCodec(6, 1..5, mirror = true, types = listOf("Manual", "Adaptive"))
        val V6_SPACE_PRO = SoundcoreCodec(6, 1..5, types = listOf("Manual", "Adaptive"))
    }
}

/** A single-byte switch in the state, or the two-byte auto power-off `[enabled, duration index]`. */
data class SoundcoreSwitch(val id: String, val title: String, val command: Int, val at: Int, val autoOff: Boolean = false)

enum class SoundcoreBattery(val percent: (Int) -> Int?) {
    FIVE({ if (it in 0..5) it * 20 else null }),
    NINE({ if (it in 0..9) (it + 1) * 10 else null }),
    TEN({ if (it in 0..10) it * 10 else null }),
}

private val TENS = listOf(10, 20, 30, 60)
private val HALF_HOURS = listOf(30, 60, 90, 120)
private fun tone(at: Int) = SoundcoreSwitch("touch-tone", "Touch tone", SoundcoreIds.TOUCH_TONE, at)
private fun multi(at: Int) = SoundcoreSwitch("multipoint", "Multipoint", SoundcoreIds.MULTIPOINT, at)
private fun off(at: Int) = SoundcoreSwitch("auto-off", "Auto power off", SoundcoreIds.AUTO_OFF, at, autoOff = true)
private fun low(at: Int) = SoundcoreSwitch("low-battery", "Low battery prompt", SoundcoreIds.LOW_BATTERY, at)
private fun game(at: Int, command: Int) = SoundcoreSwitch("gaming", "Gaming mode", command, at)
private fun wear(at: Int) = SoundcoreSwitch("wear-detection", "Wear detection", SoundcoreIds.WEAR_DETECTION, at)
private fun wearTone(at: Int) = SoundcoreSwitch("wearing-tone", "Wearing tone", SoundcoreIds.WEARING_TONE, at)

/**
 * The models with a documented state layout. [stateSize], [modeAt] and [lengthAt] must all match what the earbuds
 * send, and the serial must start with the model digits, before anything is written.
 */
enum class SoundcoreModel(
    val code: String,
    val label: String,
    name: String,
    val headphones: Boolean,
    val battery: SoundcoreBattery,
    val stateSize: Int,
    val modeAt: Int,
    val codec: SoundcoreCodec,
    val lengthAt: Int?,
    val caseAt: Int?,
    val switches: List<SoundcoreSwitch>,
    val autoOffMinutes: List<Int>,
    val sessionInit: Boolean = false,
    extra: List<String> = emptyList(),
) {
    LIBERTY_4_NC("A3947", "Liberty 4 NC", """liberty\s*4[\s_-]*nc""", false, SoundcoreBattery.FIVE, 159, 126, SoundcoreCodec.V7_TRANSPORT, 108, 139,
        listOf(tone(144), game(143, SoundcoreIds.GAMING_10), SoundcoreSwitch("leak", "Sound leak compensation", SoundcoreIds.LEAK, 141), multi(147), low(157), off(154)), TENS),
    LIBERTY_5("A3957", "Liberty 5", """liberty\s*5(?![\s_-]*pro)""", false, SoundcoreBattery.NINE, 154, 119, SoundcoreCodec.V7_TRANSPORT, 109, 37,
        listOf(wearTone(127), multi(130), off(131), wear(144), tone(145), game(146, SoundcoreIds.GAMING_10)), TENS, sessionInit = true),
    P40I("A3955", "P40i", """p40i""", false, SoundcoreBattery.FIVE, 152, 119, SoundcoreCodec.V7_SCENE, 109, 37,
        listOf(tone(133), multi(134), off(138), low(141)), TENS, sessionInit = true),
    R50I_NC("A3959", "R50i NC", """(?:r50i[\s_-]*nc|p30i)""", false, SoundcoreBattery.TEN, 91, 64, SoundcoreCodec.V7_MIRROR, 54, null,
        listOf(tone(72), multi(73), off(75), game(78, SoundcoreIds.GAMING)), TENS, extra = listOf("b395b")),
    A30I("A3958", "A30i", """a30i""", false, SoundcoreBattery.NINE, 91, 64, SoundcoreCodec.V7_MIRROR, 54, null,
        listOf(tone(72), SoundcoreSwitch("surround", "3D surround", SoundcoreIds.SURROUND, 74), off(75)), TENS),
    P31I("D1202", "P31i", """p31i""", false, SoundcoreBattery.NINE, 152, 119, SoundcoreCodec.V8, 109, 37,
        listOf(tone(128), low(129), multi(131), off(132)), TENS, sessionInit = true),
    R60I_NC("D1202C", "R60i NC", """r60i""", false, SoundcoreBattery.NINE, 152, 119, SoundcoreCodec.V8, 109, 37,
        listOf(tone(128), low(129), multi(131), off(132)), TENS, sessionInit = true, extra = listOf("1202c")),
    SPACE_A40("A3936", "Space A40", """space\s*a40""", false, SoundcoreBattery.FIVE, 143, 117, SoundcoreCodec.V6_TWS, 103, 124,
        listOf(tone(123), multi(127), off(128), game(130, SoundcoreIds.GAMING)), HALF_HOURS),
    LIBERTY_3_PRO("A3952", "Liberty 3 Pro", """liberty\s*3[\s_-]*pro""", false, SoundcoreBattery.FIVE, 153, 121, SoundcoreCodec.V6_TWS, 103, 130,
        listOf(tone(127), wear(128), wearTone(136), off(138)), HALF_HOURS),
    SPACE_ONE("A3035", "Space One", """space\s*one(?![\s_-]*pro)""", true, SoundcoreBattery.FIVE, 95, 69, SoundcoreCodec.V6_SPACE, null, null,
        listOf(multi(82), off(85)), HALF_HOURS),
    SPACE_ONE_PRO("A3062", "Space One Pro", """space\s*one[\s_-]*pro""", true, SoundcoreBattery.NINE, 95, 69, SoundcoreCodec.V6_SPACE_PRO, null, null,
        listOf(multi(79), off(80)), HALF_HOURS),
    SPACE_Q45("A3040", "Space Q45", """space\s*q\s*45""", true, SoundcoreBattery.FIVE, 142, 49, SoundcoreCodec(6, 1..5, types = listOf("Manual", "Adaptive")), null, null,
        listOf(multi(62), off(65)), HALF_HOURS);

    private val rule = Regex("""soundcore[\s_-]*$name""", RegexOption.IGNORE_CASE)
    val id get() = label.lowercase().replace(Regex("[^a-z0-9]+"), "-")
    /** The digits a unit's serial starts with. */
    val serialPrefix get() = code.drop(1).take(4)
    /** The vendor service: the prefix and five hex digits from the product code. */
    val uuids get() = (listOf("%05x".format(code.take(5).toInt(16) or 0x10000)) + extraSuffixes).map { SoundcoreIds.SERVICE_PREFIX + it }
    private val extraSuffixes = extra

    companion object {
        /** JBL publishes the same service base; a JBL or Harman name is never claimed. */
        fun forName(name: String) = if (Regex("""\bjbl\b|harman""", RegexOption.IGNORE_CASE).containsMatchIn(name)) null
            else entries.firstOrNull { it.rule.containsMatchIn(name) }
    }
}

/** Soundcore earbuds and headphones: everything comes from the one `01 01` state, read again after each change. */
class SoundcoreDriver(private val model: SoundcoreModel) : Driver() {
    override val link = Link.Rfcomm(model.uuids)
    override val pollSeconds get() = 60
    private val buffer = SoundcorePacket.buffer()
    private var block: ByteArray? = null
    /** The state matched the documented layout and serial: writes may go out. */
    var writable = false
        private set
    private var initialised = false

    init {
        val c = model.codec
        update { it.copy(
            product = "Soundcore ${model.label}",
            noise = Noise(listOf(
                NoiseOption(ANC, "ANC", NoiseType.CANCELLING, "Noise cancelling"),
                NoiseOption(TRANSPARENCY, "Transparency", NoiseType.AMBIENT),
                NoiseOption(NORMAL, "Normal", NoiseType.OFF),
            )),
            controls = buildList {
                if (c.types.isNotEmpty()) add(Choice(TYPE, "Noise cancelling type", c.types.mapIndexed { i, t -> i to t }, Section.NOISE))
                c.levels?.let { r -> add(Choice(LEVEL, "Noise cancelling strength", r.map { it to "$it" }, Section.NOISE)) }
                add(Toggle(WIND, "Wind noise reduction", section = Section.NOISE))
                model.switches.forEach { s ->
                    add(if (s.autoOff) Choice(s.id, s.title, listOf(-1 to "Off") + model.autoOffMinutes.mapIndexed { i, m -> i to "$m minutes" })
                        else Toggle(s.id, s.title))
                }
            },
        ) }
    }

    private fun packet(command: Int, vararg body: Int) = SoundcorePacket(command, bytesOf(*body)).encode()
    private fun readState() = packet(SoundcoreIds.STATE)

    override fun start() = listOf(readState())
    override fun refresh() = listOf(readState())

    override fun receive(bytes: ByteArray): List<ByteArray> = buffer.feed(bytes).mapNotNull(SoundcorePacket::decode).filter { it.inbound }.flatMap { p ->
        when (p.command) {
            SoundcoreIds.STATE -> state(p.body)
            SoundcoreIds.MODES_PUSH -> { if (p.body.size == model.codec.size) modes(p.body); emptyList() }
            else -> emptyList()
        }
    }

    private fun text(b: ByteArray, at: Int, length: Int) = if (at + length <= b.size) b.ascii(at, at + length).takeIf { it.length == length } else null

    private fun state(b: ByteArray): List<ByteArray> {
        val fw: String?
        val serial: String?
        var next = state.value
        if (model.headphones) {
            if (b.size < 23) return emptyList()
            model.battery.percent(b[0].u())?.let { next = next.withBattery(Battery(Part.MAIN, it, b[1].u() == 1)) }
            fw = text(b, 2, 5); serial = text(b, 7, 16)
        } else {
            if (b.size < 32) return emptyList()
            model.battery.percent(b[2].u())?.let { next = next.withBattery(Battery(Part.LEFT, it, b[4].u() == 1)) }
            model.battery.percent(b[3].u())?.let { next = next.withBattery(Battery(Part.RIGHT, it, b[5].u() == 1)) }
            fw = listOfNotNull(text(b, 6, 5), text(b, 11, 5)).distinct().joinToString(" / ").ifEmpty { null }
            serial = text(b, 16, 16)
        }
        val sizeOk = b.size == model.stateSize
        if (sizeOk) model.caseAt?.let { at -> model.battery.percent(b[at].u())?.let { next = next.withBattery(Battery(Part.CASE, it)) } }
        val lengthOk = model.lengthAt?.let { at -> at < b.size && at + b[at].u() == model.modeAt } ?: true
        writable = sizeOk && lengthOk && serial?.startsWith(model.serialPrefix) == true
        live.value = next.copy(firmware = fw ?: next.firmware, serial = serial ?: next.serial)
            .withFact("Settings", if (writable) null else "Read only: this unit's layout differs from the documented one")
        if (sizeOk && lengthOk) {
            modes(b.copyOfRange(model.modeAt, model.modeAt + model.codec.size))
            model.switches.forEach { s ->
                if (s.autoOff) chosen(s.id, if (b[s.at].u() == 0) -1 else b[s.at + 1].u().takeIf { it in model.autoOffMinutes.indices })
                else toggled(s.id, b[s.at].u() == 1)
            }
        }
        if (writable && model.sessionInit && !initialised) {
            initialised = true
            return listOf(packet(SoundcoreIds.SESSION_INFO), packet(SoundcoreIds.SESSION_INIT))
        }
        return emptyList()
    }

    private fun modes(m: ByteArray) {
        block = m.copyOf()
        val c = model.codec
        val mode = when (m[0].u()) { 0 -> ANC; 1 -> TRANSPARENCY; 2 -> NORMAL; else -> null }
        update { it.copy(noise = it.noise?.copy(active = mode)) }
        chosen(TYPE, m[3].u().takeIf { it in c.types.indices })
        chosen(LEVEL, c.levels?.let { r -> (m[1].u() shr 4).takeIf { it in r } })
        toggled(WIND, m[4].u() and 1 != 0)
    }

    /** Read-modify-write of the whole block: the bytes Hush does not understand go back as read. */
    private fun writeBlock(edit: (ByteArray) -> Unit): List<ByteArray> {
        val now = block ?: return emptyList()
        if (!writable) return emptyList()
        val next = now.copyOf().also(edit)
        modes(next)
        return listOf(SoundcorePacket(SoundcoreIds.SET_MODES, next).encode(), readState())
    }

    override fun setNoise(mode: String): List<ByteArray> {
        val value = when (mode) { ANC -> 0; TRANSPARENCY -> 1; NORMAL -> 2; else -> return emptyList() }
        return writeBlock { it[0] = value.toByte(); if (model.codec.mirror) it[2] = value.toByte() }
    }

    override fun setToggle(id: String, on: Boolean): List<ByteArray> {
        if (id == WIND) return writeBlock { it[4] = ((it[4].u() and 0x02) or (if (on) 1 else 0)).toByte() }
        val s = model.switches.firstOrNull { it.id == id && !it.autoOff } ?: return emptyList()
        if (!writable) return emptyList()
        toggled(id, on)
        return listOf(packet(s.command, if (on) 1 else 0), readState())
    }

    override fun setChoice(id: String, value: Int): List<ByteArray> {
        val c = model.codec
        when (id) {
            TYPE -> return if (value in c.types.indices) writeBlock { it[3] = value.toByte() } else emptyList()
            LEVEL -> return if (c.levels?.contains(value) == true) writeBlock { it[1] = ((value shl 4) or (it[1].u() and 0x0f)).toByte() } else emptyList()
        }
        val s = model.switches.firstOrNull { it.id == id && it.autoOff } ?: return emptyList()
        if (!writable || (value != -1 && value !in model.autoOffMinutes.indices)) return emptyList()
        chosen(id, value)
        // Off keeps the duration index the earbuds had (0 when unknown).
        return listOf(packet(s.command, if (value == -1) 0 else 1, value.coerceAtLeast(0)), readState())
    }

    companion object {
        const val ANC = "ANC"
        const val TRANSPARENCY = "TRANSPARENCY"
        const val NORMAL = "NORMAL"
        const val TYPE = "anc-type"
        const val LEVEL = "anc-level"
        const val WIND = "wind"
    }
}

/** A [model] unit answering with a state of exactly the documented size and keeping every write. */
class SoundcoreDemo(private val model: SoundcoreModel) : FakeHeadset {
    private val buffer = SoundcorePacket.buffer()
    private val state = ByteArray(model.stateSize).also { s ->
        fun put(at: Int, text: String) = text.toByteArray().copyInto(s, at)
        if (model.headphones) { s[0] = 4; put(2, "03.11"); put(7, model.serialPrefix + "DEMO00000000") }
        else { s[2] = 4; s[3] = 3; s[5] = 1; put(6, "03.11"); put(11, "03.11"); put(16, model.serialPrefix + "DEMO00000000") }
        model.lengthAt?.let { s[it] = (model.modeAt - it).toByte() }
        model.caseAt?.let { s[it] = 3 }
        s[model.modeAt + 1] = 0x31
        s[model.modeAt + 4] = 1
        model.switches.forEach { sw -> s[sw.at] = 1; if (sw.autoOff) s[sw.at + 1] = 1 }
    }

    override fun receive(bytes: ByteArray): List<ByteArray> = buffer.feed(bytes).mapNotNull(SoundcorePacket::decode).mapNotNull { p ->
        val b = p.body
        when (p.command) {
            SoundcoreIds.STATE -> return@mapNotNull SoundcorePacket(SoundcoreIds.STATE, state.copyOf(), inbound = true).encode()
            SoundcoreIds.SET_MODES -> b.copyInto(state, model.modeAt)
            else -> model.switches.firstOrNull { it.command == p.command }?.let { sw -> b.copyInto(state, sw.at) }
        }
        SoundcorePacket(p.command, bytesOf(0), inbound = true).encode()
    }
}
