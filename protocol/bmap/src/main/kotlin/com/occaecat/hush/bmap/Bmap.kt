package com.occaecat.hush.bmap

import com.occaecat.hush.headset.*

/** One BMAP packet: `function block, function, flags, length, payload` (docs/BOSE.md). The low nibble of flags is the operator. */
data class BmapPacket(val block: Int, val function: Int, val operator: Int, val payload: ByteArray = ByteArray(0)) {
    fun encode() = bytesOf(block, function, operator and 0x0f, payload.size) + payload

    override fun equals(other: Any?) = other is BmapPacket && block == other.block && function == other.function &&
        operator == other.operator && payload.contentEquals(other.payload)
    override fun hashCode() = 31 * (31 * block + function) + payload.contentHashCode()

    companion object {
        const val SET = 0
        const val GET = 1
        const val SETGET = 2
        const val STATUS = 3
        const val ERROR = 4
        const val START = 5
        const val RESULT = 6
        const val PROCESSING = 7

        fun decode(frame: ByteArray): BmapPacket? =
            if (frame.size < 4 || frame.size < 4 + frame[3].u()) null
            else BmapPacket(frame[0].u(), frame[1].u(), frame[2].u() and 0x0f, frame.copyOfRange(4, 4 + frame[3].u()))

        /** Packets come back to back with no start byte: only the operator nibble says a frame is plausible. */
        fun buffer() = FrameBuffer(limit = 1024) { held ->
            when {
                held.size < 4 -> if (held.size >= 3 && held[2].u() and 0x0f > PROCESSING) -1 else 0
                held[2].u() and 0x0f > PROCESSING -> -1
                else -> 4 + held[3].u()
            }
        }
    }
}

/** Function addresses as (block, function). */
object BmapIds {
    val INIT = 0 to 1
    val FIRMWARE = 0 to 5
    val NAME = 1 to 2
    val CNC = 1 to 5
    val ANR = 1 to 6
    val EQ = 1 to 7
    val MULTIPOINT = 1 to 10
    val SIDETONE = 1 to 11
    val BATTERY = 2 to 2
    val MODE = 31 to 3
}

/** How a model's noise control is reached. */
enum class BoseNoise {
    /** QC35: the ANR setting, high / low / wind / off. */
    ANR,
    /** Listening modes switched by index; the first [BoseModel.modes] are the built-in ones. */
    MODES,
    /** No noise control (open earbuds). */
    NONE,
}

enum class BoseModel(
    val id: String,
    val label: String,
    name: String,
    val noise: BoseNoise,
    /** Built-in listening modes by index. */
    val modes: List<String> = emptyList(),
    /** The RFCOMM channel bosectl found the protocol on; the Serial Port record is tried first where it resolves there. */
    val channel: Int,
    val viaSpp: Boolean,
    val eq: Boolean = true,
    val multipoint: Boolean = false,
    val sidetone: Boolean = false,
    /** The noise-cancelling level as its own setting (QC Earbuds). */
    val directLevel: Boolean = false,
    /** Left, right and case batteries as 4-byte records. */
    val budBatteries: Boolean = false,
    val earbuds: Boolean = false,
) {
    QC35("qc35", "QuietComfort 35", """\bqc\s*35\b|quietcomfort\s*35""", BoseNoise.ANR, channel = 8, viaSpp = true, eq = false, sidetone = true),
    QC45("qc45", "QuietComfort 45", """\bqc\s*45\b|quietcomfort\s*45""", BoseNoise.MODES, listOf("Quiet", "Aware"), 8, true, multipoint = true, sidetone = true),
    QC_SE("qc-se", "QuietComfort SE", """\bqc\s*se\b|quietcomfort\s*se\b""", BoseNoise.MODES, listOf("Quiet", "Aware"), 8, true, multipoint = true, sidetone = true),
    QC_HEADPHONES("qc-headphones", "QuietComfort Headphones", """\bqc\s*headphones\b|quietcomfort\s*headphones\b""", BoseNoise.MODES, listOf("Quiet", "Aware"), 8, true),
    QC_EARBUDS("qc-earbuds", "QuietComfort Earbuds", """\bqc\s*earbuds\b(?!\s*ii)|quietcomfort\s*earbuds\b(?!\s*ii)""", BoseNoise.MODES, listOf("Quiet", "Aware"), 8, true,
        multipoint = true, sidetone = true, directLevel = true, earbuds = true),
    QC_ULTRA_HEADPHONES("qc-ultra-headphones", "QuietComfort Ultra Headphones", """\b(?:qc|quietcomfort)\s*ultra\s*headphones""", BoseNoise.MODES,
        listOf("Quiet", "Aware", "Immersion", "Cinema"), 2, false, multipoint = true, sidetone = true),
    QC_ULTRA_EARBUDS("qc-ultra-earbuds", "QuietComfort Ultra Earbuds", """\b(?:qc|quietcomfort)\s*ultra\s*earbuds""", BoseNoise.MODES,
        listOf("Quiet", "Aware", "Immersion", "Cinema"), 2, false, multipoint = true, sidetone = true, budBatteries = true, earbuds = true),
    ULTRA_OPEN("ultra-open", "Ultra Open Earbuds", """\bultra\s*open""", BoseNoise.NONE, channel = 2, viaSpp = false, multipoint = true, budBatteries = true, earbuds = true);

    private val rule = Regex(name, RegexOption.IGNORE_CASE)

    companion object {
        /** Only names that say Bose (or QuietComfort) are claimed. */
        fun forName(name: String): BoseModel? {
            if (!name.contains("bose", ignoreCase = true) && !name.contains("quietcomfort", ignoreCase = true)) return null
            return entries.firstOrNull { it.rule.containsMatchIn(name) }
        }
    }
}

