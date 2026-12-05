package com.occaecat.hush.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.SelectableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.occaecat.hush.devices.DeviceController
import com.occaecat.hush.devices.DeviceState
import com.occaecat.hush.devices.NoiseUi
import com.occaecat.hush.devices.Tab
import com.occaecat.hush.tv.R

/** Noise control and the switches a device puts on Listen. */
@Composable
fun ListenScreen(state: DeviceState, controller: DeviceController, noiseUi: NoiseUi?, session: SessionActions) {
    val dialogs = rememberDialogState()
    val noise = remember(controller) { controller.noise }
    val groups = controller.settings().on(Tab.LISTEN)
    val quickSettings = stringResource(R.string.quick_settings)
    SectionScaffold(stringResource(R.string.listen)) {
        if (!sessionBanner(state, session)) return@SectionScaffold
        if (noise != null && noiseUi != null) {
            val modes = noise.modes
            item { SectionHeader(stringResource(R.string.noise_control)) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(Tv.Gap)) {
                    modes.forEach { mode ->
                        ModeTile(painterResource(mode.icon), mode.title, mode.id == noiseUi.active, Modifier.weight(1f)) { noise.setMode(mode.id) }
                    }
                }
            }
            // The level and Focus on voice belong to the mode that has them, while it is the active one.
            if (modes.firstOrNull { it.id == noiseUi.active }?.hasOptions == true) {
                noiseUi.level?.let { level ->
                    item(key = "level") {
                        StepperRow(Icons.Outlined.Hearing, level.title, level.value, level.range) { noise.setLevel(it, dragging = false) }
                    }
                }
                noiseUi.voiceFocus?.let { on ->
                    item(key = "focus") {
                        SwitchRow(
                            Icons.Outlined.RecordVoiceOver, stringResource(R.string.focus_on_voice),
                            stringResource(R.string.let_voices_through_keep_the_noise), on, onCheckedChange = noise::setVoiceFocus,
                        )
                    }
                }
            }
        }
        settingsGroups(groups, dialogs, untitled = quickSettings)
    }
    DialogHost(dialogs)
}

/** One noise mode. The selected one keeps a primary tint even while another tile has focus. */
@Composable
private fun ModeTile(icon: Painter, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        selected = selected,
        onClick = onClick,
        modifier = modifier.height(Tv.ModeTile),
        shape = SelectableSurfaceDefaults.shape(MaterialTheme.shapes.large),
        colors = SelectableSurfaceDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            focusedContainerColor = MaterialTheme.colorScheme.inverseSurface,
            focusedContentColor = MaterialTheme.colorScheme.inverseOnSurface,
            focusedSelectedContainerColor = MaterialTheme.colorScheme.primary,
            focusedSelectedContentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        scale = SelectableSurfaceDefaults.scale(focusedScale = Tv.TileFocus),
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Icon(icon, null, Modifier.size(28.dp))
            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        }
    }
}
