package com.occaecat.hush.plugin

import org.json.JSONObject

/**
 * Everything a plugin can ask Hush to do, each with the permission it needs. The list is closed: an action that
 * isn't here (switching the headphones off, anything about firmware, a raw frame) cannot be expressed, and
 * [parse] refuses it.
 */
sealed interface PluginAction {
    val needs: PluginPermission

    /** Switch to one of the snapshot's noise modes. */
    data class SetNoiseMode(val mode: String) : PluginAction { override val needs get() = PluginPermission.SET_NOISE }
    /** The next noise mode, as the headphones' own button does it. */
    data object CycleNoiseMode : PluginAction { override val needs get() = PluginPermission.SET_NOISE }
    /** Flip one of the snapshot's toggles. */
    data class SetToggle(val id: String, val on: Boolean) : PluginAction { override val needs get() = PluginPermission.SET_TOGGLES }
    /** Turn a scene on (a scene trigger). */
    data class ApplyScene(val id: String) : PluginAction { override val needs get() = PluginPermission.SCENES }
    /** Turn the active scene off and put back what was before it. */
    data object ClearScene : PluginAction { override val needs get() = PluginPermission.SCENES }
    /** Open the controls of the current device. */
    data object Connect : PluginAction { override val needs get() = PluginPermission.CONNECTION }
    /** Let go of the controls (audio keeps playing). */
    data object Disconnect : PluginAction { override val needs get() = PluginPermission.CONNECTION }
    data class SetVolume(val level: Int) : PluginAction { override val needs get() = PluginPermission.VOLUME }

    fun toJson(): JSONObject = when (this) {
        is SetNoiseMode -> JSONObject().put("action", "set_noise_mode").put("mode", mode)
        CycleNoiseMode -> JSONObject().put("action", "cycle_noise_mode")
        is SetToggle -> JSONObject().put("action", "set_toggle").put("id", id).put("on", on)
        is ApplyScene -> JSONObject().put("action", "apply_scene").put("id", id)
        ClearScene -> JSONObject().put("action", "clear_scene")
        Connect -> JSONObject().put("action", "connect")
        Disconnect -> JSONObject().put("action", "disconnect")
        is SetVolume -> JSONObject().put("action", "set_volume").put("level", level)
    }

    companion object {
        /** Null for anything unknown or malformed; the host answers that with an error and does nothing. */
        fun parse(json: String?): PluginAction? = runCatching {
            val o = JSONObject(json ?: return null)
            when (o.getString("action")) {
                "set_noise_mode" -> SetNoiseMode(o.getString("mode"))
                "cycle_noise_mode" -> CycleNoiseMode
                "set_toggle" -> SetToggle(o.getString("id"), o.getBoolean("on"))
                "apply_scene" -> ApplyScene(o.getString("id"))
                "clear_scene" -> ClearScene
                "connect" -> Connect
                "disconnect" -> Disconnect
                "set_volume" -> SetVolume(o.getInt("level"))
                else -> null
            }
        }.getOrNull()
    }
}

/** The answer to [IHushHost.perform]. */
data class PluginResult(val ok: Boolean, val error: String? = null) {
    fun toJson(): String = JSONObject().put("ok", ok).apply { error?.let { put("error", it) } }.toString()

    companion object {
        val OK = PluginResult(true)
        fun parse(json: String?): PluginResult = runCatching {
            val o = JSONObject(json ?: return PluginResult(false, "no answer"))
            PluginResult(o.optBoolean("ok"), if (o.has("error")) o.getString("error") else null)
        }.getOrDefault(PluginResult(false, "unreadable answer"))
    }
}
