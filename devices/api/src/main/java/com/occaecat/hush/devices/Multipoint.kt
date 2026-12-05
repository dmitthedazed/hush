package com.occaecat.hush.devices

import kotlinx.coroutines.flow.StateFlow

/**
 * The hosts a pair of headphones is connected to (multipoint), as the headphones themselves report it: who is
 * connected, how many fit, and a way to make one let go. Brand-agnostic on purpose: a host is a name and an id the
 * device module understands; how the list is read and a host dropped is the module's protocol.
 *
 * It works from whichever host holds the control channel, so one Hush can free a slot for another device.
 */
interface Multipoint : Capability {
    /** The live list; null until the headphones have reported it (the page shows "reading" meanwhile). */
    val state: StateFlow<MultipointState?>

    /** Ask the headphones again (the page opened). */
    fun refresh() {}

    /** Make [hostId] let go of the headphones. It stays paired and can come back by itself. */
    fun disconnect(hostId: String)

    /** Have the headphones connect to a paired host; null when they can't be told to. */
    val connect: ((hostId: String) -> Unit)? get() = null

    /** Remove a host's pairing from the headphones; null when they can't. */
    val forget: ((hostId: String) -> Unit)? get() = null
}

data class MultipointState(
    /** Paired hosts, connected ones first is up to the UI; ids are unique. */
    val hosts: List<MultipointHost>,
    /** How many hosts can be connected at once; null when the headphones don't say. */
    val maxConnected: Int? = null,
    /** How many pairings they remember; null when they don't say. */
    val maxPaired: Int? = null,
    /** One line about what is going on or what limits apply ("LDAC is off while two devices are connected"). */
    val note: String? = null,
) {
    val connected: List<MultipointHost> get() = hosts.filter { it.connected }

    /** Connections still available; null when the limit is unknown. */
    val freeSlots: Int? get() = maxConnected?.let { (it - connected.size).coerceAtLeast(0) }

    /** Every slot is taken: another device can only connect once one of these lets go. */
    val full: Boolean get() = freeSlots == 0

    /**
     * The host to ask first when a slot is needed: one that isn't this phone and isn't playing, else null. (Which
     * of several is "longest idle" is the caller's knowledge; the headphones only say who plays.)
     */
    val canLetGo: MultipointHost? get() = connected.firstOrNull { !it.thisPhone && !it.playing }
}

data class MultipointHost(
    /** The module's handle for the host (an address, an index); never shown. */
    val id: String,
    val name: String,
    val connected: Boolean,
    /** The headphones are playing this host's audio right now. */
    val playing: Boolean = false,
    /** The host is the phone Hush runs on: dropping it also drops Hush's own controls. */
    val thisPhone: Boolean = false,
)
