package com.occaecat.hush.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.HeadsetMic
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.NoiseControlOff
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.occaecat.hush.R
import com.occaecat.hush.features.ActivityBar
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.occaecat.hush.features.ActivityLog
import com.occaecat.hush.features.ActivityRange
import com.occaecat.hush.features.ActivityStats
import com.occaecat.hush.features.ActivitySummary
import com.occaecat.hush.features.Badge
import com.occaecat.hush.features.BadgeId
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/** "45 min", "3 h 20 min", "12 h". */
@Composable
private fun duration(minutes: Int): String = when {
    minutes < 60 -> stringResource(R.string.activity_minutes, minutes)
    minutes % 60 == 0 -> stringResource(R.string.activity_hours, minutes / 60)
    else -> stringResource(R.string.activity_hours_minutes, minutes / 60, minutes % 60)
}

/** [duration] outside a composition (the share text). */
private fun durationText(res: android.content.res.Resources, minutes: Int): String = when {
    minutes < 60 -> res.getString(R.string.activity_minutes, minutes)
    minutes % 60 == 0 -> res.getString(R.string.activity_hours, minutes / 60)
    else -> res.getString(R.string.activity_hours_minutes, minutes / 60, minutes % 60)
}

private fun rangeRes(r: ActivityRange) = when (r) {
    ActivityRange.DAY -> R.string.activity_range_day
    ActivityRange.WEEK -> R.string.activity_range_week
    ActivityRange.MONTH -> R.string.activity_range_month
    ActivityRange.YEAR -> R.string.activity_range_year
    ActivityRange.ALL -> R.string.activity_range_all
}

@Composable
private fun rangeLabel(r: ActivityRange) = stringResource(rangeRes(r))

/** A noise mode as the log keeps it (a `NoiseKind` name) in words. */
@Composable
private fun modeLabel(mode: String) = when (mode) {
    "CANCELLING" -> stringResource(R.string.activity_mode_cancelling)
    "AMBIENT" -> stringResource(R.string.activity_mode_ambient)
    "ADAPTIVE" -> stringResource(R.string.activity_mode_adaptive)
    "OFF" -> stringResource(R.string.activity_mode_off)
    else -> mode
}

private data class BadgeLook(val title: Int, val text: Int, val icon: ImageVector, val shape: RoundedPolygon)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun look(id: BadgeId) = when (id) {
    BadgeId.FIRST_HOUR -> BadgeLook(R.string.badge_first_hour, R.string.badge_first_hour_text, Icons.Outlined.Headphones, MaterialShapes.Circle)
    BadgeId.TEN_HOURS -> BadgeLook(R.string.badge_ten_hours, R.string.badge_ten_hours_text, Icons.Outlined.Schedule, MaterialShapes.Cookie6Sided)
    BadgeId.HUNDRED_HOURS -> BadgeLook(R.string.badge_hundred_hours, R.string.badge_hundred_hours_text, Icons.Outlined.Star, MaterialShapes.Cookie9Sided)
    BadgeId.THOUSAND_HOURS -> BadgeLook(R.string.badge_thousand_hours, R.string.badge_thousand_hours_text, Icons.Outlined.AutoAwesome, MaterialShapes.Sunny)
    BadgeId.WEEK_STREAK -> BadgeLook(R.string.badge_week_streak, R.string.badge_week_streak_text, Icons.Outlined.LocalFireDepartment, MaterialShapes.Cookie7Sided)
    BadgeId.MONTH_STREAK -> BadgeLook(R.string.badge_month_streak, R.string.badge_month_streak_text, Icons.Outlined.LocalFireDepartment, MaterialShapes.Cookie12Sided)
    BadgeId.QUIET -> BadgeLook(R.string.badge_quiet, R.string.badge_quiet_text, Icons.Outlined.NoiseControlOff, MaterialShapes.Pill)
    BadgeId.AWARE -> BadgeLook(R.string.badge_aware, R.string.badge_aware_text, Icons.Outlined.Hearing, MaterialShapes.Flower)
    BadgeId.EXPLORER -> BadgeLook(R.string.badge_explorer, R.string.badge_explorer_text, Icons.Outlined.Explore, MaterialShapes.Diamond)
    BadgeId.SCENE_SETTER -> BadgeLook(R.string.badge_scene_setter, R.string.badge_scene_setter_text, Icons.Outlined.Tune, MaterialShapes.Clover4Leaf)
    BadgeId.NIGHT_OWL -> BadgeLook(R.string.badge_night_owl, R.string.badge_night_owl_text, Icons.Outlined.Bedtime, MaterialShapes.Arch)
    BadgeId.EARLY_BIRD -> BadgeLook(R.string.badge_early_bird, R.string.badge_early_bird_text, Icons.Outlined.WbSunny, MaterialShapes.Slanted)
    BadgeId.COLLECTOR -> BadgeLook(R.string.badge_collector, R.string.badge_collector_text, Icons.Outlined.HeadsetMic, MaterialShapes.Pentagon)
}

