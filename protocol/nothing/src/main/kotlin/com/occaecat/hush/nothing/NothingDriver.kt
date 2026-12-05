package com.occaecat.hush.nothing

import com.occaecat.hush.headset.*
import com.occaecat.hush.nothing.NothingCommands as C

/** Nothing and CMF earbuds: reads everything the model has when the channel opens, then follows the pushes. */
class NothingDriver(private val model: NothingModel) : Driver() {
    override val link = Link.Rfcomm(C.SERVICE)
    private val buffer = NothingFrame.buffer()
    private var sequence = 0

    init {
        update { it.copy(
            product = model.label,
            noise = if (model.noise.isEmpty()) null else Noise(model.noise.map(::option)),
            eq = if (model.presets.isEmpty()) null else Eq(model.presets.map { EqPreset(it.name, it.label) }),
            controls = buildList {
                if (model.inEar) add(Toggle(IN_EAR, "In-ear detection", "Pause when an earbud is taken out"))
                if (model.ultraBass) {
                    add(Toggle(ULTRA_BASS, "Ultra Bass", section = Section.SOUND))
                    add(Choice(ULTRA_BASS_LEVEL, "Ultra Bass level", (1..5).map { it to "Level $it" }, Section.SOUND))
                }
                if (model.spatial) add(Toggle(SPATIAL, "Spatial audio", section = Section.SOUND))
                if (model.lowLatency) add(Toggle(LOW_LATENCY, "Low latency", "Less delay for games and video"))
                model.slots.forEach { slot -> add(Choice(slot.id, slot.title, slot.actions.map { it.code to it.label }, Section.CONTROLS)) }
            },
        ) }
    }

    private fun option(mode: NothingNoise) = when (mode) {
        NothingNoise.HIGH -> NoiseOption(mode.name, "ANC", NoiseType.CANCELLING, if (model.noise.count { it.cancelling } > 1) "Noise cancelling: high" else "Noise cancelling")
        NothingNoise.MEDIUM -> NoiseOption(mode.name, "Medium", NoiseType.CANCELLING, "Noise cancelling: medium")
        NothingNoise.LIGHT -> NoiseOption(mode.name, "Light", NoiseType.CANCELLING, "Noise cancelling: light")
        NothingNoise.ADAPTIVE -> NoiseOption(mode.name, "Adaptive", NoiseType.ADAPTIVE, "Noise cancelling: adaptive")
        NothingNoise.TRANSPARENCY -> NoiseOption(mode.name, "Transparency", NoiseType.AMBIENT)
        NothingNoise.OFF -> NoiseOption(mode.name, "Off", NoiseType.OFF)
    }

    private val NothingNoise.cancelling get() = this in setOf(NothingNoise.HIGH, NothingNoise.MEDIUM, NothingNoise.LIGHT)

    private fun frame(command: Int, vararg payload: Int, control: Int = C.REQUEST): ByteArray {
        val frame = NothingFrame(if (model.counted) control or NothingFrame.COUNTED else control, command, sequence, bytesOf(*payload))
        // Counting models go up by one and never reach 0xFD.
        if (model.counted) sequence = if (sequence + 1 >= 0xfd) 0 else sequence + 1
        return frame.encode()
    }

    override fun start(): List<ByteArray> = buildList {
        add(frame(C.FIRMWARE))
        add(frame(C.BATTERY, control = C.BATTERY_REQUEST))
        if (model.inEar) add(frame(C.IN_EAR))
        if (model.noise.isNotEmpty()) add(frame(C.NOISE))
        if (model.presets.isNotEmpty()) add(frame(C.EQ))
        if (model.ultraBass) add(frame(C.ULTRA_BASS))
        if (model.lowLatency) add(frame(C.LOW_LATENCY))
        if (model.slots.isNotEmpty()) add(frame(C.GESTURES))
        if (model.spatial) add(frame(C.SPATIAL))
    }

    override fun refresh() = listOf(frame(C.BATTERY, control = C.BATTERY_REQUEST))

