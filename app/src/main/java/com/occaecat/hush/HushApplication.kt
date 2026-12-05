package com.occaecat.hush

import android.app.Application
import kotlinx.coroutines.launch

class HushApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // First: the theme, the online gate and "closed completely" are read by everything below.
        com.occaecat.hush.settings.AppSettings.init(this)
        com.occaecat.hush.devices.EqLibrary.init(this)
        com.occaecat.hush.devices.DeviceRegistry.init(this)
        DeviceModules.all.forEach { it.init(this) }
        DeviceModules.init(this)
        // Scenes and automation work on whichever devices are connected.
        com.occaecat.hush.scenes.SceneStore.init(this)
        com.occaecat.hush.scenes.Scenes.targets = DeviceModules.targets
        com.occaecat.hush.sound.SoundAutomation.start(this, DeviceModules.targets)
        // The Activity tab's history: written only while its switch is on, and described from what Hush already knows.
        com.occaecat.hush.features.ActivityLog.init(this)
        com.occaecat.hush.features.ActivityLog.probe = { key ->
            val c = DeviceModules.targets.value.firstOrNull { it.controller.insights?.key == key }
            val config = com.occaecat.hush.scenes.SceneStore.config.value
            val inside = com.occaecat.hush.sound.SoundAutomation.inputs.value.inside
            com.occaecat.hush.features.Moment(
                mode = c?.controller?.noise?.let { n -> n.modes.firstOrNull { it.id == n.state.value?.active }?.kind?.name },
                place = config.places.firstOrNull { it.id in inside }?.name,
                scene = c?.let { t ->
                    com.occaecat.hush.scenes.Scenes.active.value[t.key]?.let { id ->
                        com.occaecat.hush.scenes.SceneStore.device(config, t.key, t.controller).scenes.firstOrNull { it.id == id }?.name
                    }
                },
            )
        }
        // Home screen widgets (a live Glance session recomposes by itself; this covers ended sessions) and the tile.
        val app = this
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)
        scope.launch {
            com.occaecat.hush.widget.widgetState(app).collect {
                com.occaecat.hush.widget.HushWidgets.updateAll(app)
                HushTileService.refresh(app)
            }
        }
        // The watch follows the same device the widgets show.
        com.occaecat.hush.wear.WatchBridge.start(app, scope)
        DeviceEvents.start(app, scope)
        // A long press on the app icon lists the current device's scenes.
        SceneShortcuts.start(app, scope)
        scope.launch { com.occaecat.hush.settings.AppSettings.values.collect { com.occaecat.hush.features.ActivityLog.enabled = it.activity } }
        // Plugins the user switched on (separate APKs, bound over AIDL); not after "Close the app completely".
        if (!com.occaecat.hush.settings.AppSettings.closed) com.occaecat.hush.plugins.PluginHost.start(app)
    }
}
