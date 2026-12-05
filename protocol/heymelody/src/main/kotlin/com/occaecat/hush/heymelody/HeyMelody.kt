package com.occaecat.hush.heymelody

import com.occaecat.hush.headset.*

/** One frame of the HeyMelody channel shared by OPPO, OnePlus and realme earbuds (docs/HEYMELODY.md). */
data class HeyMelodyFrame(val command: Int, val sequence: Int, val payload: ByteArray = ByteArray(0)) {
    fun encode(): ByteArray =
        bytesOf(START) + varint(payload.size + 7) + bytesOf(0, 0) + u16le(command) + bytesOf(sequence) + u16le(payload.size) + payload

    override fun equals(other: Any?) = other is HeyMelodyFrame && command == other.command && sequence == other.sequence && payload.contentEquals(other.payload)
    override fun hashCode() = 31 * command + payload.contentHashCode()

    companion object {
        const val START = 0xaa
        const val REPLY = 0x8000

        /** The length is LEB128: seven bits per byte, low group first, top bit set while more follow. */
        fun varint(value: Int): ByteArray {
            val out = mutableListOf<Byte>()
            var v = value
            do {
                val low = v and 0x7f
                v = v ushr 7
                out += (if (v != 0) low or 0x80 else low).toByte()
            } while (v != 0)
            return out.toByteArray()
        }

        /** (value, bytes used) of the length starting at [at]; null when it is not complete yet. */
        private fun readVarint(data: ByteArray, at: Int): Pair<Int, Int>? {
            var value = 0
            var shift = 0
            var i = at
            while (i < data.size && shift <= 21) {
                val b = data[i].u()
                value = value or ((b and 0x7f) shl shift)
                i++
                if (b and 0x80 == 0) return value to (i - at)
                shift += 7
            }
            return null
        }

        fun decode(frame: ByteArray): HeyMelodyFrame? {
            if (frame.isEmpty() || frame[0].u() != START) return null
            val (length, used) = readVarint(frame, 1) ?: return null
            val head = 1 + used + 2
            if (length < 7 || frame.size < 1 + used + length) return null
            val size = frame.u16le(head + 3)
            val end = minOf(head + 5 + size, 1 + used + length)
            return HeyMelodyFrame(frame.u16le(head), frame[head + 2].u(), frame.copyOfRange(head + 5, end))
        }

        fun buffer() = FrameBuffer(limit = 8192) { held ->
            if (held[0].u() != START) -1 else when (val l = readVarint(held, 1)) {
                null -> if (held.size > 5) -1 else 0
                else -> if (l.first < 7) -1 else 1 + l.second + l.first
            }
        }
    }
}

object HeyMelodyCommands {
    const val HELLO = 0x0100
    const val PRODUCT_ID = 0x0103
    const val BATTERY = 0x0106
    const val NOISE = 0x010c
    const val SWITCHES = 0x010d
    const val EQ = 0x010f
    const val PUSH = 0x0204
    const val SUBSCRIBE = 0x0205
    const val SET_SWITCH = 0x0403
    const val SET_NOISE = 0x0404
    const val SET_EQ = 0x0406

    /** The switch id of low latency ("game mode"). */
    const val LOW_LATENCY = 6

    /** Capability bits in the reply to [HELLO]. */
    const val CAN_NOISE = 8
    const val CAN_EQ = 10

    const val SERVICE = "0000079a-d102-11e1-9b23-00025b00a5a5"
    const val SERVICE_ALT = "00001107-d102-11e1-9b23-00025b00a5a5"
}

enum class HeyMelodyBrand { ONEPLUS, OPPO, REALME }

/**
 * What one model has, keyed by the product id the earbuds report. Noise modes are "mode types" (1 off, 2 transparency,
 * 3 mild, 4 max, 5 plain ANC, 6 voice enhancement, 7 smart, 8 moderate, 10 adaptive); [setBits] says which bit of the
 * mode mask selects each type, [reportedBits] how the earbuds report it back. [features] null = not known.
 */
