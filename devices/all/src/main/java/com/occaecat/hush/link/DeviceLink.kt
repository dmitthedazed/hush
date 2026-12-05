package com.occaecat.hush.link

import com.occaecat.hush.Phase
import com.occaecat.hush.devices.Connection
import com.occaecat.hush.devices.DeviceController
import com.occaecat.hush.devices.DeviceState
import com.occaecat.hush.devices.NoiseKind
import com.occaecat.hush.devices.NoiseUi
import com.occaecat.hush.devices.PresetGroup
import com.occaecat.hush.devices.QuickToggle
import com.occaecat.hush.devices.capabilities
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

// Any brand's controller on the watch link: its state as a [Snapshot], and [Command]s run against it. The phone
// uses it to mirror its device to the watch (WatchBridge); the watch uses the same code for a headset it drives
// itself, so both routes show and do the same thing.

/** The live [Snapshot] of this device; [brand] is its module id. */
fun DeviceController.snapshots(brand: String?): Flow<Snapshot> = combine(
    state,
    noise?.state ?: flowOf(null),
    quick?.toggles ?: flowOf(emptyList()),
    equalizer?.presets ?: flowOf(emptyList()),
) { s, noise, toggles, presets -> deviceSnapshot(this, s, noise, toggles, presets, brand) }

/** What the watch shows about a device, from the values its controller reports right now. */
fun deviceSnapshot(
    c: DeviceController,
    s: DeviceState,
    noise: NoiseUi?,
    toggles: List<QuickToggle>,
    presets: List<PresetGroup>,
    brand: String?,
): Snapshot {
    val modes = c.noise?.modes.orEmpty()
    val active = modes.firstOrNull { it.id == noise?.active }
    val all = presets.flatMap { it.presets }
    val equalizer = c.equalizer
    return Snapshot(
        phase = linkPhase(s.connection, s.failure),
        name = s.name,
        battery = s.battery,
        charging = s.charging,
        mode = active?.kind?.toLink(),
        modes = modes.mapNotNull { it.kind.toLink() }.distinct(),
        ambientLevel = noise?.level?.value ?: 0,
        ambientMax = noise?.level?.range?.last,
        voiceFocus = noise?.voiceFocus,
        toggles = toggles.filter { it.enabled }.map { Snapshot.Toggle(it.id, it.label, it.checked) },
        eqPreset = all.firstOrNull { it.active }?.id,
        eqPresets = all.map { Snapshot.Preset(it.id, it.name) },
        hasAddress = true,
        // Why it is reconnecting, when the device says ("Applying sound quality…").
        reconnectReason = s.banner.takeIf { s.connection == Connection.RECONNECTING },
        brand = brand,
        capabilities = c.capabilities.sources.mapKeys { it.key.name }.mapValues { it.value.name },
        components = s.batteries.map { Snapshot.ComponentBattery(it.part.name, it.level, it.charging, it.providedBy.name) },
        eq = equalizer?.state?.value?.let { current ->
            Snapshot.EqMetadata(equalizer.layout, current.labels, current.levels,
                current.range.first, current.range.last, current.enabled)
        },
    )
}

/** A device that isn't connected is idle, unless its last attempt failed. */
fun linkPhase(connection: Connection, failure: String?): Phase = when (connection) {
    Connection.CONNECTED -> Phase.CONNECTED
    Connection.CONNECTING -> Phase.CONNECTING
    Connection.RECONNECTING -> Phase.RECONNECTING
    Connection.DISCONNECTED -> if (failure != null) Phase.FAILED else Phase.IDLE
}

/** The watch draws three noise states; an adaptive mode has no button there. */
fun NoiseKind.toLink(): NoiseMode? = when (this) {
    NoiseKind.CANCELLING -> NoiseMode.NOISE_CANCELLING
    NoiseKind.AMBIENT -> NoiseMode.AMBIENT
    NoiseKind.OFF -> NoiseMode.OFF
    NoiseKind.ADAPTIVE -> null
}

/** Runs a watch [Command] on this device. [beforeConnect] runs when a connect is really about to happen. */
fun DeviceController.run(command: Command, beforeConnect: () -> Unit = {}) {
    val noise = noise
    fun modeId(m: NoiseMode) = noise?.modes?.firstOrNull { it.kind.toLink() == m }?.id
    when (command) {
        Command.Connect -> if (!state.value.connected) { beforeConnect(); reconnect() }
        Command.Disconnect -> disconnect()
        Command.CycleNoise -> quick?.cycleMode()
        // The device keeps its own state fresh; nothing to ask for.
        Command.Refresh -> Unit
        is Command.SetMode -> modeId(command.mode)?.let { noise?.setMode(it) }
        is Command.SetAmbientLevel -> modeId(NoiseMode.AMBIENT)?.let { noise?.apply(it, command.level, null) }
        is Command.SetVoiceFocus -> noise?.setVoiceFocus(command.on)
        // A toggle only flips; ask for it when the watch wants the other state.
        is Command.SetToggle -> quick?.let { q ->
            if (q.toggles.value.any { it.id == command.id && it.checked != command.on }) q.toggle(command.id)
        }
        is Command.SetEqPreset -> equalizer?.selectPreset(command.id)
    }
}
