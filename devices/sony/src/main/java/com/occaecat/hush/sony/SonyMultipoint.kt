package com.occaecat.hush.sony

import com.occaecat.hush.HeadphonesController
import com.occaecat.hush.HeadphonesState
import com.occaecat.hush.devices.Multipoint
import com.occaecat.hush.devices.MultipointHost
import com.occaecat.hush.devices.MultipointState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * The headset's own source list as the shared "Connected devices" page reads it. Null until the headset has sent the
 * list; headsets without source management (the WH-1000XM4) never do, and keep Sony's Connection section only.
 */
internal fun sonyHosts(s: HeadphonesState): MultipointState? {
    val peers = s.peers ?: return null
    val hosts = peers.map { p ->
        MultipointHost(
            id = p.address,
            name = p.name.ifBlank { p.address },
            connected = p.connected,
            playing = p.connected && s.peerPlayback > 0 && p.order == s.peerPlayback,
            thisPhone = s.isThisPhone(p),
        )
    }
    val multipointOn = s.generalSettings.values.firstOrNull { it.title == "MULTIPOINT_SETTING" }?.let { s.generalValues[it.id] }
    val connected = hosts.count { it.connected }
    // With "Connect to 2 devices" off only one fits, whatever the headset could hold; never less than it holds now.
    val fits = when (multipointOn) {
        false -> 1
        else -> s.peerLimits?.second?.takeIf { it > 0 } ?: if (multipointOn == true) 2 else null
    }?.coerceAtLeast(connected)
    return MultipointState(
        hosts = hosts,
        maxConnected = fits,
        maxPaired = s.peerLimits?.first?.takeIf { it > 0 },
        note = if (multipointOn == false) "Connect to 2 devices is off: the headphones keep one connection at a time." else null,
    )
}

internal class SonyMultipoint(private val vm: HeadphonesController, scope: CoroutineScope) : Multipoint {
    override val state: StateFlow<MultipointState?> =
        vm.state.map(::sonyHosts).distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, sonyHosts(vm.state.value))

    override fun refresh() { vm.refreshPeers() }
    override fun disconnect(hostId: String) = vm.disconnectPeer(hostId)
    override val connect: (String) -> Unit = { vm.connectPeer(it) }
    override val forget: (String) -> Unit = { vm.unpairPeer(it) }
}
