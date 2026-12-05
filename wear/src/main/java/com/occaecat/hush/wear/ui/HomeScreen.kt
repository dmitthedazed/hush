package com.occaecat.hush.wear.ui

import androidx.compose.ui.res.stringResource
import com.occaecat.hush.wear.R as Res
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SettingsBluetooth
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ButtonGroup
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconToggleButton
import androidx.wear.compose.material3.IconToggleButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.occaecat.hush.Phase
import com.occaecat.hush.link.Command
import com.occaecat.hush.link.HushLink
import com.occaecat.hush.wear.hub.Label
import com.occaecat.hush.link.NoiseMode
import com.occaecat.hush.wear.hub.HubState
import com.occaecat.hush.wear.hub.HushHub
import com.occaecat.hush.wear.hub.Route
import com.occaecat.hush.wear.hub.RoutePref
import com.occaecat.hush.wear.hub.WearLabels

@Composable
fun HomeScreen(
    hub: HushHub,
    onAmbient: () -> Unit,
    onEqualizer: () -> Unit,
    onConnection: () -> Unit,
    onOpenOnPhone: () -> Unit,
) {
    val s by hub.state.collectAsStateWithLifecycle()
    val snap = s.snapshot
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()

    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            when {
                snap.connected -> EdgeButton(
                    onClick = onConnection,
                    buttonSize = EdgeButtonSize.ExtraSmall,
                    colors = ButtonDefaults.filledTonalButtonColors(),
                ) { Icon(Icons.Rounded.SettingsBluetooth, contentDescription = stringResource(Res.string.connection)) }
                s.needsSetup -> EdgeButton(onClick = onConnection, buttonSize = EdgeButtonSize.Medium) { Text(stringResource(Res.string.set_up)) }
                else -> EdgeButton(
                    onClick = { hub.perform(Command.Connect) },
                    buttonSize = EdgeButtonSize.Medium,
                    enabled = !snap.busy,
                ) { Text(if (snap.busy) stringResource(Res.string.connecting_2) else stringResource(Res.string.connect)) }
            }
        },
    ) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            item { Hero(s, Modifier.fillMaxWidth().scrollFade(this, spec)) }

            if (snap.connected) {
                item {
                    ModeGroup(
                        snap.mode,
                        snap.modes,
                        Modifier.fillMaxWidth().transformedHeight(this, spec),
                        SurfaceTransformation(spec),
                    ) { hub.perform(Command.SetMode(it)) }
                }
                item {
                    Text(
                        WearLabels.mode(snap.mode).text(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().scrollFade(this, spec),
                    )
                }
                if (snap.mode == NoiseMode.AMBIENT) {
                    snap.ambientMax?.let { max ->
                        item {
                            ListButton(
                                spec, label = stringResource(Res.string.ambient_level), secondary = stringResource(Res.string.level_of, snap.ambientLevel, max),
                                icon = { Icon(painterResource(com.occaecat.hush.wear.R.drawable.ic_w_ambient), null) },
                                onClick = onAmbient,
                            )
                        }
                    }
                    snap.voiceFocus?.let { on ->
                        item {
                            ListSwitch(spec, stringResource(Res.string.voice_focus), on, Icons.Rounded.RecordVoiceOver) {
                                hub.perform(Command.SetVoiceFocus(it))
                            }
                        }
                    }
                }
                if (snap.eqPresets.isNotEmpty() || snap.eqPreset != null) item {
                    ListButton(
                        spec, label = stringResource(Res.string.equalizer),
                        secondary = snap.eqPresets.firstOrNull { it.id == snap.eqPreset }?.name ?: WearLabels.NONE,
                        icon = { Icon(Icons.Rounded.Equalizer, null) }, onClick = onEqualizer,
                    )
                }
                for (t in snap.toggles) item(key = "toggle:${t.id}") {
                    ListSwitch(spec, t.label, t.on, toggleIcon(t.id)) { hub.perform(Command.SetToggle(t.id, it)) }
                }
            } else if (s.needsSetup) {
                item {
                    Text(stringResource(Res.string.open_hush_on_your_phone_or),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    )
                }
            }

            if (!s.needsSetup) item { ListHeader { Text(stringResource(Res.string.more)) } }
            if (!s.needsSetup) item {
                ListButton(
                    spec, label = stringResource(Res.string.connection),
                    secondary = WearLabels.routeSummary(s.pref, s.route).text(),
                    icon = { Icon(Icons.Rounded.Tune, null) }, onClick = onConnection,
                )
            }
            if (s.phoneReachable) item {
                ListButton(
                    spec, label = stringResource(Res.string.all_settings), secondary = stringResource(Res.string.open_on_phone),
                    icon = { Icon(Icons.Rounded.SmartDisplay, null) }, onClick = onOpenOnPhone,
                )
            }
        }
    }
}

