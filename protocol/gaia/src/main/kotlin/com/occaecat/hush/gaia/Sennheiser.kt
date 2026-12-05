package com.occaecat.hush.gaia

import com.occaecat.hush.headset.*

/** Sennheiser's GAIA v3 commands, vendor 0x0495 (docs/SENNHEISER.md). Multi-byte values are big-endian. */
object SennheiserIds {
    const val VENDOR = 0x0495
    const val SERVICE = "a2129ff3-081b-4c45-8afe-469d9c4842ec"

    const val FEATURES = 0x0001
    const val REGISTER = 0x0007
    const val ON_HEAD_SET = 0x0400
    const val ON_HEAD = 0x0401
    const val AUTO_OFF_SET = 0x0600
    const val AUTO_OFF = 0x0601
    const val CHARGING = 0x0602
    const val BATTERY = 0x0603
    const val SIDETONE_SET = 0x0805
    const val SIDETONE = 0x0806
    const val AUTO_ANSWER_SET = 0x080a
    const val AUTO_ANSWER = 0x080b
    const val SMART_PAUSE_SET = 0x080c
    const val SMART_PAUSE = 0x080d
    const val COMFORT_CALL_SET = 0x0814
    const val COMFORT_CALL = 0x0815
    const val EQ_SUBMODE_SET = 0x1008
    const val EQ_SUBMODE = 0x1009
    const val FIRMWARE = 0x1201
    const val MODEL_ID = 0x1206
    const val TH_BEHAVIOUR_SET = 0x1800
    const val TH_BEHAVIOUR = 0x1801
    const val TH_LEVEL_SET = 0x1802
    const val TH_LEVEL = 0x1803
    const val TH_SET = 0x1804
    const val TH = 0x1805
    const val ANC_MODE_SET = 0x1a00
    const val ANC_MODE = 0x1a01
    const val ANC_LEVEL_SET = 0x1a02
    const val ANC_LEVEL = 0x1a03
    const val ANC_SET = 0x1a04
    const val ANC = 0x1a05

    const val F_DEVICE = 2
    const val F_BATTERY = 3
    const val F_AUDIO = 4
    const val F_EQ = 8
    const val F_VERSIONS = 9
    const val F_TRANSPARENCY = 12
    const val F_ANC = 13
    /** Feature 8 from this version on is the second-generation equalizer; the first reuses its ids for other things. */
    const val EQ_GEN2 = 6

    const val MODE_ANTI_WIND = 1
    const val MODE_COMFORT = 2
    const val MODE_ADAPTIVE = 3

    val AUTO_OFF_CHOICES = listOf(0, 900, 1800, 3600)
}

/** How a model's noise control works. */
enum class SennheiserFamily {
    /** Noise cancelling on/off plus one 0-100 blend from full cancelling to full transparency. */
    SLIDER,
    /** Noise cancelling and transparency as two switches. */
    TOGGLES,
    /** Earbuds: noise cancelling with anti-wind, transparency with its own level. */
    EARBUDS,
}

enum class SennheiserModel(val id: String, val label: String, private val modelPrefix: String, val family: SennheiserFamily, name: String) {
    MOMENTUM_4("momentum-4", "MOMENTUM 4", "M4AEBT", SennheiserFamily.SLIDER, """\bmomentum\s*4\b"""),
    MOMENTUM_5("momentum-5", "MOMENTUM 5", "M5AEBT", SennheiserFamily.SLIDER, """\bmomentum\s*5\b"""),
    ACCENTUM_PLUS("accentum-plus", "ACCENTUM Plus", "ACPAEBT", SennheiserFamily.SLIDER, """\baccentum\s*plus\b"""),
    ACCENTUM("accentum", "ACCENTUM", "ACAEBT", SennheiserFamily.TOGGLES, """\baccentum\b(?!\s*(?:plus|tw|true|clip))"""),
    MOMENTUM_TW3("momentum-tw-3", "MOMENTUM True Wireless 3", "MTW3", SennheiserFamily.EARBUDS, """\bmomentum\s*(?:tw|true\s*wireless)\s*3\b"""),
    MOMENTUM_TW4("momentum-tw-4", "MOMENTUM True Wireless 4", "MTW4", SennheiserFamily.EARBUDS, """\bmomentum\s*(?:tw|true\s*wireless)\s*4\b"""),
    ACCENTUM_TW("accentum-tw", "ACCENTUM True Wireless", "ATW1", SennheiserFamily.EARBUDS, """\baccentum\s*(?:tw|true\s*wireless)\b"""),
    MOMENTUM_SPORT("momentum-sport", "MOMENTUM Sport", "MSPORT1", SennheiserFamily.EARBUDS, """\bmomentum\s*sport|\bmsport1\b""");