    override fun receive(bytes: ByteArray): List<ByteArray> {
        buffer.feed(bytes).mapNotNull(NothingFrame::decode).filter { it.accepted }.forEach(::read)
        return emptyList()
    }

    private fun read(frame: NothingFrame) {
        val p = frame.payload
        when (frame.message) {
            C.FIRMWARE -> p.ascii().takeIf { it.isNotEmpty() }?.let { v -> update { it.copy(firmware = v) } }
            C.BATTERY, C.BATTERY_PUSH -> battery(p)
            // 01 mode 00; anything else is another message sharing the number.
            C.NOISE, C.NOISE_PUSH -> if (p.size >= 3 && p[0].u() == 1 && p[2].u() == 0) {
                NothingNoise.of(p[1].u())?.takeIf { it in model.noise }?.let { mode -> update { it.copy(noise = it.noise?.copy(active = mode.name)) } }
            }
            C.IN_EAR -> if (p.size >= 3) toggled(IN_EAR, p[2].u() == 1)
            C.EQ -> if (p.isNotEmpty()) NothingEq.of(p[0].u())?.takeIf { it in model.presets }?.let { preset ->
                update { it.copy(eq = it.eq?.copy(active = preset.name)) }
            }
            C.ULTRA_BASS -> if (p.isNotEmpty()) {
                toggled(ULTRA_BASS, p[0].u() == 1)
                if (p.size >= 2) chosen(ULTRA_BASS_LEVEL, ((p[1].u() + 1) / 2).coerceIn(1, 5))
            }
            C.SPATIAL -> if (p.isNotEmpty()) toggled(SPATIAL, p[0].u() == 1)
            C.LOW_LATENCY -> if (p.isNotEmpty()) toggled(LOW_LATENCY, p[0].u() == 1)
            C.GESTURES -> gestures(p)
        }
    }

    /** A count, then (part, value) pairs: bits 0-6 the level, bit 7 charging. */
    private fun battery(p: ByteArray) {
        if (p.isEmpty()) return
        var next = state.value
        for (i in 0 until p[0].u()) {
            val at = 1 + 2 * i
            if (at + 1 >= p.size) break
            val part = when (p[at].u()) { C.LEFT -> Part.LEFT; C.RIGHT -> Part.RIGHT; C.CASE -> Part.CASE; else -> continue }
            val level = p[at + 1].u() and 0x7f
            if (level <= 100) next = next.withBattery(Battery(part, level, p[at + 1].u() and 0x80 != 0))
        }
        live.value = next
    }

    /** A count, then (side, 01, gesture, action) per slot. */
    private fun gestures(p: ByteArray) {
        if (p.isEmpty()) return
        for (i in 0 until p[0].u()) {
            val at = 1 + 4 * i
            if (at + 3 >= p.size) break
            val slot = model.slots.firstOrNull { it.side == p[at].u() && it.gesture.code == p[at + 2].u() } ?: continue
            chosen(slot.id, p[at + 3].u())
        }
    }

    override fun setNoise(mode: String): List<ByteArray> {
        val wanted = model.noise.firstOrNull { it.name == mode } ?: return emptyList()
        update { it.copy(noise = it.noise?.copy(active = wanted.name)) }
        return listOf(frame(C.SET_NOISE, 1, wanted.code, 0))
    }

    override fun setEqPreset(id: String): List<ByteArray> {
        val preset = model.presets.firstOrNull { it.name == id } ?: return emptyList()
        update { it.copy(eq = it.eq?.copy(active = preset.name)) }
        return listOf(frame(C.SET_EQ, preset.code, 0))
    }

    override fun setToggle(id: String, on: Boolean): List<ByteArray> {
        val flag = if (on) 1 else 0
        val out = when (id) {
            IN_EAR -> if (model.inEar) frame(C.SET_IN_EAR, 1, 1, flag) else null
            SPATIAL -> if (model.spatial) frame(C.SET_SPATIAL, flag) else null
            // Low latency is 1 for on and 2 for off.
            LOW_LATENCY -> if (model.lowLatency) frame(C.SET_LOW_LATENCY, if (on) 1 else 2) else null
            ULTRA_BASS -> if (model.ultraBass) frame(C.SET_ULTRA_BASS, flag, 2 * (state.value.choice(ULTRA_BASS_LEVEL) ?: 2)) else null
            else -> null
        } ?: return emptyList()
        toggled(id, on)
        return listOf(out)
    }

