package com.occaecat.hush

import android.content.Context
import com.occaecat.hush.devices.Contract
import com.occaecat.hush.devices.Device
import com.occaecat.hush.devices.DeviceController
import com.occaecat.hush.devices.DeviceDirectory
import com.occaecat.hush.fallback.withPhoneFallbacks
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/**
 * The phone's directory of every brand ([Brands], listed in :devices:all): the shared [DeviceDirectory] plus what
 * only the phone adds, its fallbacks for missing hardware and the targets of scenes and automation.
 */
object DeviceModules : DeviceDirectory(Brands.all) {
    private lateinit var app: Context
    private var debuggable = false

    /** The device's controller, with the phone filling in what its hardware lacks (marked as such). */
    override fun decorate(controller: DeviceController, device: Device): DeviceController =
        controller.withPhoneFallbacks(app, device)
            .also { c -> if (debuggable) Contract.check(c).forEach { android.util.Log.w("Contract", "${device.key}: $it") } }

    /** After every module's init: register what older versions remembered (once). */
    fun init(context: Context) {
        app = context.applicationContext
        debuggable = app.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        // Debug builds stop at a brand that breaks the module contract (unit tests check the same).
        if (debuggable) all.flatMap(Contract::check).let { check(it.isEmpty()) { it.joinToString("\n") } }
        migrate(context)
    }

    /**
     * Connected devices that are ready to take settings (noise control reported, if they have one), for scenes and
     * automation.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val targets: StateFlow<List<com.occaecat.hush.scenes.SceneTarget>> by lazy {
        devices.flatMapLatest { list ->
            val ready = list.filter { it.active }.map { d ->
                val c = controller(d)
                combine(c.state, c.noise?.state ?: kotlinx.coroutines.flow.flowOf(null)) { s, n ->
                    com.occaecat.hush.scenes.SceneTarget(d.key, d.moduleId, c).takeIf { s.connected && (c.noise == null || n != null) }
                }
            }
            if (ready.isEmpty()) kotlinx.coroutines.flow.flowOf(emptyList()) else combine(ready) { it.filterNotNull() }
        }.distinctUntilChanged { a, b -> a.map { it.key } == b.map { it.key } }
            .stateIn(scope, SharingStarted.Eagerly, emptyList())
    }
}
