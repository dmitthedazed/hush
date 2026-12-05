package com.occaecat.hush.plugin

import org.json.JSONArray
import org.json.JSONObject

/**
 * The current device as a plugin sees it: capabilities, never a brand's opcodes. Travels as JSON so a plugin built
 * against an older API ignores fields it doesn't know.
 */
data class PluginSnapshot(
    /** Hush's key for the device; stable while it stays added. */
    val key: String,
    val name: String,
    val model: String? = null,
    /** "bluetooth", "usb" or "wired". */
    val transport: String = "bluetooth",
    /** Only with [PluginPermission.DEVICE_IDENTITY]. */
    val address: String? = null,
    val connected: Boolean = false,
    val connecting: Boolean = false,
    val batteries: List<Battery> = emptyList(),
    /** The noise modes it can switch between; empty when it has no noise control. */
    val noiseModes: List<NoiseMode> = emptyList(),
    /** Id of the active one of [noiseModes]; null while unknown. */
    val noiseMode: String? = null,
    val toggles: List<Toggle> = emptyList(),
    val scenes: List<Scene> = emptyList(),
    /** Id of the scene that is on; null for none. */
    val scene: String? = null,
    val volume: Int? = null,
    val volumeSteps: Int = 0,
) {
    data class Battery(val part: String, val level: Int, val charging: Boolean)
    /** [kind]: "cancelling", "ambient", "adaptive" or "off". */
    data class NoiseMode(val id: String, val title: String, val kind: String)
    data class Toggle(val id: String, val title: String, val on: Boolean, val enabled: Boolean = true)
    data class Scene(val id: String, val name: String)

    /** The level that says how long listening lasts: the lowest that isn't the case. */
    val battery: Int? get() = batteries.filter { it.part != "case" }.minOfOrNull { it.level }
    val charging: Boolean get() = batteries.any { it.part != "case" && it.charging }

    fun toJson(): JSONObject = JSONObject()
        .put("key", key).put("name", name).put("model", model ?: JSONObject.NULL).put("transport", transport)
        .put("address", address ?: JSONObject.NULL)
        .put("connected", connected).put("connecting", connecting)
        .put("batteries", JSONArray(batteries.map { JSONObject().put("part", it.part).put("level", it.level).put("charging", it.charging) }))
        .put("noiseModes", JSONArray(noiseModes.map { JSONObject().put("id", it.id).put("title", it.title).put("kind", it.kind) }))
        .put("noiseMode", noiseMode ?: JSONObject.NULL)
        .put("toggles", JSONArray(toggles.map { JSONObject().put("id", it.id).put("title", it.title).put("on", it.on).put("enabled", it.enabled) }))
        .put("scenes", JSONArray(scenes.map { JSONObject().put("id", it.id).put("name", it.name) }))
        .put("scene", scene ?: JSONObject.NULL)
        .put("volume", volume ?: JSONObject.NULL).put("volumeSteps", volumeSteps)

    companion object {
        /** Null for anything that isn't a snapshot (including the JSON null a host sends for "no device"). */
        fun parse(json: String?): PluginSnapshot? = runCatching {
            if (json.isNullOrEmpty() || json == "null") return null
            val o = JSONObject(json)
            PluginSnapshot(
                key = o.getString("key"), name = o.getString("name"), model = o.str("model"),
                transport = o.optString("transport", "bluetooth"), address = o.str("address"),
                connected = o.optBoolean("connected"), connecting = o.optBoolean("connecting"),
                batteries = o.objects("batteries").map { Battery(it.getString("part"), it.getInt("level"), it.optBoolean("charging")) },
                noiseModes = o.objects("noiseModes").map { NoiseMode(it.getString("id"), it.optString("title"), it.optString("kind", "off")) },
                noiseMode = o.str("noiseMode"),
                toggles = o.objects("toggles").map { Toggle(it.getString("id"), it.optString("title"), it.optBoolean("on"), it.optBoolean("enabled", true)) },
                scenes = o.objects("scenes").map { Scene(it.getString("id"), it.optString("name")) },
                scene = o.str("scene"),
                volume = if (o.isNull("volume")) null else o.optInt("volume"), volumeSteps = o.optInt("volumeSteps"),
            )
        }.getOrNull()

        private fun JSONObject.str(k: String): String? = if (!has(k) || isNull(k)) null else getString(k)
        private fun JSONObject.objects(k: String): List<JSONObject> = optJSONArray(k)?.let { a -> List(a.length()) { a.getJSONObject(it) } }.orEmpty()
    }
}
