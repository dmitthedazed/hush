package com.occaecat.hush.plugins

import com.occaecat.hush.AppExit
import com.occaecat.hush.DeviceModules
import com.occaecat.hush.devices.BatteryPart
import com.occaecat.hush.devices.Connection
import com.occaecat.hush.devices.Device
import com.occaecat.hush.devices.DeviceController
import com.occaecat.hush.devices.NoiseKind
import com.occaecat.hush.devices.Transport
import com.occaecat.hush.plugin.PluginAction
import com.occaecat.hush.plugin.PluginSnapshot
import com.occaecat.hush.scenes.SceneStore
import com.occaecat.hush.scenes.Scenes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/**
 * The current device ([DeviceModules.current]) in the plugin vocabulary, and the hands that run an allowed action on
 * it. Built from capabilities only, so every brand is the same to a plugin. Main thread only.
 */
object PluginBridge : PluginTarget {
    private fun current(): Pair<Device, DeviceController>? = DeviceModules.current.value?.let { it to DeviceModules.controller(it) }

    override fun snapshot(): PluginSnapshot? = current()?.let { (d, c) -> snapshot(d, c) }

    fun snapshot(d: Device, c: DeviceController): PluginSnapshot {
        val s = c.state.value
        val noise = c.noise
        return PluginSnapshot(
            key = d.key, name = s.name, model = s.model,
            transport = when (d.transport) { Transport.BLUETOOTH -> "bluetooth"; Transport.USB -> "usb"; Transport.WIRED -> "wired" },
            address = d.address,
            connected = s.connection == Connection.CONNECTED,
            connecting = s.connection == Connection.CONNECTING || s.connection == Connection.RECONNECTING,
            batteries = s.batteries.map { PluginSnapshot.Battery(part(it.part), it.level, it.charging) },
            noiseModes = noise?.modes.orEmpty().map { PluginSnapshot.NoiseMode(it.id, it.title, kind(it.kind)) },
            noiseMode = noise?.state?.value?.active,
            toggles = c.quick?.toggles?.value.orEmpty().map { PluginSnapshot.Toggle(it.id, it.label, it.checked, it.enabled) },
            scenes = if (c.noise != null || c.equalizer != null) {
                SceneStore.device(SceneStore.config.value, d.key, c).scenes.map { PluginSnapshot.Scene(it.id, it.name) }
            } else emptyList(),
            scene = Scenes.active.value[d.key],
            volume = s.volume, volumeSteps = s.volumeSteps,
        )
    }

    private fun part(p: BatteryPart) = when (p) {
        BatteryPart.MAIN -> "main"; BatteryPart.LEFT -> "left"; BatteryPart.RIGHT -> "right"
        BatteryPart.EARBUD_1 -> "earbud_1"; BatteryPart.EARBUD_2 -> "earbud_2"; BatteryPart.CASE -> "case"
    }

    private fun kind(k: NoiseKind) = when (k) {
        NoiseKind.CANCELLING -> "cancelling"; NoiseKind.AMBIENT -> "ambient"; NoiseKind.ADAPTIVE -> "adaptive"; NoiseKind.OFF -> "off"
    }

    /** Emits whenever anything a snapshot shows may have changed. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val snapshots: Flow<PluginSnapshot?> = DeviceModules.current.flatMapLatest { d ->
        if (d == null) return@flatMapLatest flowOf(null)
        val c = DeviceModules.controller(d)
        combine(
            c.state, c.noise?.state ?: flowOf(null), c.quick?.toggles ?: flowOf(emptyList()), Scenes.active, SceneStore.config,
        ) { _, _, _, _, _ -> snapshot(d, c) }
    }.distinctUntilChanged()

    override fun run(action: PluginAction): Boolean {
        val (d, c) = current() ?: return false
        when (action) {
            is PluginAction.SetNoiseMode -> c.noise?.setMode(action.mode) ?: return false
            PluginAction.CycleNoiseMode -> c.quick?.cycleMode() ?: return false
            is PluginAction.SetToggle -> {
                val q = c.quick ?: return false
                // QuickControls only flips; flip when the wanted value differs.
                if (q.toggles.value.firstOrNull { it.id == action.id }?.checked != action.on) q.toggle(action.id)
            }
            is PluginAction.ApplyScene -> {
                val scene = SceneStore.device(SceneStore.config.value, d.key, c).scenes.firstOrNull { it.id == action.id } ?: return false
                if (Scenes.active.value[d.key] != scene.id) Scenes.apply(d.key, c, scene)
            }
            PluginAction.ClearScene -> {
                val on = Scenes.active.value[d.key] ?: return true
                SceneStore.device(SceneStore.config.value, d.key, c).scenes.firstOrNull { it.id == on }?.let { Scenes.toggle(d.key, c, it) }
                    ?: Scenes.clear(d.key, c)
            }
            // An explicit connect also ends "closed completely", like the tile and the widgets.
            PluginAction.Connect -> { AppExit.reopened(); c.reconnect() }
            PluginAction.Disconnect -> c.disconnect()
            is PluginAction.SetVolume -> c.setVolume(action.level)
        }
        return true
    }
}
