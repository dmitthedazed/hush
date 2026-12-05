package com.occaecat.hush

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Sony's surface outside the app UI: the foreground service that keeps its session alive. Alerts, the tile, widgets,
 * the watch and plugins are the app's and follow any brand.
 */
object PhoneIntegrations {

    @Volatile private var installed = false

    fun install(app: Application) {
        if (installed) return
        installed = true
        val controller = HeadphonesController.get(app)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val state = controller.state

        scope.launch {
            state.map { it.needsForeground }.distinctUntilChanged().collect { active ->
                if (active) HushService.start(app) else HushService.stop(app)
            }
        }
    }
}
