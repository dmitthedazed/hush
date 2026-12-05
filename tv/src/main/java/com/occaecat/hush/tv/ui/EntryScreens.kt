package com.occaecat.hush.tv.ui

import androidx.compose.ui.res.stringResource
import com.occaecat.hush.tv.R as Res
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.occaecat.hush.devices.Candidate
import com.occaecat.hush.devices.Device
import com.occaecat.hush.devices.icon
import com.occaecat.hush.tv.R

/** Full-screen two-pane layout for the screens before a session: render on the left, the task on the right. */
@Composable
private fun EntryLayout(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        Modifier.fillMaxSize(),
        colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = Tv.SideMargin, vertical = Tv.TopMargin),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painterResource(R.drawable.xm4_angle), null,
                Modifier.fillMaxHeight(0.8f).width(Tv.EntryRender),
                contentScale = ContentScale.Fit,
            )
            Spacer(Modifier.width(Tv.Gutter * 2))
            Column(Modifier.weight(1f)) { content() }
        }
    }
}

@Composable
fun PermissionScreen(onGrant: () -> Unit) {
    val focus = remember { FocusRequester() }
    EntryLayout {
        Text(stringResource(Res.string.hush), style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(Tv.Small))
        Text(stringResource(Res.string.control_your_headphones_from_the),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Tv.Gutter))
        Text(stringResource(Res.string.hush_needs_the_nearby_devices_permission),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Tv.Gutter))
        Button(onClick = onGrant, modifier = Modifier.focusRequester(focus)) {
            Icon(Icons.Outlined.Bluetooth, null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
            Text(stringResource(Res.string.allow))
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

/**
 * The headphones Hush already knows (connected or not) and the ones a brand module can see paired with this TV.
 * Nothing here names a brand: [brandOf] is the module's own name for itself.
 */
@Composable
fun DevicePickerScreen(
    devices: List<Device>,
    found: List<Candidate>,
    brandOf: (moduleId: String) -> String,
    onRefresh: () -> Unit,
    onOpen: (Device) -> Unit,
    onAdd: (Candidate) -> Unit,
) {
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    val empty = devices.isEmpty() && found.isEmpty()
    // Coming back from Bluetooth settings: show what was just paired.
    LifecycleResumeEffect(Unit) {
        onRefresh()
        onPauseOrDispose {}
    }
    EntryLayout {
        Text(stringResource(Res.string.choose_headphones), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(Res.string.pair_them_with_the_tv_first),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Tv.Gutter))
        LazyColumn(
            Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(Tv.Small),
        ) {
            itemsIndexed(devices, key = { _, d -> d.key }) { i, d ->
                PickerRow(
                    d.transport.icon, d.name,
                    stringResource(if (d.active) Res.string.connected_brand else Res.string.used_before, brandOf(d.moduleId)),
                    if (i == 0) Modifier.focusRequester(focus) else Modifier,
                ) { onOpen(d) }
            }
            itemsIndexed(found, key = { _, c -> c.key }) { i, c ->
                PickerRow(
                    c.transport.icon, c.name, brandOf(c.moduleId),
                    if (i == 0 && devices.isEmpty()) Modifier.focusRequester(focus) else Modifier,
                ) { onAdd(c) }
            }
        }
        if (empty) {
            Text(stringResource(Res.string.no_supported_headphones_paired_yet),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(Tv.Gutter))
        Row(horizontalArrangement = Arrangement.spacedBy(Tv.Gap)) {
            Button(
                onClick = { openPairing(context) },
                modifier = if (empty) Modifier.focusRequester(focus) else Modifier,
            ) {
                Icon(Icons.Outlined.Bluetooth, null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(Res.string.pair_headphones))
            }
            OutlinedButton(onClick = onRefresh) {
                Icon(Icons.Outlined.Refresh, null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(Res.string.refresh))
            }
        }
    }
    LaunchedEffect(empty) { runCatching { focus.requestFocus() } }
}

@Composable
private fun PickerRow(icon: androidx.compose.ui.graphics.vector.ImageVector, name: String, supporting: String, modifier: Modifier, onClick: () -> Unit) {
    ListItem(
        selected = false,
        onClick = onClick,
        modifier = modifier,
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        scale = ListItemDefaults.scale(focusedScale = Tv.RowFocus),
        leadingContent = { Icon(icon, null, Modifier.size(ListItemDefaults.IconSize)) },
        headlineContent = { Text(name) },
        supportingContent = { Text(supporting) },
    )
}

/**
 * Google TV has no ACTION_BLUETOOTH_SETTINGS activity; pairing lives in TV Settings' "Remotes & accessories",
 * reached through CONNECT_INPUT. Fall back to the phone-style action (other Android TV builds), then Settings.
 */
private fun openPairing(context: android.content.Context) {
    val candidates = listOf(
        Intent("com.google.android.intent.action.CONNECT_INPUT"),
        Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )
    candidates.firstOrNull { it.resolveActivity(context.packageManager) != null }
        ?.let { runCatching { context.startActivity(it) } }
}