/** Bose headphones and earbuds over BMAP. Every write is a SETGET or START the source project ran on hardware without pairing secrets. */
class BoseDriver(private val model: BoseModel) : Driver() {
    override val link = if (model.viaSpp) Link.Rfcomm(listOf(Link.SPP), listOf(model.channel, 9)) else Link.Rfcomm(emptyList(), listOf(model.channel))
    override val pollSeconds get() = 120
    private val buffer = BmapPacket.buffer()

    init {
        update { it.copy(
            product = model.label,
            noise = when (model.noise) {
                BoseNoise.ANR -> Noise(listOf(
                    NoiseOption("HIGH", "High", NoiseType.CANCELLING, "Noise cancelling: high"),
                    NoiseOption("LOW", "Low", NoiseType.CANCELLING, "Noise cancelling: low"),
                    NoiseOption("WIND", "Wind", NoiseType.CANCELLING, "Noise cancelling: wind"),
                    NoiseOption("OFF", "Off", NoiseType.OFF)))
                BoseNoise.MODES -> Noise(model.modes.mapIndexed { i, name ->
                    NoiseOption(i.toString(), name, when (name) { "Quiet" -> NoiseType.CANCELLING; "Aware" -> NoiseType.AMBIENT; else -> NoiseType.ADAPTIVE }, "$name mode")
                })
                BoseNoise.NONE -> null
            },
            eq = if (model.eq) Eq(bands = listOf(100, 1000, 10000), range = -10..10, labels = listOf("Bass", "Mid", "Treble"), approximate = true) else null,
            controls = buildList {
                if (model.directLevel) add(Choice(LEVEL, "Noise cancelling level", (10 downTo 0).map { it to if (it == 10) "10 (most)" else "$it" }, Section.NOISE))
                if (model.sidetone) add(Choice(SIDETONE, "Self voice", listOf(0 to "Off", 3 to "Low", 2 to "Medium", 1 to "High")))
                if (model.multipoint) add(Toggle(MULTIPOINT, "Multipoint", "Stay connected to two devices"))
            },
        ) }
    }

    private fun packet(address: Pair<Int, Int>, operator: Int, vararg payload: Int) = BmapPacket(address.first, address.second, operator, bytesOf(*payload)).encode()
    private fun get(address: Pair<Int, Int>) = packet(address, BmapPacket.GET)

    override fun start() = buildList {
        // The CSR models answer nothing until this first GET.
        add(get(BmapIds.INIT))
        add(get(BmapIds.FIRMWARE))
        add(get(BmapIds.BATTERY))
        when (model.noise) {
            BoseNoise.ANR -> add(get(BmapIds.ANR))
            BoseNoise.MODES -> add(get(BmapIds.MODE))
            BoseNoise.NONE -> Unit
        }
        if (model.directLevel) add(get(BmapIds.CNC))
        if (model.eq) add(get(BmapIds.EQ))
        if (model.sidetone) add(get(BmapIds.SIDETONE))
        if (model.multipoint) add(get(BmapIds.MULTIPOINT))
    }

