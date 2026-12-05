package com.occaecat.hush.backup

import com.occaecat.hush.devices.DeviceRegistry
import com.occaecat.hush.devices.EqLibrary
import com.occaecat.hush.features.Insights
import com.occaecat.hush.scenes.SceneStore
import com.occaecat.hush.settings.AppSettings
import org.json.JSONObject

/**
 * Everything Hush itself keeps, for every brand, as one JSON document: the app settings, the device list, the EQ
 * library, scenes and automation, and optionally the insights history. A brand may write the same format with its
 * own section on top (Sony adds a snapshot of the headset's settings under "headset"), so either reads the other's.
 * Nothing in it identifies the phone; Bluetooth addresses of the added devices are in it, so the file is the user's
 * to keep.
 */
object AppBackup {
    const val FORMAT = "hush-backup"
    const val VERSION = 2

    /**
     * A module's own part of the file, under [key]: what only that module knows how to read and put back (Sony's
     * snapshot of the headset's settings, its touch-and-hold choice). There is one backup, in Settings; a brand
     * adds to it here instead of drawing a backup page of its own.
     */
    interface Section {
        val key: String
        /** Null or empty leaves the section out (nothing connected, nothing to say). */
        fun export(): JSONObject?
        fun restore(o: JSONObject)
    }

    private val sections = java.util.concurrent.CopyOnWriteArrayList<Section>()

    fun register(section: Section) {
        sections.removeAll { it.key == section.key }
        sections += section
    }

    data class Summary(
        val created: Long,
        val version: Int,
        val devices: Int,
        val eqCurves: Int,
        val scenes: Int,
        val hasSettings: Boolean,
        val hasInsights: Boolean,
        /** The file carries a headset's own settings, which go back to the headphones if they are connected. */
        val hasHeadset: Boolean = false,
    )

    /** Which parts of a backup to bring back. */
    data class Parts(val settings: Boolean = true, val devices: Boolean = true, val sound: Boolean = true, val insights: Boolean = false, val extras: Boolean = true)

    fun export(includeInsights: Boolean, now: Long = System.currentTimeMillis()): JSONObject {
        val o = JSONObject()
            .put("format", FORMAT).put("version", VERSION).put("created", now)
            .put("settings", AppSettings.encode(AppSettings.values.value))
            .put("devices", DeviceRegistry.exportJson())
            .put("scenes", SceneStore.exportJson())
            .put("eqLibrary", EqLibrary.exportJson())
        if (includeInsights) o.put("insights", Insights.exportJson()).put("activity", com.occaecat.hush.features.ActivityLog.exportJson())
        sections.forEach { s -> s.export()?.takeIf { it.length() > 0 }?.let { o.put(s.key, it) } }
        return o
    }

    /** Throws [IllegalArgumentException] for anything that isn't a Hush backup or comes from a newer format. */
    fun parse(text: String): JSONObject {
        val o = runCatching { JSONObject(text) }.getOrElse { throw IllegalArgumentException("Not a Hush backup") }
        require(o.optString("format") == FORMAT) { "Not a Hush backup" }
        require(o.optInt("version", 1) <= VERSION) { "This backup was made by a newer Hush" }
        return o
    }

    fun summary(o: JSONObject): Summary {
        val scenes = o.optJSONObject("scenes")?.optJSONObject("devices")?.let { d ->
            d.keys().asSequence().sumOf { d.getJSONObject(it).optJSONArray("scenes")?.length() ?: 0 }
        } ?: 0
        return Summary(
            created = o.optLong("created"),
            version = o.optInt("version", 1),
            devices = o.optJSONObject("devices")?.optJSONArray("devices")?.length() ?: 0,
            eqCurves = o.optJSONObject("eqLibrary")?.optJSONArray("curves")?.length() ?: 0,
            scenes = scenes,
            hasSettings = o.has("settings"),
            hasInsights = o.has("insights"),
            hasHeadset = (o.optJSONObject("headset")?.length() ?: 0) > 0,
        )
    }

    /** Brings back the chosen [parts]; a part the file doesn't have is skipped. "Closed" is never restored. */
    fun restore(o: JSONObject, parts: Parts = Parts()) {
        if (parts.settings) o.optJSONObject("settings")?.let { s -> AppSettings.update { AppSettings.decode(s) } }
        if (parts.devices) o.optJSONObject("devices")?.let(DeviceRegistry::importJson)
        if (parts.sound) {
            o.optJSONObject("eqLibrary")?.let(EqLibrary::importJson)
            // Version 1 files from before 0.18 held one headset's scenes, under "sound".
            o.optJSONObject("scenes")?.let(SceneStore::importJson) ?: o.optJSONObject("sound")?.let(SceneStore::importLegacy)
        }
        if (parts.insights) {
            o.optJSONObject("insights")?.let(Insights::importJson)
            o.optJSONObject("activity")?.let(com.occaecat.hush.features.ActivityLog::importJson)
        }
        if (parts.extras) sections.forEach { s -> o.optJSONObject(s.key)?.let(s::restore) }
    }
}
