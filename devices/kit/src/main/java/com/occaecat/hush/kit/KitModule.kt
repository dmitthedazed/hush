package com.occaecat.hush.kit

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.occaecat.hush.devices.Candidate
import com.occaecat.hush.devices.Connection
import com.occaecat.hush.devices.Device
import com.occaecat.hush.devices.DeviceController
import com.occaecat.hush.devices.DeviceModule
import com.occaecat.hush.devices.DeviceRegistry
import com.occaecat.hush.devices.Model
import com.occaecat.hush.devices.Transport
import com.occaecat.hush.headset.Driver
import com.occaecat.hush.headset.FakeHeadset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Over-ear headphones or true-wireless earbuds: the glyph and the words ("Earbuds"). */
enum class KitForm { EARBUDS, HEADPHONES }

/** One model of a driver-based brand: how to recognise a paired unit, and the driver that talks to it. */
class KitModel(
    val id: String,
    val name: String,
    /** True for the Bluetooth names this model pairs under. Be exact: every brand looks at every paired device. */
    val matches: (bluetoothName: String) -> Boolean,
    val driver: () -> Driver,
    /** A fake headset for "Add as demo"; null = no demo for this model. */
    val demo: (() -> FakeHeadset)? = null,
    val form: KitForm = KitForm.EARBUDS,
    /** Section on the brand page (a product line). */
    val group: String? = null,
    /** Shown under the name on the add screen. Nothing built on the kit has run on hardware unless it says so. */
    val note: String = UNTESTED,
    /** The maker's app, named in the pairing instructions because only one app can hold the control channel. */
    val makerApp: String? = null,
) {
    companion object { const val UNTESTED = "Not tested on hardware" }
}

/**
 * A brand whose headsets are reached through [Driver]s. It finds paired units by name, keeps one session with the
 * unit the user opened, brings it back when the headset reconnects, and gives every model with a fake headset a demo.
 * A brand is an `object` extending this with its id, name, notice and models.
 */
abstract class KitModule(
    final override val id: String,
    final override val brand: String,
    final override val notice: String,
    val kitModels: List<KitModel>,
) : DeviceModule {
    final override val models: List<Model> = kitModels.map { m ->
        val wake = if (m.form == KitForm.EARBUDS) "Take the earbuds out of the case" else "Switch the headphones on"
        val maker = m.makerApp?.let { " Close $it first: only one app can hold the control channel." }.orEmpty()
        Model(m.id, m.name, Transport.BLUETOOTH,
            "Pair the ${m.name} in Android Bluetooth settings, then choose it here. $wake so they are connected.$maker",
            permission = Manifest.permission.BLUETOOTH_CONNECT, note = m.note, group = m.group)
    }

    private val scope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    private val found = MutableStateFlow<List<Candidate>>(emptyList())
    final override val candidates: StateFlow<List<Candidate>> = found
    private val live = MutableStateFlow<List<Device>>(emptyList())
    final override val devices: StateFlow<List<Device>> = live
    private val controllers = mutableMapOf<String, KitController>()
    private var selected: String? = null
    private var autoReconnect = true
    private var app: Context? = null

    private fun kitModel(id: String?) = kitModels.firstOrNull { it.id == id }

    override fun init(context: Context) {
        val application = context.applicationContext
        app = application
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                scan(context)
                if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED || !autoReconnect) return
                val address = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)?.address
                if (address != null && address == selected) controllers[address]?.reconnect()
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        ContextCompat.registerReceiver(application, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        scan(application)
    }

    /** The context alone, without watching Bluetooth or scanning: for demos run by tests on the JVM. */
    @androidx.annotation.VisibleForTesting
    fun attach(context: Context) { app = context }

    override fun setAutoReconnect(allowed: Boolean) { autoReconnect = allowed }

    private fun permitted(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    override fun scan(context: Context) {
        val application = app ?: return
        if (!permitted(context)) return
        val saved = DeviceRegistry.items.value.filter { it.moduleId == id && it.address != null }.associateBy { it.address }
        val adapter = application.getSystemService(BluetoothManager::class.java)?.adapter ?: return
        found.value = runCatching { adapter.bondedDevices }.getOrNull().orEmpty().mapNotNull { device ->
            val name = runCatching { device.name }.getOrNull() ?: saved[device.address]?.name.orEmpty()
            // A unit the user added keeps its model even after being renamed.
            val model = saved[device.address]?.modelId?.let(::kitModel) ?: kitModels.firstOrNull { it.matches(name) }
                ?: return@mapNotNull null
            Candidate(id, model.id, name.ifBlank { model.name }, Transport.BLUETOOTH, device.address)
        }.sortedBy { it.name }
    }

    override fun onOpen(device: Device) {
        val application = app ?: return
        val address = device.address ?: return
        if (!permitted(application)) return
        if (selected != address) {
            selected?.let { controllers[it]?.disconnect() }
            selected = address
        }
        val controller = controller(device) as KitController
        live.value = listOf(device.copy(active = controller.state.value.connection == Connection.CONNECTED))
        controller.reconnect()
    }

    override fun onRemove(device: Device) {
        val address = device.address ?: return
        controllers.remove(address)?.dispose()
        if (selected == address) { selected = null; live.value = emptyList() }
    }

    override fun release() {
        // No selected unit: the ACL receiver then brings nothing back.
        selected = null
        controllers.values.forEach { it.disconnect() }
        live.value = emptyList()
    }

    override fun hasDemo(model: Model) = kitModel(model.id)?.demo != null

    override fun demoController(device: Device): DeviceController {
        val model = kitModel(device.modelId) ?: kitModels.first { it.demo != null }
        val fake = checkNotNull(model.demo) { "${model.id} has no demo" }
        return KitController(checkNotNull(app), device, model, bluetooth = null, demo = fake).also { it.reconnect() }
    }

    override fun controller(device: Device): DeviceController {
        val application = checkNotNull(app) { "$id was not initialised" }
        val model = kitModel(device.modelId) ?: kitModels.first()
        val address = device.address ?: return KitController(application, device, model, null, null)
        return controllers.getOrPut(address) {
            val remote = runCatching { application.getSystemService(BluetoothManager::class.java)?.adapter?.getRemoteDevice(address) }.getOrNull()
            val controller = KitController(application, device, model, remote, null)
            scope.launch {
                controller.state.collectLatest { state ->
                    if (selected == address) live.value = listOf(device.copy(active = state.connection == Connection.CONNECTED))
                }
            }
            controller
        }
    }
}