    override fun refresh() = listOf(get(BmapIds.BATTERY))

    override fun receive(bytes: ByteArray): List<ByteArray> {
        buffer.feed(bytes).mapNotNull(BmapPacket::decode).forEach(::read)
        return emptyList()
    }

    private fun read(p: BmapPacket) {
        // A GET is answered with STATUS, a SETGET with STATUS or RESULT; errors change nothing.
        if (p.operator != BmapPacket.STATUS && p.operator != BmapPacket.RESULT) return
        val b = p.payload
        when (p.block to p.function) {
            BmapIds.FIRMWARE -> b.ascii().takeIf { it.isNotEmpty() }?.let { v -> update { it.copy(firmware = v) } }
            BmapIds.BATTERY -> battery(b)
            BmapIds.ANR -> if (model.noise == BoseNoise.ANR && b.isNotEmpty()) {
                val id = when (b[0].u()) { 0 -> "OFF"; 1 -> "HIGH"; 2 -> "WIND"; 3 -> "LOW"; else -> null }
                update { it.copy(noise = it.noise?.copy(active = id)) }
            }
            BmapIds.MODE -> if (model.noise == BoseNoise.MODES && b.isNotEmpty()) {
                val index = b[0].u()
                // A custom mode is not one of the buttons: the card shows none, the details say which.
                update { s -> s.copy(noise = s.noise?.copy(active = index.toString().takeIf { index < model.modes.size }))
                    .withFact("Listening mode", if (index < model.modes.size) model.modes[index] else "Custom mode ${index - model.modes.size + 1}") }
            }
            // [steps, current, flags]: current 0 is the most cancelling.
            BmapIds.CNC -> if (model.directLevel && b.size >= 2) chosen(LEVEL, (10 - b[1].u()).coerceIn(0, 10))
            BmapIds.EQ -> if (model.eq) eq(b)
            BmapIds.SIDETONE -> if (b.size >= 2) chosen(SIDETONE, b[1].u().takeIf { it in 0..3 })
            BmapIds.MULTIPOINT -> if (b.isNotEmpty()) toggled(MULTIPOINT, b[0].u() and 0x02 != 0)
        }
    }

    /** One byte, or 4-byte records `level, -, -, component` with 1 right, 2 left, 3 case (4 is both buds together). */
    private fun battery(b: ByteArray) {
        if (b.isEmpty()) return
        if (!model.budBatteries || b.size % 4 != 0) {
            if (b[0].u() <= 100) live.value = state.value.withBattery(Battery(Part.MAIN, b[0].u()))
            return
        }
        var next = state.value
        for (i in b.indices step 4) {
            val part = when (b[i + 3].u()) { 1 -> Part.RIGHT; 2 -> Part.LEFT; 3 -> Part.CASE; else -> null } ?: continue
            if (b[i].u() <= 100) next = next.withBattery(Battery(part, b[i].u()))
        }
        live.value = next
    }

    /** 4-byte records: min, max, current (signed), band id 0 bass, 1 mid, 2 treble. */
    private fun eq(b: ByteArray) {
        val levels = IntArray(3)
        var seen = 0
        for (i in 0 until b.size - 3 step 4) {
            val band = b[i + 3].u()
            if (band !in 0..2) continue
            levels[band] = b[i + 2].toInt()
            seen = seen or (1 shl band)
        }
        if (seen == 7) update { it.copy(eq = it.eq?.copy(levels = levels.toList().map { l -> l.coerceIn(-10, 10) })) }
    }

    override fun setNoise(mode: String): List<ByteArray> = when (model.noise) {
        BoseNoise.ANR -> {
            val value = when (mode) { "OFF" -> 0; "HIGH" -> 1; "WIND" -> 2; "LOW" -> 3; else -> null }
            if (value == null) emptyList() else { update { it.copy(noise = it.noise?.copy(active = mode)) }; listOf(packet(BmapIds.ANR, BmapPacket.SETGET, value)) }
        }
        BoseNoise.MODES -> {
            val index = mode.toIntOrNull()?.takeIf { it in model.modes.indices }
            // START [31.3] with the index and 0 = no voice prompt; then read which mode took.
            if (index == null) emptyList() else { update { it.copy(noise = it.noise?.copy(active = mode)) }; listOf(packet(BmapIds.MODE, BmapPacket.START, index, 0), get(BmapIds.MODE)) }
        }
        BoseNoise.NONE -> emptyList()
    }