data class HeyMelodyEntry(
    val productId: String,
    val name: String,
    val brand: HeyMelodyBrand,
    val modeTypes: List<Int>,
    val setBits: Map<Int, Int>,
    val reportedBits: Map<Int, Int>,
    /** (preset id, preset type) in display order. */
    val eqPresets: List<Pair<Int, Int>>,
    val features: Set<String>?,
) {
    fun bit(type: Int): Int? = setBits.filterValues { it == type }.keys.minOrNull() ?: reportedBits.filterValues { it == type }.keys.minOrNull()
    fun has(feature: String) = features?.contains(feature) == true

    companion object {
        /** A model the catalog does not know: only off, transparency and plain ANC, whose bits most models share. */
        val GENERIC = HeyMelodyEntry("", "", HeyMelodyBrand.OPPO, listOf(1, 2, 5),
            mapOf(0 to 1, 1 to 5, 2 to 2, 3 to 1, 8 to 2), mapOf(0 to 1, 1 to 5, 2 to 2, 3 to 1, 4 to 4, 5 to 8, 6 to 3, 7 to 7, 8 to 2), emptyList(), null)

        /** realme Link's one layout for every realme model: off, transparency, mild, max, moderate, smart. */
        val GENERIC_REALME = HeyMelodyEntry("", "", HeyMelodyBrand.REALME, listOf(1, 2, 3, 4, 7, 8),
            mapOf(0 to 1, 1 to 2, 2 to 3, 3 to 4, 4 to 8, 5 to 7), mapOf(0 to 1, 1 to 2, 2 to 3, 3 to 4, 4 to 8, 5 to 7), emptyList(), null)

        val catalog: List<HeyMelodyEntry> get() = CATALOG

        fun byProductId(id: String) = CATALOG.firstOrNull { it.productId.equals(id, ignoreCase = true) }
        fun byName(name: String) = CATALOG.firstOrNull { it.name.isNotEmpty() && it.name.equals(name.trim(), ignoreCase = true) }

        /** realme product ids end in 12 or 52 (OnePlus 14 or 54, OPPO 10 or 50). */
        fun fallback(productId: String?, brand: HeyMelodyBrand) =
            if (brand == HeyMelodyBrand.REALME || productId?.let { it.endsWith("12") || it.endsWith("52") } == true) GENERIC_REALME else GENERIC

        fun presetName(type: Int) = when (type) {
            1 -> "Classic"; 2 -> "Bass boost"; 3 -> "Clear vocals"; 4 -> "Bright"; 5, 35 -> "Default"
            6, 36 -> "Dynaudio Natural"; 7, 37 -> "Dynaudio Warm"; 8, 38 -> "Dynaudio Bold"; 9, 39 -> "Dynaudio Pure"
            10 -> "Joe Hisaishi"; 11, 17 -> "Balanced"; 12 -> "Bass"; 13 -> "Bright"; 14 -> "Vocal"; 15 -> "Mellow"; 16 -> "Classic"
            18 -> "Reno Dawn"; 19 -> "Hans Zimmer"; 20 -> "Natural"; 21 -> "Reno Sunrise"; 22 -> "Pure"; 23 -> "Bold"; 24 -> "Spacious"
            25 -> "Reno Galaxy"; 26 -> "Ultimate"; 27 -> "Detailed"; 28 -> "Pure vocals"; 29 -> "Big bass"; 30 -> "Dynaudio"
            31 -> "Punchy bass"; 32 -> "Warm vocals"; 33 -> "Galaxy"; 34 -> "Vibrant"; 40 -> "Dynaudio Vocal"; 41 -> "Clear"
            else -> "Preset $type"
        }
    }
}

/**
 * OPPO, OnePlus and realme earbuds. The model is known by name before connecting and confirmed by the product id
 * the earbuds report, which picks the noise-mode layout.
 */
class HeyMelodyDriver(private val brand: HeyMelodyBrand, start: HeyMelodyEntry?) : Driver() {
    override val link = Link.Rfcomm(listOf(HeyMelodyCommands.SERVICE, HeyMelodyCommands.SERVICE_ALT, Link.SPP))
    override val pollSeconds get() = 60
    private val buffer = HeyMelodyFrame.buffer()
    private var sequence = 0
    var entry: HeyMelodyEntry = start ?: HeyMelodyEntry.fallback(null, brand)
        private set
    /** The ANC level last chosen, used when switching to noise cancelling. */
    private var level: Int? = null
    /** Capability bits from the reply to HELLO; null until (or unless) the earbuds send them. */
    private var capabilities: Set<Int>? = null
    private fun can(bit: Int) = capabilities?.contains(bit) ?: true

    init { describe() }

