package com.occaecat.hush.kit

import android.bluetooth.BluetoothDevice
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.occaecat.hush.devices.*
import com.occaecat.hush.headset.Choice
import com.occaecat.hush.headset.Driver
import com.occaecat.hush.headset.FakeHeadset
import com.occaecat.hush.headset.HeadsetState
import com.occaecat.hush.headset.Link
import com.occaecat.hush.headset.NoiseType
import com.occaecat.hush.headset.Part
import com.occaecat.hush.headset.Section
import com.occaecat.hush.headset.Toggle
import com.occaecat.hush.ui.BatteryGlyphs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.occaecat.hush.kit.R as Res

/**
 * One unit of a driver-based brand on the shared pages. What it offers comes from the driver's state: noise control
 * when the driver lists modes, the equalizer hero when it has bands (presets alone are a picker on Sound), a row per
 * [Toggle] and [Choice]. Anything the driver does not report is simply not drawn.
 */
class KitController internal constructor(
    private val app: Context,
    private val device: Device,
    private val model: KitModel,
    private val bluetooth: BluetoothDevice?,
    /** A fake headset in place of [bluetooth]: a fresh one per session. */
    private val demo: (() -> FakeHeadset)?,
) : DeviceController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** A driver that never connects, for what the model has before the first session (and whether it has it at all). */
    private val shape: HeadsetState = model.driver().state.value
    private val raw = MutableStateFlow(shape)
    private val phase = MutableStateFlow(Connection.DISCONNECTED)
    private val failure = MutableStateFlow<String?>(null)
    private var session: KitSession? = null
    private var running: Job? = null
    private val earbuds get() = model.form == KitForm.EARBUDS

    override val state: StateFlow<DeviceState> = combine(raw, phase, failure) { s, connection, error ->
        val connected = connection == Connection.CONNECTED
        val batteries = if (connected) s.batteries.map { BatteryLevel(it.level.coerceIn(0, 100), it.charging, it.part.shared()) } else emptyList()
        val lowest = batteries.filter { it.part != BatteryPart.CASE }.minOfOrNull { it.level }
        DeviceState(
            name = device.name,
            connection = connection,
            subtitle = if (connected) listOfNotNull("Connected", lowest?.let { "$it%" }).joinToString(" · ") else null,
            statusText = if (connected) null else error ?: if (connection == Connection.CONNECTING) "Connecting…" else "Not connected",
            banner = if (connected) error else null,
            batteries = batteries,
            noiseCancelling = connected && s.noise?.let { n -> n.options.firstOrNull { it.id == n.active }?.type }
                .let { it == NoiseType.CANCELLING || it == NoiseType.ADAPTIVE },
            cardFacts = listOfNotNull(s.firmware?.let { "Firmware $it" }, model.note.takeIf { it.isNotBlank() }),
            details = if (connected) details(s) else emptyList(),
            disconnectedHelp = error ?: if (earbuds) "Take the earbuds out of the case, connect them in Bluetooth settings and close the maker's app."
                else "Switch the headphones on, connect them in Bluetooth settings and close the maker's app.",
            model = model.name,
            failure = error.takeIf { !connected },
        )
    }.stateIn(scope, SharingStarted.Eagerly, DeviceState(device.name, Connection.DISCONNECTED, null, model = model.name))

    private fun Part.shared() = when (this) {
        Part.LEFT -> BatteryPart.LEFT
        Part.RIGHT -> BatteryPart.RIGHT
        Part.CASE -> BatteryPart.CASE
        Part.MAIN -> BatteryPart.MAIN
    }

    private fun details(s: HeadsetState): List<DetailGroup> = buildList {
        add(DetailGroup("Identity", listOfNotNull(
            Detail("Model", model.name, Icons.Outlined.Headphones),
            s.product?.takeIf { it != model.name }?.let { Detail("Reported as", it, Icons.Outlined.Info) },
            s.firmware?.let { Detail("Firmware", it, Icons.Outlined.Info) },
            s.serial?.let { Detail("Serial", it, Icons.Outlined.Info, copy = true, hidden = true) },
            device.address?.takeIf { !device.isDemo }?.let { Detail("Bluetooth address", it, Icons.Outlined.Bluetooth, copy = true, hidden = true) },
            Detail("Support", model.note, Icons.Outlined.Info),
        )))
        if (s.batteries.isNotEmpty()) add(DetailGroup("Battery", s.batteries.map {
            Detail(it.part.shared().label, "${it.level}%" + if (it.charging) " · charging" else "")
        }))
        if (s.facts.isNotEmpty()) add(DetailGroup("Status", s.facts.map { Detail(it.first, it.second) }))
    }

    // ---- noise ------------------------------------------------------------------------------------------------

    private val noiseShape = shape.noise
    override val noise: NoiseControl? = if (noiseShape == null) null else object : NoiseControl {
        override val modes: List<NoiseMode> get() = (raw.value.noise ?: noiseShape).options.map { o ->
            val icon = when (o.type) {
                NoiseType.CANCELLING -> Res.drawable.kit_ic_mode_cancelling
                NoiseType.AMBIENT -> Res.drawable.kit_ic_mode_ambient
                NoiseType.ADAPTIVE -> Res.drawable.kit_ic_mode_adaptive
                NoiseType.OFF -> Res.drawable.kit_ic_mode_off
            }
            NoiseMode(o.id, o.label, NoiseKind.valueOf(o.type.name), icon, title = o.title, hasOptions = o.level != null, levelRange = o.level)
        }

        override val state: StateFlow<NoiseUi?> = combine(raw, phase) { s, c ->
            val n = s.noise
            val active = n?.options?.firstOrNull { it.id == n.active }
            if (c != Connection.CONNECTED || active == null) null
            else NoiseUi(active.id, active.level?.let { range ->
                NoiseLevel(active.levelTitle ?: "Strength", (n.level ?: range.first).coerceIn(range), range)
            })
        }.stateIn(scope, SharingStarted.Eagerly, null)

        override fun setMode(id: String) = command { it.setNoise(id) }

        override fun setLevel(level: Int, dragging: Boolean) {
            if (!dragging) command { it.setNoiseLevel(level) }
        }
    }

    override val quick: QuickControls? = noise?.let { n ->
        object : QuickControls {
            override val modes = n.quickModes(scope)
            override fun setMode(id: String) = n.setMode(id)
            override fun cycleMode() {
                val options = n.modes
                val at = options.indexOfFirst { it.id == n.state.value?.active }
                options.getOrNull((at + 1) % options.size.coerceAtLeast(1))?.let { n.setMode(it.id) }
            }
            override val toggles: StateFlow<List<QuickToggle>> = MutableStateFlow(emptyList())
            override fun toggle(id: String) = Unit
        }
    }

    // ---- sound ------------------------------------------------------------------------------------------------

    private val bands = shape.eq?.bands.orEmpty()
    private val eqControl = if (bands.isEmpty()) null else KitEqualizer("${device.moduleId}-${model.id}", raw, phase, scope, ::command)
    override val equalizer: Equalizer? get() = eqControl

    override val microphone = Microphone(Transport.BLUETOOTH, device.address?.takeIf { !device.isDemo })

    // ---- settings ---------------------------------------------------------------------------------------------

    @Composable
    override fun settings(): List<SettingsGroup> {
        val s by raw.collectAsStateWithLifecycle()
        val connection by phase.collectAsStateWithLifecycle()
        val ready = connection == Connection.CONNECTED
        val waiting = stringResource(Res.string.kit_not_reported)

        fun rows(section: Section) = s.controls.filter { it.section == section }.map { control ->
            val icon = when (section) {
                Section.NOISE -> Icons.Outlined.Hearing
                Section.SOUND -> Icons.Outlined.Tune
                Section.CONTROLS -> Icons.Outlined.TouchApp
                Section.DEVICE -> Icons.Outlined.Settings
            }
            when (control) {
                is Toggle -> Setting.Toggle(icon, control.title, control.summary, control.value == true,
                    enabled = ready && control.value != null, onChange = { on -> command { it.setToggle(control.id, on) } })
                is Choice -> Setting.Choice(icon, control.title, control.options, control.value, enabled = ready && control.value != null,
                    value = control.options.firstOrNull { it.first == control.value }?.second ?: waiting,
                    onSelect = { v -> command { it.setChoice(control.id, v) } })
            }
        }

        // An equalizer with no editable bands is a list of presets: one picker.
        val presets = s.eq?.takeIf { bands.isEmpty() && it.presets.isNotEmpty() }?.let { eq ->
            Setting.Choice(Icons.Outlined.GraphicEq, stringResource(Res.string.kit_equalizer_preset),
                eq.presets.mapIndexed { i, p -> i to p.name }, eq.presets.indexOfFirst { it.id == eq.active }.takeIf { it >= 0 },
                enabled = ready, value = eq.presets.firstOrNull { it.id == eq.active }?.name ?: waiting,
                onSelect = { i -> eq.presets.getOrNull(i)?.let { p -> command { it.setEqPreset(p.id) } } })
        }
        return listOf(
            SettingsGroup(stringResource(Res.string.kit_group_noise), rows(Section.NOISE), Tab.LISTEN),
            SettingsGroup(stringResource(Res.string.kit_group_sound), listOfNotNull(presets) + rows(Section.SOUND), Tab.SOUND),
            SettingsGroup(stringResource(if (earbuds) Res.string.kit_group_earbuds else Res.string.kit_group_headphones), rows(Section.DEVICE),
                note = stringResource(Res.string.kit_untested_note).takeIf { model.note == KitModel.UNTESTED }),
            SettingsGroup(stringResource(Res.string.kit_group_controls), rows(Section.CONTROLS)),
        ).filter { it.items.isNotEmpty() }
    }

    // ---- look -------------------------------------------------------------------------------------------------

    @Composable
    override fun Render(modifier: Modifier, connected: Boolean) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Icon(if (earbuds) BatteryGlyphs.earbud else Icons.Outlined.Headphones, model.name, Modifier.size(96.dp),
                tint = if (connected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.outline)
        }
    }

    override fun onHeroTap() = command { it.refresh() }

    // ---- connection -------------------------------------------------------------------------------------------

    override fun reconnect() {
        if (bluetooth == null && demo == null) return
        if (phase.value == Connection.CONNECTED || phase.value == Connection.CONNECTING) return
        running?.cancel()
        session?.close()
        failure.value = null
        phase.value = Connection.CONNECTING
        val driver: Driver = model.driver()
        val channel: KitChannel = demo?.let { DemoChannel(it()) } ?: when (val link = driver.link) {
            is Link.Rfcomm -> RfcommChannel(bluetooth!!, link)
            is Link.Gatt -> GattChannel(app, bluetooth!!, link)
        }
        val next = KitSession(driver, channel, scope)
        session = next
        running = scope.launch {
            val collector = launch { driver.state.collect { if (session === next) raw.value = it } }
            try {
                next.open()
                if (session === next) phase.value = Connection.CONNECTED
                next.closed.await()?.let { if (session === next) failure.value = "The connection to the headset was lost" }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (session === next) failure.value = e.message ?: "Could not connect to the headset"
            } finally {
                collector.cancel()
                next.close()
                if (session === next) {
                    session = null
                    eqControl?.clearPending()
                    phase.value = Connection.DISCONNECTED
                    raw.value = shape
                }
            }
        }
    }

    override fun disconnect() {
        running?.cancel()
        session?.close()
        session = null
        eqControl?.clearPending()
        phase.value = Connection.DISCONNECTED
        raw.value = shape
    }

    internal fun dispose() {
        disconnect()
        scope.cancel()
    }

    private fun command(action: (Driver) -> List<ByteArray>) {
        if (phase.value != Connection.CONNECTED) return
        session?.command(action)
    }
}
