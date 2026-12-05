package com.occaecat.hush.kit

import com.occaecat.hush.autoeq.AutoEq
import com.occaecat.hush.devices.AutoEqTarget
import com.occaecat.hush.devices.Connection
import com.occaecat.hush.devices.EqLibrary
import com.occaecat.hush.devices.Equalizer
import com.occaecat.hush.devices.Preset
import com.occaecat.hush.devices.PresetGroup
import com.occaecat.hush.headset.Driver
import com.occaecat.hush.headset.HeadsetState
import com.occaecat.hush.ui.EqUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Where on a band layout a level of [hz] sits: straight lines between the bands on a log-frequency axis. */
internal fun interpolate(points: List<AutoEq.Point>, hz: Double): Double {
    if (hz <= points.first().hz) return points.first().db
    if (hz >= points.last().hz) return points.last().db
    val upper = points.indexOfFirst { it.hz >= hz }
    val lo = points[upper - 1]
    val hi = points[upper]
    val t = (ln(hz) - ln(lo.hz)) / (ln(hi.hz) - ln(lo.hz))
    return lo.db + (hi.db - lo.db) * t
}

/** Fits a correction curve onto graphic bands at [bands] Hz, each limited to [range]; null when the curve is too thin. */
internal fun fitBands(curve: List<AutoEq.Point>, bands: List<Int>, range: IntRange): AutoEq.Fit? {
    val points = curve.filter { it.hz in 20.0..16_000.0 }.sortedBy { it.hz }
    if (points.size < 10 || bands.isEmpty()) return null
    val mean = points.map { it.db }.average()
    val levels = bands.map { hz -> (interpolate(points, hz.toDouble()) - mean).roundToInt().coerceIn(range) }
    val fitted = bands.mapIndexed { i, hz -> AutoEq.Point(hz.toDouble(), levels[i].toDouble()) }.sortedBy { it.hz }
    val target = points.map { AutoEq.Point(it.hz, it.db - mean) }
    val result = points.map { AutoEq.Point(it.hz, interpolate(fitted, it.hz)) }
    val rms = sqrt(target.indices.sumOf { (target[it].db - result[it].db).let { d -> d * d } } / target.size)
    return AutoEq.Fit(levels, target, result, rms)
}

internal fun bandLabel(hz: Int) = if (hz >= 1000) (if (hz % 1000 == 0) "${hz / 1000}k" else "%.1fk".format(hz / 1000.0)) else "$hz"

/** A driver's band equalizer as the shared Sound page draws it. */
internal class KitEqualizer(
    private val key: String,
    private val raw: StateFlow<HeadsetState>,
    phase: StateFlow<Connection>,
    scope: CoroutineScope,
    private val command: ((Driver) -> List<ByteArray>) -> Unit,
) : Equalizer {
    private val bands get() = raw.value.eq?.bands.orEmpty()
    private val range get() = raw.value.eq?.range ?: 0..0

    override val layout: String get() = "$key-${bands.joinToString("-")}"

    override val state: StateFlow<EqUi?> = combine(raw, phase) { s, c ->
        val eq = s.eq
        if (c != Connection.CONNECTED || eq == null || eq.bands.isEmpty()) return@combine null
        val levels = eq.levels?.takeIf { it.size == eq.bands.size } ?: return@combine null
        EqUi(eq.presets.firstOrNull { it.id == eq.active }?.name ?: "Custom", levels.map { it.coerceIn(eq.range) },
            eq.labels ?: eq.bands.map(::bandLabel), eq.range)
    }.stateIn(scope, SharingStarted.Eagerly, null)

    override val presets: StateFlow<List<PresetGroup>> = combine(raw, phase) { s, c ->
        val eq = s.eq
        if (c != Connection.CONNECTED || eq == null || eq.presets.isEmpty()) emptyList()
        else listOf(PresetGroup("Headset presets", eq.presets.map { Preset(it.id, it.name, it.id == eq.active) }))
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val applied = MutableStateFlow<String?>(null)
    override val autoEqApplied: StateFlow<String?> = applied
    override val libraryNote = "Curves are saved in Hush and applied to the headset's own equalizer."

    override fun setBand(index: Int, level: Int) {
        val now = raw.value.eq?.levels ?: return
        if (index !in now.indices || level !in range) return
        command { it.setEqLevels(now.toMutableList().also { l -> l[index] = level }) }
    }

    override fun selectPreset(id: String) = command { it.setEqPreset(id) }

    override fun applyLevels(levels: List<Int>) {
        require(levels.size == bands.size && levels.all { it in range }) { "This curve does not match the headset's equalizer" }
        command { it.setEqLevels(levels) }
    }

    override fun reset() = command { it.setEqLevels(List(bands.size) { 0 }) }

    private var beforeCompare: List<Int>? = null
    fun clearPending() { beforeCompare = null; applied.value = null }

    override fun compare(pressed: Boolean) {
        if (pressed) {
            if (beforeCompare != null) return
            val levels = raw.value.eq?.levels ?: return
            beforeCompare = levels
            command { it.setEqLevels(List(levels.size) { 0 }) }
        } else {
            val levels = beforeCompare ?: return
            beforeCompare = null
            command { it.setEqLevels(levels) }
        }
    }

    override val autoEq = object : AutoEqTarget {
        override val label = "Headset equalizer"
        override val bandLabels: List<String> get() = raw.value.eq?.labels ?: bands.map(::bandLabel)
        override val note = "A nearby fit to the headset's bands and limits; its exact filter shapes are unknown."
        // Bands named but not placed (bass, mid, treble) cannot carry a measured correction.
        override fun fit(curve: List<AutoEq.Point>) = if (raw.value.eq?.approximate == true) null else fitBands(curve, bands, range)
        override fun apply(entry: AutoEq.Entry, curve: List<AutoEq.Point>, fit: AutoEq.Fit) {
            applyLevels(fit.levels)
            applied.value = entry.name
        }
        override val saveToLibrary: (AutoEq.Entry, AutoEq.Fit) -> Unit = { entry, fit ->
            EqLibrary.save(entry.name, layout, fit.levels, "AutoEq · ${entry.detail}")
        }
    }
}
