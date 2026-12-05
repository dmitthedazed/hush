@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.occaecat.hush.ui

import androidx.compose.ui.res.stringResource
import com.occaecat.hush.R as Res
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.occaecat.hush.devices.BlobRole
import com.occaecat.hush.devices.Connection
import com.occaecat.hush.devices.DeviceController
import com.occaecat.hush.devices.DeviceState
import com.occaecat.hush.devices.Feature
import com.occaecat.hush.devices.SettingsGroup
import com.occaecat.hush.devices.Source
import com.occaecat.hush.devices.Tab

/**
 * The one UI every device gets: Listen, Sound and Device built from what [c] reports and can do, with its own
 * sections slotted in. A device that can't do something simply has nothing there.
 */
@Composable
fun DeviceUi(c: DeviceController, key: String, tab: androidx.compose.runtime.MutableState<com.occaecat.hush.ui.Tab>? = null) {
    val s by c.state.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(c) {
        com.occaecat.hush.features.SleepTimer.target = c.sleepTarget ?: com.occaecat.hush.features.PhoneSleepTarget(context, s.name)
    }
    val open = c.openPage?.collectAsState()?.value
    // A notification asking for updates: the Device tab underneath, the Updates page on top.
    val nav = LocalNavigator.current
    LaunchedEffect(open) {
        if (open == "updates" || open == "firmware") {
            nav.push(Route.Updates(key))
            c.consumeOpenPage()
        }
    }
    c.Gate {
        val settings = c.settings()
        val activityOn = com.occaecat.hush.settings.AppSettings.values.collectAsState().value.activity
        DeviceShell(
            listen = { ListenPage(c, s, settings.filter { it.tab == Tab.LISTEN }) },
            sound = { SoundPage(c, s, key, settings.filter { it.tab == Tab.SOUND }) },
            device = { DevicePage(c, s, key, settings.filter { it.tab == Tab.DEVICE }) },
            openDevice = open,
            statusPane = c.statusPane,
            tabState = tab,
            activity = if (activityOn) ({
                ActivityTab(c.insights?.let { p -> p.key to { nav.push(Route.Insight(key, "hearing")) } })
            }) else null,
        )
        c.Overlays()
    }
}

// --- Listen --------------------------------------------------------------------------------------------------------

