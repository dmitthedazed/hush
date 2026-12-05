@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.occaecat.hush.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.ExtensionOff
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.occaecat.hush.R
import com.occaecat.hush.plugin.PluginPermission
import com.occaecat.hush.plugins.PluginHost
import com.occaecat.hush.plugins.PluginInfo

/** What a permission lets a plugin do, in the user's words. */
@Composable
private fun PluginPermission.text(): String = stringResource(when (this) {
    PluginPermission.READ_STATE -> R.string.plugin_perm_read_state
    PluginPermission.DEVICE_IDENTITY -> R.string.plugin_perm_device_identity
    PluginPermission.SET_NOISE -> R.string.plugin_perm_set_noise
    PluginPermission.SET_TOGGLES -> R.string.plugin_perm_set_toggles
    PluginPermission.SCENES -> R.string.plugin_perm_scenes
    PluginPermission.CONNECTION -> R.string.plugin_perm_connection
    PluginPermission.VOLUME -> R.string.plugin_perm_volume
})

@Composable
private fun PluginInfo.statusLine(): String = when (status) {
    PluginInfo.Status.ON -> stringResource(if (bound) R.string.plugin_status_on else R.string.plugin_status_starting)
    PluginInfo.Status.OFF -> description ?: stringResource(R.string.plugin_status_off)
    PluginInfo.Status.SIGNATURE_CHANGED -> stringResource(R.string.plugin_status_signature)
    PluginInfo.Status.ASKS_MORE -> stringResource(R.string.plugin_status_asks_more)
    PluginInfo.Status.TOO_NEW -> stringResource(R.string.plugin_status_too_new)
}

/**
 * The plugins installed on the phone. Switching one on shows what it asks for first: that dialog is the consent, and
 * it is pinned to the plugin's signing certificate, so an update signed by someone else asks again.
 */
@Composable
fun PluginsPage(onClose: () -> Unit) {
    val context = LocalContext.current
    val plugins by PluginHost.plugins.collectAsState()
    // A plugin installed while this page was in the background shows up on return.
    LifecycleResumeEffect(Unit) {
        PluginHost.start(context)
        PluginHost.refresh()
        onPauseOrDispose {}
    }
    var asking by remember { mutableStateOf<PluginInfo?>(null) }

    FullScreenPage(stringResource(R.string.plugins_title), onClose) {
        if (plugins.isEmpty()) {
            EmptyState(Icons.Outlined.Extension, stringResource(R.string.plugins_none), stringResource(R.string.plugins_intro), polygon = MaterialShapes.Clover4Leaf)
        } else {
            Note(stringResource(R.string.plugins_intro))
            SectionHeader(stringResource(R.string.plugins_installed))
            SegmentedGroup {
                plugins.forEachIndexed { i, p ->
                    val icon = when (p.status) {
                        PluginInfo.Status.ON -> Icons.Outlined.Extension
                        PluginInfo.Status.SIGNATURE_CHANGED, PluginInfo.Status.ASKS_MORE -> Icons.Outlined.GppMaybe
                        else -> Icons.Outlined.ExtensionOff
                    }
                    SwitchRow(
                        i, plugins.size, icon, p.label, p.statusLine(),
                        checked = p.status == PluginInfo.Status.ON, enabled = p.status != PluginInfo.Status.TOO_NEW,
                    ) { on -> if (on) asking = p else PluginHost.disable(p.packageName) }
                }
            }
        }
        Note(stringResource(R.string.plugins_safety))
    }

    asking?.let { p ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(stringResource(R.string.plugin_consent_title, p.label)) },
            text = {
                Column {
                    if (p.status == PluginInfo.Status.SIGNATURE_CHANGED) {
                        Text(stringResource(R.string.plugin_consent_signature), color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(Space.s))
                    }
                    Text(stringResource(if (p.requested.isEmpty()) R.string.plugin_consent_nothing else R.string.plugin_consent_asks))
                    p.requested.forEach { Text("• " + it.text(), modifier = Modifier.padding(top = Space.xs)) }
                    if (p.unknown.isNotEmpty()) {
                        Spacer(Modifier.height(Space.s))
                        Text(stringResource(R.string.plugin_consent_unknown, p.unknown.joinToString()), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(Space.m))
                    Text(stringResource(R.string.plugin_consent_never), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(Space.s))
                    Text(
                        stringResource(R.string.plugin_consent_signer, p.packageName, p.certificate.take(16)),
                        style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { PluginHost.enable(p); asking = null }) { Text(stringResource(R.string.plugin_consent_allow)) } },
            dismissButton = { TextButton(onClick = { asking = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
