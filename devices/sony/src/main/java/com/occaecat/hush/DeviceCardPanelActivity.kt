package com.occaecat.hush

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.occaecat.hush.ui.HeadphonesPanel
import com.occaecat.hush.ui.HeadsetAlertDialog
import com.occaecat.hush.ui.theme.HushTheme

/**
 * The quick panel: a translucent activity showing [HeadphonesPanel] over whatever is on screen. Opened by the
 * notification, the widgets and, through the neutral `com.occaecat.hush.action.DEVICE_PANEL` action, by plugins.
 */
class DeviceCardPanelActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val vm = HeadphonesController.get(this)
        vm.connectSaved()
        setContent {
            HushTheme {
                val state by vm.state.collectAsStateWithLifecycle()
                state.alert?.let { (type, actionType) -> HeadsetAlertDialog(type, actionType, vm::answerAlert) }
                HeadphonesPanel(
                    state = state,
                    vm = vm,
                    onDismiss = ::finish,
                    onOpenApp = {
                        startActivity(com.occaecat.hush.devices.appIntent(this))
                        finish()
                    },
                )
            }
        }
    }
}