@Composable
private fun ListenPage(c: DeviceController, s: DeviceState, settings: List<SettingsGroup>) {
    val key = com.occaecat.hush.devices.LocalDeviceHost.current?.current?.key
    val showHero = LocalLayout.current.tabletopTop == null
    val colors = MaterialTheme.colorScheme
    TabScaffold(
        title = s.name,
        subtitle = s.subtitle,
        pinnedHero = if (showHero) ({ collapse ->
            ProductHero(
                name = s.name,
                collapse = collapse,
                connected = s.connected,
                busy = s.connection == Connection.CONNECTING,
                blobShape = s.blobShape ?: MaterialShapes.Cookie9Sided,
                blobColor = when {
                    !s.connected -> colors.surfaceContainerHighest
                    s.blobRole == BlobRole.TERTIARY -> colors.tertiaryContainer
                    s.blobRole == BlobRole.SECONDARY -> colors.secondaryContainer
                    else -> colors.primaryContainer
                },
                onTap = if (s.connection == Connection.CONNECTED) c::onHeroTap else null,
                tapLabel = stringResource(Res.string.refresh),
                image = { m -> c.Render(m, s.connected) },
                status = {
                    val label = s.statusLabel
                    when {
                        s.connected && s.batteries.isNotEmpty() -> BatteryStatus(s.batteries) { c.partImage(it) }
                        s.connected && label != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(label.first, null, Modifier.size(18.dp), tint = colors.primary)
                            Spacer(Modifier.width(Space.xs))
                            Text(label.second, style = MaterialTheme.typography.titleMedium)
                        }
                        s.connected -> {}
                        else -> Text(s.statusText ?: stringResource(Res.string.not_connected), style = MaterialTheme.typography.headlineSmallEmphasized)
                    }
                },
                shrinkStatus = !s.connected,
                chips = if (s.connected && s.heroChips.isNotEmpty()) ({
                    s.heroChips.forEach { chip ->
                        chip.logo?.let { LogoPill(it, chip.label, dimmed = chip.dimmed, tight = chip.tight) } ?: Pill(chip.label)
                    }
                }) else null,
            )
        }) else null,
    ) {
        s.banner?.let { wideItem("banner") { SettlingBanner(it, ItemWidth) } }
        // Disconnected, the hero already says so; below it, what to do (or all of it, when the hero is hidden).
        if (!s.connected) wideItem("offline") { if (showHero) DisconnectedHelp(s, ItemWidth) else NotConnected(c, s, ItemWidth) }
        // The device's own cards come next: disconnected, they are what to do about it.
        c.listenSections(this)
        if (s.connected) c.noise?.let { noise ->
            item(key = "noise", contentType = "noise") {
                val ui by noise.state.collectAsState()
                ui?.let { NoiseControlCard(noise, it, ItemWidth) }
            }
        }
        if (s.connected && key != null && (c.noise != null || c.equalizer != null)) item(key = "scenes", contentType = "scenes") { ScenesRow(key, c, ItemWidth) }
        // What plays and how loud comes before the switches: it is used every day, they are set once.
        if (s.connected) item(key = "player", contentType = "player") {
            NowPlayingCard(
                ItemWidth,
                source = s.source ?: (Icons.Outlined.Smartphone to stringResource(Res.string.hosts_this_phone)),
                fallback = s.track,
                badge = { SleepTimerChip() },
                volume = s.volume?.let { v -> { VolumeRow(v, s.volumeSteps, c::setVolume) } },
            )
        }
        if (s.connected) settingsItems(settings)
    }
}

/** A device's settings groups as grid items. Keyed by title, so a group that appears or leaves doesn't reset the others. */
private fun androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope.settingsItems(groups: List<SettingsGroup>) {
    groups.forEachIndexed { i, g ->
        item(key = "group:" + (g.title ?: "#$i"), contentType = "group") { SettingsGroupView(g, ItemWidth) }
    }
}

// --- Sound ---------------------------------------------------------------------------------------------------------

