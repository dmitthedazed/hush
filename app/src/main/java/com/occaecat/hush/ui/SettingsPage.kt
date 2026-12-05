package com.occaecat.hush.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.occaecat.hush.AppExit
import com.occaecat.hush.R
import com.occaecat.hush.backup.AppBackup
import com.occaecat.hush.devices.Confirm
import com.occaecat.hush.devices.Setting
import com.occaecat.hush.devices.SettingsGroup
import com.occaecat.hush.settings.AppSettings
import com.occaecat.hush.settings.MotionMode
import com.occaecat.hush.settings.ThemeMode
import com.occaecat.hush.settings.Units
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

/**
 * Hush's own settings in one place: how it looks, its language, notifications, units, privacy, backup, plugins and
 * closing it completely. Drawn with the same rows a device's settings use ([SettingsGroupView]).
 */
@Composable
fun SettingsPage(onClose: () -> Unit, onPlugins: (() -> Unit)? = null) {
    val context = LocalContext.current
    val v by AppSettings.values.collectAsState()
    val scope = rememberCoroutineScope()
    fun toast(id: Int) = Toast.makeText(context, id, Toast.LENGTH_SHORT).show()

    var closing by remember { mutableStateOf(false) }
    var restoring by remember { mutableStateOf<JSONObject?>(null) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { writeBackup(context, uri) }
            toast(if (ok) R.string.settings_backup_saved else R.string.settings_backup_failed)
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val read = withContext(Dispatchers.IO) { runCatching { AppBackup.parse(readText(context, uri)) } }
            read.onSuccess { restoring = it }.onFailure { e ->
                toast(if (e.message?.contains("newer") == true) R.string.settings_backup_newer else R.string.settings_backup_unreadable)
            }
        }
    }

    FullScreenPage(stringResource(R.string.settings_title), onClose) {
        val groups = buildList {
            add(appearance(v))
            if (Build.VERSION.SDK_INT >= 33) add(language(context))
            add(notifications(v, context))
            add(units(v))
            add(privacy(v))
            add(SettingsGroup(
                stringResource(R.string.settings_backup_section),
                listOf(
                    Setting.Action(Icons.Outlined.Save, stringResource(R.string.settings_backup_save), stringResource(R.string.settings_backup_save_summary)) {
                        save.launch("hush-backup-${java.time.LocalDate.now()}.json")
                    },
                    Setting.Action(Icons.Outlined.Restore, stringResource(R.string.settings_backup_restore), null) {
                        open.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                    },
                ),
            ))
            // Plugins sit with the app's own rows: a section of their own only repeated the row's title.
            add(SettingsGroup(
                stringResource(R.string.settings_app_section),
                listOfNotNull(
                    onPlugins?.let { Setting.Action(Icons.Outlined.Extension, stringResource(R.string.settings_plugins), stringResource(R.string.settings_plugins_summary), onClick = it) },
                    Setting.Action(Icons.Outlined.PowerSettingsNew, stringResource(R.string.settings_close), stringResource(R.string.settings_close_summary)) { closing = true },
                ),
            ))
        }
        // The same gap between groups as between the cards of a tab.
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            groups.forEach { SettingsGroupView(it, Modifier.fillMaxWidth()) }
        }
    }

    if (closing) ConfirmDialog(
        stringResource(R.string.settings_close_message),
        onConfirm = { context.findActivity()?.let(AppExit::closeCompletely) },
        onDismiss = { closing = false },
        title = stringResource(R.string.settings_close_title),
        confirm = stringResource(R.string.settings_close_confirm),
    )
    restoring?.let { o ->
        val s = remember(o) { AppBackup.summary(o) }
        val restored = stringResource(R.string.settings_backup_restored)
        ConfirmDialog(
            stringResource(
                R.string.settings_restore_message,
                DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(s.created)), s.devices, s.eqCurves, s.scenes,
            ) + if (s.hasHeadset) " " + stringResource(R.string.settings_restore_headset) else "",
            onConfirm = {
                AppBackup.restore(o, AppBackup.Parts(insights = s.hasInsights))
                Toast.makeText(context, restored, Toast.LENGTH_SHORT).show()
            },
            onDismiss = { restoring = null },
            title = stringResource(R.string.settings_restore_title),
            confirm = stringResource(R.string.settings_restore),
        )
    }
}

