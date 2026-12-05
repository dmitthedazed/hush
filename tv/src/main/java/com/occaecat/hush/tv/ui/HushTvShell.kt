package com.occaecat.hush.tv.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Battery2Bar
import androidx.compose.material.icons.outlined.Battery4Bar
import androidx.compose.material.icons.outlined.Battery6Bar
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BatteryFull
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.ModalNavigationDrawer
import androidx.tv.material3.NavigationDrawerItem
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import androidx.tv.material3.rememberDrawerState
import com.occaecat.hush.devices.Device
import com.occaecat.hush.devices.DeviceController
import com.occaecat.hush.devices.DeviceState
import com.occaecat.hush.devices.NoiseMode
import com.occaecat.hush.devices.NoiseUi
import com.occaecat.hush.tv.R
import kotlinx.coroutines.flow.MutableStateFlow

enum class Section(@StringRes val label: Int, val icon: ImageVector) {
    LISTEN(R.string.listen, Icons.Outlined.Headphones),
    SOUND(R.string.sound, Icons.Outlined.GraphicEq),
    DEVICE(R.string.device, Icons.Outlined.Tune),
}

/**
 * TV home for one pair of headphones of any brand: the modal navigation drawer (collapsed to icons, expands over
 * the content while focused), a status pane with the render, and the section content, all drawn from what
 * [controller] reports and can do. Back from the content returns to the drawer; back from the drawer leaves the
 * app, as the TV navigation guide asks.
 */
@Composable
fun HushTvShell(device: Device, controller: DeviceController, onSwitch: () -> Unit, onForget: () -> Unit) {
    var section by rememberSaveable { mutableStateOf(Section.LISTEN) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val itemFocus = remember { Section.entries.associateWith { FocusRequester() } }
    val contentFocus = remember { FocusRequester() }
    var contentHasFocus by remember { mutableStateOf(false) }

    val state by controller.state.collectAsStateWithLifecycle()
    val noise = remember(controller) { controller.noise }
    val noiseUi by remember(noise) { noise?.state ?: MutableStateFlow(null) }.collectAsStateWithLifecycle()
    val session = remember(controller, onSwitch) { SessionActions(retry = controller::reconnect, choose = onSwitch) }

    // The headphones' own questions come up over whichever section is showing.
    controller.prompt?.collectAsStateWithLifecycle()?.value?.let { PromptDialog(it) }

    BackHandler(enabled = contentHasFocus) { runCatching { itemFocus.getValue(section).requestFocus() } }

    // Modal: the expanded drawer floats over a scrim instead of squeezing the content beside it.
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            Column(
                Modifier
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = Tv.Gap, vertical = Tv.TopMargin),
                verticalArrangement = Arrangement.spacedBy(Tv.Small, Alignment.CenterVertically),
            ) {
                Section.entries.forEach { s ->
                    NavigationDrawerItem(
                        selected = section == s,
                        onClick = {
                            section = s
                            runCatching { contentFocus.requestFocus() }
                        },
                        modifier = Modifier
                            .focusRequester(itemFocus.getValue(s))
                            // Moving through the drawer previews each section, like the TV catalog app.
                            .onFocusChanged { if (it.isFocused) section = s }
                            // ▶ enters the content through its restorer (last row in this section, else the
                            // first one), not by geometry, which would pick whatever row sits beside the item.
                            .onPreviewKeyEvent { e ->
                                if (e.key == Key.DirectionRight && e.type == KeyEventType.KeyDown) {
                                    runCatching { contentFocus.requestFocus() }; true
                                } else false
                            },
                        // The collapsed drawer shows the icon alone, so it names the section.
                        leadingContent = { Icon(s.icon, stringResource(s.label)) },
                    ) { Text(stringResource(s.label)) }
                }
            }
        },
    ) {
        Surface(
            Modifier.fillMaxSize(),
            colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
        ) {
            Row(Modifier.fillMaxSize().padding(start = Tv.CollapsedDrawer + Tv.Gap, end = Tv.SideMargin)) {
                StatusPane(
                    controller, state, noise?.modes.orEmpty(), noiseUi,
                    Modifier.width(Tv.StatusPane).fillMaxHeight().padding(vertical = Tv.TopMargin),
                )
                Spacer(Modifier.width(Tv.Gutter))
                AnimatedContent(
                    targetState = section,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .focusRequester(contentFocus)
                        .focusRestorer()
                        .onFocusChanged { contentHasFocus = it.hasFocus },
                    label = "section",
                ) { s ->
                    when (s) {
                        Section.LISTEN -> ListenScreen(state, controller, noiseUi, session)
                        Section.SOUND -> SoundScreen(state, controller, session)
                        Section.DEVICE -> DeviceScreen(device, state, controller, session, onSwitch, onForget)
                    }
                }
            }
        }
    }
    // Land in the content on launch: the first thing the user sees is focused, the drawer is one ◀ away.
    LaunchedEffect(Unit) { runCatching { contentFocus.requestFocus() } }
}

@Composable
private fun StatusPane(controller: DeviceController, state: DeviceState, modes: List<NoiseMode>, noise: NoiseUi?, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.Center) {
        Box(Modifier.fillMaxWidth().height(Tv.StatusPane), contentAlignment = Alignment.Center) {
            BrandTheme { controller.Render(Modifier.fillMaxSize(), state.connection == com.occaecat.hush.devices.Connection.CONNECTED) }
        }
        Spacer(Modifier.height(Tv.Gap))
        Text(state.name, style = MaterialTheme.typography.titleLarge, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(
            when (val line = statusLine(state)) {
                is Line.Fixed -> stringResource(line.id)
                is Line.Said -> line.text
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
        )
        state.battery?.takeIf { state.connected }?.let { level ->
            Spacer(Modifier.height(Tv.Gap))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    batteryGlyph(level, state.charging).icon, stringResource(R.string.battery),
                    Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.percent, level), style = MaterialTheme.typography.titleMedium)
                if (state.charging) {
                    Spacer(Modifier.width(Tv.Small))
                    Text(
                        stringResource(R.string.charging),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        val chips = statusChips(state, modes, noise)
        if (chips.isNotEmpty()) {
            Spacer(Modifier.height(Tv.Small))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { chips.forEach { Tag(it) } }
        }
    }
}

@Composable
private fun Tag(text: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        colors = SurfaceDefaults.colors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Text(text, Modifier.padding(horizontal = Tv.Small, vertical = 3.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

private val BatteryGlyph.icon get() = when (this) {
    BatteryGlyph.CHARGING -> Icons.Outlined.BatteryChargingFull
    BatteryGlyph.FULL -> Icons.Outlined.BatteryFull
    BatteryGlyph.HIGH -> Icons.Outlined.Battery6Bar
    BatteryGlyph.HALF -> Icons.Outlined.Battery4Bar
    BatteryGlyph.LOW -> Icons.Outlined.Battery2Bar
}
