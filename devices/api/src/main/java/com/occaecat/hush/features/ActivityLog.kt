package com.occaecat.hush.features

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/** What one minute of listening looked like: the noise mode, the named place and the scene that was on, if any. */
data class Moment(val mode: String? = null, val place: String? = null, val scene: String? = null)

/** One device's listening on one day, in minutes: in total, by hour of the day, by noise mode, place and scene. */
data class ListenDay(
    val date: LocalDate,
    val minutes: Int = 0,
    val hours: List<Int> = List(24) { 0 },
    val modes: Map<String, Int> = emptyMap(),
    val places: Map<String, Int> = emptyMap(),
    val scenes: Map<String, Int> = emptyMap(),
)

enum class ActivityRange {
    DAY, WEEK, MONTH, YEAR, ALL;

    /** The first day the range covers, counted back from [today]; null for all time. */
    fun start(today: LocalDate): LocalDate? = when (this) {
        DAY -> today
        WEEK -> today.minusDays(6)
        MONTH -> today.minusDays(29)
        YEAR -> today.minusMonths(11).withDayOfMonth(1)
        ALL -> null
    }
}

/** A bar of the chart: an hour (DAY), a day (WEEK, MONTH), a month (YEAR) or a year (ALL). */
data class ActivityBar(val start: LocalDate, val hour: Int?, val minutes: Int)

data class ActivitySummary(
    val minutes: Int,
    /** Days with any listening. */
    val activeDays: Int,
    /** Device key → minutes, most first. */
    val devices: List<Pair<String, Int>>,
    val modes: List<Pair<String, Int>>,
    val places: List<Pair<String, Int>>,
    val scenes: List<Pair<String, Int>>,
    val bars: List<ActivityBar>,
)

enum class BadgeId(val target: Int) {
    FIRST_HOUR(60), TEN_HOURS(600), HUNDRED_HOURS(6_000), THOUSAND_HOURS(60_000),
    WEEK_STREAK(7), MONTH_STREAK(30),
    /** Hours with noise cancelling on. */
    QUIET(3_000),
    /** Hours with ambient sound on. */
    AWARE(600),
    /** Different named places listened in. */
    EXPLORER(3),
    /** Hours with a scene on. */
    SCENE_SETTER(600),
    /** Minutes between midnight and 5:00. */
    NIGHT_OWL(300),
    /** Minutes between 5:00 and 8:00. */
    EARLY_BIRD(300),
    /** Different headphones listened on. */
    COLLECTOR(3),
}

data class Badge(val id: BadgeId, val value: Int) {
    val earned get() = value >= id.target
    val progress get() = (value.toFloat() / id.target).coerceIn(0f, 1f)
}

/** The arithmetic of the Activity tab, free of Android so it is tested on the JVM. A log is device key → days. */
object ActivityStats {
    const val MODE_CANCELLING = "CANCELLING"
    const val MODE_AMBIENT = "AMBIENT"

    /**
     * A summary as text to share: a [heading] line, the [facts] that exist on one line (" · " between them), then
     * each of [lines] that exists on its own. Blank parts are dropped; with nothing but the heading there is nothing
     * worth sharing, so the result is null.
     */
    fun recap(heading: String, facts: List<String?>, lines: List<String?>): String? {
        val f = facts.mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
        val l = lines.mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
        if (f.isEmpty() && l.isEmpty()) return null
        return (listOf(heading.trim()) + listOfNotNull(f.joinToString(" · ").takeIf { it.isNotEmpty() }) + l).joinToString("\n")
    }

    private fun Map<String, Int>.plusOne(key: String?) = if (key == null) this else this + (key to ((this[key] ?: 0) + 1))