    private val rule = Regex(name, RegexOption.IGNORE_CASE)
    val earbuds get() = family == SennheiserFamily.EARBUDS

    companion object {
        fun forName(name: String) = entries.firstOrNull { it.rule.containsMatchIn(name) }

        /** From the model string ("M4AEBT Black"); longest prefix first so "ACPAEBT" is not read as "ACAEBT". */
        fun forModelId(id: String) = entries.sortedByDescending { it.modelPrefix.length }.firstOrNull { id.trim().uppercase().startsWith(it.modelPrefix) }
    }
}

/**
 * Sennheiser headphones and earbuds over GAIA v3. Nothing but the feature list is asked before the headset has said
 * which features it has; every other read and write is for a feature on that list.
 */
class SennheiserDriver(private val model: SennheiserModel) : Driver() {
    override val link = Link.Rfcomm(SennheiserIds.SERVICE)
    override val pollSeconds get() = 120
    private val buffer = GaiaFrame.buffer()
    private var features: Map<Int, Int>? = null
    private var ancOn: Boolean? = null
    private var transparencyOn: Boolean? = null
    private val family = model.family

    init {
        update { s -> s.copy(product = model.label, noise = Noise(listOfNotNull(
            NoiseOption(ANC, "ANC", NoiseType.CANCELLING, "Noise cancelling",
                level = (0..10).takeIf { family == SennheiserFamily.SLIDER }, levelTitle = "Cancelling strength"),
            NoiseOption(TRANSPARENCY, "Transparency", NoiseType.AMBIENT,
                level = (1..3).takeIf { family == SennheiserFamily.EARBUDS }, levelTitle = "Transparency level"),
            NoiseOption(OFF, "Off", NoiseType.OFF),
        ))) }
    }

    private fun has(feature: Int) = features?.containsKey(feature) == true
    private val eqGen2 get() = (features?.get(SennheiserIds.F_EQ) ?: 0) >= SennheiserIds.EQ_GEN2

    private fun frame(command: Int, vararg payload: Int) = GaiaFrame(SennheiserIds.VENDOR, command, bytesOf(*payload)).encode()

    override fun start() = listOf(frame(SennheiserIds.FEATURES))

    override fun refresh() = if (has(SennheiserIds.F_BATTERY)) listOf(frame(SennheiserIds.BATTERY), frame(SennheiserIds.CHARGING)) else emptyList()

    private fun readNoise() = buildList {
        if (has(SennheiserIds.F_ANC)) add(frame(SennheiserIds.ANC))
        if (has(SennheiserIds.F_TRANSPARENCY)) add(frame(SennheiserIds.TH))
        if (family == SennheiserFamily.SLIDER && has(SennheiserIds.F_ANC)) add(frame(SennheiserIds.ANC_LEVEL))
        // The Accentum's mode table reads zeros and ignores writes.
        if (family != SennheiserFamily.TOGGLES && has(SennheiserIds.F_ANC)) add(frame(SennheiserIds.ANC_MODE))
        if (family == SennheiserFamily.EARBUDS && has(SennheiserIds.F_TRANSPARENCY)) add(frame(SennheiserIds.TH_LEVEL))
    }

