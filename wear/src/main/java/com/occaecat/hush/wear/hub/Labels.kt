package com.occaecat.hush.wear.hub

import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.occaecat.hush.Phase
import com.occaecat.hush.link.NoiseMode
import com.occaecat.hush.link.Snapshot
import com.occaecat.hush.wear.R

/**
 * A piece of wording before it is text: the watch's own (a string resource, with arguments that may be labels
 * themselves) or something the headphones or the phone said. Built without a Context so it can be unit-tested;
 * [resolve] turns it into text where one is at hand.
 */
sealed interface Label {
    data class Res(@StringRes val id: Int, val args: List<Any> = emptyList()) : Label {
        constructor(@StringRes id: Int, vararg args: Any) : this(id, args.toList())
    }

    data class Plain(val text: String) : Label
}

fun Label.resolve(resources: Resources): String = when (this) {
    is Label.Plain -> text
    is Label.Res -> resources.getString(id, *args.map { if (it is Label) it.resolve(resources) else it }.toTypedArray())
}

/** Wording, icons and thresholds shared by the app, tiles, complications and the ongoing activity. */
object WearLabels {
    /** At or under this the battery is drawn in the error colour, everywhere. */
    const val LOW_BATTERY = 15

    fun isLow(level: Int) = level <= LOW_BATTERY

    /** The battery level the surfaces show: only a connected headset's is current. */
    fun shownBattery(s: Snapshot): Int? = s.battery.takeIf { s.connected }

    fun mode(m: NoiseMode?): Label = when (m) {
        NoiseMode.NOISE_CANCELLING -> Label.Res(R.string.noise_cancelling)
        NoiseMode.AMBIENT -> Label.Res(R.string.ambient_sound)
        NoiseMode.OFF -> Label.Res(R.string.off)
        null -> Label.Plain(NONE)
    }

    fun modeShort(m: NoiseMode?): Label = when (m) {
        NoiseMode.NOISE_CANCELLING -> Label.Res(R.string.mode_short_nc)
        NoiseMode.AMBIENT -> Label.Res(R.string.mode_short_ambient)
        NoiseMode.OFF -> Label.Res(R.string.mode_short_off)
        null -> Label.Plain(NONE)
    }

    @DrawableRes
    fun modeIcon(m: NoiseMode?) = when (m) {
        NoiseMode.NOISE_CANCELLING -> R.drawable.ic_w_nc
        NoiseMode.AMBIENT -> R.drawable.ic_w_ambient
        NoiseMode.OFF -> R.drawable.ic_w_off
        null -> R.drawable.ic_w_disconnected
    }

    fun name(s: Snapshot): Label = s.name?.let(Label::Plain) ?: Label.Res(R.string.headphones)

    /** "85%", or "85% ⚡" while charging. */
    fun battery(level: Int, charging: Boolean): Label =
        Label.Res(if (charging) R.string.battery_percent_charging else R.string.battery_percent, level)

    fun via(route: Route): Label = Label.Res(if (route == Route.PHONE) R.string.via_phone else R.string.on_watch)

    fun status(s: Snapshot, route: Route, phoneReachable: Boolean): Label = when (s.phase) {
        Phase.CONNECTED -> s.battery?.let { Label.Res(R.string.joined, battery(it, s.charging), via(route)) } ?: via(route)
        Phase.CONNECTING -> Label.Res(R.string.connecting)
        Phase.RECONNECTING -> s.reconnectReason?.let(Label::Plain) ?: Label.Res(R.string.reconnecting)
        Phase.FAILED -> Label.Res(R.string.couldn_t_connect)
        Phase.IDLE -> Label.Res(if (route == Route.PHONE && !phoneReachable) R.string.phone_not_reachable else R.string.disconnected)
    }

    /** The ongoing activity's line: the status, and the noise mode while connected. */
    fun session(s: Snapshot): Label {
        val status = status(s, Route.WATCH, phoneReachable = false)
        return if (s.connected && s.mode != null) Label.Res(R.string.joined, status, modeShort(s.mode)) else status
    }

    /** "Auto · via phone": the choice, then what it comes to right now. */
    fun routeSummary(pref: RoutePref, route: Route): Label = Label.Res(
        R.string.joined,
        Label.Res(
            when (pref) {
                RoutePref.AUTO -> R.string.route_auto
                RoutePref.WATCH -> R.string.route_watch_only
                RoutePref.PHONE -> R.string.route_phone_only
            }
        ),
        via(route),
    )

    /** No value to show. */
    const val NONE = "—"
}