    /** [days] with one more minute at [at]; days stay sorted by date. */
    fun add(days: List<ListenDay>, at: LocalDateTime, moment: Moment): List<ListenDay> {
        val date = at.toLocalDate()
        val old = days.firstOrNull { it.date == date } ?: ListenDay(date)
        val new = old.copy(
            minutes = old.minutes + 1,
            hours = old.hours.mapIndexed { h, m -> if (h == at.hour) m + 1 else m },
            modes = old.modes.plusOne(moment.mode),
            places = old.places.plusOne(moment.place),
            scenes = old.scenes.plusOne(moment.scene),
        )
        return (days.filter { it.date != date } + new).sortedBy { it.date }
    }

    private fun merge(maps: List<Map<String, Int>>): List<Pair<String, Int>> =
        maps.flatMap { it.entries }.groupBy({ it.key }, { it.value }).map { it.key to it.value.sum() }.sortedByDescending { it.second }

    fun summary(log: Map<String, List<ListenDay>>, range: ActivityRange, today: LocalDate): ActivitySummary {
        val from = range.start(today)
        val inRange = log.mapValues { (_, days) -> days.filter { (from == null || !it.date.isBefore(from)) && !it.date.isAfter(today) } }
        val all = inRange.values.flatten()
        val perDate = all.groupBy { it.date }.mapValues { it.value.sumOf { d -> d.minutes } }
        val bars = when (range) {
            ActivityRange.DAY -> (0 until 24).map { h -> ActivityBar(today, h, all.sumOf { it.hours.getOrElse(h) { 0 } }) }
            ActivityRange.WEEK, ActivityRange.MONTH ->
                generateSequence(from!!) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.map { ActivityBar(it, null, perDate[it] ?: 0) }.toList()
            ActivityRange.YEAR ->
                generateSequence(from!!) { it.plusMonths(1) }.takeWhile { !it.isAfter(today) }.map { month ->
                    ActivityBar(month, null, perDate.filterKeys { it.year == month.year && it.month == month.month }.values.sum())
                }.toList()
            ActivityRange.ALL -> {
                val first = perDate.keys.minOrNull()?.year ?: today.year
                (first..today.year).map { y -> ActivityBar(LocalDate.of(y, 1, 1), null, perDate.filterKeys { it.year == y }.values.sum()) }
            }
        }
        return ActivitySummary(
            minutes = all.sumOf { it.minutes },
            activeDays = perDate.count { it.value > 0 },
            devices = inRange.map { (k, days) -> k to days.sumOf { it.minutes } }.filter { it.second > 0 }.sortedByDescending { it.second },
            modes = merge(all.map { it.modes }),
            places = merge(all.map { it.places }),
            scenes = merge(all.map { it.scenes }),
            bars = bars,
        )
    }

    private fun activeDates(log: Map<String, List<ListenDay>>) = log.values.flatten().filter { it.minutes > 0 }.map { it.date }.toSortedSet()

    /** Days in a row with listening, ending today (or yesterday, so the streak isn't lost before today's first song). */
    fun streak(log: Map<String, List<ListenDay>>, today: LocalDate): Int {
        val dates = activeDates(log)
        var day = if (today in dates) today else today.minusDays(1)
        var n = 0
        while (day in dates) { n++; day = day.minusDays(1) }
        return n
    }

    fun longestStreak(log: Map<String, List<ListenDay>>): Int {
        var best = 0; var run = 0; var prev: LocalDate? = null
        for (d in activeDates(log)) {
            run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1
            best = maxOf(best, run); prev = d
        }
        return best
    }

