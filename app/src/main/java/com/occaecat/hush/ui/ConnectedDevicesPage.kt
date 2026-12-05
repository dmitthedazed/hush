package com.occaecat.hush.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.BluetoothConnected
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.occaecat.hush.R
import com.occaecat.hush.devices.Multipoint
import com.occaecat.hush.devices.MultipointHost
import com.occaecat.hush.devices.MultipointState

/** "2 of 2 connected · no free slot", from what the headphones say fits. */
@Composable
private fun slotsLine(m: MultipointState): String {
    val n = m.connected.size
    val max = m.maxConnected ?: return stringResource(R.string.hosts_slots_unknown, n)
    val free = m.freeSlots ?: 0
    return if (free == 0) stringResource(R.string.hosts_slots_full, n, max)
    else pluralStringResource(R.plurals.hosts_slots_free, free, n, max, free)
}

/** The Device tab's way in: one row with how many hosts are connected. */
@Composable
fun ConnectedDevicesRow(index: Int, count: Int, multipoint: Multipoint, open: () -> Unit) {
    val m by multipoint.state.collectAsState()
    ValueRow(
        index, count, Icons.Outlined.Devices, stringResource(R.string.hosts_title),
        m?.let { s -> s.maxConnected?.let { stringResource(R.string.hosts_row_summary_slots, s.connected.size, it) } ?: stringResource(R.string.hosts_slots_unknown, s.connected.size) },
        modifier = Modifier.sharedPage("hosts"), onClick = open,
    )
}

/**
 * Who the headphones are connected to, how many fit, and a way to make one let go. Drawn for any device with the
 * [Multipoint] capability; nothing here knows the brand.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ConnectedDevicesPage(multipoint: Multipoint, name: String, connected: Boolean, onClose: () -> Unit) {
    val m by multipoint.state.collectAsState()
    LaunchedEffect(multipoint, connected) { if (connected) multipoint.refresh() }
    var dropping by remember { mutableStateOf<MultipointHost?>(null) }
    var forgetting by remember { mutableStateOf<MultipointHost?>(null) }

    FullScreenPage(stringResource(R.string.hosts_title), onClose) {
        val s = m
        when {
            !connected -> Status(stringResource(R.string.hosts_not_connected), busy = false)
            s == null -> Status(stringResource(R.string.hosts_reading), busy = true)
            s.hosts.isEmpty() -> Status(stringResource(R.string.hosts_none), busy = false)
            else -> {
                val on = s.connected
                val off = s.hosts.filterNot { it.connected }
                if (on.isNotEmpty()) {
                    SectionHeader(stringResource(R.string.hosts_connected_section))
                    SegmentedGroup {
                        on.forEachIndexed { i, h ->
                            HostRow(i, on.size, h, multipoint, onDisconnect = { if (h.thisPhone) dropping = h else multipoint.disconnect(h.id) }) { forgetting = h }
                        }
                    }
                }
                Note(listOfNotNull(slotsLine(s), stringResource(R.string.hosts_full_hint).takeIf { s.full && off.isNotEmpty() }, s.note).joinToString("\n"))
                if (off.isNotEmpty()) {
                    SectionHeader(stringResource(R.string.hosts_paired_section))
                    SegmentedGroup {
                        off.forEachIndexed { i, h -> HostRow(i, off.size, h, multipoint, onDisconnect = {}) { forgetting = h } }
                    }
                }
            }
        }
    }

    dropping?.let { h ->
        ConfirmDialog(
            stringResource(R.string.hosts_disconnect_this_message),
            onConfirm = { multipoint.disconnect(h.id) }, onDismiss = { dropping = null },
            title = stringResource(R.string.hosts_disconnect_this_title), confirm = stringResource(R.string.hosts_disconnect),
        )
    }
    forgetting?.let { h ->
        ConfirmDialog(
            stringResource(R.string.hosts_forget_message, h.name),
            onConfirm = { multipoint.forget?.invoke(h.id) }, onDismiss = { forgetting = null },
            title = stringResource(R.string.hosts_forget_title, h.name), confirm = stringResource(R.string.hosts_remove),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Status(text: String, busy: Boolean) {
    Row(Modifier.padding(horizontal = Space.l, vertical = Space.l), verticalAlignment = Alignment.CenterVertically) {
        if (busy) { LoadingIndicator(Modifier.size(32.dp)); Spacer(Modifier.width(Space.m)) }
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HostRow(index: Int, count: Int, h: MultipointHost, multipoint: Multipoint, onDisconnect: () -> Unit, onForget: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val connect = multipoint.connect
    val primary: (() -> Unit)? = if (h.connected) onDisconnect else connect?.let { { it(h.id) } }
    val line = listOfNotNull(
        stringResource(R.string.hosts_this_phone).takeIf { h.thisPhone },
        stringResource(R.string.hosts_playing).takeIf { h.playing },
        stringResource(R.string.hosts_connected).takeIf { h.connected && !h.playing && !h.thisPhone },
    ).joinToString(" · ")
    SegmentedListItem(
        // The row itself opens the actions: one tap must never drop a connection by accident.
        onClick = { menu = true },
        shapes = segShapes(index = index, count = count),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        leadingContent = {
            LeadIcon(
                when {
                    h.thisPhone -> Icons.Outlined.Smartphone
                    h.connected -> Icons.Outlined.BluetoothConnected
                    else -> Icons.Outlined.Bluetooth
                },
                enabled = h.connected,
            )
        },
        supportingContent = line.takeIf { it.isNotEmpty() }?.let { { Text(it, color = if (h.playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) } },
        trailingContent = {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.hosts_more, h.name)) }
                DropdownMenu(menu, { menu = false }) {
                    if (primary != null) DropdownMenuItem(
                        text = { Text(stringResource(if (h.connected) R.string.hosts_disconnect else R.string.hosts_connect)) },
                        onClick = { menu = false; primary() },
                    )
                    if (multipoint.forget != null) DropdownMenuItem(
                        text = { Text(stringResource(R.string.hosts_forget)) }, onClick = { menu = false; onForget() },
                    )
                }
            }
        },
        content = { Text(h.name) },
    )
}
