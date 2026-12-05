package com.occaecat.hush.plugins

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import com.occaecat.hush.plugin.HushPlugins
import com.occaecat.hush.plugin.IHushHost
import com.occaecat.hush.plugin.IHushPlugin
import com.occaecat.hush.plugin.PluginPermission
import com.occaecat.hush.plugin.PluginResult
import com.occaecat.hush.plugin.PluginSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** A plugin APK found on the phone, with what the user decided about it. */
data class PluginInfo(
    val packageName: String,
    val service: String,
    val label: String,
    val description: String?,
    val version: String?,
    /** The lowest plugin API it needs. */
    val api: Int,
    /** What its manifest asks for. */
    val requested: Set<PluginPermission>,
    /** Ids it asks for that this Hush doesn't know; never granted. */
    val unknown: List<String>,
    /** SHA-256 of its signing certificate, hex. */
    val certificate: String,
    val status: Status,
    val bound: Boolean = false,
) {
    enum class Status {
        /** Never switched on (or switched off). */
        OFF,
        /** Switched on with the permissions it asks for now. */
        ON,
        /** Switched on before, but it is now signed by someone else: off until the user looks again. */
        SIGNATURE_CHANGED,
        /** Switched on before, but an update asks for more: off until the user agrees. */
        ASKS_MORE,
        /** Needs a newer Hush. */
        TOO_NEW,
    }
}

/** What the user agreed to for one plugin: who signed it then, and what it may do. */
data class PluginConsent(val certificate: String, val granted: Set<PluginPermission>)

/** Where a plugin stands, from what it is now and what the user agreed to. Pure, so it is unit-tested. */
fun pluginStatus(api: Int, requested: Set<PluginPermission>, certificate: String, consent: PluginConsent?): PluginInfo.Status = when {
    api > HushPlugins.API_VERSION -> PluginInfo.Status.TOO_NEW
    consent == null -> PluginInfo.Status.OFF
    consent.certificate != certificate -> PluginInfo.Status.SIGNATURE_CHANGED
    !consent.granted.containsAll(requested) -> PluginInfo.Status.ASKS_MORE
    else -> PluginInfo.Status.ON
}

/**
 * Hosts plugins: finds the APKs that offer [HushPlugins.ACTION_PLUGIN], remembers the user's consent per plugin
 * (pinned to its signing certificate and to the permissions it asked for), binds the ones that are on, tells them
 * what happens and runs what they ask through a [PluginGate].
 *
 * The safety model (docs/ROADMAP.md, Plugins): a plugin is another process and another APK; nothing of it is loaded
 * here. It gets an [IHushHost] with its own gate, never a controller, a connection or a frame.
 */
object PluginHost {
    private const val TAG = "PluginHost"
    private const val PREFS = "plugins"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val main = Handler(Looper.getMainLooper())
    private lateinit var app: Context

    private val _plugins = MutableStateFlow<List<PluginInfo>>(emptyList())
    val plugins: StateFlow<List<PluginInfo>> = _plugins

    private class Link(val info: PluginInfo, val connection: ServiceConnection, val gate: PluginGate) {
        var plugin: IHushPlugin? = null
    }

    private val links = mutableMapOf<String, Link>()
    private var events: Job? = null
    private var started = false