    override fun setEqLevels(levels: List<Int>): List<ByteArray> {
        if (!model.eq || levels.size != 3 || levels.any { it !in -10..10 }) return emptyList()
        val now = state.value.eq?.levels
        update { it.copy(eq = it.eq?.copy(levels = levels)) }
        // One SETGET per band that changes: value (signed), band id.
        return levels.indices.filter { now == null || now[it] != levels[it] }.map { packet(BmapIds.EQ, BmapPacket.SETGET, levels[it] and 0xff, it) }
    }

    override fun setChoice(id: String, value: Int): List<ByteArray> = when {
        id == LEVEL && model.directLevel && value in 0..10 -> { chosen(id, value); listOf(packet(BmapIds.CNC, BmapPacket.SETGET, 10 - value, 1)) }
        id == SIDETONE && model.sidetone && value in 0..3 -> { chosen(id, value); listOf(packet(BmapIds.SIDETONE, BmapPacket.SETGET, 1, value)) }
        else -> emptyList()
    }

    override fun setToggle(id: String, on: Boolean): List<ByteArray> {
        if (id != MULTIPOINT || !model.multipoint) return emptyList()
        toggled(id, on)
        return listOf(packet(BmapIds.MULTIPOINT, BmapPacket.SETGET, if (on) 1 else 0))
    }

    companion object {
        const val LEVEL = "cnc-level"
        const val SIDETONE = "sidetone"
        const val MULTIPOINT = "multipoint"
    }
}

/** A Bose headset in memory: answers GETs, applies SETGETs and STARTs, and echoes the new value as STATUS. */
class BoseDemo(private val model: BoseModel) : FakeHeadset {
    private val buffer = BmapPacket.buffer()
    private var anr = 1
    private var mode = 0
    private var cnc = 2
    private val eq = intArrayOf(2, 0, -1)
    private var sidetone = 3
    private var multipoint = 1

    private fun status(address: Pair<Int, Int>, vararg payload: Int) = BmapPacket(address.first, address.second, BmapPacket.STATUS, bytesOf(*payload)).encode()

    override fun receive(bytes: ByteArray): List<ByteArray> = buffer.feed(bytes).mapNotNull(BmapPacket::decode).mapNotNull { p ->
        val b = p.payload
        val address = p.block to p.function
        if (p.operator == BmapPacket.SETGET) when (address) {
            BmapIds.ANR -> anr = b[0].u()
            BmapIds.CNC -> cnc = b[0].u()
            BmapIds.EQ -> eq[b[1].u()] = b[0].toInt()
            BmapIds.SIDETONE -> sidetone = b[1].u()
            BmapIds.MULTIPOINT -> multipoint = b[0].u()
        }
        if (p.operator == BmapPacket.START && address == BmapIds.MODE) { mode = b[0].u(); return@mapNotNull BmapPacket(31, 3, BmapPacket.RESULT).encode() }
        when (address) {
            BmapIds.INIT -> status(address, 1, 0)
            BmapIds.FIRMWARE -> BmapPacket(0, 5, BmapPacket.STATUS, "1.2.13".toByteArray()).encode()
            BmapIds.BATTERY -> if (model.budBatteries) status(address, 60, 0xff, 0xff, 1, 64, 0xff, 0xff, 2, 80, 0xff, 0xff, 3, 60, 0xff, 0xff, 4)
                else status(address, 75)
            BmapIds.ANR -> status(address, anr, 0x0f)
            BmapIds.MODE -> status(address, mode)
            BmapIds.CNC -> status(address, 11, cnc, 1)
            BmapIds.EQ -> status(address, *(0..2).flatMap { listOf(0xf6, 10, eq[it] and 0xff, it) }.toIntArray())
            BmapIds.SIDETONE -> status(address, 1, sidetone)
            BmapIds.MULTIPOINT -> status(address, if (multipoint == 1) 0x07 else 0x05)
            else -> BmapPacket(p.block, p.function, BmapPacket.ERROR, bytesOf(4)).encode()
        }
    }
}