    override fun setChoice(id: String, value: Int): List<ByteArray> {
        if (id == ULTRA_BASS_LEVEL) {
            if (!model.ultraBass || value !in 1..5) return emptyList()
            chosen(id, value)
            return listOf(frame(C.SET_ULTRA_BASS, if (state.value.toggle(ULTRA_BASS) == true) 1 else 0, 2 * value))
        }
        val slot = model.slots.firstOrNull { it.id == id } ?: return emptyList()
        if (slot.actions.none { it.code == value }) return emptyList()
        chosen(id, value)
        return listOf(frame(C.SET_GESTURE, 1, slot.side, 1, slot.gesture.code, value))
    }

    companion object {
        const val IN_EAR = "in-ear"
        const val ULTRA_BASS = "ultra-bass"
        const val ULTRA_BASS_LEVEL = "ultra-bass-level"
        const val SPATIAL = "spatial"
        const val LOW_LATENCY = "low-latency"
    }
}

/** A pair of [model] earbuds that answers like the description in docs/NOTHING.md; values live in memory only. */
class NothingDemo(private val model: NothingModel) : FakeHeadset {
    private val buffer = NothingFrame.buffer()
    private var noise = model.noise.firstOrNull()?.code ?: NothingNoise.OFF.code
    private var eq = model.presets.firstOrNull()?.code ?: 0
    private var inEar = 1
    private var bass = 1
    private var bassLevel = 4
    private var spatial = 0
    private var lowLatency = 0
    private val gestures = model.slots.associate { (it.side to it.gesture.code) to it.actions.last().code }.toMutableMap()

    override fun receive(bytes: ByteArray): List<ByteArray> = buffer.feed(bytes).mapNotNull(NothingFrame::decode).mapNotNull(::answer)

    private fun answer(request: NothingFrame): ByteArray? {
        val p = request.payload
        fun reply(vararg payload: Int) = reply(request, bytesOf(*payload))
        return when (request.command) {
            C.FIRMWARE -> reply(request, "1.0.1.101".toByteArray())
            C.BATTERY -> reply(3, C.LEFT, 82, C.RIGHT, 79, C.CASE, 0x80 or 64)
            C.IN_EAR -> reply(1, 1, inEar)
            C.NOISE -> reply(1, noise, 0)
            C.EQ -> reply(eq)
            C.ULTRA_BASS -> reply(bass, bassLevel)
            C.SPATIAL -> reply(spatial)
            C.LOW_LATENCY -> reply(lowLatency)
            C.GESTURES -> reply(request, bytesOf(gestures.size) + gestures.entries.flatMap { (slot, action) ->
                listOf(slot.first, 1, slot.second, action) }.map(Int::toByte).toByteArray())
            C.SET_NOISE -> { noise = p[1].u(); reply() }
            C.SET_EQ -> { eq = p[0].u(); reply() }
            C.SET_IN_EAR -> { inEar = p[2].u(); reply() }
            C.SET_ULTRA_BASS -> { bass = p[0].u(); bassLevel = p[1].u(); reply() }
            C.SET_SPATIAL -> { spatial = p[0].u(); reply() }
            C.SET_LOW_LATENCY -> { lowLatency = if (p[0].u() == 1) 1 else 0; reply() }
            C.SET_GESTURE -> { gestures[p[1].u() to p[3].u()] = p[4].u(); reply() }
            else -> null
        }
    }

    /** Replies carry the request's number without the top bit, device type 1 and response code 0. */
    private fun reply(request: NothingFrame, payload: ByteArray) =
        NothingFrame(0x0100 or NothingFrame.CRC, request.command and 0x7fff, request.sequence, payload).encode()
}
