package com.occaecat.hush.wear.hub

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import com.occaecat.hush.Phase
import com.occaecat.hush.devices.Device
import com.occaecat.hush.link.Command
import com.occaecat.hush.link.HushLink
import com.occaecat.hush.link.Snapshot
import com.occaecat.hush.link.run
import com.occaecat.hush.link.snapshots
import com.occaecat.hush.wear.complication.BatteryComplicationService
import com.occaecat.hush.wear.complication.NoiseComplicationService
import com.occaecat.hush.wear.tile.HushTileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Headphones the watch can drive itself: its own pair, and the ones a brand module sees paired with the watch. */
data class WatchUnit(val key: String, val name: String)

data class HubState(
    /** What every surface shows: the active route's view of the headset. */
    val snapshot: Snapshot = Snapshot(),
    val route: Route = Route.PHONE,
    val pref: RoutePref = RoutePref.AUTO,
    val phoneReachable: Boolean = false,
    val phoneName: String? = null,
    /** The watch's own pair first, then what else it could take, for the standalone route. */
    val watchUnits: List<WatchUnit> = emptyList(),
    /** The [WatchUnit.key] of the pair the watch drives itself; null when it has none. */
    val watchHeadset: String? = null,
    val watchError: String? = null,
) {
    /** Nothing to connect to on either side yet. */
    val needsSetup get() = !phoneReachable && watchHeadset == null
}

/**
 * The watch's single source of truth. It merges two routes to the headset and decides which one to use
 * (Routing.kt):
 *
 * - **Companion** — the phone runs Hush and owns the control channel; the watch mirrors its state from the Data
 *   Layer and sends commands as messages. Cheapest on the watch battery.
 * - **Standalone** — the watch opens the channel itself through the brand's own module ([WatchDevices]), for when
 *   the phone is away, off, or the headset is paired only with the watch.
 *
 * Both routes speak [Snapshot] and [Command] (DeviceLink.kt maps any brand's controller onto them), so nothing
 * above this class knows which route, or which brand, it is looking at.
 */
