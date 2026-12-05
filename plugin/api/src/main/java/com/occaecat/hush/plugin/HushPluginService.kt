package com.occaecat.hush.plugin

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.util.Log

/**
 * The service a plugin extends. Hush binds it while the plugin is switched on; [onEvent] delivers what happens to
 * the current device and [perform] asks Hush to do something. Calls arrive on binder threads.
 */
abstract class HushPluginService : Service() {
    @Volatile private var host: IHushHost? = null
    @Volatile var granted: Set<PluginPermission> = emptySet()
        private set

    /** True between [onAttached] and [onDetached]. */
    val attached: Boolean get() = host != null

    /** Hush is here. [snapshot] is the current device, null when there is none (or state isn't readable). */
    open fun onAttached(snapshot: PluginSnapshot?) {}

    /** [type] is one of [PluginEvent]; [snapshot] is the state after it, null when there is no device now. */
    open fun onEvent(type: String, snapshot: PluginSnapshot?) {}

    open fun onDetached() {}

    /** The current device, or null (no device, not attached, or no "read_state"). */
    fun state(): PluginSnapshot? = runCatching { PluginSnapshot.parse(host?.state()) }.getOrNull()

    /** Asks Hush to run [action]; fails without throwing when Hush is gone or refuses. */
    fun perform(action: PluginAction): PluginResult {
        val h = host ?: return PluginResult(false, "Hush is not attached")
        return runCatching { PluginResult.parse(h.perform(action.toJson().toString())) }
            .getOrElse { PluginResult(false, it.message ?: "Hush did not answer") }
    }

    private val binder = object : IHushPlugin.Stub() {
        override fun onAttach(h: IHushHost, hostApiVersion: Int, grantedPermissions: Array<String>) {
            if (!fromHush()) return
            granted = grantedPermissions.mapNotNull(PluginPermission::of).toSet()
            host = h
            runCatching { onAttached(PluginSnapshot.parse(h.state())) }.onFailure { Log.w(TAG, "onAttached failed", it) }
        }

        override fun onEvent(type: String, snapshot: String?) {
            if (!fromHush()) return
            runCatching { this@HushPluginService.onEvent(type, PluginSnapshot.parse(snapshot)) }.onFailure { Log.w(TAG, "onEvent failed", it) }
        }

        override fun onDetach() {
            if (!fromHush()) return
            host = null
            runCatching { onDetached() }
        }
    }

    /** The bind permission already keeps strangers out; this also holds when a build forgot to declare it. */
    private fun fromHush(): Boolean {
        val uid = Binder.getCallingUid()
        return uid == android.os.Process.myUid() || packageManager.getPackagesForUid(uid).orEmpty().contains(HushPlugins.HUSH_PACKAGE)
    }

    override fun onBind(intent: Intent?): IBinder? = if (intent?.action == HushPlugins.ACTION_PLUGIN) binder else null

    override fun onUnbind(intent: Intent?): Boolean {
        if (host != null) { host = null; runCatching { onDetached() } }
        return false
    }

    private companion object { const val TAG = "HushPlugin" }
}
