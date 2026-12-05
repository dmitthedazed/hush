@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.occaecat.hush.ui

import androidx.compose.ui.res.stringResource
import com.occaecat.hush.ui.R as Res
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon

/** 8dp spacing scale. */
object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 16.dp
    val l = 24.dp
    val xl = 32.dp
}

/**
 * A product render on a light disc. The XM4 renders are black on transparent, so the disc stays light in both
 * themes; [dimmed] desaturates it for "not connected".
 */
@Composable
fun ProductDisk(@DrawableRes image: Int, size: Dp, modifier: Modifier = Modifier, dimmed: Boolean = false) =
    ProductDisk(painterResource(image), size, modifier, dimmed)

@Composable
fun ProductDisk(image: androidx.compose.ui.graphics.painter.Painter, size: Dp, modifier: Modifier = Modifier, dimmed: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val backdrop = if (colors.surface.luminance() < 0.5f) colors.onSurface.copy(alpha = 0.92f) else colors.surfaceContainerLowest
    Box(modifier.size(size).clip(CircleShape).background(backdrop), contentAlignment = Alignment.Center) {
        Image(
            image, contentDescription = null,
            modifier = Modifier.fillMaxSize(0.8f),
            contentScale = ContentScale.Fit,
            alpha = if (dimmed) 0.55f else 1f,
            colorFilter = if (dimmed) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null,
        )
    }
}

/** Icon inside an expressive MaterialShapes container; optionally spins slowly (charging, connecting). */
@Composable
fun ShapeBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    polygon: RoundedPolygon = MaterialShapes.Cookie9Sided,
    container: Color = MaterialTheme.colorScheme.primaryContainer,
    content: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    spinning: Boolean = false,
) {
    // Read in the layer block, so a spinning badge redraws without recomposing.
    val angle = if (spinning && !com.occaecat.hush.ui.theme.LocalReduceMotion.current) {
        rememberInfiniteTransition(label = "spin")
            .animateFloat(0f, 360f, infiniteRepeatable(tween(12_000, easing = LinearEasing), RepeatMode.Restart), label = "a")
    } else null
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Surface(
            shape = polygon.toShape(),
            color = container,
            modifier = Modifier.size(size).then(if (angle != null) Modifier.graphicsLayer { rotationZ = angle.value } else Modifier),
        ) {}
        Icon(icon, null, tint = content, modifier = Modifier.size(size * 0.46f))
    }
}

/** Widens a grid item by [side] on both ends, past the grid's content padding (edge-to-edge rows). */
fun Modifier.bleed(side: Dp): Modifier = layout { m, c ->
    val extra = (side * 2).roundToPx()
    val p = m.measure(c.copy(minWidth = c.maxWidth + extra, maxWidth = c.maxWidth + extra))
    layout(c.maxWidth, p.height) { p.place(-extra / 2, 0) }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, top: Dp = Space.l) {
    Text(
        text,
        style = MaterialTheme.typography.labelLargeEmphasized,
        color = MaterialTheme.colorScheme.primary,
        // A heading for TalkBack: a page is read section by section, not row by row.
        modifier = modifier.padding(start = Space.m, top = top, bottom = Space.s).semantics { heading() },
    )
}

/**
 * A sentence under a group or at the top of a page: quiet, and lined up with the section headers. A [lead] opens a
 * page (what it is for) and is a size larger than a footnote.
 */
@Composable
fun Note(text: String, modifier: Modifier = Modifier, lead: Boolean = false) {
    Text(
        text,
        style = if (lead) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = Space.m, vertical = Space.s),
    )
}

/** What a page says when it has nothing to list yet: a shape, a title and what to do about it. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    text: String?,
    modifier: Modifier = Modifier,
    polygon: RoundedPolygon = MaterialShapes.Cookie9Sided,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.xl + Space.m),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ShapeBadge(
            icon, size = 88.dp, polygon = polygon,
            container = MaterialTheme.colorScheme.secondaryContainer, content = MaterialTheme.colorScheme.onSecondaryContainer,
        )
        Spacer(Modifier.height(Space.m))
        Text(title, style = MaterialTheme.typography.titleLargeEmphasized, textAlign = TextAlign.Center)
        if (text != null) {
            Spacer(Modifier.height(Space.xs))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

/**
 * The switch a whole page hangs on (an automation, the sleep timer), as the page's first card. Its state is the title
 * ("On" / "Off"), so the card never repeats the page's name; the container takes the primary role and rounder corners
 * while it is on, on the expressive springs.
 */