@Composable
private fun appearance(v: AppSettings.Values): SettingsGroup {
    val themes = listOf(
        ThemeMode.SYSTEM.ordinal to stringResource(R.string.settings_theme_system),
        ThemeMode.LIGHT.ordinal to stringResource(R.string.settings_theme_light),
        ThemeMode.DARK.ordinal to stringResource(R.string.settings_theme_dark),
    )
    val sizes = listOf(R.string.settings_text_small, R.string.settings_text_default, R.string.settings_text_large, R.string.settings_text_largest)
        .mapIndexed { i, id -> i to stringResource(id) }
    return SettingsGroup(
        stringResource(R.string.settings_appearance),
        listOf(
            Setting.Choice(Icons.Outlined.DarkMode, stringResource(R.string.settings_theme), themes, v.theme.ordinal) { i ->
                AppSettings.update { it.copy(theme = ThemeMode.entries[i]) }
            },
            Setting.Toggle(
                Icons.Outlined.Palette, stringResource(R.string.settings_dynamic_color),
                stringResource(if (v.dynamicColor) R.string.settings_dynamic_color_on else R.string.settings_dynamic_color_off), v.dynamicColor,
            ) { on -> AppSettings.update { it.copy(dynamicColor = on) } },
            Setting.Choice(Icons.Outlined.FormatSize, stringResource(R.string.settings_text_size), sizes, AppSettings.TEXT_SCALES.indexOf(v.textScale)) { i ->
                AppSettings.update { it.copy(textScale = AppSettings.TEXT_SCALES[i]) }
            },
            Setting.Toggle(
                Icons.Outlined.Animation, stringResource(R.string.settings_reduce_motion), stringResource(R.string.settings_reduce_motion_summary),
                v.motion == MotionMode.REDUCED,
            ) { on -> AppSettings.update { it.copy(motion = if (on) MotionMode.REDUCED else MotionMode.SYSTEM) } },
        ),
    )
}

/** Android 13+ keeps the per-app language itself; the row opens its page for Hush. */
@Composable
private fun language(context: Context) = SettingsGroup(
    stringResource(R.string.settings_language_section),
    listOf(Setting.Action(
        Icons.Outlined.Language, stringResource(R.string.settings_language),
        context.resources.configuration.locales[0].let { it.getDisplayName(it) }.replaceFirstChar(Char::titlecase),
    ) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        }
    }),
    note = stringResource(R.string.settings_language_note),
)

@Composable
private fun notifications(v: AppSettings.Values, context: Context) = SettingsGroup(
    stringResource(R.string.settings_notifications),
    listOf(
        Setting.Toggle(
            Icons.Outlined.NotificationsActive, stringResource(R.string.settings_event_alerts), stringResource(R.string.settings_event_alerts_summary), v.eventAlerts,
        ) { on -> AppSettings.update { it.copy(eventAlerts = on) } },
        Setting.Action(Icons.Outlined.Notifications, stringResource(R.string.settings_notification_settings), stringResource(R.string.settings_notification_settings_summary)) {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }
        },
    ),
    note = stringResource(R.string.settings_notifications_note),
)

@Composable
private fun units(v: AppSettings.Values): SettingsGroup {
    val options = listOf(
        Units.AUTO.ordinal to stringResource(R.string.settings_units_auto),
        Units.METRIC.ordinal to stringResource(R.string.settings_units_metric),
        Units.IMPERIAL.ordinal to stringResource(R.string.settings_units_imperial),
    )
    return SettingsGroup(
        stringResource(R.string.settings_units_section),
        listOf(Setting.Choice(Icons.Outlined.Straighten, stringResource(R.string.settings_units), options, v.units.ordinal) { i ->
            AppSettings.update { it.copy(units = Units.entries[i]) }
        }),
    )
}

@Composable
private fun privacy(v: AppSettings.Values): SettingsGroup {
    val offTitle = stringResource(R.string.settings_online_off_title)
    val offMessage = stringResource(R.string.settings_online_off_message)
    val off = stringResource(R.string.settings_turn_off)
    return SettingsGroup(
        stringResource(R.string.settings_privacy),
        listOf(
            Setting.Toggle(Icons.Outlined.Insights, stringResource(R.string.settings_activity), stringResource(R.string.settings_activity_summary), v.activity) { on ->
                AppSettings.update { it.copy(activity = on) }
            },
            Setting.Toggle(
                Icons.Outlined.CloudOff, stringResource(R.string.settings_online), stringResource(R.string.settings_online_summary), v.online,
                confirm = { on -> if (on) null else Confirm(offTitle, offMessage, off) },
            ) { on -> AppSettings.update { it.copy(online = on) } },
        ),
        note = stringResource(R.string.settings_privacy_note),
    )
}

private fun writeBackup(context: Context, uri: Uri): Boolean = runCatching {
    val text = AppBackup.export(includeInsights = true).toString(2)
    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
}.isSuccess

private fun readText(context: Context, uri: Uri): String =
    context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
