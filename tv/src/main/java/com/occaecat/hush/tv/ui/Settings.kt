package com.occaecat.hush.tv.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.occaecat.hush.devices.Confirm
import com.occaecat.hush.devices.Setting
import com.occaecat.hush.devices.SettingsGroup

/**
 * A device's settings as TV rows: the same [SettingsGroup]s the phone draws, whatever the brand. A group without a
 * title gets [untitled] (or no header when that is null too).
 */
fun LazyListScope.settingsGroups(groups: List<SettingsGroup>, dialogs: DialogState, untitled: String? = null) {
    groups.forEach { group ->
        (group.title ?: untitled)?.let { title -> item { SectionHeader(title) } }
        group.items.forEach { setting -> item { SettingRow(setting, dialogs) } }
        group.note?.let { note ->
            item {
                Text(
                    note, Modifier.padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (group.noteIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun SettingRow(setting: Setting, dialogs: DialogState) {
    /** Runs [change], after the question the setting has for it, if any. */
    fun confirmed(confirm: Confirm?, change: () -> Unit) {
        if (confirm == null) change() else dialogs.ask = Ask(confirm.title, confirm.message, confirm.button, change)
    }
    when (setting) {
        is Setting.Toggle -> SwitchRow(setting.icon, setting.title, setting.summary, setting.checked, enabled = setting.enabled) { on ->
            confirmed(setting.confirm?.invoke(on)) { setting.onChange(on) }
        }
        is Setting.Choice -> ValueRow(setting.icon, setting.title, setting.value, enabled = setting.enabled) {
            dialogs.pick = Pick(setting.title, setting.options, setting.selected) { picked ->
                // Picking what is already set changes nothing, so it asks nothing.
                if (picked != setting.selected) confirmed(setting.confirm?.invoke(picked)) { setting.onSelect(picked) }
            }
        }
        is Setting.Action -> ValueRow(
            setting.icon, setting.title, setting.button, supporting = setting.summary, enabled = setting.enabled, onClick = setting.onClick,
        )
    }
}
