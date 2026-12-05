@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.occaecat.hush.ui

import androidx.compose.ui.res.stringResource
import com.occaecat.hush.sony.R as Res
import com.occaecat.hush.assistant.Assistant
import com.occaecat.hush.assistant.Assistants
import com.occaecat.hush.mdr.PeerDevice
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.BluetoothConnected
import androidx.compose.material.icons.outlined.BluetoothSearching
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.SegmentedListItem
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LooksTwo
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.SettingsSuggest
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Timelapse
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Surface
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.occaecat.hush.sony.R
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.occaecat.hush.HeadphonesState
import com.occaecat.hush.HeadphonesController
import com.occaecat.hush.Phase
import com.occaecat.hush.mdr.v1.FunctionType

/** What Sony's device sections open: dialogs, the guide, help, the headset check. */
class SonyDeviceUi {
    val dialogs = DialogState()
    var guide by mutableStateOf(false)
    var page by mutableStateOf<String?>(null)
}

/** Sony's cards on the shared Device page after its settings groups (sonySettings): multipoint and pairing. */
internal fun LazyStaggeredGridScope.sonyDevice(state: HeadphonesState, vm: HeadphonesController, ui: SonyDeviceUi) = with(ui) {
    val busy = state.audioSettling || state.phase != Phase.CONNECTED
    if (state.phase == Phase.CONNECTED || state.phase == Phase.RECONNECTING) {
        // Multipoint, the headset's source list and pairing mode; models with none of them get no section.
        val hasConnection = state.peers != null || state.has(FunctionType.PAIRING_DEVICE_MANAGEMENT_CLASSIC_BT) ||
            state.generalSettings.values.any { it.title == "MULTIPOINT_SETTING" }
        if (hasConnection) item { ConnectionSection(state, vm, busy, dialogs, ItemWidth) }
    }
    item { SonyBackground(ItemWidth) }
}

/**
 * The tile, the My Devices card and Bluetooth settings start the session from the background, which Android only
 * allows an app exempt from battery optimization. Asked here, on the user's tap, never on start.
 */
@Composable
private fun SonyBackground(modifier: Modifier) {
    val context = LocalContext.current
    val power = context.getSystemService(android.os.PowerManager::class.java)
    var exempt by remember { mutableStateOf(power.isIgnoringBatteryOptimizations(context.packageName)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        exempt = power.isIgnoringBatteryOptimizations(context.packageName)
        onPauseOrDispose {}
    }
    if (exempt) return
    Column(modifier) {
        SectionHeader(stringResource(Res.string.background), top = Space.s)
        SegmentedGroup {
            ValueRow(0, 1, Icons.Outlined.PowerSettingsNew, stringResource(Res.string.connect_from_the_background),
                stringResource(Res.string.lets_the_tile_and_bluetooth_settings)) {
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                            .setData(android.net.Uri.parse("package:" + context.packageName))
                    )
                }
            }
        }
    }
}

/** Sony's rows in the shared About group. */
internal fun sonyAbout(ui: SonyDeviceUi, state: HeadphonesState, debuggable: Boolean) = listOfNotNull(
    com.occaecat.hush.devices.AboutRow(Icons.AutoMirrored.Outlined.HelpOutline, "Help", "Guide, tour and Sony support") { ui.page = "help" },
    // The WH-1000XM4 is the model Hush was built on; every other one gets the self test.
    if (debuggable || state.modelName?.contains("WH-1000XM4", ignoreCase = true) != true) {
        com.occaecat.hush.devices.AboutRow(Icons.Outlined.FactCheck, "Headset check", "Test this model and email the results") { ui.page = "check" }
    } else null,
)

@Composable
internal fun SonyDeviceOverlays(state: HeadphonesState, ui: SonyDeviceUi) = with(ui) {
    DialogHost(dialogs)
    if (guide) GuidePage(state) { guide = false }
    when (val p = page) {
        null -> {}
        "help" -> HelpPage(state, onGuide = { page = null; guide = true }, onTour = { page = "tour" }) { page = null }
        "tour" -> TourPage(state) { page = null }
        "check" -> HeadsetCheckPage(state) { page = null }
        else -> {}
    }
}