/** A [Label] as text in a composable: it follows the locale like any string resource. */
@Composable
fun Label.text(): String = when (this) {
    is Label.Plain -> text
    is Label.Res -> stringResource(id, *args.map { if (it is Label) it.text() else it }.toTypedArray())
}

/**
 * For items that are not Material surfaces (the hero, plain labels): keep the measured height so nothing below
 * slides under them, and scale/fade the whole item as it reaches the curved edge instead.
 */
private fun Modifier.scrollFade(scope: TransformingLazyColumnItemScope, spec: TransformationSpec): Modifier =
    with(scope) {
        graphicsLayer {
            with(spec) {
                applyContainerTransformation(scrollProgress)
                applyContentTransformation(scrollProgress)
            }
        }
    }

/** Battery ring around the headphones glyph, name and status underneath. */
@Composable
private fun Hero(s: HubState, modifier: Modifier) {
    val snap = s.snapshot
    Column(modifier.padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            when {
                snap.busy -> CircularProgressIndicator(modifier = Modifier.size(64.dp), strokeWidth = 4.dp)
                snap.connected && snap.battery != null -> CircularProgressIndicator(
                    progress = { snap.battery!! / 100f },
                    modifier = Modifier.size(64.dp),
                    strokeWidth = 5.dp,
                    colors = if (WearLabels.isLow(snap.battery!!)) ProgressIndicatorDefaults.colors(
                        indicatorColor = MaterialTheme.colorScheme.error,
                    ) else ProgressIndicatorDefaults.colors(),
                )
            }
            Icon(
                painterResource(com.occaecat.hush.wear.R.drawable.ic_xm4),
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = if (snap.connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            WearLabels.name(snap).text(),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            if (snap.phase == Phase.FAILED && s.route == Route.WATCH) s.watchError ?: stringResource(Res.string.couldn_t_connect)
            else WearLabels.status(snap, s.route, s.phoneReachable).text(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The glyph for a headset's on/off feature; the link only names it. */
private fun toggleIcon(id: String) = when (id) {
    HushLink.TOGGLE_SPEAK_TO_CHAT -> Icons.Rounded.Forum
    HushLink.TOGGLE_UPSCALING -> Icons.Rounded.GraphicEq
    else -> Icons.Rounded.Tune
}

/** NC / Ambient / Off: an expressive group whose pressed button grows and whose active button morphs its shape. */
@Composable
private fun ModeGroup(
    mode: NoiseMode?,
    modes: List<NoiseMode>,
    modifier: Modifier,
    transformation: androidx.wear.compose.material3.SurfaceTransformation,
    onSelect: (NoiseMode) -> Unit,
) {
    // The group carries the list transformation; its buttons stay untransformed (no double scaling).
    ButtonGroup(modifier, transformation = transformation) {
        for (m in modes) {
            val source = remember { MutableInteractionSource() }
            IconToggleButton(
                checked = mode == m,
                onCheckedChange = { onSelect(m) },
                interactionSource = source,
                shapes = IconToggleButtonDefaults.animatedShapes(),
                modifier = Modifier.weight(1f).animateWidth(source),
            ) {
                Icon(painterResource(WearLabels.modeIcon(m)), contentDescription = WearLabels.mode(m).text())
            }
        }
    }
}

@Composable
private fun TransformingLazyColumnItemScope.ListButton(
    spec: TransformationSpec,
    label: String,
    secondary: String?,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
        transformation = SurfaceTransformation(spec),
        colors = ButtonDefaults.filledTonalButtonColors(),
        icon = { icon() },
        secondaryLabel = secondary?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    )
}

@Composable
private fun TransformingLazyColumnItemScope.ListSwitch(
    spec: TransformationSpec,
    label: String,
    checked: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onChange: (Boolean) -> Unit,
) {
    SwitchButton(
        checked = checked,
        onCheckedChange = onChange,
        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
        transformation = SurfaceTransformation(spec),
        icon = { Icon(icon, null) },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    )
}
