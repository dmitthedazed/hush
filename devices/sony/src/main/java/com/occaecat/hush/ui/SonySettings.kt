package com.occaecat.hush.ui

import androidx.compose.ui.res.stringResource
import com.occaecat.hush.sony.R as Res
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.SpatialAudio
import androidx.compose.material.icons.outlined.SurroundSound
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.SettingsSuggest
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Timelapse
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.occaecat.hush.HeadphonesController
import com.occaecat.hush.HeadphonesState
import com.occaecat.hush.Phase
import com.occaecat.hush.assistant.Assistant
import com.occaecat.hush.assistant.Assistants
import com.occaecat.hush.devices.Confirm
import com.occaecat.hush.devices.Setting
import com.occaecat.hush.devices.SettingsGroup
import com.occaecat.hush.devices.Shell
import com.occaecat.hush.devices.Tab
import com.occaecat.hush.mdr.AmbientMode
import com.occaecat.hush.mdr.ListeningMode
import com.occaecat.hush.mdr.v1.FunctionType

private val TouchTitles = setOf("TOUCH_PANEL_SETTING", "TOUCH_SENSOR_CONTROL_PANEL")

private fun reconnect(extra: String? = null) =
    Confirm("Reconnection is necessary", listOfNotNull(extra, Labels.RECONNECT + " Change?").joinToString(" "))

/** Sony's settings as shared rows: Listen switches, buttons, wearing, conversation, power and prompts. */
@Composable
internal fun sonySettings(state: HeadphonesState, vm: HeadphonesController, ui: SonyDeviceUi): List<SettingsGroup> {
    if (state.phase != Phase.CONNECTED && state.phase != Phase.RECONNECTING) return emptyList()
    val busy = state.audioSettling || state.phase != Phase.CONNECTED
    // The phone draws the multipoint switch in Sony's own Connection section (with the list of paired sources); the
    // TV and watch apps only draw rows, so there it is a row.
    val phone = Shell.current.isPhone
    return listOfNotNull(
        listenSwitches(state, vm),
        soundQuality(state, vm),
        soundEffects(state, vm),
        if (phone) null else connection(state, vm, busy),
        if (phone) buttons(state, vm, ui, busy) else SettingsGroup(stringResource(Res.string.buttons), buttonRows(state, vm, busy)).takeIf { it.items.isNotEmpty() },
        wearing(state, vm),
        conversation(state, vm),
        power(state, vm),
    )
}

/** Upscaling, and what the codec is negotiated for (changing that reconnects). */
@Composable
private fun soundQuality(state: HeadphonesState, vm: HeadphonesController): SettingsGroup? {
    val dsee = state.dseeAuto?.let {
        Setting.Toggle(Icons.Outlined.AutoAwesome, Labels.upscaling[state.upscalingType ?: 0x02] ?: "DSEE",
            if (state.dseeActive) stringResource(Res.string.upscaling_compressed_audio_now) else stringResource(Res.string.restores_detail_in_compressed_audio),
            it, onChange = vm::setDsee)
    }
    val title = stringResource(Res.string.sound_quality)
    state.soundQualityPreferConnection ?: return dsee?.let { SettingsGroup(title, listOf(it), Tab.SOUND) }
    val options = listOfNotNull(
        0 to stringResource(Res.string.prioritize_sound_quality), 1 to stringResource(Res.string.prioritize_stable_connection),
        (2 to stringResource(Res.string.le_audio_low_latency_beta)).takeIf { vm.canUseLowLatencyMode },
    )
    val current = when {
        state.soundQualityLowLatency -> 2
        state.soundQualityPreferConnection == true -> 1
        else -> 0
    }
    val row = Setting.Choice(Icons.Outlined.Compress, stringResource(Res.string.bluetooth_connection_quality), options, current,
        enabled = !state.audioSettling, confirm = { v -> reconnect().takeIf { v != current } }) { v ->
        if (v != current) { if (v == 2) vm.setLowLatencyMode() else vm.setSoundQualityMode(v == 1) }
    }
    return SettingsGroup(title, listOfNotNull(dsee, row), Tab.SOUND)
}

/** "Connect to 2 devices": the multipoint switch itself. Who is connected is the Multipoint capability. */
@Composable
private fun connection(state: HeadphonesState, vm: HeadphonesController, busy: Boolean): SettingsGroup? {
    val multipoint = state.generalSettings.values.firstOrNull { it.title == "MULTIPOINT_SETTING" } ?: return null
    val on = state.generalValues[multipoint.id] ?: return null
    val row = Setting.Toggle(Icons.Outlined.Devices, Labels.gsTitle(multipoint.title), Labels.gsSupporting(multipoint.title), on,
        enabled = !busy && state.generalEnabled[multipoint.id] != false,
        confirm = { v -> reconnect(if (v) "LDAC cannot be used while this is on." else null) }) { vm.setGeneralSetting(multipoint.id, it) }
    return SettingsGroup(stringResource(Res.string.connection), listOf(row))
}

