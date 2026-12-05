package com.occaecat.hush.headset

/** Everything a [Driver] knows about its headset. A null or empty part has not been reported (or does not exist). */
data class HeadsetState(
    val batteries: List<Battery> = emptyList(),
    val firmware: String? = null,
    val serial: String? = null,
    /** The model as the headset names itself, when it does. */
    val product: String? = null,
    val noise: Noise? = null,
    val eq: Eq? = null,
    /** Switches and pickers, in display order. */
    val controls: List<Control> = emptyList(),
    /** More read-only facts for the details page (codec, wearing state), as title to value. */
    val facts: List<Pair<String, String>> = emptyList(),
) {
    fun toggle(id: String): Boolean? = controls.filterIsInstance<Toggle>().firstOrNull { it.id == id }?.value
    fun choice(id: String): Int? = controls.filterIsInstance<Choice>().firstOrNull { it.id == id }?.value

    /** Replaces the battery of [part], keeping the others in the order left, right, main, case. */
    fun withBattery(battery: Battery) =
        copy(batteries = (batteries.filterNot { it.part == battery.part } + battery).sortedBy { it.part.ordinal })

    /** Sets the fact [title], or removes it when [value] is null. */
    fun withFact(title: String, value: String?) =
        copy(facts = facts.filterNot { it.first == title } + listOfNotNull(value?.let { title to it }))
}

enum class Part { LEFT, RIGHT, MAIN, CASE }

data class Battery(val part: Part, val level: Int, val charging: Boolean = false)

enum class NoiseType { CANCELLING, AMBIENT, ADAPTIVE, OFF }

data class NoiseOption(
    val id: String,
    /** On the button, short ("ANC"). */
    val label: String,
    val type: NoiseType,
    /** Spelled out ("Noise cancelling"). */
    val title: String = label,
    /** A strength the headset takes under this mode, with its name; null = none. */
    val level: IntRange? = null,
    val levelTitle: String? = null,
)

data class Noise(
    val options: List<NoiseOption>,
    /** The mode in effect; null until the headset says. */
    val active: String? = null,
    /** The strength under the active mode, when it has one. */
    val level: Int? = null,
)

data class EqPreset(val id: String, val name: String)

/**
 * A headset equalizer. Presets alone (no [bands]) are drawn as a picker; with [bands] the curve is drawn, and it is
 * editable when the headset takes custom levels ([levels] non-null while a custom curve is in effect or readable).
 */
data class Eq(
    val presets: List<EqPreset> = emptyList(),
    val active: String? = null,
    /** Centre frequencies in Hz of the editable bands; empty when only presets are known. */
    val bands: List<Int> = emptyList(),
    /** Whole steps a band can take (usually dB). */
    val range: IntRange = 0..0,
    /** The curve in effect, one per band. */
    val levels: List<Int>? = null,
    /** The preset id that holds the user's own curve, when writing levels selects it. */
    val custom: String? = null,
    /** Names for the bands ("Bass", "Mid", "Treble") when the headset gives no frequencies. */
    val labels: List<String>? = null,
    /** [bands] are nominal centres, not the headset's own: no AutoEq fit is offered on them. */
    val approximate: Boolean = false,
)

/** Which shared page a control belongs on. */
enum class Section(val title: String) {
    NOISE("Noise control"), SOUND("Sound"), CONTROLS("Controls"), DEVICE("Headset")
}

sealed interface Control {
    val id: String
    val title: String
    val section: Section
}

data class Toggle(
    override val id: String,
    override val title: String,
    val summary: String? = null,
    override val section: Section = Section.DEVICE,
    /** Null while the headset has not reported it: the row shows disabled. */
    val value: Boolean? = null,
) : Control

data class Choice(
    override val id: String,
    override val title: String,
    val options: List<Pair<Int, String>>,
    override val section: Section = Section.DEVICE,
    val value: Int? = null,
) : Control
