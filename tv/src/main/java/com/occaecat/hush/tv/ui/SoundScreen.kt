@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.occaecat.hush.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.FilterChip
import androidx.tv.material3.FilterChipDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.occaecat.hush.devices.DeviceController
import com.occaecat.hush.devices.DeviceState
import com.occaecat.hush.devices.Equalizer
import com.occaecat.hush.devices.Preset
import com.occaecat.hush.devices.Tab
import com.occaecat.hush.tv.R
import com.occaecat.hush.ui.EqUi
import kotlinx.coroutines.flow.MutableStateFlow

/** The equalizer, when the device has one, and the settings it puts on Sound. */
@Composable
fun SoundScreen(state: DeviceState, controller: DeviceController, session: SessionActions) {
    val dialogs = rememberDialogState()
    val equalizer = remember(controller) { controller.equalizer }
    val eq by remember(equalizer) { equalizer?.state ?: MutableStateFlow(null) }.collectAsStateWithLifecycle()
    val presetGroups by remember(equalizer) { equalizer?.presets ?: MutableStateFlow(emptyList()) }.collectAsStateWithLifecycle()
    val groups = controller.settings().on(Tab.SOUND)
    SectionScaffold(stringResource(R.string.sound)) {
        if (!sessionBanner(state, session)) return@SectionScaffold
        val ui = eq
        if (equalizer != null && ui != null) equalizer(equalizer, ui, presetGroups.flatMap { it.presets })
        settingsGroups(groups, dialogs)
    }
    DialogHost(dialogs)
}

private fun androidx.compose.foundation.lazy.LazyListScope.equalizer(equalizer: Equalizer, eq: EqUi, presets: List<Preset>) {
    item {
        Row(verticalAlignment = Alignment.Bottom) {
            SectionHeader(stringResource(R.string.equalizer), Modifier.weight(1f))
            Text(
                eq.preset,
                Modifier.padding(bottom = Tv.Small, end = 4.dp),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    if (presets.isNotEmpty()) item {
        LazyRow(
            state = rememberLazyListState(initialFirstVisibleItemIndex = presets.indexOfFirst { it.active }.coerceAtLeast(0)),
            horizontalArrangement = Arrangement.spacedBy(Tv.Small),
            contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp),
        ) {
            // Ids are a device's own and may repeat across its groups, so the position is the key.
            itemsIndexed(presets) { _, preset ->
                FilterChip(
                    selected = preset.active,
                    onClick = { equalizer.selectPreset(preset.id) },
                    leadingIcon = if (preset.active) {
                        { Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                    } else null,
                ) { Text(preset.name) }
            }
        }
    }
    if (eq.levels.isNotEmpty()) item {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Tv.Small)) {
            eq.levels.forEachIndexed { i, level ->
                EqBand(
                    eq.labels.getOrNull(i) ?: "${i + 1}", level, eq.bandRanges?.getOrNull(i) ?: eq.range,
                    eq.editable && eq.enabled, Modifier.weight(1f),
                ) { equalizer.setBand(i, it) }
            }
        }
    }
    if (eq.levels.isNotEmpty() && eq.editable) item {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = equalizer::reset) {
                Icon(Icons.Outlined.RestartAlt, null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.reset))
            }
            Spacer(Modifier.width(Tv.Gap))
            Text(
                stringResource(R.string.select_a_band_and_press_ok),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * One EQ band, in the equalizer's own steps around a flat centre line. A D-pad can't drag, so OK enters edit mode
 * (▲ ▼ change the level, OK or Back leave it); outside edit mode ▲ ▼ move focus normally. A band that can't be
 * changed (fixed presets) only shows its level.
 */
@Composable
private fun EqBand(label: String, level: Int, range: IntRange, editable: Boolean, modifier: Modifier, onChange: (Int) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary
    val value = signed(level)
    val name = stringResource(R.string.band, label)
    // With targetSdk 36 Back arrives through the predictive-back dispatcher, not as a key event, so leaving
    // edit mode needs its own (innermost, so it wins over the shell's) BackHandler.
    BackHandler(enabled = editing) { editing = false }
    Surface(
        onClick = { if (editable) editing = !editing },
        modifier = modifier
            .height(Tv.EqBand)
            .semantics(mergeDescendants = true) { contentDescription = name; stateDescription = value }
            .onFocusChanged { focused = it.isFocused; if (!it.isFocused) editing = false }
            .onPreviewKeyEvent { e ->
                if (!editing) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionUp -> { if (e.type == KeyEventType.KeyDown && level < range.last) onChange(level + 1); true }
                    Key.DirectionDown -> { if (e.type == KeyEventType.KeyDown && level > range.first) onChange(level - 1); true }
                    else -> false
                }
            },
        shape = ClickableSurfaceDefaults.shape(MaterialTheme.shapes.medium),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            focusedContainerColor = if (editing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.inverseSurface,
            focusedContentColor = if (editing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.inverseOnSurface,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = if (editing) Border(BorderStroke(2.dp, accent)) else Border.None,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = Tv.BandFocus),
    ) {
        Column(Modifier.fillMaxSize().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text((if (editing) "▲ " else "") + value + (if (editing) " ▼" else ""), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            val onFocusSurface = focused && !editing
            val track = if (onFocusSurface) MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.2f)
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
            val fill = if (onFocusSurface) MaterialTheme.colorScheme.inversePrimary else accent
            BoxWithConstraints(Modifier.weight(1f).width(Tv.Track).clip(CircleShape).background(track)) {
                // Fill from the flat centre line towards the level.
                val half = maxHeight / 2
                val len = half * bandFill(level, range)
                Box(Modifier.align(Alignment.Center).width(Tv.Track).height(2.dp).background(fill.copy(alpha = 0.5f)))
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = if (level >= 0) half - len else half)
                        .width(Tv.Track)
                        .height(len)
                        .background(fill),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, textAlign = TextAlign.Center)
        }
    }
}
