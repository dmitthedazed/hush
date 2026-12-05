package com.occaecat.hush

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import com.occaecat.hush.ui.HushApp
import com.occaecat.hush.ui.LocalLayout
import com.occaecat.hush.ui.rememberHushLayout
import com.occaecat.hush.ui.theme.HushTheme

/** The shell: [HushApp] draws every device with one UI ([com.occaecat.hush.ui.DeviceUi]) and owns the navigation. */
class MainActivity : ComponentActivity() {
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        route(intent)
    }

    private fun route(intent: Intent) = DeviceModules.all.forEach { it.onIntent(this, intent) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Opening Hush ends "closed completely": the background may connect again.
        AppExit.reopened()
        enableEdgeToEdge()
        route(intent)
        if (com.occaecat.hush.devices.DeviceRegistry.items.value.isNotEmpty()) HushTileService.offer(this)
        // Debug builds: `am start -n com.occaecat.hush/.MainActivity --ez demo true` shows the first model with a demo
        // (any brand) connected without hardware, for checking layouts on emulators; `--es demo <model name>` picks one.
        val demoModel = intent.getStringExtra("demo")
        val demo = applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0 &&
            (demoModel != null || intent.getBooleanExtra("demo", false))
        setContent {
            HushTheme {
                // The bars' icons follow the app's theme, which may differ from the phone's.
                val dark = com.occaecat.hush.ui.theme.hushDarkTheme()
                androidx.compose.runtime.LaunchedEffect(dark) {
                    val style = androidx.activity.SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark }
                    enableEdgeToEdge(style, style)
                }
                CompositionLocalProvider(LocalLayout provides rememberHushLayout()) {
                    val demoDevice = if (demo) remember { DeviceModules.demo(demoModel) } else null
                    HushApp(demoDevice)
                }
            }
        }
    }
}