@Composable
fun MainSwitch(text: String, checked: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onCheckedChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val container by animateColorAsState(if (checked) colors.primaryContainer else colors.surfaceContainerHigh, motion.defaultEffectsSpec(), label = "container")
    val content by animateColorAsState(if (checked) colors.onPrimaryContainer else colors.onSurface, motion.defaultEffectsSpec(), label = "content")
    val corner by animateDpAsState(if (checked) 40.dp else 28.dp, motion.defaultSpatialSpec(), label = "corner")
    val press = remember { MutableInteractionSource() }
    Surface(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().squishy(press, 0.98f).semantics { role = Role.Switch },
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        color = container,
        contentColor = content,
        interactionSource = press,
    ) {
        Row(Modifier.padding(horizontal = Space.l, vertical = Space.m), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(if (checked) Res.string.state_on else Res.string.state_off), style = MaterialTheme.typography.headlineSmallEmphasized)
                Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.graphicsLayer { alpha = 0.8f })
            }
            Spacer(Modifier.width(Space.m))
            HushSwitch(checked, null, enabled = enabled)
        }
    }
}

/** A group of segmented list items: rounded ends, tight gaps (M3 Expressive lists). */
@Composable
fun SegmentedGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap), content = content)
}

/** [ListItemDefaults.segmentedShapes], except a lone row is rounded all round instead of ending in the small inner corners. */
@Composable
fun segShapes(index: Int, count: Int): androidx.compose.material3.ListItemShapes {
    val s = ListItemDefaults.segmentedShapes(index = index, count = count)
    if (count != 1) return s
    val top = ListItemDefaults.segmentedShapes(index = 0, count = 2).shape
    val round = (top as? androidx.compose.foundation.shape.CornerBasedShape)?.let { it.copy(bottomStart = it.topStart, bottomEnd = it.topEnd) } ?: top
    return ListItemDefaults.shapes(shape = round, selectedShape = round, pressedShape = round)
}

@Composable
private fun segmentColors() = ListItemDefaults.colors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    // A switched-on row is not a "selected" row; the switch already carries the state.
    selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
)

/**
 * A list row's leading icon on a 40dp container. A plain row keeps the primaryContainer circle; a row with a switch
 * passes [on], and the container says it too: a quiet circle while off, a primary cookie while on, morphing between
 * the two on the fast spatial spring (drawn, so the morph costs no recomposition).
 */
@Composable
fun LeadIcon(icon: ImageVector, enabled: Boolean = true, on: Boolean? = null) {
    val colors = MaterialTheme.colorScheme
    if (on == null) {
        Box(
            Modifier.size(40.dp).clip(CircleShape)
                .background(if (enabled) colors.primaryContainer else colors.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon, null, Modifier.size(24.dp),
                tint = if (enabled) colors.onPrimaryContainer else colors.onSurface.copy(alpha = 0.38f),
            )
        }
        return
    }
    val motion = MaterialTheme.motionScheme
    val still = com.occaecat.hush.ui.theme.LocalReduceMotion.current
    val progress = animateFloatAsState(if (on) 1f else 0f, if (still) snap() else motion.fastSpatialSpec(), label = "shape")
    val container by animateColorAsState(
        when { !enabled -> colors.surfaceContainerHighest; on -> colors.primary; else -> colors.surfaceContainerHighest },
        motion.fastEffectsSpec(), label = "container",
    )
    val tint by animateColorAsState(
        when { !enabled -> colors.onSurface.copy(alpha = 0.38f); on -> colors.onPrimary; else -> colors.onSurfaceVariant },
        motion.fastEffectsSpec(), label = "tint",
    )
    val path = remember { android.graphics.Path() }
    Box(
        Modifier.size(40.dp).drawBehind {
            path.rewind()
            // The spring overshoots; Morph extrapolates past 1, which is the wobble.
            SwitchMorph.toPath(progress.value, path)
            scale(size.minDimension, size.minDimension, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                drawPath(path.asComposePath(), container)
            }
        },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(24.dp), tint = tint) }
}

/** Off → on for a switch row's icon container. */
private val SwitchMorph by lazy { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }

/** Toggle buttons sitting on a surfaceContainer card need a visible resting container. */
@Composable
fun onCardToggleColors() = androidx.compose.material3.ToggleButtonDefaults.toggleButtonColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    contentColor = MaterialTheme.colorScheme.onSurface,
)

