package com.occaecat.hush.tv

import android.Manifest
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.occaecat.hush.tv.ui.DevicePickerScreen
import com.occaecat.hush.tv.ui.HushTvShell
import com.occaecat.hush.tv.ui.HushTvTheme
import com.occaecat.hush.tv.ui.PermissionScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Debug builds: `am start -n com.occaecat.hush/.tv.MainActivity --ez demo true [--es model "Elite 10"]` shows
        // a connected demo of any brand without hardware, for checking the layout on the TV emulator.
        val demo = if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 && intent.getBooleanExtra("demo", false)) {
            TvDevices.demo(intent.getStringExtra("model"))
        } else null
        setContent {
            HushTvTheme {
                if (demo != null) HushTvShell(demo.first, demo.second, onSwitch = ::finish, onForget = ::finish)
                else TvRoot()
            }
        }
    }
}

@Composable
private fun TvRoot() {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }

    if (!granted) {
        PermissionScreen(onGrant = { launcher.launch(Manifest.permission.BLUETOOTH_CONNECT) })
        return
    }

    LaunchedEffect(Unit) { TvDevices.resume(context) }
    val devices by TvDevices.devices.collectAsStateWithLifecycle()
    val found by TvDevices.found.collectAsStateWithLifecycle()
    val selected by TvDevices.selected.collectAsStateWithLifecycle()

    val device = devices.firstOrNull { it.key == selected }
    if (device == null) {
        DevicePickerScreen(
            devices = devices, found = found, brandOf = { TvDevices.module(it).brand },
            onRefresh = { TvDevices.scan(context) }, onOpen = TvDevices::select, onAdd = TvDevices::select,
        )
    } else {
        HushTvShell(
            device, remember(device.key) { TvDevices.controller(device) },
            onSwitch = TvDevices::leave, onForget = { TvDevices.forget(device) },
        )
    }
}
