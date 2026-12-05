package com.occaecat.hush.tv

import android.content.Context
import android.content.SharedPreferences
import com.occaecat.hush.Brands
import com.occaecat.hush.devices.Candidate
import com.occaecat.hush.devices.Device
import com.occaecat.hush.devices.DeviceDirectory
import com.occaecat.hush.devices.Shell
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The TV's directory of every brand that runs on a TV ([Brands]), plus the one thing the TV adds: which headphones
 * the user is controlling. One pair at a time; "Switch headphones" goes back to the list.
 */
object TvDevices : DeviceDirectory(Brands.on(Shell.TV)) {
    private const val KEY = "selected"
    private lateinit var prefs: SharedPreferences

    private val _selected = MutableStateFlow<String?>(null)

    /** The key of the headphones on screen; null = the list. */
    val selected: StateFlow<String?> = _selected

    fun launch(context: Context) {
        start(context)
        prefs = context.getSharedPreferences("hush_tv", Context.MODE_PRIVATE)
        _selected.value = startingSelection(prefs.contains(KEY), prefs.getString(KEY, null), current.value?.key)
    }

    /** Once the Bluetooth permission is there: look for headphones and connect to the selected ones. */
    fun resume(context: Context) {
        scan(context)
        devices.value.firstOrNull { it.key == _selected.value }?.let(::open)
    }

    fun select(device: Device) {
        remember(device.key)
        open(device)
    }

    /** A unit a brand found that isn't registered yet. */
    fun select(candidate: Candidate) = select(add(candidate))

    /** Back to the list; the control channel is let go so another pair (or another app) can have it. */
    fun leave() {
        devices.value.firstOrNull { it.key == _selected.value }?.let { controller(it).disconnect() }
        remember(null)
    }

    fun forget(device: Device) {
        remove(device)
        if (_selected.value == device.key) remember(null)
    }

    private fun remember(key: String?) {
        _selected.value = key
        prefs.edit().putString(KEY, key).apply()
    }
}

/**
 * What the TV opens on: the user's last choice ([saved], even when that was "none"), else whatever Hush would show
 * by itself ([current]), which is the headset an older version of the app remembered.
 */
internal fun startingSelection(saved: Boolean, savedKey: String?, current: String?): String? = if (saved) savedKey else current
