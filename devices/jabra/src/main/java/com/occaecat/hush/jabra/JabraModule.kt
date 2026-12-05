package com.occaecat.hush.jabra

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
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
import com.occaecat.hush.gnp.JabraModel
import com.occaecat.hush.devices.Transport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Original Elite 10 and Elite 85t over Bluetooth GNP. Product ID is checked after connection. */
object JabraModule : DeviceModule {
    override val id = "jabra"
    override val brand = "Jabra"
    override val notice = "Hush is independent and is not made, endorsed or supported by Jabra. " +
        "Jabra, Elite 10, Elite 85t and Sound+ are trademarks of GN Audio A/S. " +
        "Firmware information comes from Jabra's public manifest."

    override val models = listOf(
        Model("elite-10", "Elite 10", Transport.BLUETOOTH,
            "Pair the original Elite 10 in Android Bluetooth settings, then choose it here. Close Jabra Sound+ before opening controls.",
            permission = Manifest.permission.BLUETOOTH_CONNECT, imageUrl = ELITE_10_ART,
            note = "Experimental", group = "Bluetooth"),
        Model("elite-85t", "Elite 85t", Transport.BLUETOOTH,
            "Pair the Elite 85t in Android Bluetooth settings, then choose it here. Close Jabra Sound+ before opening controls.",
            permission = Manifest.permission.BLUETOOTH_CONNECT, imageUrl = ELITE_85T_ART,
            note = "Experimental", group = "Bluetooth"),
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val found = MutableStateFlow<List<Candidate>>(emptyList())
    override val candidates: StateFlow<List<Candidate>> = found
    private val live = MutableStateFlow<List<Device>>(emptyList())
    override val devices: StateFlow<List<Device>> = live
    private val controllers = mutableMapOf<String, JabraController>()
    private var selected: String? = null
    private var watchingAudio = false
    private var autoReconnect = true
    private lateinit var app: Context

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED) {
                if (intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED)
                    != BluetoothProfile.STATE_CONNECTED) return
                val address = IntentCompat.getParcelableExtra(
                    intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java
                )?.address ?: return
                connectAudio(listOf(address))
            } else {
                scan(context)
            }
        }
    }

    override fun init(context: Context) {
        app = context.applicationContext
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(app, bluetoothReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        scan(app)
    }

    private fun modelFor(name: String): String? = when {
        name.contains("Elite 85t", ignoreCase = true) -> "elite-85t"
        name.contains("Elite 10", ignoreCase = true) && !name.contains("Gen 2", ignoreCase = true) -> "elite-10"
        else -> null
    }

    @SuppressLint("MissingPermission")
    override fun scan(context: Context) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
        val remembered = DeviceRegistry.items.value.filter { it.moduleId == id && it.address != null }
        val saved = remembered.associateBy { it.address }
        val adapter = app.getSystemService(BluetoothManager::class.java).adapter ?: return
        if (!watchingAudio) {
            watchingAudio = adapter.getProfileProxy(app, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    // A cold start can miss the broadcast for audio links that are already up.
                    connectAudio(runCatching { proxy.connectedDevices.map { it.address } }.getOrDefault(emptyList()))
                }

                override fun onServiceDisconnected(profile: Int) = Unit
            }, BluetoothProfile.A2DP)
        }
        found.value = adapter.bondedDevices.mapNotNull { device ->
            val name = device.name ?: saved[device.address]?.name.orEmpty()
            val model = modelFor(name) ?: saved[device.address]?.modelId ?: return@mapNotNull null
            if (model !in setOf("elite-10", "elite-85t")) return@mapNotNull null
            Candidate(id, model, name, Transport.BLUETOOTH, device.address)
        }.sortedBy { it.name }
    }

    override fun remembered(context: Context): List<Candidate> = emptyList()

    private fun connectAudio(addresses: List<String>) {
        if (!autoReconnect) return
        val entry = savedJabraAudioDevice(DeviceRegistry.items.value, addresses, selected) ?: return
        onOpen(
            Device(entry.key, id, entry.name, entry.transport, active = false, modelId = entry.modelId, address = entry.address),
        )
    }

    @SuppressLint("MissingPermission")
    override fun onOpen(device: Device) {
        val address = device.address ?: return
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
        if (selected != address) {
            selected?.let { controllers[it]?.disconnect() }
            selected = address
        }
        val controller = controller(device) as JabraController
        live.value = listOf(device.copy(active = controller.state.value.connection == Connection.CONNECTED))
        controller.reconnect()
    }

    override fun onRemove(device: Device) {
        val address = device.address ?: return
        controllers.remove(address)?.dispose()
        if (selected == address) { selected = null; live.value = emptyList() }
    }

    override fun setAutoReconnect(allowed: Boolean) { autoReconnect = allowed }

    override fun release() {
        // Audio links coming up afterwards must not open a session again.
        autoReconnect = false
        selected = null
        controllers.values.forEach { it.disconnect() }
        live.value = emptyList()
    }

    override fun hasDemo(model: Model) = true

    override fun demoController(device: Device): DeviceController {
        val model = if (device.modelId == "elite-85t") JabraModel.ELITE_85T else JabraModel.ELITE_10
        return JabraController(app, device, null) { JabraDemo(model) }.also { it.reconnect() }
    }

    override fun controller(device: Device): DeviceController {
        val address = device.address ?: return JabraController(app, device, null)
        return controllers.getOrPut(address) {
            val bluetooth = app.getSystemService(BluetoothManager::class.java).adapter
            val controller = JabraController(app, device, bluetooth?.getRemoteDevice(address))
            scope.launch {
                controller.state.collectLatest { state ->
                    if (selected == address) live.value = listOf(device.copy(active = state.connection == Connection.CONNECTED))
                }
            }
            controller
        }
    }

    internal const val ELITE_10_ART = "https://assets2.jabra.com/7/7/0/1/7701381317c83cf54e47fcaaf95fabff58363c12_0_Elite_10_TitaniumBlack.png"
    internal const val ELITE_85T_ART = "https://assets2.jabra.com/a/8/5/9/a8598c278583d541a7e8f57ab3f71a73b740fa73_Jabra_elite85t_black_01a.png"
}

/** Match the saved Classic audio endpoint by address, even if the earbuds also have a BLE bond. */
internal fun savedJabraAudioDevice(
    entries: List<DeviceRegistry.Entry>,
    addresses: List<String>,
    selected: String?,
): DeviceRegistry.Entry? {
    val connected = entries.filter { entry ->
        entry.moduleId == "jabra" && entry.transport == Transport.BLUETOOTH &&
            addresses.any { it.equals(entry.address, ignoreCase = true) }
    }
    return connected.firstOrNull { it.address == selected } ?: connected.firstOrNull()
}