@Composable
private fun SoundPage(c: DeviceController, s: DeviceState, key: String, settings: List<SettingsGroup>) {
    val nav = LocalNavigator.current
    val eq = c.equalizer
    val eqState = eq?.state?.collectAsState()?.value
    var autoEqOpen by rememberSaveable { mutableStateOf(false) }
    TabScaffold(
        title = stringResource(Res.string.sound),
        subtitle = s.subtitle,
        // Same frame as Listen: the equalizer is the page's hero, so there is no app bar while it is shown.
        hero = if (s.connected && eq != null && eqState != null) ({
            EqualizerHero(
                eq = eqState,
                onBand = eq::setBand,
                onReset = eq::reset,
                onCompare = eq::compare,
                actions = { eq.toggle?.let { t -> HushSwitch(eqState.enabled, t, Modifier.padding(start = Space.s)) } },
                extra = {
                    if (eq.providedBy == Source.PHONE) PhoneSourceNote(Feature.EQUALIZER, Modifier.padding(horizontal = Space.l, vertical = Space.xs))
                    eq.HeroExtra()
                },
            )
        }) else null,
    ) {
        s.banner?.let { wideItem("banner") { SettlingBanner(it, ItemWidth) } }
        if (!s.connected) {
            wideItem("offline") { NotConnected(c, s, ItemWidth) }
            return@TabScaffold
        }
        if (eq != null) {
            item(key = "presets", contentType = "presets") {
                val groups by eq.presets.collectAsState()
                val library by com.occaecat.hush.devices.EqLibrary.items.collectAsState()
                val enabled = eqState?.enabled != false
                // The phone's library curves this equalizer can play, after the device's own presets.
                val saved = library.filter { it.layout == eq.layout }
                Column(ItemWidth) {
                    groups.forEachIndexed { i, g ->
                        SectionHeader(g.title, top = if (i == 0) Space.s else Space.l)
                        PresetChips(g.presets.map { p -> Triple(p.name, p.active) { eq.selectPreset(p.id) } }, enabled = enabled)
                    }
                    if (saved.isNotEmpty() && eqState?.editable != false) {
                        SectionHeader(stringResource(Res.string.library))
                        PresetChips(saved.map { c -> Triple(c.name, eqState?.levels == c.levels) { eq.applyLevels(c.levels) } }, enabled = enabled)
                    }
                }
            }
            if (eqState?.editable != false) item(key = "personalize", contentType = "rows") {
                val applied by eq.autoEqApplied.collectAsState()
                val library by com.occaecat.hush.devices.EqLibrary.items.collectAsState()
                val n = library.count { it.layout == eq.layout }
                Column(ItemWidth) {
                    SectionHeader(stringResource(Res.string.personalize))
                    SegmentedGroup {
                        ValueRow(0, 2, Icons.Outlined.AutoGraph, stringResource(Res.string.autoeq_title),
                            applied?.let { stringResource(Res.string.autoeq, it) },
                            enabled = eqState?.enabled != false) { autoEqOpen = true }
                        ValueRow(1, 2, Icons.Outlined.LibraryMusic, stringResource(Res.string.eq_library),
                            when (n) { 0 -> null; 1 -> stringResource(Res.string.s_1_saved_curve); else -> stringResource(Res.string.saved_curves, n) },
                            modifier = Modifier.sharedPage(Route.EqLibrary(key).pageKey!!)) { nav.push(Route.EqLibrary(key)) }
                    }
                }
            }
        }
        // The device's own sound switches sit with the equalizer; automation, which is Hush's, comes after them.
        settingsItems(settings)
        c.soundSections(this)
        if (c.noise != null || c.equalizer != null) item(key = "automation", contentType = "rows") { AutomationSection(key, c, ItemWidth) { nav.push(Route.Automation(key, it)) } }
    }
    if (autoEqOpen && eq != null) AutoEqSheet(eq.autoEq.exactName ?: s.model, eq.autoEq) { autoEqOpen = false }
}

// --- Device --------------------------------------------------------------------------------------------------------

