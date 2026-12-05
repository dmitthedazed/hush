package com.occaecat.hush.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Button
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.RadioButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.occaecat.hush.devices.Prompt
import com.occaecat.hush.tv.R

/** A question before something happens. */
data class Ask(val title: String, val message: String, val button: String, val action: () -> Unit)

/** One of a few values. */
data class Pick(val title: String, val options: List<Pair<Int, String>>, val selected: Int?, val onPick: (Int) -> Unit)

/** Holds the one dialog a screen may show at a time. */
class DialogState {
    var pick by mutableStateOf<Pick?>(null)
    var ask by mutableStateOf<Ask?>(null)
}

@Composable
fun rememberDialogState() = remember { DialogState() }

@Composable
fun DialogHost(d: DialogState) {
    d.pick?.let { p -> PickDialog(p) { d.pick = null } }
    d.ask?.let { a -> ConfirmDialog(a.title, a.message, confirm = a.button, onConfirm = a.action) { d.ask = null } }
}

@Composable
private fun DialogSurface(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.widthIn(min = Tv.DialogMin, max = Tv.DialogMax),
            shape = RoundedCornerShape(28.dp),
            colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) { Column(Modifier.padding(24.dp)) { content() } }
    }
}

@Composable
private fun PickDialog(p: Pick, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    // Opens on the current value; on the first option when the current one isn't in the list.
    val focusId = p.options.firstOrNull { it.first == p.selected }?.first ?: p.options.firstOrNull()?.first
    DialogSurface(onDismiss) {
        Text(p.title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(p.options) { (id, label) ->
                val selected = id == p.selected
                ListItem(
                    selected = selected,
                    onClick = { p.onPick(id); onDismiss() },
                    modifier = if (id == focusId) Modifier.focusRequester(first) else Modifier,
                    headlineContent = { Text(label) },
                    leadingContent = { RadioButton(selected = selected, onClick = null) },
                )
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirm: String,
    dismiss: String? = stringResource(R.string.cancel),
    onConfirm: () -> Unit,
    onDismissed: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    DialogSurface({ onDismissed(); onDismiss() }) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(Tv.Gap))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Tv.Gap, Alignment.End)) {
            if (dismiss != null) OutlinedButton(onClick = { onDismissed(); onDismiss() }) { Text(dismiss) }
            Button(onClick = { onConfirm(); onDismiss() }, modifier = Modifier.focusRequester(focus)) { Text(confirm) }
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

/** A question the headphones raise by themselves; the answer goes back to them either way. */
@Composable
fun PromptDialog(prompt: Prompt) {
    ConfirmDialog(
        title = stringResource(R.string.headphones),
        message = prompt.message,
        confirm = prompt.confirm,
        dismiss = prompt.dismiss,
        onConfirm = { prompt.answer(true) },
        onDismissed = { prompt.answer(false) },
        onDismiss = {},
    )
}
