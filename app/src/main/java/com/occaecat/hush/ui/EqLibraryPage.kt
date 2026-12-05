@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.occaecat.hush.ui

import androidx.compose.ui.res.stringResource
import com.occaecat.hush.R as Res
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.occaecat.hush.devices.EqLibrary
import com.occaecat.hush.devices.Equalizer
import kotlin.math.abs

/** The EQ library for the current equalizer: save, apply, store on the device, rename, share, import, delete. */
@Composable
fun EqLibraryPage(eq: Equalizer, onClose: () -> Unit) {
    val context = LocalContext.current
    val all by EqLibrary.items.collectAsState()
    val ui by eq.state.collectAsState()
    val items = all.filter { it.layout == eq.layout }
    var naming by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<EqLibrary.Curve?>(null) }
    var deleting by remember { mutableStateOf<EqLibrary.Curve?>(null) }
    val current = ui
    val range = current?.range ?: -10..10

    FullScreenPage(stringResource(Res.string.eq_library), onClose) {
        eq.libraryNote?.let { Note(it, lead = true) }
        Spacer(Modifier.height(Space.m))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            FilledTonalButton(onClick = { naming = true }, enabled = current?.levels?.isNotEmpty() == true, modifier = Modifier.weight(1f).height(48.dp)) {
                Icon(Icons.Outlined.Save, null, Modifier.size(18.dp)); Spacer(Modifier.width(Space.s)); Text(stringResource(Res.string.save_current))
            }
            FilledTonalButton(onClick = { importing = true }, enabled = current != null, modifier = Modifier.weight(1f).height(48.dp)) {
                Icon(Icons.Outlined.ContentPaste, null, Modifier.size(18.dp)); Spacer(Modifier.width(Space.s)); Text(stringResource(Res.string.import_label))
            }
        }
        Spacer(Modifier.height(Space.m))
        if (items.isEmpty()) EmptyState(
            Icons.Outlined.Equalizer, stringResource(Res.string.no_saved_curves_yet), stringResource(Res.string.save_the_current_eq_import_a),
        )
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            items.forEachIndexed { i, item ->
                var menu by remember { mutableStateOf(false) }
                SegmentedListItem(
                    onClick = { eq.applyLevels(item.levels) },
                    shapes = segShapes(index = i, count = items.size),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    leadingContent = { CurveShape(item.levels, range, Modifier.size(width = 56.dp, height = 32.dp)) },
                    supportingContent = { Text(item.source ?: stringResource(Res.string.tap_to_apply), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingContent = {
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.Edit, stringResource(Res.string.more)) }
                            DropdownMenu(menu, { menu = false }) {
                                eq.slots.forEach { (slot, name) ->
                                    DropdownMenuItem(text = { Text(stringResource(Res.string.save_to, name)) }, onClick = { menu = false; eq.saveToSlot(slot, item.levels) })
                                }
                                DropdownMenuItem(text = { Text(stringResource(Res.string.rename)) }, leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                                    onClick = { menu = false; renaming = item })
                                DropdownMenuItem(text = { Text(stringResource(Res.string.share_code)) }, leadingIcon = { Icon(Icons.Outlined.Share, null) }, onClick = {
                                    menu = false
                                    context.startActivity(Intent.createChooser(
                                        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, EqLibrary.shareCode(item)),
                                        item.name,
                                    ))
                                })
                                DropdownMenuItem(text = { Text(stringResource(Res.string.delete)) }, leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) },
                                    onClick = { menu = false; deleting = item })
                            }
                        }
                    },
                    content = { Text(item.name) },
                )
            }
        }
    }

    if (naming && current != null) NameDialog(stringResource(Res.string.save_current_eq), current.preset, stringResource(Res.string.save)) { name ->
        naming = false
        if (name != null) EqLibrary.save(name, eq.layout, current.levels, "Saved from ${current.preset}")
    }
    renaming?.let { item ->
        NameDialog(stringResource(Res.string.rename), item.name, stringResource(Res.string.rename)) { name -> renaming = null; if (name != null) EqLibrary.rename(item.id, name) }
    }
    deleting?.let { item ->
        ConfirmDialog(
            stringResource(Res.string.automations_that_use_it_will_stop),
            onConfirm = { EqLibrary.delete(item.id); deleting = null },
            onDismiss = { deleting = null },
            title = stringResource(Res.string.delete_2, item.name),
            confirm = stringResource(Res.string.delete),
        )
    }
    if (importing && current != null) {
        var text by remember { mutableStateOf("") }
        val parsed = EqLibrary.parseCode(text, eq.layout, current.levels.size, range, current.bandRanges)
        AlertDialog(
            onDismissRequest = { importing = false },
            title = { Text(stringResource(Res.string.import_eq_code)) },
            text = {
                Column {
                    Text(stringResource(Res.string.paste_a_code_shared_from_hush), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(Space.s))
                    OutlinedTextField(text, { text = it }, minLines = 2, isError = text.isNotBlank() && parsed == null)
                    if (text.isNotBlank() && parsed == null) {
                        Text(stringResource(Res.string.not_a_valid_code_for_this), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { parsed?.let { (name, lv) -> EqLibrary.save(name, eq.layout, lv, "Imported") }; importing = false }, enabled = parsed != null) {
                    Text(stringResource(Res.string.import_label))
                }
            },
            dismissButton = { TextButton(onClick = { importing = false }) { Text(stringResource(Res.string.cancel_2)) } },
        )
    }
}

/** Tiny bars around a centre line: the shape of a curve at a glance. */
@Composable
fun CurveShape(levels: List<Int>, range: IntRange, modifier: Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val top = maxOf(abs(range.first), abs(range.last)).coerceAtLeast(1).toFloat()
    Canvas(modifier) {
        val n = levels.size.coerceAtLeast(1)
        val gap = (if (n > 8) 2 else 4).dp.toPx()
        val w = (size.width - gap * (n - 1)) / n
        val mid = size.height / 2
        drawLine(color.copy(alpha = 0.3f), Offset(0f, mid), Offset(size.width, mid), strokeWidth = 1.dp.toPx())
        levels.forEachIndexed { i, db ->
            val h = (abs(db) / top * mid).coerceAtLeast(2.dp.toPx())
            drawRoundRect(color, Offset(i * (w + gap), if (db >= 0) mid - h else mid), Size(w, h), CornerRadius(w / 2, w / 2))
        }
    }
}

@Composable
private fun NameDialog(title: String, initial: String, confirm: String, onDone: (String?) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text(title) },
        text = {
            OutlinedTextField(text, { text = it.take(40) }, singleLine = true, label = { Text(stringResource(Res.string.name)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done))
        },
        confirmButton = { TextButton(onClick = { onDone(text) }, enabled = text.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text(stringResource(Res.string.cancel_2)) } },
    )
}
