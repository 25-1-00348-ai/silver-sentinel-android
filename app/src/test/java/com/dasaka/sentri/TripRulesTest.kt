package com.dasaka.sentri

import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.Departure
import com.dasaka.sentri.data.Fare
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.ui.browse.Age
import com.dasaka.sentri.ui.browse.Trip
import com.dasaka.sentri.ui.browse.ageOf
import com.dasaka.sentri.ui.browse.defaultDayType
import com.dasaka.sentri.ui.browse.faresFor
import com.dasaka.sentri.ui.browse.isPastDeparture
import com.dasaka.sentri.ui.browse.minutesUntil
import com.dasaka.sentri.ui.browse.nextDeparture
import com.dasaka.sentri.ui.browse.originDepartures
import com.dasaka.sentri.ui.browse.searchTerm
import com.dasaka.sentri.ui.browse.timeLabel
import com.dasaka.sentri.ui.browse.trip
import com.dasaka.sentri.ui.theme.TextSizeOption
import com.dasaka.sentri.ui.theme.ThemeMode
import java.time.DayOfWeek
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TripRulesTest {
    private val first = Stop("s1", "First", 1)
    private val middle = Stop("s2", "Middle", 2)
    private val last = Stop("s3", "Last", 3)

    @Test
    fun searchIsTrimmedAndLimited() {
        assertEquals("ormoc", searchTerm("  ormoc "))
        assertEquals("", searchTerm("   "))
        assertEquals(100, searchTerm("a".repeat(150)).length)
    }

    @Test
    fun theDayFollowsTheCalendar() {
        assertEquals(DayType.WEEKDAY, defaultDayType(DayOfWeek.FRIDAY))
        assertEquals(DayType.SATURDAY, defaultDayType(DayOfWeek.SATURDAY))
        assertEquals(DayType.SUNDAY_HOLIDAY, defaultDayType(DayOfWeek.SUNDAY))
    }

    @Test
    fun onlyDeparturesFromTheStartAreShownEarliestFirst() {
        fun departure(id: String, stop: String?, hour: Int) =
            Departure(id, stop, null, LocalTime.of(hour, 0))
        val all = listOf(
            departure("late", null, 18),
            departure("elsewhere", "s2", 7),
            departure("early", "s1", 6)
        )

        val result = originDepartures(all, listOf(first, middle, last))

        assertEquals(listOf("early", "late"), result.map { it.uuid })
    }

    @Test
    fun theNextDepartureIncludesTheCurrentMinute() {
        val six = Departure("six", null, null, LocalTime.of(6, 0))
        val eight = Departure("eight", null, null, LocalTime.of(8, 0))
        val all = listOf(eight, six)

        assertEquals(six, nextDeparture(all, LocalTime.of(6, 0, 30)))
        assertEquals(eight, nextDeparture(all, LocalTime.of(6, 1)))
        assertEquals(null, nextDeparture(all, LocalTime.of(8, 1)))
    }

    @Test
    fun anAgeUsesTheLargestWholeUnit() {
        assertEquals(Age.JustNow, ageOf(0))
        assertEquals(Age.JustNow, ageOf(59))
        assertEquals(Age.Minutes(1), ageOf(60))
        assertEquals(Age.Minutes(59), ageOf(3_599))
        assertEquals(Age.Hours(1), ageOf(3_600))
        assertEquals(Age.Days(2), ageOf(2 * 86_400L + 5))
    }

    @Test
    fun timesUseTheTwelveHourClock() {
        assertEquals("6:00 AM", timeLabel(LocalTime.of(6, 0)))
        assertEquals("6:30 PM", timeLabel(LocalTime.of(18, 30)))
    }

    @Test
    fun aTripNeedsTwoDifferentStopsInRouteOrder() {
        assertEquals(Trip.Incomplete, trip(first, null))
        assertEquals(Trip.SameStop, trip(first, first))
        assertEquals(Trip.WrongDirection, trip(last, first))
        assertEquals(Trip.Valid(first, last), trip(first, last))
    }

    @Test
    fun faresMatchBothEndsOfTheTrip() {
        fun fare(id: String, from: String, to: String) = Fare(id, from, to, null, "1.00", null)
        val fares = listOf(
            fare("match", "s1", "s3"),
            fare("shorter", "s1", "s2"),
            fare("reverse", "s3", "s1")
        )

        val result = faresFor(fares, Trip.Valid(first, last))

        assertEquals(listOf("match"), result.map { it.uuid })
    }

    @Test
    fun countdownAndPastDepartureFollowMinuteBoundaries() {
        val now = LocalTime.of(9, 15, 40)
        assertTrue(isPastDeparture(LocalTime.of(9, 14), now))
        assertFalse(isPastDeparture(LocalTime.of(9, 15), now))
        assertFalse(isPastDeparture(LocalTime.of(9, 45), now))

        assertEquals(0L, minutesUntil(LocalTime.of(9, 15), now))
        assertEquals(0L, minutesUntil(LocalTime.of(9, 10), now))
        assertEquals(30L, minutesUntil(LocalTime.of(9, 45), now))
        assertEquals(75L, minutesUntil(LocalTime.of(10, 30), now))
    }

    @Test
    fun textSizeOptionParsesSavedPreferenceSafely() {
        assertEquals(TextSizeOption.DEFAULT, TextSizeOption.fromPref(null))
        assertEquals(TextSizeOption.DEFAULT, TextSizeOption.fromPref("unknown"))
        assertEquals(TextSizeOption.LARGE, TextSizeOption.fromPref("large"))
        assertEquals(TextSizeOption.EXTRA_LARGE, TextSizeOption.fromPref("extra_large"))
    }

    @Test
    fun themeModeDefaultsToDarkMidnightTeal() {
        assertEquals(ThemeMode.DARK, ThemeMode.fromPref(null))
        assertEquals(ThemeMode.DARK, ThemeMode.fromPref("unknown"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromPref("light"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromPref("system"))
    }
}