@Composable
private fun DevicePage(c: DeviceController, s: DeviceState, key: String, settings: List<SettingsGroup>) {
    val nav = LocalNavigator.current
    val app = rememberAppUpdate()
    val fw = c.firmware
    val fwPending = fw?.pending()
    val fwChecking = fw?.checking() == true
    // The device's connections: a row the device puts next to its own multipoint switch, or one under Tools.
    val hosts = c.multipoint.takeIf { s.connected }
    val hostsRow: (@Composable (Int, Int) -> Unit)? = hosts?.let { m -> { i, n -> ConnectedDevicesRow(i, n, m) { nav.push(Route.Hosts(key)) } } }
    androidx.compose.runtime.CompositionLocalProvider(com.occaecat.hush.devices.LocalConnectedDevicesRow provides hostsRow) {
    TabScaffold(title = stringResource(Res.string.device), subtitle = null) {
        s.banner?.let { wideItem("banner") { SettlingBanner(it, ItemWidth) } }
        item(key = "card", contentType = "card") { DeviceCard(c, s, key, ItemWidth.padding(top = Space.s)) }
        if (s.connected) settingsItems(settings)
        c.deviceSections(this)
        // Pages Hush has for what the device can do, in one group instead of a section each.
        val multipoint = hosts.takeUnless { c.placesConnectedDevices }
        val mic = s.connected && c.microphone != null
        if (multipoint != null || mic) item(key = "tools", contentType = "rows") {
            val n = (if (multipoint != null) 1 else 0) + (if (mic) 1 else 0)
            Column(ItemWidth) {
                SectionHeader(stringResource(Res.string.tools), top = Space.s)
                SegmentedGroup {
                    if (multipoint != null) hostsRow?.invoke(0, n)
                    if (mic) MicTestRow(n - 1, n) { nav.push(Route.MicTest(key)) }
                }
            }
        }
        c.insights?.let { profile ->
            item(key = "insights", contentType = "rows") {
                // With the Activity tab on, Hearing is there.
                val activityOn = com.occaecat.hush.settings.AppSettings.values.collectAsState().value.activity
                InsightsSection(profile, live(s), ItemWidth, hearing = !activityOn) { nav.push(Route.Insight(key, it)) }
            }
        }
        item(key = "about", contentType = "rows") {
            val auth = c.authenticity()
            var showAuth by rememberSaveable { mutableStateOf(false) }
            if (showAuth && auth != null) AuthenticitySheet(auth) { showAuth = false }
            // The app's own pages are destinations (rows grow into them); a device's own rows open what it draws.
            val rows = buildList {
                add(com.occaecat.hush.devices.AboutRow(Icons.Outlined.SystemUpdate, stringResource(Res.string.updates), updatesSummary(app, fwPending, fwChecking)) {
                    nav.push(Route.Updates(key))
                } to Route.Updates(key).pageKey)
                addAll(c.aboutRows.map { it to null })
                // Is it the real thing: one row here, the checks behind it, instead of a card of its own on the tab.
                if (auth != null) add(com.occaecat.hush.devices.AboutRow(
                    auth.icon, stringResource(com.occaecat.hush.ui.R.string.authenticity),
                    auth.title + " · " + stringResource(com.occaecat.hush.ui.R.string.of_checks_passed, auth.passed, auth.items.size),
                ) { showAuth = true } to null)
                add(com.occaecat.hush.devices.AboutRow(Icons.Outlined.Tune, stringResource(Res.string.features), null) {
                    nav.push(Route.Features(key))
                } to Route.Features(key).pageKey)
            }
            Column(ItemWidth) {
                SectionHeader(stringResource(Res.string.about), top = Space.s)
                SegmentedGroup {
                    rows.forEachIndexed { i, (r, page) ->
                        ValueRow(i, rows.size, r.icon, r.title, r.value,
                            modifier = if (page != null) Modifier.sharedPage(page) else Modifier, onClick = r.onClick)
                    }
                }
            }
        }
        // The app itself, apart from the device: it is the same on every device's tab.
        item(key = "app", contentType = "rows") {
            Column(ItemWidth.padding(bottom = Space.l)) {
                SectionHeader(stringResource(Res.string.app_name_section), top = Space.s)
                SegmentedGroup {
                    ValueRow(0, 2, Icons.Outlined.Settings, stringResource(com.occaecat.hush.R.string.about_row_settings), null) { nav.push(Route.Settings) }
                    ValueRow(1, 2, Icons.Outlined.Favorite, stringResource(Res.string.about_hush), null,
                        modifier = Modifier.sharedPage(Route.About(key).pageKey!!)) { nav.push(Route.About(key)) }
                }
            }
        }
    }
    }
}