/**
 * The Activity tab: how long, on what, where and how the user listened, over a day, a week, a month, a year or all
 * time, and the badges that come with it. Everything is read from [ActivityLog], which lives on the phone only; the
 * tab exists only while the Activity switch in Settings is on.
 */
@Composable
fun ActivityTab(
    /** The device's Insights key and what opens its Hearing page; null when the device keeps no sound dose. */
    hearing: Pair<String, () -> Unit>? = null,
) {
    val log by ActivityLog.log.collectAsState()
    var range by rememberSaveable { mutableStateOf(ActivityRange.WEEK) }
    val today = LocalDate.now()
    val summary = remember(log, range, today) { ActivityStats.summary(log, range, today) }
    val badges = remember(log) { ActivityStats.badges(log) }
    val streak = remember(log, today) { ActivityStats.streak(log, today) }
    val names = trackedDevices(null).associate { it.key to it.name }
    val removed = stringResource(R.string.activity_removed_device)
    var clearing by remember { mutableStateOf(false) }

    val context = androidx.compose.ui.platform.LocalContext.current
    TabScaffold(
        title = stringResource(R.string.activity_title), subtitle = null,
        actions = {
            // The range on screen as a few lines of text, through Android's share sheet. Nothing is sent anywhere by Hush.
            if (summary.minutes > 0) IconButton(onClick = {
                val res = context.resources
                val top = summary.devices.firstOrNull()
                val text = ActivityStats.recap(
                    res.getString(R.string.activity_share_heading, res.getString(rangeRes(range))),
                    listOf(
                        durationText(res, summary.minutes),
                        res.getQuantityString(R.plurals.activity_streak, streak, streak).takeIf { streak > 1 },
                    ),
                    listOf(
                        top?.let { res.getString(R.string.activity_share_top, names[it.first] ?: removed, durationText(res, it.second)) },
                        res.getString(R.string.activity_share_badges, badges.count { it.earned }, badges.size),
                    ),
                )
                if (text != null) context.startActivity(
                    android.content.Intent.createChooser(
                        android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text),
                        null,
                    ),
                )
            }) { androidx.compose.material3.Icon(Icons.Outlined.Share, stringResource(R.string.activity_share)) }
        },
    ) {
        wideItem("range") {
            // The same chips as the equalizer's presets, bleeding to the window's edges while they scroll.
            Row(
                Modifier.bleed(Space.m).horizontalScroll(rememberScrollState()).padding(horizontal = Space.m).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                ActivityRange.entries.forEach { r -> ChoiceChip(rangeLabel(r), r == range) { range = r } }
            }
        }
        item(key = "total", contentType = "total") { TotalCard(summary, range, streak, ItemWidth) }
        item(key = "chart", contentType = "chart") { BarChart(summary.bars, range, today, ItemWidth) }
        // How loud, next to how long: the weekly sound dose lives here rather than among the device's rows.
        if (hearing != null) item(key = "hearing", contentType = "rows") {
            SegmentedGroup(ItemWidth) { HearingRow(0, 1, hearing.first, hearing.second) }
        }
        if (summary.devices.isNotEmpty()) item(key = "devices", contentType = "breakdown") {
            Breakdown(stringResource(R.string.activity_by_headphones), Icons.Outlined.Headphones, summary.devices.map { (names[it.first] ?: removed) to it.second }, summary.minutes)
        }
        if (summary.modes.isNotEmpty()) item(key = "modes", contentType = "breakdown") {
            Breakdown(stringResource(R.string.activity_by_mode), Icons.Outlined.NoiseControlOff, summary.modes.map { modeLabel(it.first) to it.second }, summary.minutes)
        }
        if (summary.places.isNotEmpty()) item(key = "places", contentType = "breakdown") {
            Breakdown(stringResource(R.string.activity_by_place), Icons.Outlined.Place, summary.places, summary.minutes)
        }
        if (summary.scenes.isNotEmpty()) item(key = "scenes", contentType = "breakdown") {
            Breakdown(stringResource(R.string.activity_by_scene), Icons.Outlined.Tune, summary.scenes, summary.minutes)
        }
        item(key = "badges", contentType = "badges") { Badges(badges, ItemWidth) }
        item(key = "privacy", contentType = "footer") {
            Column(ItemWidth) {
                Note(stringResource(R.string.activity_privacy_note))
                if (log.isNotEmpty()) TextButton(onClick = { clearing = true }) {
                    androidx.compose.material3.Icon(Icons.Outlined.DeleteOutline, null)
                    Spacer(Modifier.width(Space.s))
                    Text(stringResource(R.string.activity_delete))
                }
            }
        }
    }
    if (clearing) ConfirmDialog(
        stringResource(R.string.activity_delete_message),
        onConfirm = { ActivityLog.clear() }, onDismiss = { clearing = false },
        title = stringResource(R.string.activity_delete_title), confirm = stringResource(R.string.activity_delete),
    )
}

