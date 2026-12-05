package com.occaecat.hush.plugin.coloros

import android.net.Uri
import com.occaecat.hush.plugin.PluginSnapshot
import org.json.JSONArray
import org.json.JSONObject

/**
 * ColorOS "My devices" card, served by [DeviceCardProvider] from the snapshot Hush sends the plugin.
 *
 * My Devices (com.heytap.mydevices 17.4.10) finds third-party device apps through a content provider with the
 * `oplus.devicecards.action.DEVICE_INFO` intent filter, queries `device_info_table_new`, and parses the
 * `device_data` column with Gson into `com.oplus.mydevices.domain.entities.compat.DeviceModel`. Only packages in
 * its built-in allowlist are read; the Xposed hook ([com.occaecat.hush.plugin.coloros.xposed.HushModule]) adds
 * this plugin.
 */
object DeviceCard {
    const val AUTHORITY = "com.occaecat.hush.plugin.coloros.devicecard"
    const val TABLE = "device_info_table_new"
    val URI: Uri by lazy { Uri.parse("content://$AUTHORITY/$TABLE") }

    /** Provider `call` method behind the card's mode shortcuts; `extra` is a noise kind. */
    const val METHOD_MODE = "hush_mode"

    /** Provider `call` returning connected / mode (a noise kind) / battery / address, for the Bluetooth settings hook. */
    const val METHOD_STATE = "hush_state"

    /** Noise kinds of the plugin API ([PluginSnapshot.NoiseMode.kind]); what the card and the switches speak. */
    const val KIND_CANCELLING = "cancelling"
    const val KIND_AMBIENT = "ambient"
    const val KIND_OFF = "off"

    private const val ICON = "android.resource://com.occaecat.hush.plugin.coloros/drawable/card_headphones"

    /**
     * Same id My Devices gives the headset's own Bluetooth card (md5 of the upper-case MAC,
     * OplusBluetoothAdapterWrapper), so the hook can mark it linked and the Bluetooth card steps aside.
     */
    fun deviceId(address: String): String =
        java.security.MessageDigest.getInstance("MD5").digest(address.uppercase().toByteArray())
            .joinToString("") { "%02x".format(it) }

    /** Id used by Hush 0.2.0 builds, removed from My Devices by the hook. */
    fun legacyDeviceId(address: String) = "hush_" + address.replace(":", "").lowercase()

    /** The active mode's kind, or null. */
    fun kind(s: PluginSnapshot): String? = s.noiseModes.firstOrNull { it.id == s.noiseMode }?.kind

    /** The mode a kind stands for on this device; null when it has none of that kind. */
    fun modeFor(s: PluginSnapshot, kind: String): String? = s.noiseModes.firstOrNull { it.kind == kind }?.id

    /** [labels]: kind → button text. Only modes the device has get a button. */
    fun deviceData(s: PluginSnapshot, revision: Long, labels: Map<String, String>, now: Long = System.currentTimeMillis()): JSONObject {
        val address = s.address.orEmpty()
        val state = if (s.connected) "CONNECTED" else "DISCONNECTED"
        val batteries = JSONArray()
        val levels = JSONArray()
        s.battery?.takeIf { it in 0..100 }?.let {
            batteries.put(JSONObject().put("batteryType", "SINGLE").put("value", it).put("charge", s.charging))
            levels.put(it)
        }
        return JSONObject()
            .put("mDeviceId", deviceId(address))
            .put("mDeviceName", s.name)
            .put("mMacAddress", address)
            // HEADSET makes My Devices drop mDeviceIcon and use the picture below.
            .put("mDeviceType", "HEADSET")
            .put("iconUrl", ICON)
            .put("mIconUrl", ICON)
            .put("mBatteryInfoList", batteries)
            .put("mBatteryList", levels)
            .put("connection", JSONObject()
                .put("connectState", state)
                .put("coordinationState", "DEFAULT")
                .put("lastConnectTime", if (s.connected) now else 0)
                .put("lastDisconnectTime", if (s.connected) 0 else now))
            .put("mConnectState", state)
            .put("mAuthority", AUTHORITY)
            .put("isActive", s.connected)
            .put("cardStyle", 1)
            .put("timestamp", now)
            .put("versionCode", 1L)
            .put("feature", 0)
            .put("linkageVersion", 0)
            .put("autoSwitch", false)
            .put("shortcuts", if (s.connected) shortcuts(s, labels) else JSONArray())
            .put("revision", revision)
    }

    /**
     * Card buttons. componentType 2 (provider) makes My Devices call `call(content://AUTHORITY, method, …)` with
     * `extra` in the bundle (remotecards/utils/CardsUtils.b); type 1 would need a signature-only permission.
     */
    private fun shortcuts(s: PluginSnapshot, labels: Map<String, String>): JSONArray {
        val out = JSONArray()
        val current = kind(s)
        for (kind in listOf(KIND_CANCELLING, KIND_AMBIENT, KIND_OFF)) {
            if (modeFor(s, kind) == null) continue
            val extra = JSONObject().put("authority", AUTHORITY).put("method", METHOD_MODE).put("extra", kind)
            out.put(JSONObject()
                .put("shortcutId", "hush_mode_$kind")
                .put("shortcutName", labels[kind] ?: kind)
                .put("action", "")
                .put("links", "")
                .put("componentType", 2)
                .put("componentExtra", extra.toString())
                .put("style", 0)
                .put("state", if (kind == current) 1 else 0))
        }
        return out
    }
}
