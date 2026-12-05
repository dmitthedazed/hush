package com.occaecat.hush.features

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class ActivityStatsTest {
    private val today = LocalDate.of(2026, 11, 13)

    private fun day(date: LocalDate, minutes: Int, hour: Int = 12, modes: Map<String, Int> = emptyMap(),
                    places: Map<String, Int> = emptyMap(), scenes: Map<String, Int> = emptyMap()) =
        ListenDay(date, minutes, List(24) { if (it == hour) minutes else 0 }, modes, places, scenes)

    @Test fun `a minute lands in its day, hour, mode, place and scene`() {
        val at = LocalDateTime.of(2026, 11, 13, 7, 30)
        var days = ActivityStats.add(emptyList(), at, Moment("CANCELLING", "Office", "Focus"))
        days = ActivityStats.add(days, at.plusMinutes(1), Moment("CANCELLING", null, null))
        days = ActivityStats.add(days, at.minusDays(1), Moment("AMBIENT"))
        assertEquals(listOf(today.minusDays(1), today), days.map { it.date })
        val d = days.last()
        assertEquals(2, d.minutes)
        assertEquals(2, d.hours[7])
        assertEquals(2, d.hours.sum())
        assertEquals(mapOf("CANCELLING" to 2), d.modes)
        assertEquals(mapOf("Office" to 1), d.places)
        assertEquals(mapOf("Focus" to 1), d.scenes)
    }

    @Test fun `ranges cover a day, seven days, thirty days, twelve months and everything`() {
        val log = mapOf(
            "a" to listOf(day(today.minusDays(400), 100), day(today.minusDays(40), 50), day(today.minusDays(10), 20), day(today.minusDays(6), 10), day(today, 5)),
            "b" to listOf(day(today.minusDays(3), 7), day(today, 1)),
        )
        assertEquals(6, ActivityStats.summary(log, ActivityRange.DAY, today).minutes)
        assertEquals(23, ActivityStats.summary(log, ActivityRange.WEEK, today).minutes)
        assertEquals(43, ActivityStats.summary(log, ActivityRange.MONTH, today).minutes)
        assertEquals(93, ActivityStats.summary(log, ActivityRange.YEAR, today).minutes)
        assertEquals(193, ActivityStats.summary(log, ActivityRange.ALL, today).minutes)
    }

    @Test fun `bars are hours, days, months and years`() {
        val log = mapOf("a" to listOf(day(LocalDate.of(2025, 3, 2), 30), day(today.minusDays(1), 20, hour = 9), day(today, 10, hour = 9)))
        val dayBars = ActivityStats.summary(log, ActivityRange.DAY, today).bars
        assertEquals(24, dayBars.size); assertEquals(10, dayBars[9].minutes); assertEquals(9, dayBars[9].hour)
        val week = ActivityStats.summary(log, ActivityRange.WEEK, today).bars
        assertEquals(7, week.size); assertEquals(listOf(20, 10), week.takeLast(2).map { it.minutes }); assertEquals(today, week.last().start)
        assertEquals(30, ActivityStats.summary(log, ActivityRange.MONTH, today).bars.size)
        val year = ActivityStats.summary(log, ActivityRange.YEAR, today).bars
        assertEquals(12, year.size); assertEquals(LocalDate.of(2025, 12, 1), year.first().start); assertEquals(30, year.last().minutes)
        val all = ActivityStats.summary(log, ActivityRange.ALL, today).bars
        assertEquals(listOf(30, 30), all.map { it.minutes }); assertEquals(listOf(2025, 2026), all.map { it.start.year })
    }

    @Test fun `devices, modes, places and scenes are merged and sorted, most first`() {
        val log = mapOf(
            "a" to listOf(day(today, 10, modes = mapOf("CANCELLING" to 8, "AMBIENT" to 2), places = mapOf("Home" to 10))),
            "b" to listOf(day(today, 30, modes = mapOf("AMBIENT" to 30), places = mapOf("Office" to 25), scenes = mapOf("Focus" to 12))),
            "c" to listOf(day(today.minusDays(100), 99)),
        )
        val s = ActivityStats.summary(log, ActivityRange.WEEK, today)
        assertEquals(listOf("b" to 30, "a" to 10), s.devices)
        assertEquals(listOf("AMBIENT" to 32, "CANCELLING" to 8), s.modes)
        assertEquals(listOf("Office" to 25, "Home" to 10), s.places)
        assertEquals(listOf("Focus" to 12), s.scenes)
        assertEquals(1, s.activeDays)
    }

    @Test fun `an empty log gives an empty summary with a full set of bars`() {
        val s = ActivityStats.summary(emptyMap(), ActivityRange.WEEK, today)
        assertEquals(0, s.minutes); assertEquals(0, s.activeDays); assertEquals(7, s.bars.size); assertTrue(s.devices.isEmpty())
        assertEquals(1, ActivityStats.summary(emptyMap(), ActivityRange.ALL, today).bars.size)
    }

    @Test fun `a streak survives until the end of the next day and counts across devices`() {
        val log = mapOf("a" to listOf(day(today.minusDays(3), 5), day(today.minusDays(1), 5)), "b" to listOf(day(today.minusDays(2), 5)))
        assertEquals(3, ActivityStats.streak(log, today))
        assertEquals(0, ActivityStats.streak(log, today.plusDays(1)))
        assertEquals(4, ActivityStats.streak(log + ("c" to listOf(day(today, 1))), today))
        assertEquals(3, ActivityStats.longestStreak(log))
        assertEquals(0, ActivityStats.longestStreak(emptyMap()))
    }

    @Test fun `badges count what they say`() {
        val log = mapOf(
            "a" to (0 until 7).map { day(today.minusDays(it.toLong()), 10, hour = 2, modes = mapOf("CANCELLING" to 10), places = mapOf("P$it" to 10)) },
            "b" to listOf(day(today.minusDays(20), 5, hour = 6, scenes = mapOf("Focus" to 5))),
        )
        val b = ActivityStats.badges(log).associateBy { it.id }
        assertEquals(BadgeId.entries, ActivityStats.badges(log).map { it.id })
        assertEquals(75, b.getValue(BadgeId.FIRST_HOUR).value); assertTrue(b.getValue(BadgeId.FIRST_HOUR).earned)
        assertFalse(b.getValue(BadgeId.TEN_HOURS).earned); assertEquals(0.125f, b.getValue(BadgeId.TEN_HOURS).progress, 0.001f)
        assertTrue(b.getValue(BadgeId.WEEK_STREAK).earned); assertFalse(b.getValue(BadgeId.MONTH_STREAK).earned)
        assertEquals(70, b.getValue(BadgeId.QUIET).value)
        assertEquals(0, b.getValue(BadgeId.AWARE).value)
        assertTrue(b.getValue(BadgeId.EXPLORER).earned)
        assertEquals(5, b.getValue(BadgeId.SCENE_SETTER).value)
        assertEquals(70, b.getValue(BadgeId.NIGHT_OWL).value)
        assertEquals(5, b.getValue(BadgeId.EARLY_BIRD).value)
        assertEquals(2, b.getValue(BadgeId.COLLECTOR).value)
    }

    @Test fun `the log survives a round trip through JSON`() {
        val log = mapOf(
            "sony:AA" to listOf(day(today.minusDays(1), 12, hour = 23, modes = mapOf("CANCELLING" to 12), places = mapOf("Home" to 3), scenes = mapOf("Sleep" to 2)), day(today, 1)),
            "apple:earpods" to emptyList(),
        )
        assertEquals(log, ActivityStats.decode(org.json.JSONObject(ActivityStats.encode(log).toString())))
    }

    @Test
    fun recapJoinsFactsOnOneLineAndDropsBlanks() {
        assertEquals(
            "Hush · 7 days\n3 h 40 min · 2 days in a row\nMostly WH-1000XM4",
            ActivityStats.recap("Hush · 7 days ", listOf("3 h 40 min", null, " ", "2 days in a row"), listOf("Mostly WH-1000XM4", "")),
        )
    }

    @Test
    fun recapWithoutFactsStillListsLines() {
        assertEquals("Hush\n1 of 13 badges", ActivityStats.recap("Hush", emptyList(), listOf("1 of 13 badges")))
    }

    @Test
    fun recapOfNothingIsNull() {
        assertEquals(null, ActivityStats.recap("Hush · Today", listOf(null, ""), emptyList()))
    }
}