/** Who the device is, at a glance: render, model, short facts, and the device's own actions. */
@Composable
private fun DeviceCard(c: DeviceController, s: DeviceState, key: String, modifier: Modifier) {
    var showDetails by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    if (showDetails) DeviceDetailsSheet(s.details) { showDetails = false }
    Surface(modifier, shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainerHigh) {
        Column(Modifier.padding(Space.m)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                c.Render(Modifier.size(88.dp), s.connected)
                Spacer(Modifier.width(Space.m))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    // Device is about the hardware: the model, not the phone's nickname for it.
                    val title = @Composable {
                        Text(s.model ?: s.name, style = MaterialTheme.typography.titleLargeEmphasized, modifier = Modifier.weight(1f, fill = false))
                    }
                    if (s.details.isNotEmpty()) Row(
                        Modifier.clip(MaterialTheme.shapes.small).clickable { showDetails = true },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        title()
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, stringResource(Res.string.device_details), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else Row { title() }
                    if (s.connected && s.batteries.isNotEmpty()) BatteryStatus(s.batteries) { c.partImage(it) }
                    val chips = if (s.connected) s.heroChips.take(1) else emptyList()
                    val facts = s.cardFacts.filter { f -> chips.none { it.label == f } }
                    if (chips.isNotEmpty() || facts.isNotEmpty()) androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        chips.forEach { chip ->
                            chip.logo?.let { LogoPill(it, chip.label, dimmed = chip.dimmed, tight = chip.tight) } ?: Pill(chip.label)
                        }
                        facts.forEach { Fact(it) }
                    }
                }
            }
            val host = com.occaecat.hush.devices.LocalDeviceHost.current
            var removing by androidx.compose.runtime.remember { mutableStateOf(false) }
            Spacer(Modifier.height(Space.m))
            // A flow, not a row: at a large font scale the labelled buttons take a line each instead of being cut short.
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                with(c) { CardActions() }
                // Icon only: three labelled buttons don't fit a phone ("Disconne…"), and Remove asks first anyway.
                if (host?.current != null) androidx.compose.material3.OutlinedIconButton(onClick = { removing = true }) {
                    Icon(Icons.Outlined.DeleteOutline, stringResource(Res.string.hosts_remove))
                }
            }
            val device = host?.current
            if (removing && device != null) ConfirmDialog(
                if (device.transport == com.occaecat.hush.devices.Transport.BLUETOOTH)
                    stringResource(Res.string.leaves_the_device_switcher_and_hush, device.name)
                else stringResource(Res.string.leaves_the_device_switcher_with_its, device.name),
                onConfirm = { host.remove(device) }, onDismiss = { removing = false },
                title = stringResource(Res.string.hosts_forget_title, device.name), confirm = stringResource(Res.string.hosts_remove),
            )
        }
    }
}

@Composable
private fun Fact(text: String) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = Space.s, vertical = 2.dp))
    }
}

/** While something settles (a codec change, a reconnect). */
@Composable
fun SettlingBanner(text: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Row(Modifier.padding(Space.m), verticalAlignment = Alignment.CenterVertically) {
            LoadingIndicator(Modifier.size(48.dp), color = MaterialTheme.colorScheme.onTertiaryContainer)
            Spacer(Modifier.width(Space.m))
            Column {
                Text(stringResource(Res.string.reconnecting), style = MaterialTheme.typography.titleMediumEmphasized)
                Text(stringResource(Res.string.this_takes_a_few_seconds, text), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Listen while the device isn't connected, under the hero: what to do, or a plain hint when the device has none. */
@Composable
private fun DisconnectedHelp(s: DeviceState, modifier: Modifier) {
    Text(
        s.disconnectedHelp ?: stringResource(Res.string.connect_to_this_phone_and_its, s.name),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center, modifier = modifier.padding(horizontal = Space.l, vertical = Space.l),
    )
}

/** Sound while the device isn't connected: the render, dimmed, and what to do. */
@Composable
private fun NotConnected(c: DeviceController, s: DeviceState, modifier: Modifier) {
    Column(modifier.padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        c.Render(Modifier.size(112.dp), false)
        Spacer(Modifier.height(Space.m))
        Text(s.statusText ?: stringResource(Res.string.not_connected), style = MaterialTheme.typography.headlineSmallEmphasized)
        s.disconnectedHelp?.let {
            Spacer(Modifier.height(Space.s))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = Space.l))
        }
    }
}

internal fun live(s: DeviceState) = com.occaecat.hush.features.Insights.Sample(
    connected = s.connected, battery = s.battery, charging = s.charging, nc = s.noiseCancelling,
    volume = s.volume, volumeSteps = s.volumeSteps.coerceAtLeast(2),
)