/** The number the tab is about, as large as the type scale goes, on the primary container. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TotalCard(s: ActivitySummary, range: ActivityRange, streak: Int, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier, shape = MaterialTheme.shapes.extraLarge, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
        Row(Modifier.padding(Space.l), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(rangeLabel(range), style = MaterialTheme.typography.labelLargeEmphasized)
                Text(
                    if (s.minutes == 0) stringResource(R.string.activity_nothing) else duration(s.minutes),
                    style = if (s.minutes == 0) MaterialTheme.typography.headlineMediumEmphasized else MaterialTheme.typography.displayMediumEmphasized,
                )
                val lines = listOfNotNull(
                    pluralStringResource(R.plurals.activity_active_days, s.activeDays, s.activeDays).takeIf { range != ActivityRange.DAY && s.activeDays > 0 },
                    pluralStringResource(R.plurals.activity_streak, streak, streak).takeIf { streak > 1 },
                )
                if (lines.isNotEmpty()) Text(lines.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
            }
            // A streak is the one thing here worth a shape of its own.
            if (streak > 1) ShapeBadge(
                Icons.Outlined.LocalFireDepartment, size = 56.dp, polygon = MaterialShapes.SoftBurst,
                container = colors.primary, content = colors.onPrimary, spinning = true,
            )
        }
    }
}

/** One bar per hour, day, month or year. Read aloud as a single sentence: the bars carry nothing the totals don't. */
@Composable
private fun BarChart(bars: List<ActivityBar>, range: ActivityRange, today: LocalDate, modifier: Modifier) {
    val locale = androidx.compose.ui.platform.LocalLocale.current.platformLocale
    val max = bars.maxOfOrNull { it.minutes }?.coerceAtLeast(1) ?: 1
    val peak = bars.maxByOrNull { it.minutes }?.takeIf { it.minutes > 0 }
    fun label(b: ActivityBar): String = when (range) {
        ActivityRange.DAY -> "%02d".format(b.hour)
        ActivityRange.WEEK -> b.start.dayOfWeek.getDisplayName(TextStyle.NARROW, locale)
        ActivityRange.MONTH -> b.start.dayOfMonth.toString()
        ActivityRange.YEAR -> b.start.month.getDisplayName(TextStyle.NARROW, locale)
        ActivityRange.ALL -> b.start.year.toString()
    }
    fun spoken(b: ActivityBar): String = when (range) {
        ActivityRange.DAY -> "%02d:00".format(b.hour)
        ActivityRange.WEEK, ActivityRange.MONTH -> b.start.format(DateTimeFormatter.ofPattern("d MMMM", locale))
        ActivityRange.YEAR -> b.start.month.getDisplayName(TextStyle.FULL, locale)
        ActivityRange.ALL -> b.start.year.toString()
    }
    // Every bar gets a label when they fit; otherwise every sixth (hours) or fifth (days of a month).
    val every = when { bars.size <= 12 -> 1; range == ActivityRange.DAY -> 6; else -> 5 }
    val description = peak?.let { stringResource(R.string.activity_chart_peak, spoken(it), duration(it.minutes)) } ?: stringResource(R.string.activity_nothing)
    Surface(modifier.height(190.dp).clearAndSetSemantics { contentDescription = description },
        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.padding(Space.m), horizontalArrangement = Arrangement.spacedBy(if (bars.size > 12) 2.dp else Space.s), verticalAlignment = Alignment.Bottom) {
            bars.forEachIndexed { i, b ->
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    val current = when (range) {
                        ActivityRange.DAY -> false
                        ActivityRange.WEEK, ActivityRange.MONTH -> b.start == today
                        ActivityRange.YEAR -> b.start.year == today.year && b.start.month == today.month
                        ActivityRange.ALL -> b.start.year == today.year
                    }
                    // The bar rises to its height on the spatial spring; the height is read while drawing, so a range
                    // change redraws the chart without recomposing it frame by frame.
                    val rise = animateFloatAsState(
                        (b.minutes.toFloat() / max).coerceIn(0.02f, 1f), MaterialTheme.motionScheme.defaultSpatialSpec(), label = "bar",
                    )
                    val color = when {
                        b.minutes == 0 -> MaterialTheme.colorScheme.secondaryContainer
                        current -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    }
                    val radius = if (bars.size > 12) 3.dp else 8.dp
                    Box(
                        Modifier.fillMaxWidth().weight(1f).drawBehind {
                            val h = (size.height * rise.value).coerceIn(0f, size.height)
                            val r = minOf(radius.toPx(), size.width / 2f)
                            drawRoundRect(color, Offset(0f, size.height - h), Size(size.width, h), CornerRadius(r, r))
                        },
                    )
                    Spacer(Modifier.height(Space.xs))
                    Text(if (i % every == 0) label(b) else "", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** A section of shares: a name, its time, and a bar for its part of the whole. */
@Composable
private fun Breakdown(title: String, icon: ImageVector, rows: List<Pair<String, Int>>, total: Int) {
    Column(ItemWidth) {
        SectionHeader(title)
        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.m)) {
                rows.take(8).forEach { (name, minutes) ->
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(Space.s))
                            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                            Text(duration(minutes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(Space.xs))
                        LinearProgressIndicator(
                            progress = { if (total > 0) (minutes.toFloat() / total).coerceIn(0f, 1f) else 0f },
                            modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
                            drawStopIndicator = {},
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Badges(badges: List<Badge>, modifier: Modifier) {
    val earned = badges.count { it.earned }
    Column(modifier) {
        SectionHeader(stringResource(R.string.activity_badges, earned, badges.size))
        // Three across; two at a large font scale, where a third of the width broke titles in the middle of a word.
        val columns = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f) 2 else 3
        badges.chunked(columns).forEach { row ->
            // One height per row: a badge with a two-line title doesn't leave its neighbours short.
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(vertical = Space.xs), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                row.forEach { BadgeCell(it, Modifier.weight(1f).fillMaxHeight()) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun BadgeCell(b: Badge, modifier: Modifier) {
    val look = look(b.id)
    val title = stringResource(look.title)
    val text = stringResource(look.text)
    val state = stringResource(if (b.earned) R.string.activity_badge_earned else R.string.activity_badge_progress, (b.progress * 100).toInt())
    Surface(modifier.clearAndSetSemantics { contentDescription = "$title. $text. $state" },
        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(Space.m), horizontalAlignment = Alignment.CenterHorizontally) {
            ShapeBadge(
                look.icon, size = 56.dp, polygon = look.shape,
                container = if (b.earned) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                content = if (b.earned) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.outline,
            )
            Spacer(Modifier.height(Space.s))
            Text(title, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2,
                color = if (b.earned) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!b.earned) {
                Spacer(Modifier.height(Space.s))
                LinearProgressIndicator(progress = { b.progress }, modifier = Modifier.fillMaxWidth(), drawStopIndicator = {})
            }
        }
    }
}
