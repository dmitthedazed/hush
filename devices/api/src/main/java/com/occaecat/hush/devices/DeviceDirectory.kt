package com.occaecat.hush.devices

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * A set of brands as one list for a shell: the registered devices, the live ones, what can be found, and their
 * controllers. Every app (phone, TV, watch) has one over the brands it runs; none of it knows a brand.
 */
open class DeviceDirectory(val all: List<DeviceModule>) {
    protected val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val controllers = mutableMapOf<String, DeviceController>()

    fun module(id: String) = all.first { it.id == id }

    /** What a shell adds around a module's controller (the phone's fallbacks); the controller itself by default. */
    protected open fun decorate(controller: DeviceController, device: Device): DeviceController = controller

    /** The device's controller, made once. */
    fun controller(device: Device): DeviceController = controllers.getOrPut(device.key) {
        decorate(module(device.moduleId).let { if (device.isDemo) it.demoController(device) else it.controller(device) }, device)
    }

    /** Opening a device connects to it when it isn't the one in use; demos have nothing to connect to. */
    fun open(device: Device) { if (!device.isDemo) module(device.moduleId).onOpen(device) }

    /**
     * Everything a shell without its own start-up order needs (TV, watch): reads the registry, starts every brand,
     * then registers what older versions remembered (once).
     */
    fun start(context: Context) {
        DeviceRegistry.init(context)
        all.forEach { it.init(context) }
        migrate(context)
    }

    /** After every module's init: register what older versions remembered (once). */
    fun migrate(context: Context) = DeviceRegistry.migrate(all.flatMap { it.remembered(context) })

    private val live: StateFlow<List<Device>> by lazy {
        combine(all.map { it.devices }) { lists -> lists.flatMap { it } }
            .stateIn(scope, SharingStarted.Eagerly, all.flatMap { it.devices.value })
    }

    /** Registered devices of the brands this build ships (a different build may have saved others). */
    @androidx.annotation.VisibleForTesting(otherwise = androidx.annotation.VisibleForTesting.PRIVATE)
    fun merge(registered: List<DeviceRegistry.Entry>, live: List<Device>) =
        registered.filter { r -> all.any { it.id == r.moduleId } }.map { r ->
            val l = live.firstOrNull { it.key == r.key }
            Device(r.key, r.moduleId, r.name, r.transport, active = l?.active == true, modelId = r.modelId, address = r.address)
        }

    /** The registered devices, connected or not, in the order they were added. */
    val devices: StateFlow<List<Device>> by lazy {
        combine(DeviceRegistry.items, live, ::merge).stateIn(scope, SharingStarted.Eagerly, merge(DeviceRegistry.items.value, live.value))
    }

    /** Units the modules can see that aren't registered yet. */
    val found: StateFlow<List<Candidate>> by lazy {
        combine(listOf(DeviceRegistry.items.map { r -> r.map { it.key } }) + all.map { it.candidates }) { parts ->
            @Suppress("UNCHECKED_CAST")
            val keys = parts[0] as List<String>
            parts.drop(1).flatMap { it as List<Candidate> }.filter { it.key !in keys }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())
    }

    fun scan(context: Context) = all.forEach { it.scan(context) }

    /** Registers a unit a module found and returns it as a device, ready for [open]. */
    fun add(candidate: Candidate): Device {
        DeviceRegistry.add(candidate)
        return Device(
            candidate.key, candidate.moduleId, candidate.name, candidate.transport,
            active = false, modelId = candidate.modelId, address = candidate.address,
        )
    }

    /** See [DeviceModule.setAutoReconnect]. */
    fun setAutoReconnect(allowed: Boolean) = all.forEach { it.setAutoReconnect(allowed) }

    fun remove(device: Device) {
        if (!device.isDemo) module(device.moduleId).onRemove(device)
        controllers.remove(device.key)
        DeviceRegistry.remove(device.key)
    }

    /** What Hush shows without a user choice: a wired device in use, then any device in use, then the first one. */
    fun pick(devices: List<Device>): Device? =
        devices.firstOrNull { it.active && it.transport != Transport.BLUETOOTH }
            ?: devices.firstOrNull { it.active }
            ?: devices.firstOrNull()

    /** The device shown when nobody chose one (widgets, the watch bridge). */
    val current: StateFlow<Device?> by lazy {
        devices.map(::pick).distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, pick(devices.value))
    }

    /**
     * A demo of the model called [name] (any brand that has demos), else of the first model that has one, for the
     * debug launch intent.
     */
    fun demo(name: String?): Pair<Device, DeviceController>? {
        val demos = all.flatMap { m -> m.models.filter(m::hasDemo).map { m to it } }
        val (module, model) = name?.let { n -> demos.firstOrNull { it.second.name.equals(n, ignoreCase = true) } }
            ?: demos.firstOrNull() ?: return null
        val c = demoCandidate(module.id, model)
        val device = Device(c.key, module.id, c.name, c.transport, active = true, modelId = model.id, address = c.address)
        return device to controller(device)
    }
}