    /** The rows this model can have, now that the feature list says which exist. */
    private fun describe() {
        val controls = buildList {
            if (has(SennheiserIds.F_ANC) && family != SennheiserFamily.TOGGLES) {
                if (family == SennheiserFamily.EARBUDS) add(Choice(ANTI_WIND, "Anti-wind", listOf(0 to "Off", 1 to "Max", 2 to "Auto"), Section.NOISE))
                else {
                    add(Toggle(ANTI_WIND, "Anti-wind", "Lower wind noise while noise cancelling is on", Section.NOISE))
                    add(Toggle(ADAPTIVE, "Adaptive noise cancelling", "Adjust the cancelling to your surroundings", Section.NOISE))
                    add(Toggle(COMFORT, "Comfort mode", "Sennheiser's comfort setting for noise cancelling", Section.NOISE))
                }
            }
            if (has(SennheiserIds.F_TRANSPARENCY)) add(Toggle(PAUSE_TRANSPARENCY, "Pause music in transparency", section = Section.NOISE))
            if (eqGen2) add(Toggle(BASS_BOOST, "Bass boost", section = Section.SOUND))
            if (has(SennheiserIds.F_DEVICE) && !model.earbuds) add(Toggle(ON_HEAD, "On-head detection"))
            if (has(SennheiserIds.F_AUDIO)) {
                if (family != SennheiserFamily.TOGGLES) add(Toggle(SMART_PAUSE, "Smart pause", "Pause when you take them off"))
                add(Toggle(AUTO_ANSWER, "Auto answer", "Answer calls when you put them on"))
                if (!model.earbuds) add(Toggle(COMFORT_CALL, "Comfort call"))
                add(Choice(SIDETONE, "Sidetone", listOf(0 to "Off", 1 to "Low", 2 to "High")))
            }
            if (has(SennheiserIds.F_BATTERY)) add(Choice(AUTO_OFF, "Auto power off",
                listOf(0 to "Never", 1 to "15 minutes", 2 to "30 minutes", 3 to "60 minutes")))
        }
        update { s -> s.copy(
            controls = controls,
            noise = s.noise?.copy(options = s.noise!!.options.filter { it.id != TRANSPARENCY || has(SennheiserIds.F_TRANSPARENCY) })
                ?.takeIf { has(SennheiserIds.F_ANC) },
        ) }
    }

    override fun receive(bytes: ByteArray): List<ByteArray> =
        buffer.feed(bytes).mapNotNull(GaiaFrame::decode).filter { it.vendor == SennheiserIds.VENDOR }.flatMap(::read)

    private fun read(f: GaiaFrame): List<ByteArray> {
        if (f.isError || !(f.isResponse || f.isNotification)) return emptyList()
        val p = f.payload
        fun flag() = p.firstOrNull()?.let { it.u() != 0 }
        when (f.request) {
            SennheiserIds.FEATURES -> if (f.isResponse) return features(p)
            SennheiserIds.MODEL_ID -> p.ascii().takeIf { it.isNotEmpty() }?.let { id ->
                update { it.withFact("Model id", id) }
            }
            SennheiserIds.FIRMWARE -> if (p.size >= 6) update { it.copy(firmware = "${p.u16be(0)}.${p.u16be(2)}.${p.u16be(4)}") }
            SennheiserIds.BATTERY -> battery(p)
            SennheiserIds.CHARGING -> charging(p)
            SennheiserIds.ANC -> flag()?.let { ancOn = it; noise() }
            SennheiserIds.TH -> flag()?.let { transparencyOn = it; noise() }
            SennheiserIds.ANC_LEVEL -> p.firstOrNull()?.u()?.takeIf { it <= 100 }?.let { blend ->
                // 0 = full cancelling, 100 = full transparency; Hush shows 10 = most cancelling.
                if (state.value.noise?.active == ANC) update { it.copy(noise = it.noise?.copy(level = 10 - Math.round(blend / 10f))) }
            }
            SennheiserIds.TH_LEVEL -> p.firstOrNull()?.u()?.takeIf { it <= 100 }?.let { level ->
                if (state.value.noise?.active == TRANSPARENCY) update { it.copy(noise = it.noise?.copy(level = when { level <= 25 -> 1; level <= 75 -> 2; else -> 3 })) }
            }
            SennheiserIds.ANC_MODE -> {
                var i = 0
                while (i + 1 < p.size) {
                    val value = p[i + 1].u()
                    when (p[i].u()) {
                        SennheiserIds.MODE_ANTI_WIND -> if (family == SennheiserFamily.EARBUDS) chosen(ANTI_WIND, value.takeIf { it in 0..2 }) else toggled(ANTI_WIND, value != 0)
                        SennheiserIds.MODE_COMFORT -> toggled(COMFORT, value != 0)
                        SennheiserIds.MODE_ADAPTIVE -> toggled(ADAPTIVE, value != 0)
                    }
                    i += 2
                }
            }
            SennheiserIds.TH_BEHAVIOUR -> flag()?.let { toggled(PAUSE_TRANSPARENCY, it) }
            SennheiserIds.ON_HEAD -> flag()?.let { toggled(ON_HEAD, it) }
            SennheiserIds.SMART_PAUSE -> flag()?.let { toggled(SMART_PAUSE, it) }
            SennheiserIds.AUTO_ANSWER -> flag()?.let { toggled(AUTO_ANSWER, it) }
            SennheiserIds.COMFORT_CALL -> flag()?.let { toggled(COMFORT_CALL, it) }
            SennheiserIds.SIDETONE -> p.firstOrNull()?.u()?.let { chosen(SIDETONE, it.coerceIn(0, 2)) }
            SennheiserIds.AUTO_OFF -> if (p.size >= 3) chosen(AUTO_OFF, SennheiserIds.AUTO_OFF_CHOICES.indexOf(p.u16be(1)).takeIf { it >= 0 })
            SennheiserIds.EQ_SUBMODE -> if (eqGen2) p.firstOrNull()?.let { toggled(BASS_BOOST, it.u() and 1 != 0) }
        }
        return emptyList()
    }

