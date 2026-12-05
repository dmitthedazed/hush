package com.occaecat.hush.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import com.occaecat.hush.tv.R

// The rows every section is made of. Icons are decoration: the row's text says what it is, so they carry no
// content description and a screen reader reads each row once.

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(start = 4.dp, top = Tv.Gap, bottom = Tv.Small),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** List rows rest on a tonal card colour and invert on focus, the TV focus system's colour indication. */
@Composable
private fun rowColors() = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant)

/** A whole-row toggle: OK flips it. The Switch is only an indicator, so focus never lands on it separately. */
@Composable
fun SwitchRow(
    icon: ImageVector,
    title: String,
    supporting: String?,
    checked: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val state = stringResource(if (checked) R.string.on else R.string.off)
    ListItem(
        selected = false,
        onClick = { onCheckedChange(!checked) },
        enabled = enabled,
        modifier = modifier.semantics { stateDescription = state },
        colors = rowColors(),
        scale = ListItemDefaults.scale(focusedScale = Tv.RowFocus),
        leadingContent = { Icon(icon, null, Modifier.size(ListItemDefaults.IconSize)) },
        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = supporting?.let { { Text(it, maxLines = 2) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
    )
}

/** A row that opens a choice or runs an action; shows the current value on the right. */
@Composable
fun ValueRow(
    icon: ImageVector,
    title: String,
    value: String?,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    ListItem(
        selected = false,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        colors = rowColors(),
        scale = ListItemDefaults.scale(focusedScale = Tv.RowFocus),
        leadingContent = { Icon(icon, null, Modifier.size(ListItemDefaults.IconSize)) },
        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = supporting?.let { { Text(it, maxLines = 2) } },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp))
            }
        },
    )
}

/** Read-only fact (firmware, address). Still focusable so the list scrolls with the D-pad. */
@Composable
fun InfoRow(icon: ImageVector, title: String, value: String, modifier: Modifier = Modifier) {
    ListItem(
        selected = false,
        onClick = {},
        modifier = modifier,
        colors = rowColors(),
        scale = ListItemDefaults.scale(focusedScale = 1f),
        leadingContent = { Icon(icon, null, Modifier.size(ListItemDefaults.IconSize)) },
        headlineContent = { Text(title) },
        trailingContent = { Text(value, style = MaterialTheme.typography.bodyMedium) },
    )
}

/**
 * The TV stand-in for a slider: tv-material has none, and a D-pad can't drag. Focus the row, then
 * ◀ ▶ step the value; the headset gets every step (the controller's outbox is conflated).
 */
@Composable
fun StepperRow(
    icon: ImageVector,
    title: String,
    value: Int,
    range: IntRange,
    modifier: Modifier = Modifier,
    format: (Int) -> String = { "$it" },
    onChange: (Int) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = {},
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .semantics {
                stateDescription = format(value)
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), range.first.toFloat()..range.last.toFloat(), (range.last - range.first - 1).coerceAtLeast(0))
            }
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionLeft -> { if (value > range.first) onChange(value - 1); true }
                    Key.DirectionRight -> { if (value < range.last) onChange(value + 1); true }
                    else -> false
                }
            },
        shape = ClickableSurfaceDefaults.shape(MaterialTheme.shapes.medium),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            focusedContainerColor = MaterialTheme.colorScheme.inverseSurface,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = Tv.RowFocus),
    ) {
        Column(Modifier.padding(horizontal = Tv.RowPadding, vertical = Tv.Gap)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(ListItemDefaults.IconSize))
                Spacer(Modifier.width(Tv.RowPadding))
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (focused) Text("◀  ", style = MaterialTheme.typography.labelLarge)
                Text(format(value), style = MaterialTheme.typography.titleMedium)
                if (focused) Text("  ▶", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(10.dp))
            val track = if (focused) MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.18f)
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
            val fill = if (focused) MaterialTheme.colorScheme.inversePrimary else MaterialTheme.colorScheme.primary
            val frac = (value - range.first).toFloat() / (range.last - range.first).coerceAtLeast(1)
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(track)) {
                Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(CircleShape).background(fill))
            }
        }
    }
}