    private fun levels(e: HeyMelodyEntry) = LEVELS.filter { it in e.modeTypes }
    private fun hasAnc(e: HeyMelodyEntry) = e.modeTypes.any { it == 5 || it in LEVELS }

    /** Rebuilds what the model offers from [entry], keeping what has been read. */
    private fun describe() {
        val e = entry
        val options = buildList {
            if (hasAnc(e)) add(ANC)
            if (2 in e.modeTypes || 6 in e.modeTypes) add(TRANSPARENCY)
            if (1 in e.modeTypes) add(OFF)
        }
        val presets = e.eqPresets.takeIf { e.has("equalizer") || e.features == null }.orEmpty()
        update { s ->
            val old = s.controls
            fun keep(c: Control) = old.firstOrNull { it.id == c.id }?.let { o ->
                when { c is Toggle && o is Toggle -> c.copy(value = o.value); c is Choice && o is Choice -> c.copy(value = o.value); else -> c }
            } ?: c
            s.copy(
                product = e.name.ifEmpty { s.product },
                noise = if (options.size < 2 || !can(HeyMelodyCommands.CAN_NOISE)) null else Noise(options, s.noise?.active?.takeIf { a -> options.any { it.id == a } }),
                eq = if (presets.isEmpty() || !can(HeyMelodyCommands.CAN_EQ)) null else Eq(presets.map { (id, type) -> EqPreset(id.toString(), HeyMelodyEntry.presetName(type)) },
                    s.eq?.active?.takeIf { a -> presets.any { it.first.toString() == a } }),
                controls = buildList {
                    levels(e).takeIf { it.size > 1 }?.let { l -> add(Choice(ANC_LEVEL, "Noise cancelling level", l.map { it to LEVEL_NAMES.getValue(it) }, Section.NOISE)) }
                    if (e.has("lowLatency")) add(Toggle(LOW_LATENCY, "Low latency", "Game mode: less delay for games and video"))
                }.map(::keep),
            )
        }
    }

    private fun frame(command: Int, vararg payload: Int): ByteArray {
        val f = HeyMelodyFrame(command, sequence, bytesOf(*payload)).encode()
        sequence = (sequence + 1) and 0xff
        return f
    }

    private fun queryNoise() = frame(HeyMelodyCommands.NOISE, 1, 1)

    override fun start() = listOf(
        frame(HeyMelodyCommands.HELLO),
        frame(HeyMelodyCommands.PRODUCT_ID),
        frame(HeyMelodyCommands.BATTERY),
        frame(HeyMelodyCommands.SUBSCRIBE, 3, 1, 2, 3),
    )

    /** What depends on the model: asked once the product id has picked the layout. */
    private fun settings() = buildList {
        if (state.value.noise != null) add(queryNoise())
        if (state.value.eq != null) add(frame(HeyMelodyCommands.EQ))
        if (entry.has("lowLatency")) add(frame(HeyMelodyCommands.SWITCHES, 1, HeyMelodyCommands.LOW_LATENCY))
    }

    override fun refresh() = listOf(frame(HeyMelodyCommands.BATTERY))

    override fun receive(bytes: ByteArray): List<ByteArray> =
        buffer.feed(bytes).mapNotNull(HeyMelodyFrame::decode).flatMap(::read)

