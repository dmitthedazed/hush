package com.occaecat.hush.wear.hub

import com.occaecat.hush.Phase
import com.occaecat.hush.link.Command
import com.occaecat.hush.link.NoiseMode
import com.occaecat.hush.link.Snapshot

// The hub's decisions as plain functions: which side drives the headphones, what the watch shows meanwhile, and the
// answer it assumes before the phone confirms. No Android, no Play services, so they are unit-tested.

/** Which side holds the headset's control channel. */
enum class Route { WATCH, PHONE }

/** The user's choice; [AUTO] picks per situation. */
enum class RoutePref { AUTO, WATCH, PHONE }

/** A session the watch itself is holding or opening. */
val Snapshot.live get() = phase == Phase.CONNECTING || phase == Phase.CONNECTED || phase == Phase.RECONNECTING

/**
 * In [RoutePref.AUTO] a live watch session wins, then a reachable phone, then the watch's own saved headset; with
 * nothing at all the phone route is shown, because that is where setting up starts.
 */
fun chooseRoute(pref: RoutePref, watchLive: Boolean, phoneReachable: Boolean, watchHasHeadset: Boolean): Route = when (pref) {
    RoutePref.WATCH -> Route.WATCH
    RoutePref.PHONE -> Route.PHONE
    RoutePref.AUTO -> when {
        watchLive -> Route.WATCH
        phoneReachable -> Route.PHONE
        watchHasHeadset -> Route.WATCH
        else -> Route.PHONE
    }
}

/** What the phone route shows: its last sync while it is reachable; once it is gone only the name is still true. */
fun phoneView(reachable: Boolean, last: Snapshot?): Snapshot =
    if (reachable) last ?: Snapshot() else Snapshot(name = last?.name, hasAddress = last?.hasAddress == true)

/** Whether the watch may bring its own session back by itself: never behind a phone that is in charge. */
fun watchMayReconnect(pref: RoutePref, phoneReachable: Boolean) =
    pref == RoutePref.WATCH || (pref == RoutePref.AUTO && !phoneReachable)

/** In Auto with the phone away, a connect goes to the watch's own headset instead of into the void. */
fun connectFallsBackToWatch(pref: RoutePref, phoneReachable: Boolean, watchHasHeadset: Boolean, command: Command) =
    !phoneReachable && pref == RoutePref.AUTO && command == Command.Connect && watchHasHeadset

/** The phone's answer before it arrives, so taps on a relayed route feel local. */
fun Snapshot.optimistic(c: Command): Snapshot = when (c) {
    is Command.SetMode -> copy(mode = c.mode)
    is Command.SetAmbientLevel -> copy(mode = NoiseMode.AMBIENT, ambientLevel = c.level)
    is Command.SetVoiceFocus -> copy(voiceFocus = c.on)
    is Command.SetToggle -> copy(toggles = toggles.map { if (it.id == c.id) it.copy(on = c.on) else it })
    is Command.SetEqPreset -> copy(eqPreset = c.id)
    Command.CycleNoise -> copy(mode = nextMode(modes, mode))
    Command.Connect -> if (connected) this else copy(phase = Phase.CONNECTING)
    Command.Disconnect -> copy(phase = Phase.IDLE)
    Command.Refresh -> this
}

/** The mode after [current] in the device's own order, wrapping round; [current] when it has none to go to. */
fun nextMode(modes: List<NoiseMode>, current: NoiseMode?): NoiseMode? =
    if (modes.isEmpty()) current else modes[(modes.indexOf(current) + 1) % modes.size]