class HushHub private constructor(private val app: Application) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = app.getSharedPreferences("hush_wear", Context.MODE_PRIVATE)

    /** The watch's own pair as the directory sees it: the device, its link view, and why it last failed. */
    private data class Watch(val device: Device? = null, val snapshot: Snapshot = Snapshot(), val failure: String? = null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val watch: StateFlow<Watch> = WatchDevices.current.flatMapLatest { device ->
        if (device == null) flowOf(Watch()) else WatchDevices.controller(device).let { c ->
            combine(c.snapshots(device.moduleId), c.state) { snapshot, state -> Watch(device, snapshot, state.failure) }
        }
    }.stateIn(scope, SharingStarted.Eagerly, Watch())

    /** The standalone session alone, whatever the route: what [SessionService] keeps alive and shows. */
    val watchSnapshot: StateFlow<Snapshot> = watch.map { it.snapshot }.stateIn(scope, SharingStarted.Eagerly, Snapshot())

    private val pref = MutableStateFlow(
        runCatching { RoutePref.valueOf(prefs.getString(PREF_ROUTE, null) ?: "") }.getOrDefault(RoutePref.AUTO)
    )
    private val phoneSnapshot = MutableStateFlow<Snapshot?>(null)
    private val phoneNode = MutableStateFlow<Node?>(null)

    /** Debug builds only (DemoReceiver): stands in for a phone-relayed headset to exercise every surface. */
    private val demo = MutableStateFlow(prefs.getString(PREF_DEMO, null)?.let(Snapshot::fromJson))

    private val units: StateFlow<List<WatchUnit>> = combine(WatchDevices.devices, WatchDevices.found) { own, found ->
        own.map { WatchUnit(it.key, it.name) } + found.map { WatchUnit(it.key, it.name) }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val state: StateFlow<HubState> =
        combine(combine(watch, units, ::Pair), phoneSnapshot, phoneNode, pref, demo) { (w, u), p, node, pr, d ->
            val merged = merge(w, u, p, node, pr)
            if (d == null) merged else merged.copy(snapshot = d, route = Route.PHONE, phoneReachable = true, phoneName = "Demo phone")
        }
            .stateIn(scope, SharingStarted.Eagerly, HubState())

    private fun merge(w: Watch, units: List<WatchUnit>, phone: Snapshot?, node: Node?, pr: RoutePref): HubState {
        val reachable = node != null
        val route = chooseRoute(pr, watchLive = w.snapshot.live, phoneReachable = reachable, watchHasHeadset = w.device != null)
        return HubState(
            snapshot = when (route) {
                Route.WATCH -> w.snapshot
                Route.PHONE -> phoneView(reachable, phone)
            },
            route = route,
            pref = pr,
            phoneReachable = reachable,
            phoneName = node?.displayName,
            watchUnits = units,
            watchHeadset = w.device?.key,
            watchError = w.failure,
        )
    }

    init {
        // Never let the watch grab the headset behind the phone's back.
        scope.launch {
            state.map { watchMayReconnect(it.pref, it.phoneReachable) }
                .distinctUntilChanged().collect(WatchDevices::setAutoReconnect)
        }
        // A standalone session keeps the process alive and shows as an Ongoing Activity.
        scope.launch {
            watchSnapshot.map { it.phase != Phase.IDLE && it.phase != Phase.FAILED }.distinctUntilChanged().collect { live ->
                if (live) SessionService.start(app) else SessionService.stop(app)
            }
        }
        scope.launch { refreshSurfacesOnChange() }

        val dataClient = Wearable.getDataClient(app)
        dataClient.addListener { events -> onDataEvents(events) }
        Wearable.getCapabilityClient(app).addListener({ onCapability(it) }, HushLink.PHONE_CAPABILITY)
        scope.launch { refreshPhone() }
        refreshPaired()
    }

    @OptIn(FlowPreview::class)
    private suspend fun refreshSurfacesOnChange() {
        state.map { it.snapshot to it.route }.distinctUntilChanged().debounce(300).collect {
            TileService.getUpdater(app).requestUpdate(HushTileService::class.java)
            for (cls in listOf(BatteryComplicationService::class.java, NoiseComplicationService::class.java)) {
                ComplicationDataSourceUpdateRequester.create(app, ComponentName(app, cls)).requestUpdateAll()
            }
        }
    }

    // ---- phone link ----

    /** Re-reads the reachable phone and its last published state; cheap, safe to call from any surface. */
    suspend fun refreshPhone() {
        runCatching {
            val info = Wearable.getCapabilityClient(app)
                .getCapability(HushLink.PHONE_CAPABILITY, CapabilityClient.FILTER_REACHABLE).await()
            onCapability(info)
            val items = Wearable.getDataClient(app).dataItems.await()
            try {
                items.firstOrNull { it.uri.path == HushLink.STATE_PATH }?.let(::onPhoneItem)
            } finally {
                items.release()
            }
        }.onFailure { Log.w(TAG, "phone refresh failed", it) }
    }

    fun onCapability(info: CapabilityInfo) {
        phoneNode.value = info.nodes.firstOrNull { it.isNearby } ?: info.nodes.firstOrNull()
    }

    fun onDataEvents(events: DataEventBuffer) {
        events.forEach { e -> if (e.dataItem.uri.path == HushLink.STATE_PATH) onPhoneItem(e.dataItem) }
    }

    private fun onPhoneItem(item: DataItem) {
        val json = DataMapItem.fromDataItem(item).dataMap.getString(HushLink.KEY_SNAPSHOT) ?: return
        Snapshot.fromJson(json)?.let { phoneSnapshot.value = it }
    }

    private fun sendToPhone(c: Command) {
        val node = phoneNode.value ?: return
        // Answer instantly; the phone's next sync confirms or corrects it.
        phoneSnapshot.update { it?.optimistic(c) }
        scope.launch {
            runCatching { Wearable.getMessageClient(app).sendMessage(node.id, HushLink.COMMAND_PATH, c.encode()).await() }
                .onFailure { Log.w(TAG, "send $c failed", it) }
        }
    }

    // ---- actions (UI, tiles, complications) ----

    fun perform(c: Command) {
        if (demo.value != null) {
            demo.update { it?.optimistic(c) }
            prefs.edit().putString(PREF_DEMO, demo.value?.toJson()).apply()
            return
        }
        val s = state.value
        when (s.route) {
            Route.WATCH -> runOnWatch(c)
            Route.PHONE ->
                if (connectFallsBackToWatch(s.pref, s.phoneReachable, s.watchHeadset != null, c)) runOnWatch(c) else sendToPhone(c)
        }
    }

    /** Runs [c] on the watch's own pair. A connect goes through the brand's module, which knows how to open it. */
    private fun runOnWatch(c: Command) {
        val device = watch.value.device ?: return
        val controller = WatchDevices.controller(device)
        if (c != Command.Connect) return controller.run(c)
        if (!hasBluetoothPermission()) return
        WatchDevices.open(device)
        // Opening is a no-op for a pair the module already holds; a connect the user asked for still goes out.
        controller.run(c)
    }

    /** Survives process death so a demo session stays up while testing by hand. */
    fun setDemo(s: Snapshot?) {
        prefs.edit().putString(PREF_DEMO, s?.toJson()).apply()
        demo.value = s
    }

    fun setPref(p: RoutePref) {
        prefs.edit().putString(PREF_ROUTE, p.name).apply()
        // Hand the headset over cleanly: one side at a time holds the control channel.
        if (p == RoutePref.PHONE) watch.value.device?.let { WatchDevices.controller(it).disconnect() }
        pref.value = p
    }

    /** The user picked headphones paired with the watch ([WatchUnit.key]): go standalone with them. */
    fun pickWatchHeadset(key: String) {
        if (!hasBluetoothPermission()) return
        if (pref.value == RoutePref.PHONE) setPref(RoutePref.AUTO)
        val own = WatchDevices.devices.value
        val device = own.firstOrNull { it.key == key }
            ?: WatchDevices.found.value.firstOrNull { it.key == key }?.let(WatchDevices::add)
            ?: return
        // The watch keeps one pair of its own.
        own.filter { it.key != key }.forEach(WatchDevices::remove)
        WatchDevices.open(device)
    }

    fun forgetWatchHeadset() = WatchDevices.devices.value.forEach(WatchDevices::remove)

    fun refreshPaired() {
        if (hasBluetoothPermission()) WatchDevices.scan(app)
    }

    fun hasBluetoothPermission() =
        app.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val TAG = "HushHub"
        private const val PREF_ROUTE = "route"
        private const val PREF_DEMO = "demo"

        @Volatile private var instance: HushHub? = null

        fun get(context: Context): HushHub =
            instance ?: synchronized(this) {
                instance ?: HushHub(context.applicationContext as Application).also { instance = it }
            }
    }
}