    /** `[more, (feature, version)…]`: then register for pushes and read what each feature holds. */
    private fun features(p: ByteArray): List<ByteArray> {
        val list = LinkedHashMap<Int, Int>()
        var i = 1
        while (i + 1 < p.size) { list[p[i].u()] = p[i + 1].u(); i += 2 }
        features = list
        describe()
        return buildList {
            listOf(SennheiserIds.F_BATTERY, SennheiserIds.F_ANC, SennheiserIds.F_TRANSPARENCY, SennheiserIds.F_DEVICE, SennheiserIds.F_AUDIO)
                .filter(::has).forEach { add(frame(SennheiserIds.REGISTER, it)) }
            if (has(SennheiserIds.F_VERSIONS)) { add(frame(SennheiserIds.MODEL_ID)); add(frame(SennheiserIds.FIRMWARE)) }
            addAll(refresh())
            addAll(readNoise())
            if (has(SennheiserIds.F_TRANSPARENCY)) add(frame(SennheiserIds.TH_BEHAVIOUR))
            if (has(SennheiserIds.F_DEVICE) && !model.earbuds) add(frame(SennheiserIds.ON_HEAD))
            if (has(SennheiserIds.F_AUDIO)) {
                if (family != SennheiserFamily.TOGGLES) add(frame(SennheiserIds.SMART_PAUSE))
                add(frame(SennheiserIds.AUTO_ANSWER))
                if (!model.earbuds) add(frame(SennheiserIds.COMFORT_CALL))
                add(frame(SennheiserIds.SIDETONE))
            }
            if (has(SennheiserIds.F_BATTERY)) add(frame(SennheiserIds.AUTO_OFF, 0))
            if (eqGen2) add(frame(SennheiserIds.EQ_SUBMODE))
        }
    }

    private fun noise() {
        val mode = when {
            transparencyOn == true -> TRANSPARENCY
            ancOn == true -> ANC
            ancOn == false -> OFF
            else -> null
        }?.takeIf { m -> state.value.noise?.options?.any { it.id == m } == true }
        update { it.copy(noise = it.noise?.copy(active = mode, level = it.noise?.level.takeIf { _ -> it.noise?.active == mode })) }
    }

    /** `[p]`, `[L, R]` or `[L, R, case]`; above 100 means unknown. */
    private fun battery(p: ByteArray) {
        var next = state.value
        val parts = if (p.size == 1) listOf(Part.MAIN) else listOf(Part.LEFT, Part.RIGHT, Part.CASE)
        p.take(parts.size).forEachIndexed { i, b ->
            val level = b.u()
            if (level <= 100) next = next.withBattery(Battery(parts[i], level, next.batteries.firstOrNull { it.part == parts[i] }?.charging ?: false))
        }
        live.value = next
    }

    /** One byte per part: 0 not charging, 1 charging, 2 full. */
    private fun charging(p: ByteArray) {
        val parts = if (p.size == 1) listOf(Part.MAIN, Part.LEFT) else listOf(Part.LEFT, Part.RIGHT)
        update { s -> s.copy(batteries = s.batteries.map { b ->
            val at = parts.indexOf(b.part).takeIf { it >= 0 && it < p.size } ?: return@map b
            b.copy(charging = p[at].u() == 1)
        }) }
    }

