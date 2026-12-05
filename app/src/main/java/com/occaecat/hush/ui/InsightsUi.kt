@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.occaecat.hush.ui

import androidx.compose.ui.res.stringResource
import com.occaecat.hush.R as Res
import android.Manifest
import android.content.Intent
import android.location.Geocoder
import android.net.Uri
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.ui.graphics.Color
import com.occaecat.hush.DeviceModules
import com.occaecat.hush.devices.DeviceController
import com.occaecat.hush.features.Insights
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.TextStyle
import kotlin.math.roundToInt

private fun hours(h: Double) = when {
    h >= 10 -> "${h.roundToInt()} h"
    h >= 1 -> "%.1f h".format(h)
    else -> "${(h * 60).roundToInt()} min"
}

/** Every registered device Insights knows, one per Insights key: the current one first. */
internal data class Tracked(val key: String, val profile: Insights.Profile, val name: String, val connected: Boolean, val controller: DeviceController)

@Composable
internal fun trackedDevices(currentKey: String?): List<Tracked> {
    val devices by DeviceModules.devices.collectAsState()
    val list = devices.mapNotNull { d ->
        key(d.key) {
            val c = DeviceModules.controller(d)
            val s by c.state.collectAsState()
            c.insights?.let { Tracked(it.key, it, d.name, s.connected, c) }
        }
    }
    return list.groupBy { it.key }.values.map { same -> same.firstOrNull { it.connected } ?: same.first() }
        .sortedByDescending { it.key == currentKey }
}

/** The weekly sound dose as a row; it opens the Hearing page. On the Activity tab, or under Insights without one. */
@Composable
fun HearingRow(index: Int, count: Int, profileKey: String, open: () -> Unit) {
    val all by Insights.all.collectAsState()
    // Sums over a week of samples: only when the samples change, not on every battery or volume update.
    val dose = remember(all) { Insights.weeklyDose(all) }
    val mine = remember(all, profileKey) { Insights.weeklyDose((all[profileKey] ?: Insights.Snapshot()).days) }
    val several = trackedDevices(profileKey).size > 1
    ValueRow(index, count, Icons.Outlined.Hearing, stringResource(Res.string.hearing),
        when {
            all.values.all { it.days.isEmpty() } -> stringResource(Res.string.no_listening_recorded_yet)
            several && mine > 0 && mine < dose -> stringResource(Res.string.this_week_of_the_safe_limit, pct(dose), pct(mine))
            else -> stringResource(Res.string.this_week_of_the_safe_limit_2, pct(dose))
        }, modifier = Modifier.sharedPage("insight:hearing"), onClick = open)
}

/**
 * The Insights rows on the Device tab: this device's battery and where every device is, and the listener's hearing
 * when there is no Activity tab to carry it ([hearing]).
 */
@Composable
fun InsightsSection(profile: Insights.Profile, live: Insights.Sample, modifier: Modifier, hearing: Boolean = true, open: (String) -> Unit) {
    val all by Insights.all.collectAsState()
    val data = all[profile.key] ?: Insights.Snapshot()
    val connected = live.connected
    val level = live.battery?.takeIf { connected }
    val nc = live.nc
    val left = level?.let { it / Insights.drain(profile, nc, data.battery).percentPerHour }
    val tracked = trackedDevices(profile.key)
    val seen = data.lastSeen
    Column(modifier) {
        SectionHeader(stringResource(Res.string.insights), top = Space.s)
        SegmentedGroup {
            val b = if (profile.hasBattery) 1 else 0
            val h = if (hearing) 1 else 0
            val n = 1 + b + h
            if (profile.hasBattery) ValueRow(0, n, Icons.Outlined.BatteryChargingFull, stringResource(Res.string.battery),
                when {
                    level != null && live.charging -> "$level% · charging"
                    level != null && left != null -> "$level% · about ${hours(left)} left"
                    else -> data.battery.lastOrNull()?.let { stringResource(Res.string.last_seen_at, it.level) } ?: stringResource(Res.string.no_data_yet)
                }, modifier = Modifier.sharedPage("insight:battery")) { open("battery") }
            if (hearing) HearingRow(b, n, profile.key) { open("hearing") }
            ValueRow(b + h, n, Icons.Outlined.LocationOn, if (tracked.size > 1) stringResource(Res.string.find_my_devices) else stringResource(Res.string.find_my, profile.noun),
                when {
                    tracked.size > 1 -> "${tracked.count { it.connected }} of ${tracked.size} connected"
                    connected -> stringResource(Res.string.hosts_connected_section)
                    seen != null -> stringResource(Res.string.last_connected) + ago(seen.t)
                    else -> stringResource(Res.string.not_seen_yet)
                }, modifier = Modifier.sharedPage("insight:find")) { open("find") }
        }
    }
}