/** Track only: step dots are noise on 20-step sliders. */
@Composable
fun quietSliderColors() = androidx.compose.material3.SliderDefaults.colors(
    activeTickColor = Color.Transparent,
    inactiveTickColor = Color.Transparent,
)

/** The app's one switch: a tick on the thumb while it is on. */
@Composable
fun HushSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        thumbContent = if (checked) {
            { Icon(Icons.Filled.Check, null, Modifier.size(SwitchDefaults.IconSize)) }
        } else null,
    )
}

@Composable
fun SwitchRow(
    index: Int,
    count: Int,
    icon: ImageVector,
    title: String,
    supporting: String?,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val press = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    SegmentedListItem(
        checked = checked,
        onCheckedChange = onCheckedChange,
        interactionSource = press,
        modifier = Modifier.squishy(press, 0.97f),
        enabled = enabled,
        // A switched-on row keeps its segment's corners too; only the switch shows the state.
        shapes = segShapes(index = index, count = count).let { it.copy(selectedShape = it.shape) },
        colors = segmentColors(),
        leadingContent = { LeadIcon(icon, enabled, on = checked) },
        supportingContent = supporting?.let { { Text(it) } },
        trailingContent = {
            // A gap the list item doesn't keep by itself: at large font scales long supporting text ran into it.
            HushSwitch(checked, null, Modifier.padding(start = Space.s), enabled)
        },
        content = { Text(title) },
    )
}

@Composable
fun ValueRow(
    index: Int,
    count: Int,
    icon: ImageVector,
    title: String,
    value: String?,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    /** Instead of [icon] on its circle (a device picture). */
    leading: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val press = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    SegmentedListItem(
        onClick = onClick,
        interactionSource = press,
        modifier = modifier.squishy(press, 0.97f),
        enabled = enabled,
        shapes = segShapes(index = index, count = count),
        colors = segmentColors(),
        leadingContent = leading ?: { LeadIcon(icon, enabled) },
        supportingContent = value?.let { { Text(it, color = MaterialTheme.colorScheme.primary) } },
        trailingContent = trailing ?: {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        content = { Text(title) },
    )
}

@Composable
fun InfoRow(index: Int, count: Int, icon: ImageVector, title: String, value: String, dimmed: Boolean = false) {
    SegmentedListItem(
        onClick = {},
        enabled = false,
        shapes = segShapes(index = index, count = count),
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            // A read-only row is still part of the group; without this it renders with no container at all.
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            disabledContentColor = MaterialTheme.colorScheme.onSurface,
            disabledLeadingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            disabledSupportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        leadingContent = { LeadIcon(icon, enabled = !dimmed) },
        supportingContent = value.takeIf { it.isNotEmpty() }?.let { { Text(it) } },
        content = { Text(title) },
    )
}

/**
 * One of a few, side by side: the expressive connected button group (the picked one rounds into a pill). For two to
 * four short options that fit a row; longer lists open a [ChoiceSheet].
 */
@Composable
fun <T> ConnectedChoice(
    options: List<Pair<T, String>>,
    selected: T,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onPick: (T) -> Unit,
) {
    Row(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, (value, label) ->
            ToggleButton(
                checked = value == selected,
                onCheckedChange = { if (value != selected) onPick(value) },
                enabled = enabled,
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                colors = onCardToggleColors(),
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) { Text(label, maxLines = 1) }
        }
    }
}

/** Choice from a list, shown as a bottom sheet of segmented items. */
data class Choice(val title: String, val options: List<Pair<Int, String>>, val selected: Int?, val onPick: (Int) -> Unit)

@Composable
fun ChoiceSheet(choice: Choice, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.padding(horizontal = Space.m).padding(bottom = Space.l).navigationBarsPadding()) {
            Text(
                choice.title,
                style = MaterialTheme.typography.headlineSmallEmphasized,
                modifier = Modifier.padding(start = Space.s, bottom = Space.m),
            )
            SegmentedGroup {
                choice.options.forEachIndexed { i, (id, label) ->
                    val selected = choice.selected == id
                    SegmentedListItem(
                        selected = selected,
                        onClick = { choice.onPick(id); onDismiss() },
                        shapes = segShapes(index = i, count = choice.options.size),
                        colors = ListItemDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        ),
                        leadingContent = { RadioButton(selected = selected, onClick = null) },
                        content = { Text(label) },
                    )
                }
            }
        }
    }
}

@Composable
fun ConfirmDialog(
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    title: String = stringResource(Res.string.reconnection_is_necessary),
    confirm: String = stringResource(Res.string.change),
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