    override fun setNoise(mode: String): List<ByteArray> {
        // Nothing but the feature list goes out before the headset has named its features.
        if (!has(SennheiserIds.F_ANC) || (mode == TRANSPARENCY && !has(SennheiserIds.F_TRANSPARENCY))) return emptyList()
        if (state.value.noise?.options?.none { it.id == mode } != false) return emptyList()
        val frames = buildList {
            when (mode) {
                ANC -> { if (transparencyOn == true) add(frame(SennheiserIds.TH_SET, 0)); add(frame(SennheiserIds.ANC_SET, 1)) }
                // On headbands transparency only works with noise cancelling on.
                TRANSPARENCY -> { if (family != SennheiserFamily.EARBUDS && ancOn != true) add(frame(SennheiserIds.ANC_SET, 1)); add(frame(SennheiserIds.TH_SET, 1)) }
                else -> { if (transparencyOn == true) add(frame(SennheiserIds.TH_SET, 0)); add(frame(SennheiserIds.ANC_SET, 0)) }
            }
        }
        update { it.copy(noise = it.noise?.copy(active = mode)) }
        return frames + readNoise()
    }

    override fun setNoiseLevel(level: Int): List<ByteArray> = when (state.value.noise?.active) {
        ANC -> if (family == SennheiserFamily.SLIDER && has(SennheiserIds.F_ANC) && level in 0..10) listOf(frame(SennheiserIds.ANC_LEVEL_SET, (10 - level) * 10), frame(SennheiserIds.ANC_LEVEL)) else emptyList()
        TRANSPARENCY -> if (family == SennheiserFamily.EARBUDS && has(SennheiserIds.F_TRANSPARENCY) && level in 1..3) listOf(frame(SennheiserIds.TH_LEVEL_SET, listOf(1, 50, 100)[level - 1]), frame(SennheiserIds.TH_LEVEL)) else emptyList()
        else -> emptyList()
    }.also { if (it.isNotEmpty()) update { s -> s.copy(noise = s.noise?.copy(level = level)) } }

    override fun setToggle(id: String, on: Boolean): List<ByteArray> {
        if (state.value.controls.none { it is Toggle && it.id == id }) return emptyList()
        val v = if (on) 1 else 0
        val frames = when (id) {
            ANTI_WIND -> listOf(frame(SennheiserIds.ANC_MODE_SET, SennheiserIds.MODE_ANTI_WIND, v), frame(SennheiserIds.ANC_MODE))
            ADAPTIVE -> listOf(frame(SennheiserIds.ANC_MODE_SET, SennheiserIds.MODE_ADAPTIVE, v), frame(SennheiserIds.ANC_MODE))
            COMFORT -> listOf(frame(SennheiserIds.ANC_MODE_SET, SennheiserIds.MODE_COMFORT, v), frame(SennheiserIds.ANC_MODE))
            PAUSE_TRANSPARENCY -> listOf(frame(SennheiserIds.TH_BEHAVIOUR_SET, v), frame(SennheiserIds.TH_BEHAVIOUR))
            BASS_BOOST -> listOf(frame(SennheiserIds.EQ_SUBMODE_SET, v), frame(SennheiserIds.EQ_SUBMODE))
            ON_HEAD -> listOf(frame(SennheiserIds.ON_HEAD_SET, v), frame(SennheiserIds.ON_HEAD))
            SMART_PAUSE -> listOf(frame(SennheiserIds.SMART_PAUSE_SET, v), frame(SennheiserIds.SMART_PAUSE))
            AUTO_ANSWER -> listOf(frame(SennheiserIds.AUTO_ANSWER_SET, v), frame(SennheiserIds.AUTO_ANSWER))
            COMFORT_CALL -> listOf(frame(SennheiserIds.COMFORT_CALL_SET, v), frame(SennheiserIds.COMFORT_CALL))
            else -> return emptyList()
        }
        toggled(id, on)
        return frames
    }

    override fun setChoice(id: String, value: Int): List<ByteArray> {
        val control = state.value.controls.firstOrNull { it is Choice && it.id == id } as Choice? ?: return emptyList()
        if (control.options.none { it.first == value }) return emptyList()
        val frames = when (id) {
            ANTI_WIND -> listOf(frame(SennheiserIds.ANC_MODE_SET, SennheiserIds.MODE_ANTI_WIND, value), frame(SennheiserIds.ANC_MODE))
            SIDETONE -> listOf(frame(SennheiserIds.SIDETONE_SET, value), frame(SennheiserIds.SIDETONE))
            AUTO_OFF -> SennheiserIds.AUTO_OFF_CHOICES[value].let { s -> listOf(GaiaFrame(SennheiserIds.VENDOR, SennheiserIds.AUTO_OFF_SET, bytesOf(0) + u16be(s)).encode(), frame(SennheiserIds.AUTO_OFF, 0)) }
            else -> return emptyList()
        }
        chosen(id, value)
        return frames
    }