    private fun read(f: HeyMelodyFrame): List<ByteArray> {
        val p = f.payload
        val ok = p.isNotEmpty() && p[0].u() == 0
        return when (f.command) {
            HeyMelodyCommands.PRODUCT_ID or HeyMelodyFrame.REPLY -> {
                if (!ok || p.size < 4) return emptyList()
                val id = "%02X%02X%02X".format(p[3].u(), p[2].u(), p[1].u())
                entry = HeyMelodyEntry.byProductId(id)?.takeIf { it.modeTypes.isNotEmpty() || it.features != null }
                    ?: entry.takeIf { it.productId.isNotEmpty() } ?: HeyMelodyEntry.fallback(id, brand)
                describe()
                update { it.withFact("Product id", id) }
                settings()
            }
            HeyMelodyCommands.HELLO or HeyMelodyFrame.REPLY -> {
                // A bitmap after the status byte, bit n in byte n / 8. A short or missing one decides nothing.
                if (!ok || p.size < 3) return emptyList()
                capabilities = (0 until (p.size - 1) * 8).filter { n -> p[1 + n / 8].u() and (1 shl (n % 8)) != 0 }.toSet()
                // The earbuds say what they cannot do: drop it rather than send it, now and whenever the model is re-read.
                describe()
                emptyList()
            }
            HeyMelodyCommands.BATTERY or HeyMelodyFrame.REPLY -> { if (ok) battery(p); emptyList() }
            HeyMelodyCommands.NOISE or HeyMelodyFrame.REPLY -> { noise(p); emptyList() }
            // An accepted mode change: read back which mode the earbuds really took.
            HeyMelodyCommands.SET_NOISE or HeyMelodyFrame.REPLY -> listOf(queryNoise())
            HeyMelodyCommands.SWITCHES or HeyMelodyFrame.REPLY -> { if (ok) switches(p); emptyList() }
            HeyMelodyCommands.SET_SWITCH or HeyMelodyFrame.REPLY ->
                if (ok) emptyList() else listOf(frame(HeyMelodyCommands.SWITCHES, 1, HeyMelodyCommands.LOW_LATENCY))
            HeyMelodyCommands.EQ or HeyMelodyFrame.REPLY -> {
                if (ok && p.size >= 2) update { s -> s.copy(eq = s.eq?.let { e -> e.copy(active = p[1].u().toString().takeIf { id -> e.presets.any { it.id == id } }) }) }
                emptyList()
            }
            HeyMelodyCommands.SET_EQ or HeyMelodyFrame.REPLY -> listOf(frame(HeyMelodyCommands.EQ))
            HeyMelodyCommands.PUSH -> {
                when (p.firstOrNull()?.u()) {
                    1 -> battery(p)
                    3 -> noise(p)
                    5 -> if (p.size >= 2) toggled(LOW_LATENCY, p[1].u() != 0)
                }
                emptyList()
            }
            else -> emptyList()
        }
    }

    /** status or push type, count, then (part, value) pairs: 1 left, 2 right, 3 case; bit 7 charging. */
    private fun battery(p: ByteArray) {
        if (p.size < 2) return
        var next = state.value
        var at = 2
        repeat(p[1].u()) {
            if (at + 1 >= p.size) return@repeat
            val value = p[at + 1].u()
            val part = when (p[at].u()) { 1 -> Part.LEFT; 2 -> Part.RIGHT; 3 -> Part.CASE; else -> null }
            val level = value and 0x7f
            // A case at 0 and not charging is a case that is not there.
            if (part != null && level <= 100 && !(part == Part.CASE && value == 0)) next = next.withBattery(Battery(part, level, value and 0x80 != 0))
            at += 2
        }
        live.value = next
    }

    /** Somewhere in the payload: 01 01, then the mode mask (little-endian) with one bit set. */
    private fun noise(p: ByteArray) {
        for (i in 0 until p.size - 2) {
            if (p[i].u() != 1 || p[i + 1].u() != 1) continue
            val mask = p[i + 2].u() or (if (i + 3 < p.size) p[i + 3].u() shl 8 else 0)
            if (mask == 0) continue
            val type = entry.reportedBits[Integer.numberOfTrailingZeros(mask)] ?: return
            val mode = when (type) { 1 -> OFF.id; 2, 6 -> TRANSPARENCY.id; else -> ANC.id }
            if (type in LEVELS) level = type
            update { s -> s.copy(noise = s.noise?.copy(active = mode.takeIf { m -> s.noise?.options?.any { it.id == m } == true })) }
            chosen(ANC_LEVEL, if (type in LEVELS) type else state.value.choice(ANC_LEVEL))
            return
        }
    }

    private fun switches(p: ByteArray) {
        var at = 2
        repeat(p[1].u()) {
            if (at + 1 >= p.size) return@repeat
            if (p[at].u() == HeyMelodyCommands.LOW_LATENCY) toggled(LOW_LATENCY, p[at + 1].u() == 1)
            at += 2
        }
    }

    private fun setType(type: Int): List<ByteArray> {
        val bit = entry.bit(type) ?: return emptyList()
        val mask = 1 shl bit
        return listOf(frame(HeyMelodyCommands.SET_NOISE, 1, 1, *IntArray(bit / 8 + 1) { (mask shr (8 * it)) and 0xff }))
    }

