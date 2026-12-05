package com.occaecat.hush.features

import android.content.Context
import com.occaecat.hush.backup.AppBackup
import com.occaecat.hush.Phase
import com.occaecat.hush.HeadphonesController
import com.occaecat.hush.HeadphonesState
import com.occaecat.hush.assistant.Assistant
import com.occaecat.hush.assistant.Assistants
import com.occaecat.hush.mdr.AmbientMode
import com.occaecat.hush.mdr.SpeakToChatDetail
import org.json.JSONArray
import org.json.JSONObject

/**
 * Sony's parts of Hush's backup (Settings → Backup, [AppBackup]): the touch-and-hold choice and the sleep timer's
 * power-off switch under "prefs", and a snapshot of the connected headset's own settings under "headset". Restoring
 * writes the headset settings that don't force a reconnect, and only to a headset that is connected.
 */
object Backup {
    fun register(context: Context) {
        val app = context.applicationContext
        AppBackup.register(object : AppBackup.Section {
            override val key = "prefs"
            override fun export() = JSONObject()
                .put("holdAction", Assistants.current(app).name)
                .put("sleepPowerOff", SleepTimer.powerOffWhenDone(app))
            override fun restore(o: JSONObject) {
                o.optString("holdAction").takeIf { it.isNotEmpty() }?.let { runCatching { Assistant.valueOf(it) }.getOrNull() }
                    ?.let { Assistants.set(app, it) }
                if (o.has("sleepPowerOff")) SleepTimer.setPowerOffWhenDone(app, o.getBoolean("sleepPowerOff"))
            }
        })
        AppBackup.register(object : AppBackup.Section {
            override val key = "headset"
            override fun export() = HeadphonesController.get(app).state.value.takeIf { it.phase == Phase.CONNECTED }?.let(::headsetSnapshot)
            override fun restore(o: JSONObject) {
                val c = HeadphonesController.get(app)
                if (c.state.value.phase == Phase.CONNECTED) applyHeadset(c, o)
            }
        })
    }

    private fun headsetSnapshot(s: HeadphonesState) = JSONObject().apply {
        s.ncAsm?.let { put("nc", JSONObject().put("mode", it.mode.name).put("level", it.ambientLevel).put("voice", it.voiceFocus)) }
        s.eq?.let { put("eq", JSONObject().put("preset", it.presetId).put("bands", JSONArray(it.bands))) }
        s.speakToChat?.let { put("stc", it) }
        s.speakToChatDetail?.let { put("stcDetail", JSONObject().put("sensitivity", it.sensitivity).put("voice", it.voiceFocus).put("out", it.modeOutTime)) }
        s.pauseWhenRemoved?.let { put("pauseWhenRemoved", it) }
        s.autoPowerOff?.let { put("autoPowerOff", it.first) }
        s.dseeAuto?.let { put("dsee", it) }
        s.voiceGuidance?.let { put("voiceGuidance", it) }
        // General settings except multipoint (that one restarts the Bluetooth link).
        val gs = JSONObject()
        s.generalValues.forEach { (id, on) ->
            if (s.generalSettings[id]?.title != "MULTIPOINT_SETTING") gs.put(s.generalSettings[id]?.title ?: id.toString(), on)
        }
        if (gs.length() > 0) put("general", gs)
        s.customButton?.let { put("customButton", it) } // recorded, not restored automatically (reconnects)
    }

    private fun applyHeadset(c: HeadphonesController, h: JSONObject) {
        h.optJSONObject("nc")?.let { nc ->
            runCatching { AmbientMode.valueOf(nc.getString("mode")) }.getOrNull()?.let { mode ->
                c.setNoiseControl(mode, nc.optInt("level", 10), nc.optBoolean("voice"))
            }
        }
        h.optJSONObject("eq")?.let { eq ->
            val id = eq.getInt("preset")
            val bands = eq.optJSONArray("bands")?.let { a -> List(a.length()) { a.getInt(it) } }.orEmpty()
            if (id in HeadphonesController.WRITABLE_PRESETS && bands.isNotEmpty()) c.writeEqPreset(id, bands) else c.selectEqPreset(id)
        }
        if (h.has("stc")) c.setSpeakToChat(h.getBoolean("stc"))
        h.optJSONObject("stcDetail")?.let { c.setSpeakToChatDetail(SpeakToChatDetail(it.getInt("sensitivity"), it.getBoolean("voice"), it.getInt("out"))) }
        if (h.has("pauseWhenRemoved")) c.setPauseWhenRemoved(h.getBoolean("pauseWhenRemoved"))
        if (h.has("autoPowerOff")) c.setAutoPowerOff(h.getInt("autoPowerOff"))
        if (h.has("dsee")) c.setDsee(h.getBoolean("dsee"))
        if (h.has("voiceGuidance")) c.setVoiceGuidance(h.getBoolean("voiceGuidance"))
        h.optJSONObject("general")?.let { g ->
            val settings = c.state.value.generalSettings
            g.keys().forEach { key ->
                val id = settings.values.firstOrNull { it.title == key }?.id ?: key.toIntOrNull()
                if (id != null && settings[id]?.title != "MULTIPOINT_SETTING") c.setGeneralSetting(id, g.getBoolean(key))
            }
        }
    }
}
