package com.occaecat.hush.plugin.coloros

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.os.Process
import android.util.Log
import com.occaecat.hush.plugin.PluginAction

/**
 * Data source of the ColorOS "My devices" card (see [DeviceCard]). It holds no headphone session: what it shows is
 * the snapshot Hush sent the plugin ([CardState]), and what the card asks for goes back to Hush as plugin actions.
 *
 * Besides `query`, My Devices calls into the provider (core/connect/AppDeviceService): `connect`, `disconnect`,
 * `delete_device`, `card_show` / `card_hide`, each with a `callBinder` that expects a
 * `com.heytap.deviceinfo.DeviceAppCallbackInterface` reply; result_code 100 means success.
 */
class DeviceCardProvider : ContentProvider() {

    override fun onCreate() = true

    private fun labels() = context!!.let { c ->
        mapOf(
            DeviceCard.KIND_CANCELLING to c.getString(R.string.mode_cancelling),
            DeviceCard.KIND_AMBIENT to c.getString(R.string.mode_ambient),
            DeviceCard.KIND_OFF to c.getString(R.string.mode_off),
        )
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        requireHost()
        val columns = projection ?: COLUMNS
        val cursor = MatrixCursor(columns, 1)
        cursor.setNotificationUri(context!!.contentResolver, DeviceCard.URI)
        CardState.load(context!!)
        val snapshot = CardState.snapshot ?: return cursor
        // Without the address there is no card id; a non-Bluetooth device (wired, USB) gets no card.
        val address = snapshot.address ?: return cursor
        if (CardState.hidden(context!!)) return cursor
        val id = DeviceCard.deviceId(address)
        if (selection != null && selectionArgs?.firstOrNull() !in setOf(id, address, DeviceCard.AUTHORITY)) return cursor
        cursor.addRow(columns.map {
            when (it) {
                "device_id" -> id
                "device_mac" -> address
                "device_data" -> DeviceCard.deviceData(snapshot, CardState.revision, labels()).toString()
                "authority" -> DeviceCard.AUTHORITY
                else -> null
            }
        })
        return cursor
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        requireHost()
        CardState.load(context!!)
        if (method == DeviceCard.METHOD_STATE) return stateBundle()
        Log.i(TAG, "call $method arg=$arg")
        val callback = extras?.getBinder("callBinder")
        val ok = when (method) {
            "connect" -> {
                CardState.setHidden(context!!, false)
                ColorOsPlugin.perform(context!!, PluginAction.Connect).ok
            }
            "disconnect" -> ColorOsPlugin.perform(context!!, PluginAction.Disconnect).ok
            // Removing the card in My Devices only hides it; connecting from the card or a new device brings it back.
            "delete_device" -> { CardState.setHidden(context!!, true); true }
            DeviceCard.METHOD_MODE -> {
                val kind = extras?.getString("extra").orEmpty()
                val mode = CardState.snapshot?.let { DeviceCard.modeFor(it, kind) }
                mode != null && ColorOsPlugin.perform(context!!, PluginAction.SetNoiseMode(mode)).ok
            }
            else -> true // card_show, card_hide, call: nothing to do
        }
        callback?.let { reply(it, ok) }
        return Bundle().apply { putBoolean("result", ok) }
    }

    private fun stateBundle(): Bundle {
        val s = CardState.snapshot
        return Bundle().apply {
            putString("address", s?.address)
            putBoolean("connected", s?.connected == true)
            putString("mode", s?.let(DeviceCard::kind))
            s?.battery?.let { putInt("battery", it) }
        }
    }

    private fun reply(binder: IBinder, ok: Boolean) {
        val data = Parcel.obtain()
        val out = Parcel.obtain()
        try {
            data.writeInterfaceToken(CALLBACK_DESCRIPTOR)
            data.writeInt(CALLBACK_RESULT)
            data.writeInt(1)
            Bundle().apply {
                putInt("result_code", if (ok) 100 else 1)
                putString("result_msg", if (ok) "ok" else "failed")
            }.writeToParcel(data, 0)
            binder.transact(1, data, out, 0)
            out.readException()
        } catch (e: Exception) {
            Log.w(TAG, "callback failed", e)
        } finally {
            out.recycle()
            data.recycle()
        }
    }

    private fun requireHost() {
        val uid = Binder.getCallingUid()
        if (uid == Process.myUid() || uid == 0 || uid == Process.SHELL_UID) return
        val pm = context!!.packageManager
        // The name alone isn't enough: off ColorOS any app could take it. The real hosts are on the system image.
        val host = pm.getPackagesForUid(uid).orEmpty().any { p ->
            p in HOSTS && runCatching { pm.getApplicationInfo(p, 0).flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0 }.getOrDefault(false)
        }
        if (!host) throw SecurityException("Not a ColorOS host")
    }

    override fun getType(uri: Uri) = "vnd.android.cursor.dir/vnd.${DeviceCard.AUTHORITY}.device_info"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    companion object {
        private const val TAG = "HushCard"
        /** My Devices (card + taps) and Bluetooth settings (device page switches). */
        private val HOSTS = setOf("com.heytap.mydevices", "com.oplus.wirelesssettings")
        private const val CALLBACK_DESCRIPTOR = "com.heytap.deviceinfo.DeviceAppCallbackInterface"
        private const val CALLBACK_RESULT = 196611
        private val COLUMNS = arrayOf("device_id", "device_mac", "device_data", "authority")
    }
}