    override fun setNoise(mode: String): List<ByteArray> {
        if (state.value.noise?.options?.none { it.id == mode } != false) return emptyList()
        val type = when (mode) {
            OFF.id -> 1
            TRANSPARENCY.id -> if (2 in entry.modeTypes) 2 else 6
            else -> level?.takeIf { it in entry.modeTypes } ?: levels(entry).firstOrNull() ?: 5
        }
        val frames = setType(type)
        if (frames.isNotEmpty()) update { it.copy(noise = it.noise?.copy(active = mode)) }
        return frames
    }

    override fun setChoice(id: String, value: Int): List<ByteArray> {
        if (id != ANC_LEVEL || value !in levels(entry)) return emptyList()
        level = value
        chosen(id, value)
        return setType(value).also { if (it.isNotEmpty()) update { s -> s.copy(noise = s.noise?.copy(active = ANC.id)) } }
    }

    override fun setToggle(id: String, on: Boolean): List<ByteArray> {
        if (id != LOW_LATENCY || !entry.has("lowLatency")) return emptyList()
        toggled(id, on)
        return listOf(frame(HeyMelodyCommands.SET_SWITCH, HeyMelodyCommands.LOW_LATENCY, if (on) 1 else 0))
    }

    override fun setEqPreset(id: String): List<ByteArray> {
        val preset = state.value.eq?.presets?.firstOrNull { it.id == id } ?: return emptyList()
        update { it.copy(eq = it.eq?.copy(active = preset.id)) }
        return listOf(frame(HeyMelodyCommands.SET_EQ, id.toInt()))
    }

    companion object {
        const val ANC_LEVEL = "anc-level"
        const val LOW_LATENCY = "low-latency"
        /** ANC levels by mode type, strongest first. */
        val LEVELS = listOf(4, 8, 3, 7, 10)
        val LEVEL_NAMES = mapOf(4 to "Max", 8 to "Moderate", 3 to "Mild", 7 to "Smart", 10 to "Adaptive")
        val ANC = NoiseOption("ANC", "ANC", NoiseType.CANCELLING, "Noise cancelling")
        val TRANSPARENCY = NoiseOption("TRANSPARENCY", "Transparency", NoiseType.AMBIENT)
        val OFF = NoiseOption("OFF", "Off", NoiseType.OFF)
    }
}

/** A pair of earbuds of catalog [entry] that answers from memory. */
class HeyMelodyDemo(private val entry: HeyMelodyEntry) : FakeHeadset {
    private val buffer = HeyMelodyFrame.buffer()
    private var mask = 1 shl (entry.bit(entry.modeTypes.firstOrNull { it != 1 } ?: 1) ?: 0)
    private var eq = entry.eqPresets.firstOrNull()?.first ?: 0
    private var lowLatency = 0

    override fun receive(bytes: ByteArray): List<ByteArray> = buffer.feed(bytes).mapNotNull(HeyMelodyFrame::decode).mapNotNull { f ->
        val p = f.payload
        fun reply(vararg payload: Int) = HeyMelodyFrame(f.command or HeyMelodyFrame.REPLY, f.sequence, bytesOf(*payload)).encode()
        when (f.command) {
            HeyMelodyCommands.HELLO -> reply(0, 0x08 or 0x20 or 0x80, 0x01 or 0x04, 0, 0)
            HeyMelodyCommands.PRODUCT_ID -> entry.productId.ifEmpty { "000000" }.let { id ->
                reply(0, id.substring(4, 6).toInt(16), id.substring(2, 4).toInt(16), id.substring(0, 2).toInt(16)) }
            HeyMelodyCommands.BATTERY -> reply(0, 3, 1, 76, 2, 0x80 or 64, 3, 58)
            HeyMelodyCommands.SUBSCRIBE -> reply(0)
            HeyMelodyCommands.NOISE -> reply(0, 1, 1, mask and 0xff, mask shr 8)
            HeyMelodyCommands.SET_NOISE -> { mask = p[2].u() or (if (p.size > 3) p[3].u() shl 8 else 0); reply(0) }
            HeyMelodyCommands.EQ -> reply(0, eq)
            HeyMelodyCommands.SET_EQ -> { eq = p[0].u(); reply(0) }
            HeyMelodyCommands.SWITCHES -> reply(0, 1, HeyMelodyCommands.LOW_LATENCY, lowLatency)
            HeyMelodyCommands.SET_SWITCH -> { lowLatency = p[1].u(); reply(0) }
            else -> null
        }
    }
}