private fun listenSwitches(state: HeadphonesState, vm: HeadphonesController): SettingsGroup? {
    val rows = listOfNotNull(
        // NC_MODE_SWITCH_ASM_SEAMLESS models: noise cancelling with the outer microphones only, which wind disturbs less.
        state.ncAsm?.takeIf { state.ncAsmCaps?.windReduction == true }?.let { nc ->
            Setting.Toggle(Icons.Outlined.Air, "Wind noise reduction", null,
                nc.mode == AmbientMode.NOISE_CANCELLING && nc.windReduction, onChange = vm::setWindReduction)
        },
        state.trainingMode?.let {
            Setting.Toggle(Icons.Outlined.FitnessCenter, "Training mode", "Separate sound settings for workouts", it,
                onChange = vm::setTrainingMode)
        },
        state.speakToChat?.let {
            Setting.Toggle(Icons.Outlined.ChatBubbleOutline, "Speak-to-Chat", "Pause and let sound in when you talk", it,
                onChange = vm::setSpeakToChat)
        },
    )
    return if (rows.isEmpty()) null else SettingsGroup(null, rows, Tab.LISTEN)
}

private fun listeningLabel(m: ListeningMode) = when (m) {
    ListeningMode.STANDARD -> "Standard"
    ListeningMode.BGM -> "Background Music"
    ListeningMode.CINEMA -> "Cinema"
    ListeningMode.GAME -> "Game"
    ListeningMode.MUSIC -> "Music"
    ListeningMode.VOICE_BOOST -> "Voice boost"
    ListeningMode.LEAKAGE_REDUCTION -> "Sound leakage reduction"
}

/** Surround (VPT), Sound Position Control and the bass booster (EBB) of older models, on the Sound page. */
private fun soundEffects(state: HeadphonesState, vm: HeadphonesController): SettingsGroup? {
    val rows = listOfNotNull(
        state.ebb?.let { ebb ->
            Setting.Choice(Icons.Outlined.GraphicEq, "Bass boost", ebb.range.map { it to if (it > 0) "+$it" else "$it" }, ebb.level,
                onSelect = vm::setEbb)
        },
        state.vptPresets.takeIf { it.isNotEmpty() }?.let { presets ->
            Setting.Choice(Icons.Outlined.SurroundSound, "Surround (VPT)",
                presets.map { it.id to it.name.ifEmpty { Labels.surround[it.id] ?: Labels.hex(it.id) } }, state.vpt, onSelect = vm::setVpt)
        },
        state.soundPositionType?.let {
            Setting.Choice(Icons.Outlined.SpatialAudio, "Sound position", Labels.soundPosition.toList(), state.soundPosition,
                onSelect = vm::setSoundPosition)
        },        state.listening?.let { l ->
            Setting.Choice(Icons.Outlined.Headphones, "Listening mode", l.available.map { it.ordinal to listeningLabel(it) }, l.current.ordinal) {
                vm.setListeningMode(ListeningMode.entries[it])
            }
        },
        state.maxVolumeOn?.let {
            Setting.Toggle(Icons.Outlined.Hearing, "Max Volume Control", null, it, onChange = vm::setMaxVolumeOn)
        },
        state.maxVolumeLevel?.takeIf { state.maxVolumeOn == true }?.let { lv ->
            // MaxVolume.STEPS levels, 0 the quietest.
            Setting.Choice(Icons.Outlined.Hearing, "Max volume", (0..4).map { it to "Level ${it + 1}" }, lv, onSelect = vm::setMaxVolumeLevel)
        },
        state.listening?.takeIf { it.current == ListeningMode.BGM }?.let { l ->
            Setting.Choice(Icons.Outlined.MeetingRoom, "Room size", listOf(0 to "My room", 1 to "Living room", 2 to "Cafe"), l.roomSize) {
                vm.setListeningMode(ListeningMode.BGM, roomSize = it)
            }
        },
    )
    return if (rows.isEmpty()) null else SettingsGroup("Sound effects", rows, Tab.SOUND)
}