private fun ago(t: Long): CharSequence =
    if (System.currentTimeMillis() - t < 60_000) "just now" else DateUtils.getRelativeTimeSpanString(t)

private fun pct(dose: Double) = "${(dose * 100).roundToInt()}%"

@Composable
fun InsightsPage(which: String, profile: Insights.Profile, live: Insights.Sample, onClose: () -> Unit) = when (which) {
    "battery" -> BatteryPage(profile, live, onClose)
    "hearing" -> HearingPage(profile.key, onClose)
    else -> FindPage(profile.key, onClose)
}

// ---------------------------------------------------------------------------------------------------------------

@Composable
private fun BatteryPage(profile: Insights.Profile, live: Insights.Sample, onClose: () -> Unit) {
    val all by Insights.all.collectAsState()
    val data = all[profile.key] ?: Insights.Snapshot()
    val connected = live.connected
    val nc = live.nc
    val drainNc = Insights.drain(profile, true, data.battery)
    val drainOff = Insights.drain(profile, false, data.battery)
    val level = live.battery?.takeIf { connected } ?: data.battery.lastOrNull()?.level
    FullScreenPage(stringResource(Res.string.battery), onClose) {
        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(Space.l)) {
                Text(level?.let { "$it%" } ?: "—", style = MaterialTheme.typography.displayMedium)
                val d = if (nc) drainNc else drainOff
                Text(
                    when {
                        live.charging && connected -> stringResource(Res.string.charging)
                        level == null -> stringResource(Res.string.connect_the_to_start_measuring, profile.noun)
                        else -> "About ${hours(level / d.percentPerHour)} left with noise canceling ${if (nc) "on" else "off"}"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    if (d.measured) stringResource(Res.string.measured_over_of_use, hours(d.hoursMeasured)) else stringResource(Res.string.until_hush_has_measured_2_hours, profile.ratedBy, hours(d.hoursMeasured)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        SectionHeader(stringResource(Res.string.last_48_hours))
        BatteryChart(data.battery, Modifier.fillMaxWidth().height(160.dp))
        SectionHeader(stringResource(Res.string.drain))
        SegmentedGroup {
            InfoRow(0, 2, Icons.Outlined.BatteryChargingFull, stringResource(Res.string.noise_canceling_on),
                stringResource(Res.string.s_1f_an_hour_a_full_charge).format(drainNc.percentPerHour, hours(100 / drainNc.percentPerHour)) + if (drainNc.measured) "" else " (rated)")
            InfoRow(1, 2, Icons.Outlined.BatteryChargingFull, stringResource(Res.string.ambient_or_off),
                stringResource(Res.string.s_1f_an_hour_a_full_charge).format(drainOff.percentPerHour, hours(100 / drainOff.percentPerHour)) + if (drainOff.measured) "" else " (rated)")
        }
        Note(stringResource(Res.string.the_battery_is_the_headphones_own))
    }
}

/** Level over the last 48 h; a dashed line bridges the gaps when the phone wasn't connected. */
@Composable
private fun BatteryChart(samples: List<Insights.BatterySample>, modifier: Modifier) {
    val now = System.currentTimeMillis()
    val from = now - 48 * 3_600_000L
    val points = samples.filter { it.t >= from }
    val line = MaterialTheme.colorScheme.primary
    val gap = MaterialTheme.colorScheme.outline
    val grid = MaterialTheme.colorScheme.outlineVariant
    Surface(modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        if (points.size < 2) {
            Box(contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.the_chart_fills_in_as_you), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(Space.m))
            }
            return@Surface
        }
        Canvas(Modifier.padding(Space.m)) {
            fun x(t: Long) = ((t - from).toFloat() / (now - from)) * size.width
            fun y(l: Int) = size.height * (1 - l / 100f)
            listOf(0, 50, 100).forEach { drawLine(grid, Offset(0f, y(it)), Offset(size.width, y(it)), 1.dp.toPx()) }
            points.zipWithNext().forEach { (a, b) ->
                val same = a.session == b.session
                drawLine(
                    if (same) line else gap, Offset(x(a.t), y(a.level)), Offset(x(b.t), y(b.level)),
                    strokeWidth = if (same) 3.dp.toPx() else 1.5.dp.toPx(), cap = StrokeCap.Round,
                    pathEffect = if (same) null else PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------

/** Series colours for the devices on the Hearing page, in [trackedDevices] order. */
@Composable
private fun seriesColors() = MaterialTheme.colorScheme.let { listOf(it.primary, it.tertiary, it.secondary, it.error, it.outline) }

/**
 * The listener's ears, whatever they listened on: one dose for the week, merged from every device (each minute is
 * counted on one device only), with each device's share. Removed devices still count; their history is kept.
 */
@Composable
private fun HearingPage(currentKey: String, onClose: () -> Unit) {
    val all by Insights.all.collectAsState()
    val tracked = trackedDevices(currentKey)
    val keys = (tracked.map { it.key } + all.filterValues { it.days.isNotEmpty() }.keys).distinct()
    val names = keys.associateWith { k -> tracked.firstOrNull { it.key == k }?.name ?: stringResource(Res.string.removed_device) }
    val palette = seriesColors()
    val color = keys.withIndex().associate { (i, k) -> k to palette[i.coerceAtMost(palette.lastIndex)] }
    val dose = Insights.weeklyDose(all)
    val today = LocalDate.now()
    val week = (6 downTo 0).map { today.minusDays(it.toLong()) }
    fun day(k: String, d: LocalDate) = all[k]?.days?.firstOrNull { it.date == d }
    FullScreenPage(stringResource(Res.string.hearing), onClose) {
        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(Modifier.padding(Space.l), verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center) {
                    CircularWavyProgressIndicator(progress = { dose.toFloat().coerceIn(0f, 1f) }, modifier = Modifier.size(88.dp),
                        color = if (dose >= 1) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    Text(pct(dose), style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.width(Space.l))
                Column {
                    Text(
                        when {
                            dose < 0.5 -> stringResource(Res.string.well_within_the_safe_limit)
                            dose < 1 -> stringResource(Res.string.getting_close_to_the_limit)
                            else -> stringResource(Res.string.over_the_weekly_limit)
                        },
                        style = MaterialTheme.typography.titleLargeEmphasized,
                    )
                    Text(if (keys.size > 1) stringResource(Res.string.sound_dose_of_the_last_7_2) else stringResource(Res.string.sound_dose_of_the_last_7),
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        SectionHeader(stringResource(Res.string.this_week))
        Surface(Modifier.fillMaxWidth().height(170.dp), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Row(Modifier.padding(Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.Bottom) {
                val max = week.maxOf { d -> keys.sumOf { day(it, d)?.dose ?: 0.0 } }.coerceAtLeast(1.0 / 7)
                week.forEach { d ->
                    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                        val parts = keys.mapNotNull { k -> day(k, d)?.dose?.takeIf { it > 0 }?.let { k to it } }
                        val total = parts.sumOf { it.second }
                        val f = (total / max).toFloat().coerceIn(0.02f, 1f) * 0.85f
                        // One bar a day, stacked by device; an empty day is a stub in the neutral colour.
                        Column(Modifier.fillMaxWidth().fillMaxHeight(f).clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer)) {
                            parts.asReversed().forEach { (k, v) ->
                                Box(Modifier.fillMaxWidth().weight(v.toFloat()).background(color.getValue(k).copy(alpha = if (d == today) 1f else 0.7f)))
                            }
                        }
                        Spacer(Modifier.height(Space.xs))
                        Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, LocalLocale.current.platformLocale),
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        if (keys.isNotEmpty()) {
            SectionHeader(if (keys.size > 1) "By device" else stringResource(Res.string.listening))
            SegmentedGroup {
                keys.forEachIndexed { i, k ->
                    val days = all[k]?.days.orEmpty().filter { !it.date.isBefore(week.first()) }
                    val minutes = days.sumOf { it.minutes }
                    val profile = Insights.profile(k) ?: tracked.firstOrNull { it.key == k }?.profile
                    val avg = days.sumOf { it.volumeSum }.takeIf { minutes > 0 }?.let { (it.toDouble() / minutes).roundToInt() }
                    val steps = tracked.firstOrNull { it.key == k }?.controller?.state?.value?.volumeSteps?.coerceAtLeast(2) ?: 31
                    DeviceShareRow(i, keys.size, color.getValue(k), names.getValue(k),
                        if (minutes == 0) stringResource(Res.string.nothing_this_week)
                        else listOfNotNull(
                            hours(minutes / 60.0),
                            stringResource(Res.string.of_the_limit, pct(Insights.weeklyDose(days))),
                            if (avg != null && profile != null) "≈ ${Insights.estimatedDb(profile, avg, steps).roundToInt()} dB" else null,
                        ).joinToString(" · "))
                }
            }
        }
        val todayMinutes = keys.sumOf { day(it, today)?.minutes ?: 0 }
        SectionHeader(stringResource(Res.string.today))
        SegmentedGroup {
            InfoRow(0, 1, Icons.Outlined.Hearing, stringResource(Res.string.listening_time), if (todayMinutes > 0) hours(todayMinutes / 60.0) else stringResource(Res.string.none_yet_2))
        }
        Note(stringResource(Res.string.who_s_guideline_is_80_db))
    }
}

@Composable
private fun DeviceShareRow(index: Int, count: Int, color: Color, title: String, value: String) {
    SegmentedListItem(
        onClick = {}, enabled = false,
        shapes = segShapes(index, count),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            disabledContentColor = MaterialTheme.colorScheme.onSurface,
            disabledSupportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant),
        leadingContent = { Box(Modifier.size(12.dp).clip(CircleShape).background(color)) },
        supportingContent = { Text(value) },
    ) { Text(title) }
}

// ---------------------------------------------------------------------------------------------------------------

/** Where every device was last together with this phone, on one page. */
@Composable
private fun FindPage(currentKey: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val all by Insights.all.collectAsState()
    val tracked = trackedDevices(currentKey)
    var permTick by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permTick++ }
    val hasLoc = remember(permTick) { Insights.hasLocation(context) }
    val hasBg = remember(permTick) { Insights.hasBackgroundLocation(context) }
    val single = tracked.singleOrNull()
    FullScreenPage(single?.let { stringResource(Res.string.find_my, it.profile.noun) } ?: stringResource(Res.string.find_my_devices), onClose) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
            tracked.forEach { t -> FindCard(t, all[t.key]?.lastSeen) }
        }
        SectionHeader(stringResource(Res.string.how_it_works))
        Note(stringResource(Res.string.when_a_device_disconnects_from_this), lead = true)
        if (!hasLoc || !hasBg) {
            Spacer(Modifier.height(Space.m))
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
                Column(Modifier.padding(Space.m)) {
                    Text(if (!hasLoc) stringResource(Res.string.location_is_off_for_hush) else stringResource(Res.string.allow_location_all_the_time),
                        style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (!hasLoc) stringResource(Res.string.without_it_hush_can_only_remember)
                        else stringResource(Res.string.disconnects_usually_happen_with_the_screen),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(Space.s))
                    Button(onClick = {
                        if (!hasLoc) ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        else context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }) { Text(if (!hasLoc) stringResource(Res.string.allow_location) else stringResource(Res.string.open_settings)) }
                }
            }
        }
    }
}

@Composable
private fun FindCard(t: Tracked, seen: Insights.LastSeen?) {
    val context = LocalContext.current
    val connected = t.connected
    val address by produceState<String?>(null, seen?.lat, seen?.lng) {
        val lat = seen?.lat ?: return@produceState
        val lng = seen.lng ?: return@produceState
        value = withContext(Dispatchers.IO) {
            @Suppress("DEPRECATION")
            runCatching { Geocoder(context).getFromLocation(lat, lng, 1)?.firstOrNull()?.getAddressLine(0) }.getOrNull()
        }
    }
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
        color = if (connected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(Space.m)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                t.controller.Render(Modifier.size(56.dp), connected)
                Spacer(Modifier.width(Space.m))
                Column(Modifier.weight(1f)) {
                    Text(t.name, style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        when {
                            connected -> stringResource(Res.string.connected_to_this_phone)
                            seen != null -> stringResource(Res.string.last_connected) + ago(seen.t)
                            else -> stringResource(Res.string.hush_hasn_t_seen_it_disconnect)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (!connected && seen != null) {
                Spacer(Modifier.height(Space.s))
                Text(DateUtils.formatDateTime(context, seen.t, DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY),
                    style = MaterialTheme.typography.bodySmall)
                Text(
                    address ?: seen.lat?.let { "%.5f, %.5f".format(seen.lat, seen.lng) } ?: stringResource(Res.string.no_location_was_available_at_the),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                seen.accuracy?.let { Text(stringResource(Res.string.within_about, com.occaecat.hush.settings.AppSettings.distance(it)), style = MaterialTheme.typography.bodySmall) }
                if (seen.lat != null) {
                    Spacer(Modifier.height(Space.s))
                    FilledTonalButton(onClick = {
                        val label = Uri.encode(t.name)
                        val uri = Uri.parse("geo:${seen.lat},${seen.lng}?q=${seen.lat},${seen.lng}($label)")
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }) { Icon(Icons.Outlined.Map, null, Modifier.size(18.dp)); Spacer(Modifier.width(Space.s)); Text(stringResource(Res.string.open_in_maps)) }
                }
            }
            if (t.controller.findHub) {
                Spacer(Modifier.height(Space.s))
                Text(stringResource(Res.string.find_hub_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Space.xs))
                FilledTonalButton(onClick = { runCatching { context.startActivity(com.occaecat.hush.features.FindHub.intent(context)) } }) {
                    Icon(Icons.Outlined.TravelExplore, null, Modifier.size(18.dp)); Spacer(Modifier.width(Space.s)); Text(stringResource(Res.string.find_hub_open))
                }
            }
        }
    }
}
