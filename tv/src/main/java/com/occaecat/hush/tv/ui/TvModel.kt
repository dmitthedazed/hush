package com.occaecat.hush.tv.ui

import androidx.annotation.StringRes
import com.occaecat.hush.devices.Connection
import com.occaecat.hush.devices.DeviceState
import com.occaecat.hush.devices.NoiseKind
import com.occaecat.hush.devices.NoiseMode
import com.occaecat.hush.devices.NoiseUi
import com.occaecat.hush.devices.SettingsGroup
import com.occaecat.hush.devices.Tab
import com.occaecat.hush.tv.R
import kotlin.math.abs

// What the TV screens show, worked out from a controller's state without Compose, so it can be unit-tested.

/** A line of text that is either the TV's own wording or something the headphones (their module) said. */
sealed interface Line {
    data class Fixed(@StringRes val id: Int) : Line
    data class Said(val text: String) : Line
}

/** Under the name in the status pane. */
fun statusLine(s: DeviceState): Line = when (s.connection) {
    // A banner while connected means a change is settling ("Applying sound quality…").
    Connection.CONNECTED -> Line.Fixed(if (s.banner != null) R.string.applying_change else R.string.connected)
    Connection.CONNECTING -> Line.Fixed(R.string.connecting)
    Connection.RECONNECTING -> s.banner?.let(Line::Said) ?: Line.Fixed(R.string.reconnecting)
    Connection.DISCONNECTED -> (s.failure ?: s.statusText)?.let(Line::Said) ?: Line.Fixed(R.string.not_connected)
}

/** What the sections show above their content while there is no settled session. */
enum class SessionNotice { NONE, RECONNECTING, CONNECTING, DISCONNECTED }

fun sessionNotice(s: DeviceState): SessionNotice = when {
    s.connection == Connection.CONNECTING -> SessionNotice.CONNECTING
    s.connection == Connection.DISCONNECTED -> SessionNotice.DISCONNECTED
    s.connection == Connection.RECONNECTING || s.banner != null -> SessionNotice.RECONNECTING
    else -> SessionNotice.NONE
}

/** The small marks in the status pane: what the device shows in its hero (codec, upscaling), then the noise mode. */
fun statusChips(s: DeviceState, modes: List<NoiseMode>, noise: NoiseUi?): List<String> {
    if (!s.connected) return emptyList()
    val active = modes.firstOrNull { it.id == noise?.active }?.takeIf { it.kind != NoiseKind.OFF }
    val level = noise?.level?.takeIf { active?.hasOptions == true }
    return s.heroChips.filterNot { it.dimmed }.map { it.label } +
        listOfNotNull(active?.let { if (level != null) "${it.label} ${level.value}" else it.title })
}

enum class BatteryGlyph { CHARGING, FULL, HIGH, HALF, LOW }

fun batteryGlyph(level: Int, charging: Boolean) = when {
    charging -> BatteryGlyph.CHARGING
    level >= 90 -> BatteryGlyph.FULL
    level >= 60 -> BatteryGlyph.HIGH
    level >= 30 -> BatteryGlyph.HALF
    else -> BatteryGlyph.LOW
}

/** The groups a section draws: its own tab's, without the empty ones. */
fun List<SettingsGroup>.on(tab: Tab) = filter { it.tab == tab && it.items.isNotEmpty() }

/** "+3", "0", "-2": a band level or any signed step. */
fun signed(value: Int) = if (value > 0) "+$value" else "$value"

/** How far a band's bar reaches from the centre line, 0..1, for a level within [range]. */
fun bandFill(level: Int, range: IntRange): Float {
    val span = maxOf(abs(range.first), abs(range.last)).coerceAtLeast(1)
    return (abs(level).toFloat() / span).coerceIn(0f, 1f)
}