    /** Every badge with how far along it is, in the order of [BadgeId]. */
    fun badges(log: Map<String, List<ListenDay>>): List<Badge> {
        val all = log.values.flatten()
        val total = all.sumOf { it.minutes }
        val longest = longestStreak(log)
        fun hours(range: IntRange) = all.sumOf { d -> range.sumOf { d.hours.getOrElse(it) { 0 } } }
        return BadgeId.entries.map { id ->
            Badge(id, when (id) {
                BadgeId.FIRST_HOUR, BadgeId.TEN_HOURS, BadgeId.HUNDRED_HOURS, BadgeId.THOUSAND_HOURS -> total
                BadgeId.WEEK_STREAK, BadgeId.MONTH_STREAK -> longest
                BadgeId.QUIET -> all.sumOf { it.modes[MODE_CANCELLING] ?: 0 }
                BadgeId.AWARE -> all.sumOf { it.modes[MODE_AMBIENT] ?: 0 }
                BadgeId.EXPLORER -> all.flatMap { it.places.keys }.distinct().size
                BadgeId.SCENE_SETTER -> all.sumOf { it.scenes.values.sum() }
                BadgeId.NIGHT_OWL -> hours(0..4)
                BadgeId.EARLY_BIRD -> hours(5..7)
                BadgeId.COLLECTOR -> log.count { (_, days) -> days.any { it.minutes > 0 } }
            })
        }
    }

    // ---- JSON ----

    private fun JSONObject.put(name: String, map: Map<String, Int>) = apply {
        if (map.isNotEmpty()) put(name, JSONObject().also { o -> map.forEach { (k, v) -> o.put(k, v) } })
    }

    private fun JSONObject?.counts(): Map<String, Int> = this?.let { o -> o.keys().asSequence().associateWith { o.getInt(it) } }.orEmpty()

    fun encode(log: Map<String, List<ListenDay>>): JSONObject = JSONObject().put("devices", JSONObject().also { devices ->
        log.forEach { (key, days) ->
            devices.put(key, JSONArray(days.map { d ->
                JSONObject().put("date", d.date.toString()).put("minutes", d.minutes).put("hours", JSONArray(d.hours))
                    .put("modes", d.modes).put("places", d.places).put("scenes", d.scenes)
            }))
        }
    })

    fun decode(o: JSONObject): Map<String, List<ListenDay>> {
        val devices = o.optJSONObject("devices") ?: return emptyMap()
        return devices.keys().asSequence().associateWith { key ->
            val a = devices.getJSONArray(key)
            List(a.length()) { a.getJSONObject(it) }.map { d ->
                val h = d.optJSONArray("hours")
                ListenDay(
                    LocalDate.parse(d.getString("date")), d.optInt("minutes"),
                    List(24) { i -> h?.optInt(i) ?: 0 },
                    d.optJSONObject("modes").counts(), d.optJSONObject("places").counts(), d.optJSONObject("scenes").counts(),
                )
            }.sortedBy { it.date }
        }
    }
}

/**
 * The Activity tab's history: one small record per device and day, kept on the phone only (`activity.json`) and
 * for as long as the user wants it. Nothing is written while [enabled] is false, which is the default; the app
 * sets it from the Activity switch in Settings. [Insights] calls [minute] for the device that played that minute.
 */
object ActivityLog {
    private val _log = MutableStateFlow<Map<String, List<ListenDay>>>(emptyMap())
    val log: StateFlow<Map<String, List<ListenDay>>> = _log

    @Volatile var enabled = false

    /** What the device with this key is doing now; the app fills it in from the device list, scenes and places. */
    @Volatile var probe: (String) -> Moment = { Moment() }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var file: File? = null

    fun init(context: Context) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, "activity.json").also { file = it }
        if (f.exists()) runCatching { _log.value = ActivityStats.decode(JSONObject(f.readText())) }
    }

    fun minute(key: String, at: LocalDateTime = LocalDateTime.now()) {
        if (!enabled) return
        val moment = runCatching { probe(key) }.getOrDefault(Moment())
        _log.value = _log.value + (key to ActivityStats.add(_log.value[key].orEmpty(), at, moment))
        save()
    }

    fun clear() { _log.value = emptyMap(); save() }

    fun exportJson(): JSONObject = ActivityStats.encode(_log.value)

    fun importJson(o: JSONObject) { _log.value = ActivityStats.decode(o); save() }

    private fun save() {
        val f = file ?: return
        val all = _log.value
        scope.launch { runCatching { f.writeText(ActivityStats.encode(all).toString()) } }
    }
}
