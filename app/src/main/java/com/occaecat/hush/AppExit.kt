package com.occaecat.hush

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import com.occaecat.hush.settings.AppSettings

/**
 * "Close the app completely": every brand lets go of its control channel, Hush's services and notifications stop and
 * the process ends, so another controlling app (the maker's own, a laptop client) can take the headphones. Hush then
 * stays away, even when the headphones reconnect or the phone restarts, until the user opens it again or asks a
 * widget, the tile or the watch to connect.
 */
object AppExit {
    private const val TAG = "AppExit"
    /** Long enough for the sockets to close and the services to leave the foreground. */
    private const val LINGER_MS = 600L

    /** What closing does besides ending the process; split out so it can be checked without killing a test. */
    fun release(context: Context) {
        AppSettings.setClosed(true)
        runCatching { com.occaecat.hush.plugins.PluginHost.stop() }
        DeviceModules.all.forEach { m -> runCatching { m.release() }.onFailure { Log.w(TAG, "${m.id} did not release", it) } }
        runCatching { context.stopService(Intent(context, com.occaecat.hush.wired.PhoneEqService::class.java)) }
        runCatching { context.getSystemService(NotificationManager::class.java).cancelAll() }
    }

    fun closeCompletely(activity: Activity) {
        release(activity.applicationContext)
        activity.finishAndRemoveTask()
        Handler(Looper.getMainLooper()).postDelayed({ Process.killProcess(Process.myPid()) }, LINGER_MS)
    }

    /** The user is back (the app opened, a widget or the tile asked to connect): the background may work again. */
    fun reopened() {
        if (!AppSettings.closed) return
        AppSettings.setClosed(false)
        runCatching { com.occaecat.hush.plugins.PluginHost.refresh() }
    }
}