/** In the shared device card's action row: connect or disconnect, and turn the headset off. */
@Composable
internal fun RowScope.SonyCardActions(state: HeadphonesState, vm: HeadphonesController) {
    var confirm by remember { mutableStateOf(false) }
    val name = state.modelName ?: state.displayName
    val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)
    val live = state.phase == Phase.CONNECTED || state.phase == Phase.CONNECTING || state.phase == Phase.RECONNECTING
    FilledTonalButton(onClick = { if (live) vm.release() else state.address?.let(vm::connect) }, Modifier.weight(1f), contentPadding = pad) {
        Icon(if (live) Icons.Outlined.LinkOff else Icons.Outlined.Link, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
        Text(if (live) stringResource(Res.string.disconnect) else stringResource(Res.string.connect), maxLines = 1)
    }
    if (state.phase == Phase.CONNECTED) FilledTonalButton(onClick = { confirm = true }, Modifier.weight(1f), contentPadding = pad) {
        Icon(Icons.Outlined.PowerSettingsNew, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(Res.string.power_off), maxLines = 1)
    }
    if (confirm) ConfirmDialog(stringResource(Res.string.turn_on_the_headphones_with_their),
        onConfirm = { vm.powerOff() }, onDismiss = { confirm = false }, title = stringResource(Res.string.turn_off_2, name), confirm = stringResource(Res.string.power_off))
}

/**
 * Multipoint and pairing. The XM4 doesn't report its other connections (no PAIRING_DEVICE_MANAGEMENT function),
 * but it does take Sound Connect's pairing-mode command, so a second source can be paired from here; headsets
 * that do report their paired sources list them on the shared Connected devices page ([SonyMultipoint]).
 */
@Composable
private fun ConnectionSection(state: HeadphonesState, vm: HeadphonesController, busy: Boolean, dialogs: DialogState, modifier: Modifier) {
    val multipoint = state.generalSettings.values.firstOrNull { it.title == "MULTIPOINT_SETTING" }
    val mpOn = multipoint?.let { state.generalValues[it.id] }
    val peers = state.peers
    // Who is connected right now: the shell's page, opened from here so everything about multipoint is in one place.
    val hostsRow = com.occaecat.hush.devices.LocalConnectedDevicesRow.current
    Column(modifier) {
        SectionHeader(stringResource(Res.string.multipoint), top = Space.s)
        SegmentedGroup {
            val rows = buildList<@Composable (Int, Int) -> Unit> {
                if (hostsRow != null) add { i, n -> hostsRow(i, n) }
                if (multipoint != null && mpOn != null) add { i, n ->
                    SwitchRow(i, n, Icons.Outlined.LooksTwo, Labels.gsTitle(multipoint.title), Labels.gsSupporting(multipoint.title),
                        mpOn, enabled = !busy && state.generalEnabled[multipoint.id] != false) { v ->
                        dialogs.confirmReconnect(if (v) "LDAC cannot be used while this is on." else null) { vm.setGeneralSetting(multipoint.id, v) }
                    }
                }
                // Pairing mode is a table-2 peripheral command: only for headsets with source management or multipoint.
                if (state.has(FunctionType.PAIRING_DEVICE_MANAGEMENT_CLASSIC_BT) || multipoint != null) add { i, n ->
                    SegmentedListItem(
                        onClick = {
                            when {
                                state.pairingMode -> vm.setPairingMode(false)
                                // The headset only goes discoverable with multipoint on; offer to turn it on first.
                                mpOn == false && multipoint != null -> dialogs.confirmReconnect(
                                    "Pairing another device needs multipoint, and LDAC cannot be used while it is on. " +
                                        "When the headphones are back, tap Pair a new device again.",
                                ) { vm.setGeneralSetting(multipoint.id, true) }
                                else -> vm.setPairingMode(true)
                            }
                        },
                        enabled = !busy,
                        shapes = segShapes(index = i, count = n),
                        colors = ListItemDefaults.colors(
                            containerColor = if (state.pairingMode) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                        leadingContent = {
                            if (state.pairingMode) LoadingIndicator(Modifier.size(40.dp)) else LeadIcon(Icons.Outlined.BluetoothSearching)
                        },
                        supportingContent = {
                            Text(
                                if (state.pairingMode) stringResource(Res.string.pairing_mode_hint, state.modelName ?: stringResource(Res.string.the_headphones))
                                else if (mpOn == false) stringResource(Res.string.needs_multipoint_tap_to_turn_it)
                                else stringResource(Res.string.another_phone_tablet_or_laptop),
                            )
                        },
                        trailingContent = if (state.pairingMode) null else {
                            { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        },
                        content = { Text(if (state.pairingMode) stringResource(Res.string.pairing_mode_on) else stringResource(Res.string.pair_a_new_device)) },
                    )
                }
            }
            rows.forEachIndexed { i, r -> r(i, rows.size) }
        }
        if (peers == null && mpOn == true) {
            Text(stringResource(Res.string.these_headphones_don_t_report_which),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Space.m, vertical = Space.s),
            )
        }
    }
}