/** What the headset's buttons do: rows any shell can draw. */
@Composable
private fun buttonRows(state: HeadphonesState, vm: HeadphonesController, busy: Boolean): List<Setting> = buildList {
    // One row per key the headset lets the user reassign, with the presets it lists for that key.
    if (state.assignableKeys.isNotEmpty()) state.assignableKeys.forEachIndexed { i, key ->
        val preset = state.assignable.getOrNull(i) ?: key.defaultPreset
        val opts = (key.presets + preset).distinct().map { it to (Labels.customButton[it] ?: Labels.hex(it)) }
        add(Setting.Choice(Icons.Outlined.RadioButtonChecked, Labels.assignableKey[key.key] ?: stringResource(Res.string.button, i + 1), opts, preset,
            enabled = !busy, confirm = { reconnect() }) { vm.setAssignable(i, it) })
    } else state.customButton?.let { preset ->
        val opts = (Labels.xm4CustomButtonOptions + preset).distinct().map { it to (Labels.customButton[it] ?: Labels.hex(it)) }
        add(Setting.Choice(Icons.Outlined.RadioButtonChecked, "CUSTOM button", opts, preset, enabled = !busy,
            confirm = { reconnect() }, onSelect = vm::setCustomButton))
    }
    state.generalSettings.values
        .filter { it.title != "MULTIPOINT_SETTING" && it.isBoolean && state.generalValues[it.id] != null }
        .sortedBy { it.id }
        .forEach { gs ->
            add(Setting.Toggle(if (gs.title in TouchTitles) Icons.Outlined.TouchApp else Icons.Outlined.SettingsSuggest,
                Labels.gsTitle(gs.title), Labels.gsSupporting(gs.title), state.generalValues[gs.id] == true,
                enabled = state.generalEnabled[gs.id] != false) { vm.setGeneralSetting(gs.id, it) })
        }
    // LIST_TYPE settings name their choices themselves, e.g. what the WH-1000XM3's NC/AMBIENT button does.
    state.generalSettings.values
        .filter { !it.isBoolean && it.options.isNotEmpty() && state.generalListValues[it.id] != null }
        .sortedBy { it.id }
        .forEach { gs ->
            add(Setting.Choice(Icons.Outlined.SettingsSuggest, Labels.gsTitle(gs.title),
                gs.options.mapIndexed { i, o -> i to Labels.gsOption(o) }, state.generalListValues[gs.id],
                enabled = !busy && state.generalEnabled[gs.id] != false, confirm = { reconnect() }) { vm.setGeneralListSetting(gs.id, it) })
        }
}

/** The phone's Buttons group: [buttonRows] plus what only a phone has, the voice assistant on touch-and-hold and the guide. */
@Composable
private fun buttons(state: HeadphonesState, vm: HeadphonesController, ui: SonyDeviceUi, busy: Boolean): SettingsGroup {
    val context = LocalContext.current
    var who by remember { mutableStateOf(Assistants.current(context)) }
    val handles = rememberOnResume { Assistants.handlesVoiceButton(context) }
    val shared = buttonRows(state, vm, busy)
    // The reassignable keys come first, then touch-and-hold: both are about what the headphone buttons do.
    val keys = shared.takeWhile { it is Setting.Choice && it.icon == Icons.Outlined.RadioButtonChecked }
    val rows = buildList {
        addAll(keys)
        if (!state.trueWireless) add(Setting.Choice(Icons.Outlined.AutoAwesome, stringResource(Res.string.touch_and_hold), Assistant.entries.map { it.ordinal to it.label }, who.ordinal) { v ->
            Assistant.entries[v].let { Assistants.set(context, it); who = it }
        })
        addAll(shared.drop(keys.size))
        // Sound Connect's instruction guide (gestures, Quick Attention, CUSTOM button), from Sony's Help Guide.
        if (state.guideCategories?.isEmpty() != true) {
            add(Setting.Action(Icons.AutoMirrored.Outlined.MenuBook, stringResource(Res.string.how_to_use), stringResource(Res.string.gestures_and_buttons)) { ui.guide = true })
        }
    }
    // CUSTOM button on Gemini / Alexa takes the touch-and-hold for itself.
    val buttonTaken = state.customButton == 0x31 || state.customButton == 0x32
    val installed = Assistants.installed(context, who)
    val hint = when {
        who == Assistant.PHONE -> null
        !installed -> stringResource(Res.string.isn_t_installed_get_it_from, who.label)
        buttonTaken -> "The CUSTOM button is set to ${if (state.customButton == 0x31) "Gemini" else "Amazon Alexa"}, " +
            stringResource(Res.string.which_takes_over_touch_and_hold, who.label)
        !handles -> stringResource(Res.string.touch_and_hold_the_right_ear)
        else -> null
    }
    return SettingsGroup(stringResource(Res.string.buttons), rows, note = hint, noteIsError = hint != null && (buttonTaken || !installed))
}

