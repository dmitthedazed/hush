package com.occaecat.hush

import com.occaecat.hush.sony.R

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.IBinder
import android.util.Log
import com.occaecat.hush.mdr.AmbientMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps the process (and so the MDR session in [HeadphonesController]) alive while the headset is in use, with
 * a quiet notification that shows battery and switches the noise mode.
 */
class HushService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val controller by lazy { HeadphonesController.get(this) }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        // A plain silent notification for the controls; Fluid Cloud capsules are separate events (LiveAlerts).
        nm.deleteNotificationChannel("connection")
        nm.deleteNotificationChannel("headphones")
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Headphone controls", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        try {
            startForeground(ID, build(CardSnapshot(controller.state.value)), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } catch (e: SecurityException) {
            // connectedDevice needs BLUETOOTH_CONNECT granted.
            stopSelf()
            return
        } catch (e: IllegalStateException) {
            // Restarted in the background (START_STICKY after the process died) without a start exemption.
            Log.w(TAG, "could not enter the foreground", e)
            stopSelf()
            return
        }
        scope.launch {
            controller.state.map(::CardSnapshot).distinctUntilChanged().collect { nm.notify(ID, build(it)) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra(EXTRA_MODE)?.let { name ->
            runCatching { AmbientMode.valueOf(name) }.getOrNull()?.let(controller::setAmbientMode)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun build(s: CardSnapshot): Notification {
        val open = PendingIntent.getActivity(
            this, 0, com.occaecat.hush.devices.appIntent(this),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val status = when {
            s.connecting -> "Connecting…"
            !s.connected -> "Disconnected"
            else -> listOfNotNull(
                s.battery?.let { "$it%" + if (s.charging) " · charging" else "" },
                s.mode?.let(::modeLabel),
            ).joinToString(" · ")
        }
        val panel = PendingIntent.getActivity(
            this, 10, Intent(this, DeviceCardPanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(com.occaecat.hush.ui.R.drawable.ic_stat_headphones)
            .setLargeIcon(com.occaecat.hush.ui.notificationIcon(this))
            .setContentTitle(s.name ?: "Headphones")
            .setContentText(status)
            .setStyle(Notification.BigTextStyle().bigText(status))
            .setContentIntent(if (s.connected) panel else open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_STATUS)
        if (s.connected) {
            for (mode in AmbientMode.entries) {
                val pi = PendingIntent.getService(
                    this, mode.ordinal + 1,
                    Intent(this, HushService::class.java).putExtra(EXTRA_MODE, mode.name),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                // Short labels: the Fluid Cloud card gives each button about a third of its width.
                val label = when (mode) {
                    AmbientMode.NOISE_CANCELLING -> "NC"
                    AmbientMode.AMBIENT -> "Ambient"
                    AmbientMode.OFF -> "Off"
                }
                builder.addAction(Notification.Action.Builder(null, label, pi).build())
            }
        }
        return builder.build()
    }

    companion object {
        private const val TAG = "HushService"
        private const val CHANNEL = "controls"
        private const val ID = 1
        private const val EXTRA_MODE = "mode"

        fun modeLabel(mode: AmbientMode) = when (mode) {
            AmbientMode.NOISE_CANCELLING -> "Noise cancelling"
            AmbientMode.AMBIENT -> "Ambient"
            AmbientMode.OFF -> "Off"
        }

        fun start(context: Context) {
            // Without the permission the service could not enter the foreground, and a started foreground service
            // that never does takes the process down.
            if (context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
            try {
                context.startForegroundService(Intent(context, HushService::class.java))
            } catch (e: ForegroundServiceStartNotAllowedException) {
                // Started from the background without an exemption; the session still runs while the process lives.
                Log.w(TAG, "foreground service not allowed now", e)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "service start failed", e)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, HushService::class.java))
        }
    }
}
