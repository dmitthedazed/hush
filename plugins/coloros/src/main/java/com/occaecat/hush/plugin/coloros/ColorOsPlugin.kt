package com.occaecat.hush.plugin.coloros

import android.content.Context
import android.content.Intent
import android.util.Log
import com.occaecat.hush.plugin.HushPluginService
import com.occaecat.hush.plugin.HushPlugins
import com.occaecat.hush.plugin.PluginAction
import com.occaecat.hush.plugin.PluginEvent
import com.occaecat.hush.plugin.PluginResult
import com.occaecat.hush.plugin.PluginSnapshot
import com.occaecat.hush.plugin.coloros.xposed.ConnectPopup
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The plugin side of the ColorOS integration. Hush binds this service while the plugin is switched on; it keeps the
 * latest snapshot for the card provider, tells My Devices when it changes, asks for the quick connect card when the
 * controls come up, and carries the card's buttons back to Hush as plugin actions.
 *
 * It needs: read_state (the card), device_identity (the card's id is derived from the Bluetooth address, so the
 * system's own Bluetooth card for the same headset steps aside), set_noise (the mode buttons) and connection
 * (the card's connect / disconnect).
 */
class ColorOsPlugin : HushPluginService() {
    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onAttached(snapshot: PluginSnapshot?) {
        CardState.update(this, snapshot)
        attachedLatch.countDown()
    }

    override fun onEvent(type: String, snapshot: PluginSnapshot?) {
        CardState.update(this, snapshot)
        if (type == PluginEvent.CONNECTED && snapshot != null) showConnectCard(snapshot)
    }

    override fun onDetached() {
        // Hush let go: the card stays, as disconnected, until Hush is back.
        CardState.update(this, CardState.snapshot?.copy(connected = false, connecting = false))
        attachedLatch = CountDownLatch(1)
    }

    /** ColorOS quick device connect card, shown by the hook in com.heytap.accessory. */
    private fun showConnectCard(s: PluginSnapshot) {
        runCatching {
            sendBroadcast(
                Intent(ConnectPopup.ACTION_SHOW)
                    .setPackage("com.heytap.accessory")
                    .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                    .putExtra(ConnectPopup.EXTRA_TITLE, s.name)
                    .putExtra(ConnectPopup.EXTRA_STATUS, s.battery?.let { getString(R.string.status_battery, it) } ?: getString(R.string.status_connected)),
            )
        }.onFailure { Log.w(TAG, "connect card not requested", it) }
    }

    companion object {
        private const val TAG = "HushColorOs"
        @Volatile private var instance: ColorOsPlugin? = null
        @Volatile private var attachedLatch = CountDownLatch(1)

        /**
         * Runs [action] through Hush. When this process was started by My Devices and Hush hasn't bound it yet, asks
         * Hush to (an empty explicit broadcast) and waits briefly. Never on the main thread.
         */
        fun perform(context: Context, action: PluginAction): PluginResult {
            if (instance?.attached != true) {
                val latch = attachedLatch
                runCatching { context.sendBroadcast(Intent(HushPlugins.ACTION_WAKE).setPackage(HushPlugins.HUSH_PACKAGE)) }
                latch.await(3, TimeUnit.SECONDS)
            }
            return instance?.takeIf { it.attached }?.perform(action) ?: PluginResult(false, "Hush is not running or the plugin is switched off")
        }
    }
}

/** The last snapshot Hush sent, kept across process restarts so a cold query still draws the card. */
object CardState {
    private const val PREFS = "card"
    const val PREF_HIDDEN = "hidden"

    @Volatile var snapshot: PluginSnapshot? = null
        private set

    /** Bumped on every change so the hook can tell an update from a no-op refresh. */
    @Volatile var revision = 0L
        private set

    @Volatile private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // What was saved is history: Hush isn't attached yet, so nothing is connected as far as the card knows.
        snapshot = PluginSnapshot.parse(p.getString("snapshot", null))?.copy(connected = false, connecting = false)
        revision = p.getLong("revision", 0L)
    }

    fun update(context: Context, next: PluginSnapshot?) {
        load(context)
        // "No device" keeps the last card (disconnected); the user removes it in My Devices or in Hush.
        val now = next ?: snapshot?.copy(connected = false, connecting = false)
        if (now == snapshot) return
        snapshot = now
        revision++
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("snapshot", now?.toJson()?.toString()).putLong("revision", revision).apply()
        runCatching { context.contentResolver.notifyChange(DeviceCard.URI, null) }
    }

    fun hidden(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(PREF_HIDDEN, false)

    fun setHidden(context: Context, hidden: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(PREF_HIDDEN, hidden).apply()
        runCatching { context.contentResolver.notifyChange(DeviceCard.URI, null) }
    }
}