    /** Once per process: bind what the user switched on, and keep the list fresh as packages come and go. */
    fun start(context: Context) {
        if (started) return
        started = true
        app = context.applicationContext
        val filter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        app.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = refresh()
        }, filter)
        refresh()
    }

    private fun consent(pkg: String): PluginConsent? = runCatching {
        val o = JSONObject(app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(pkg, null) ?: return null)
        val a = o.optJSONArray("granted") ?: JSONArray()
        PluginConsent(o.getString("certificate"), (0 until a.length()).mapNotNull { PluginPermission.of(a.getString(it)) }.toSet())
    }.getOrNull()

    /** Looks at the installed plugins again and binds / unbinds to match the user's choices. */
    fun refresh() {
        if (!started) return
        val pm = app.packageManager
        val found = pm.queryIntentServices(Intent(HushPlugins.ACTION_PLUGIN), PackageManager.GET_META_DATA).mapNotNull { r ->
            val si = r.serviceInfo ?: return@mapNotNull null
            // A plugin anybody could bind is not one: it must demand Hush's bind permission.
            if (si.permission != HushPlugins.PERMISSION_BIND || si.packageName == app.packageName) return@mapNotNull null
            val cert = certificate(si.packageName) ?: return@mapNotNull null
            val meta = si.metaData
            val asked = meta?.getString(HushPlugins.META_PERMISSIONS)
            val requested = PluginPermission.parse(asked)
            val api = meta?.getInt(HushPlugins.META_API, 1) ?: 1
            PluginInfo(
                packageName = si.packageName, service = si.name,
                label = si.loadLabel(pm).toString(),
                description = meta?.getString(HushPlugins.META_DESCRIPTION),
                version = runCatching { pm.getPackageInfo(si.packageName, 0).versionName }.getOrNull(),
                api = api, requested = requested, unknown = PluginPermission.unknown(asked), certificate = cert,
                status = pluginStatus(api, requested, cert, consent(si.packageName)),
            )
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }

        // Unbind what is gone or no longer on; bind what is on and not bound yet.
        val on = found.filter { it.status == PluginInfo.Status.ON }.associateBy { it.packageName }
        links.keys.filter { it !in on }.forEach(::unbind)
        on.values.filter { it.packageName !in links }.forEach(::bind)
        publish(found)
        watch()
    }

    private fun publish(found: List<PluginInfo> = _plugins.value) {
        _plugins.value = found.map { it.copy(bound = links[it.packageName]?.plugin != null) }
    }

    /** The user switched [info] on after reading what it asks for: pin its certificate and grant exactly that. */
    fun enable(info: PluginInfo) {
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(
            info.packageName,
            JSONObject().put("certificate", info.certificate).put("granted", JSONArray(info.requested.map { it.id })).toString(),
        ).apply()
        // A changed grant must reach the plugin as a fresh attach.
        unbind(info.packageName)
        refresh()
    }

    fun disable(packageName: String) {
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(packageName).apply()
        refresh()
    }

    /** "Close the app completely": every plugin is told and let go. */
    fun stop() {
        if (!started) return
        links.keys.toList().forEach(::unbind)
        events?.cancel(); events = null
        publish()
    }

    private fun bind(info: PluginInfo) {
        val granted = consent(info.packageName)?.granted.orEmpty() intersect info.requested
        val gate = PluginGate(granted, PluginBridge)
        lateinit var link: Link
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                val plugin = IHushPlugin.Stub.asInterface(binder)
                link.plugin = plugin
                runCatching { plugin.onAttach(HostStub(info.packageName, gate), HushPlugins.API_VERSION, granted.map { it.id }.toTypedArray()) }
                    .onFailure { Log.w(TAG, "${info.packageName} did not attach", it) }
                publish()
            }

            override fun onServiceDisconnected(name: ComponentName) {
                // The plugin's process died; Android rebinds it and onServiceConnected attaches again.
                link.plugin = null
                publish()
            }
        }
        link = Link(info, connection, gate)
        val ok = runCatching {
            app.bindService(Intent(HushPlugins.ACTION_PLUGIN).setClassName(info.packageName, info.service), connection, Context.BIND_AUTO_CREATE)
        }.onFailure { Log.w(TAG, "could not bind ${info.packageName}", it) }.getOrDefault(false)
        if (ok) links[info.packageName] = link else runCatching { app.unbindService(connection) }
    }

    private fun unbind(pkg: String) {
        val link = links.remove(pkg) ?: return
        runCatching { link.plugin?.onDetach() }
        runCatching { app.unbindService(link.connection) }
    }

    /** Collects the current device's snapshots only while some plugin is bound. */
    private fun watch() {
        if (links.isEmpty()) { events?.cancel(); events = null; return }
        if (events != null) return
        events = scope.launch {
            var last: PluginSnapshot? = null
            PluginBridge.snapshots.collect { now ->
                val types = PluginEvents.diff(last, now)
                last = now
                for (link in links.values.toList()) {
                    val plugin = link.plugin ?: continue
                    // Each plugin gets the snapshot its own grant allows (no address without identity).
                    if (PluginPermission.READ_STATE !in consent(link.info.packageName)?.granted.orEmpty()) continue
                    val json = link.gate.visible(now)?.toJson()?.toString()
                    for (t in types) runCatching { plugin.onEvent(t, json) }
                }
            }
        }
    }

    /** One plugin's door into Hush. Binder threads come in; the device is touched on the main thread only. */
    private class HostStub(private val pkg: String, private val gate: PluginGate) : IHushHost.Stub() {
        override fun apiVersion() = HushPlugins.API_VERSION

        override fun state(): String? = if (allowed()) onMain { gate.state() } else null

        override fun perform(action: String?): String =
            if (!allowed()) PluginResult(false, "not this plugin's host").toJson()
            else (onMain { gate.perform(action) } ?: PluginResult(false, "Hush is busy")).toJson()

        /** The binder was handed to one plugin; anyone else who got hold of it is refused. Also off once unbound. */
        private fun allowed(): Boolean {
            val uid = Binder.getCallingUid()
            if (links[pkg] == null) return false
            return uid == android.os.Process.myUid() || app.packageManager.getPackagesForUid(uid).orEmpty().contains(pkg)
        }

        private fun <T> onMain(block: () -> T): T? {
            if (Looper.myLooper() == Looper.getMainLooper()) return block()
            val done = CountDownLatch(1)
            var result: T? = null
            main.post { result = runCatching(block).onFailure { Log.w(TAG, "plugin call failed", it) }.getOrNull(); done.countDown() }
            done.await(2, TimeUnit.SECONDS)
            return result
        }
    }

    private fun certificate(pkg: String): String? = runCatching {
        val info = app.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo ?: return null
        val signer = (if (info.hasMultipleSigners()) info.apkContentsSigners else info.signingCertificateHistory).firstOrNull() ?: return null
        MessageDigest.getInstance("SHA-256").digest(signer.toByteArray()).joinToString("") { "%02x".format(it) }
    }.getOrNull()
}

/** A plugin whose process somebody else started asks to be bound (see [HushPlugins.ACTION_WAKE]). */
class PluginWakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != HushPlugins.ACTION_WAKE) return
        // Not after "Close the app completely": Hush stays away until the user opens it.
        if (com.occaecat.hush.settings.AppSettings.closed) return
        PluginHost.start(context)
        PluginHost.refresh()
    }
}
