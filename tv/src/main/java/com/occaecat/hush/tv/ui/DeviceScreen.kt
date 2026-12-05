package com.occaecat.hush.tv.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.occaecat.hush.devices.Device
import com.occaecat.hush.devices.DeviceController
import com.occaecat.hush.devices.DeviceState
import com.occaecat.hush.devices.Tab
import com.occaecat.hush.tv.R

/** The device's own settings, what it says about itself, and what the TV can do with it: switch, forget, turn off. */
@Composable
fun DeviceScreen(
    device: Device,
    state: DeviceState,
    controller: DeviceController,
    session: SessionActions,
    onSwitch: () -> Unit,
    onForget: () -> Unit,
) {
    val dialogs = rememberDialogState()
    val groups = controller.settings().on(Tab.DEVICE)
    val powerOff = controller.powerOff
    val headphones = stringResource(R.string.headphones)
    val forgetMessage = stringResource(R.string.forget_message, device.name)
    val forget = stringResource(R.string.forget_button)
    val turnOffMessage = stringResource(R.string.turn_off_message)
    val turnOff = stringResource(R.string.turn_off_button)
    SectionScaffold(stringResource(R.string.device)) {
        if (sessionBanner(state, session)) {
            settingsGroups(groups, dialogs)
            // Serial numbers and the like stay on the phone, where they can be copied.
            state.details.forEach { group ->
                val rows = group.rows.filterNot { it.hidden }
                if (rows.isNotEmpty()) item { SectionHeader(group.title) }
                rows.forEach { row -> item { InfoRow(row.icon ?: Icons.Outlined.Info, row.title, row.value) } }
            }
        }

        item { SectionHeader(headphones) }
        item { ValueRow(Icons.Outlined.SwapHoriz, stringResource(R.string.switch_headphones), null, onClick = onSwitch) }
        item {
            ValueRow(Icons.Outlined.DeleteOutline, stringResource(R.string.forget, device.name), null) {
                dialogs.ask = Ask(headphones, forgetMessage, forget, onForget)
            }
        }
        if (powerOff != null) item {
            ValueRow(Icons.Outlined.PowerSettingsNew, stringResource(R.string.turn_off_headphones), null) {
                dialogs.ask = Ask(headphones, turnOffMessage, turnOff, powerOff)
            }
        }
    }
    DialogHost(dialogs)
}