    companion object {
        const val ANC = "ANC"
        const val TRANSPARENCY = "TRANSPARENCY"
        const val OFF = "OFF"
        const val ANTI_WIND = "anti-wind"
        const val ADAPTIVE = "adaptive"
        const val COMFORT = "comfort"
        const val PAUSE_TRANSPARENCY = "pause-in-transparency"
        const val BASS_BOOST = "bass-boost"
        const val ON_HEAD = "on-head"
        const val SMART_PAUSE = "smart-pause"
        const val AUTO_ANSWER = "auto-answer"
        const val COMFORT_CALL = "comfort-call"
        const val SIDETONE = "sidetone"
        const val AUTO_OFF = "auto-off"
    }
}

/** A Sennheiser headset in memory: answers every documented read and keeps every write. */
class SennheiserDemo(private val model: SennheiserModel) : FakeHeadset {
    private val buffer = GaiaFrame.buffer()
    private val values = mutableMapOf(
        SennheiserIds.ANC to 1, SennheiserIds.TH to 0, SennheiserIds.ANC_LEVEL to 20, SennheiserIds.TH_LEVEL to 50,
        SennheiserIds.TH_BEHAVIOUR to 1, SennheiserIds.ON_HEAD to 1, SennheiserIds.SMART_PAUSE to 1, SennheiserIds.AUTO_ANSWER to 0,
        SennheiserIds.COMFORT_CALL to 1, SennheiserIds.SIDETONE to 1, SennheiserIds.EQ_SUBMODE to 0,
    )
    private val modes = mutableMapOf(1 to 0, 2 to 0, 3 to 1)
    private var autoOff = 1800

    override fun receive(bytes: ByteArray): List<ByteArray> = buffer.feed(bytes).mapNotNull(GaiaFrame::decode).mapNotNull { f ->
        val p = f.payload
        fun reply(payload: ByteArray = ByteArray(0)) = GaiaFrame(SennheiserIds.VENDOR, GaiaFrame.response(f.command), payload).encode()
        when (f.command) {
            SennheiserIds.FEATURES -> reply(bytesOf(0, 9, 1, 8, 6, 12, 1, 3, 1, 4, 1, 2, 1, 13, 1, 0, 1))
            SennheiserIds.REGISTER -> reply()
            SennheiserIds.MODEL_ID -> reply("${if (model.earbuds) "MTW4" else "M4AEBT"} Black".toByteArray() + bytesOf(0))
            SennheiserIds.FIRMWARE -> reply(u16be(3) + u16be(37) + u16be(3))
            SennheiserIds.BATTERY -> reply(if (model.earbuds) bytesOf(81, 77, 64) else bytesOf(72))
            SennheiserIds.CHARGING -> reply(if (model.earbuds) bytesOf(0, 0) else bytesOf(0))
            SennheiserIds.ANC_MODE -> reply(modes.flatMap { listOf(it.key, it.value) }.map(Int::toByte).toByteArray())
            SennheiserIds.ANC_MODE_SET -> { modes[p[0].u()] = p[1].u(); reply() }
            SennheiserIds.AUTO_OFF -> reply(bytesOf(0) + u16be(autoOff))
            SennheiserIds.AUTO_OFF_SET -> { autoOff = p.u16be(1); reply() }
            in values.keys -> reply(bytesOf(values.getValue(f.command)))
            in values.keys.map { it - 1 } -> {
                values[f.command + 1] = p[0].u()
                // Noise cancelling and transparency exclude each other on the slider models.
                if (f.command == SennheiserIds.ANC_SET && p[0].u() == 1 && model.family == SennheiserFamily.SLIDER) values[SennheiserIds.TH] = 0
                reply()
            }
            else -> GaiaFrame(SennheiserIds.VENDOR, GaiaFrame.error(f.command), bytesOf(1)).encode()
        }
    }
}
