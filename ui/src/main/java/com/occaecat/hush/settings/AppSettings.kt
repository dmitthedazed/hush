package com.occaecat.hush.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** SYSTEM follows Android's "Remove animations"; REDUCED also calms Hush's own springs and endless loops. */
enum class MotionMode { SYSTEM, REDUCED }

/** AUTO follows the phone's region. */
enum class Units { AUTO, METRIC, IMPERIAL }

/**
 * Hush's own settings, the ones that belong to the app and not to a pair of headphones. Kept in one preferences file
 * and held as one immutable value, so the theme, the pages and the background code read the same thing.
 */
object AppSettings {
    data class Values(
        val theme: ThemeMode = ThemeMode.SYSTEM,
        /** Wallpaper colours; off = Hush's fixed green palette. */
        val dynamicColor: Boolean = true,
        /** Multiplies the system font scale inside Hush. */
        val textScale: Float = 1f,
        val motion: MotionMode = MotionMode.SYSTEM,
        /** Connected / disconnected / low battery alerts. */
        val eventAlerts: Boolean = true,
        val units: Units = Units.AUTO,
        /** The Activity tab and its local history. Off by default: it is recorded only once the user asks. */
        val activity: Boolean = false,
        /**
         * Everything Hush fetches: app updates and AutoEq from GitHub, firmware checks, guides and renders from the
         * headphone makers. Off = no request leaves the phone ([com.occaecat.hush.net.Online]).
         */
        val online: Boolean = true,
    )

    val TEXT_SCALES = listOf(0.85f, 1f, 1.15f, 1.3f)

    private const val FILE = "app_settings"
    private const val KEY = "values"
    /** Set by "Close the app completely": nothing reconnects in the background until Hush is opened again. */
    private const val KEY_CLOSED = "closed"

    private val _values = MutableStateFlow(Values())
    val values: StateFlow<Values> = _values

    private var prefs: android.content.SharedPreferences? = null

    @Volatile var closed = false
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = p
        closed = p.getBoolean(KEY_CLOSED, false)
        p.getString(KEY, null)?.let { saved -> runCatching { _values.value = decode(JSONObject(saved)) } }
    }

    fun update(change: (Values) -> Values) {
        _values.update(change)
        prefs?.edit()?.putString(KEY, encode(_values.value).toString())?.apply()
    }

    /** Written at once (commit): the process is about to die when this turns true. */
    fun setClosed(value: Boolean) {
        closed = value
        prefs?.edit()?.putBoolean(KEY_CLOSED, value)?.commit()
    }

    fun encode(v: Values): JSONObject = JSONObject()
        .put("theme", v.theme.name)
        .put("dynamicColor", v.dynamicColor)
        .put("textScale", v.textScale.toDouble())
        .put("motion", v.motion.name)
        .put("eventAlerts", v.eventAlerts)
        .put("units", v.units.name)
        .put("activity", v.activity)
        .put("online", v.online)

    /** Unknown or missing fields keep their defaults, so an older or newer file still loads. */
    fun decode(o: JSONObject): Values {
        val d = Values()
        return Values(
            theme = enumOr(o.optString("theme"), d.theme),
            dynamicColor = o.optBoolean("dynamicColor", d.dynamicColor),
            textScale = o.optDouble("textScale", d.textScale.toDouble()).toFloat().let { s -> TEXT_SCALES.minBy { kotlin.math.abs(it - s) } },
            motion = enumOr(o.optString("motion"), d.motion),
            eventAlerts = o.optBoolean("eventAlerts", d.eventAlerts),
            units = enumOr(o.optString("units"), d.units),
            activity = o.optBoolean("activity", d.activity),
            online = o.optBoolean("online", d.online),
        )
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback

    /** A short distance for the UI: whole metres, or feet where [imperial]. */
    fun distance(meters: Float, imperial: Boolean = imperial()): String =
        if (imperial) "${Math.round(meters * 3.28084f)} ft" else "${Math.round(meters)} m"

    /** Whether lengths read in feet: the user's choice, else the region's habit (US, Liberia, Myanmar). */
    fun imperial(v: Values = values.value, country: String = java.util.Locale.getDefault().country): Boolean = when (v.units) {
        Units.METRIC -> false
        Units.IMPERIAL -> true
        Units.AUTO -> country.uppercase() in setOf("US", "LR", "MM")
    }
}
