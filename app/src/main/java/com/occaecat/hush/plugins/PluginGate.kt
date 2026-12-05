package com.occaecat.hush.plugins

import com.occaecat.hush.plugin.PluginAction
import com.occaecat.hush.plugin.PluginEvent
import com.occaecat.hush.plugin.PluginPermission
import com.occaecat.hush.plugin.PluginResult
import com.occaecat.hush.plugin.PluginSnapshot

/** What the gate needs from the app: the current device as a snapshot, and hands to act on it. */
interface PluginTarget {
    /** The current device with everything in it; null when there is none. */
    fun snapshot(): PluginSnapshot?

    /** Runs an action the gate has already allowed and validated. False when the device couldn't take it. */
    fun run(action: PluginAction): Boolean
}

/**
 * Everything one plugin may see and do, decided here and nowhere else: its granted permissions against the closed
 * list of actions. Pure logic, so the safety model is unit-tested: no permission → no state and no action; no
 * identity → no address; an action for something the device doesn't have is refused instead of guessed.
 */
class PluginGate(private val granted: Set<PluginPermission>, private val target: PluginTarget) {

    /** The snapshot this plugin may read: null without [PluginPermission.READ_STATE], no address without identity. */
    fun visible(full: PluginSnapshot? = target.snapshot()): PluginSnapshot? {
        if (PluginPermission.READ_STATE !in granted) return null
        return if (PluginPermission.DEVICE_IDENTITY in granted) full else full?.let { it.copy(address = null, key = opaque(it.key)) }
    }

    /** Hush's device keys carry the Bluetooth address; without identity a plugin gets a stable stand-in instead. */
    private fun opaque(key: String): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).take(8).joinToString("") { "%02x".format(it) }

    fun state(): String? = visible()?.toJson()?.toString()

    fun perform(json: String?): PluginResult {
        val action = PluginAction.parse(json) ?: return PluginResult(false, "unknown action")
        if (action.needs !in granted) return PluginResult(false, "permission ${action.needs.id} was not granted")
        val s = target.snapshot() ?: return PluginResult(false, "no device")
        val problem = when (action) {
            is PluginAction.SetNoiseMode -> "no such noise mode".takeIf { s.noiseModes.none { it.id == action.mode } }
            PluginAction.CycleNoiseMode -> "no noise control".takeIf { s.noiseModes.isEmpty() }
            is PluginAction.SetToggle -> when (val t = s.toggles.firstOrNull { it.id == action.id }) {
                null -> "no such switch"
                else -> "switch is not available now".takeIf { !t.enabled }
            }
            is PluginAction.ApplyScene -> "no such scene".takeIf { s.scenes.none { it.id == action.id } }
            PluginAction.ClearScene -> null
            PluginAction.Connect, PluginAction.Disconnect -> null
            is PluginAction.SetVolume -> "volume out of range".takeIf { s.volumeSteps <= 0 || action.level !in 0 until s.volumeSteps }
        }
        if (problem != null) return PluginResult(false, problem)
        // Everything but connecting needs the controls to be up.
        if (action != PluginAction.Connect && action != PluginAction.Disconnect && !s.connected) return PluginResult(false, "not connected")
        return if (target.run(action)) PluginResult.OK else PluginResult(false, "the device did not take it")
    }
}

/** Which events a change of the current device's snapshot amounts to, in the order they are sent. */
object PluginEvents {
    const val LOW_BATTERY = 10

    fun diff(old: PluginSnapshot?, new: PluginSnapshot?): List<String> = buildList {
        if (old == new) return@buildList
        if (old?.key != new?.key) add(PluginEvent.DEVICE_CHANGED)
        val same = old?.takeIf { it.key == new?.key }
        // A device that goes away while connected is a disconnect too; the one that takes its place may be a connect.
        if (old?.connected == true && new?.takeIf { it.key == old.key }?.connected != true) add(PluginEvent.DISCONNECTED)
        if (new?.connected == true && same?.connected != true) add(PluginEvent.CONNECTED)
        if (new != null && same != null && same.noiseMode != new.noiseMode && new.noiseMode != null) add(PluginEvent.NOISE_CHANGED)
        if (new != null && same != null && same.scene != new.scene) add(PluginEvent.SCENE_CHANGED)
        val level = new?.battery
        if (level != null && level <= LOW_BATTERY && !new.charging && (same?.battery ?: 100) > LOW_BATTERY) add(PluginEvent.BATTERY_LOW)
        add(PluginEvent.STATE)
    }
}