private fun wearing(state: HeadphonesState, vm: HeadphonesController): SettingsGroup? {
    val r = state.optimizerResult
    val running = state.optimizerRunning
    val optimizer = if (!state.has(FunctionType.NC_OPTIMIZER)) null else Setting.Action(
        Icons.Outlined.Speed, "NC optimizer",
        if (running) "Keep the headphones on and stay still"
        else listOfNotNull(
            r?.personalMeasured?.let { if (it) "Fitted to you" else "Fit not measured" },
            r?.pressureTenthsAtm?.let { "%.1f atm".format(it / 10f) },
        ).joinToString(" · ").ifEmpty { null },
        enabled = state.phase == Phase.CONNECTED,
        busy = running,
        button = if (running) "Cancel" else "Optimize",
    ) { if (running) vm.cancelOptimizer() else vm.startOptimizer() }
    val pause = state.pauseWhenRemoved?.let { on ->
        Setting.Toggle(Icons.Outlined.PauseCircleOutline, "Pause when taken off",
            if (state.pauseWhenRemovedAvailable) null else "Not available right now",
            on, enabled = state.pauseWhenRemovedAvailable, onChange = vm::setPauseWhenRemoved)
    }
    val rows = listOfNotNull(optimizer, pause)
    return if (rows.isEmpty()) null else SettingsGroup("Wearing", rows)
}

private fun conversation(state: HeadphonesState, vm: HeadphonesController): SettingsGroup? {
    // The switch itself is on Listen; this is what tunes it, so it only shows while Speak-to-Chat is on.
    if (state.speakToChat != true) return null
    val d = state.speakToChatDetail ?: return null
    val rows = listOf(
        Setting.Choice(Icons.Outlined.SignalCellularAlt, "Voice detection sensitivity", Labels.stcSensitivity.toList(), d.sensitivity) {
            vm.setSpeakToChatDetail(d.copy(sensitivity = it))
        },
        Setting.Toggle(Icons.Outlined.RecordVoiceOver, "Voice passthrough", null, d.voiceFocus) {
            vm.setSpeakToChatDetail(d.copy(voiceFocus = it))
        },
        Setting.Choice(Icons.Outlined.Timelapse, "End Speak-to-Chat", Labels.stcModeOut.toList(), d.modeOutTime) {
            vm.setSpeakToChatDetail(d.copy(modeOutTime = it))
        },
    )
    return SettingsGroup("Speak-to-Chat", rows)
}

private fun power(state: HeadphonesState, vm: HeadphonesController): SettingsGroup? {
    val languages = state.voiceGuidanceCaps?.languages.orEmpty()
    val pickLanguage = vm.canSetVoiceGuidanceLanguage && languages.size > 1
    val rows = listOfNotNull(
        state.autoPowerOff?.let { (active, _) ->
            val ids = (state.autoPowerOffOptions.ifEmpty { listOf(0x10, 0x11) } + active).distinct()
            Setting.Choice(Icons.Outlined.Timer, "Automatic power off", ids.map { it to (Labels.autoPowerOff[it] ?: Labels.hex(it)) }, active,
                onSelect = vm::setAutoPowerOff)
        },
        state.powerSaving?.let {
            Setting.Toggle(Icons.Outlined.BatterySaver, "Power saving mode", null, it, onChange = vm::setPowerSaving)
        },
        state.vibrator?.let {
            Setting.Toggle(Icons.Outlined.Vibration, "Vibration", "Vibrate for notifications and alerts", it, onChange = vm::setVibrator)
        },
        state.voiceGuidance?.let { on ->
            Setting.Toggle(Icons.Outlined.Campaign, "Notifications & voice guidance",
                state.voiceGuidanceLanguage?.takeUnless { pickLanguage }?.let { "Language: ${Labels.languages[it] ?: "#$it"}" }, on,
                onChange = vm::setVoiceGuidance)
        },
        if (!pickLanguage) null else Setting.Choice(Icons.Outlined.Translate, "Voice guidance language",
            languages.map { it to (Labels.languages[it] ?: "#$it") }, state.voiceGuidanceLanguage, enabled = state.voiceGuidance != false,
            onSelect = vm::setVoiceGuidanceLanguage),
        state.voiceGuidanceVolume?.let { v ->
            Setting.Choice(Icons.AutoMirrored.Outlined.VolumeUp, "Voice guidance volume", (-2..2).map { it to if (it > 0) "+$it" else "$it" }, v,
                enabled = state.voiceGuidance != false, onSelect = vm::setVoiceGuidanceVolume)
        },
    )
    return if (rows.isEmpty()) null else SettingsGroup("Power & prompts", rows)
}
