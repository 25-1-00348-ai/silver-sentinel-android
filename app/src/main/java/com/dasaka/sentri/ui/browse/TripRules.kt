package com.dasaka.sentri.ui.browse

import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.Departure
import com.dasaka.sentri.data.Fare
import com.dasaka.sentri.data.LiveEntry
import com.dasaka.sentri.data.Stop
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** The server reads at most this many characters of a search. */
const val MAX_SEARCH_LENGTH = 100

/** Half of the 30-minute arrival freshness window, in seconds. */
const val ARRIVAL_HALF_WINDOW_SECONDS = 900L

/** Half of the 15-minute occupancy freshness window, in seconds. */
const val OCCUPANCY_HALF_WINDOW_SECONDS = 450L

fun searchTerm(typed: String): String = typed.take(MAX_SEARCH_LENGTH).trim()

/** Holidays are not detected, so the rider can change the day. */
fun defaultDayType(today: DayOfWeek): DayType = when (today) {
    DayOfWeek.SATURDAY -> DayType.SATURDAY
    DayOfWeek.SUNDAY -> DayType.SUNDAY_HOLIDAY
    else -> DayType.WEEKDAY
}

/** Departures from the start of the route, earliest first. [stops] must be in rank order. */
fun originDepartures(departures: List<Departure>, stops: List<Stop>): List<Departure> {
    val origin = stops.firstOrNull()?.uuid
    return departures
        .filter { it.stopUuid == null || it.stopUuid == origin }
        .sortedBy { it.time }
}

/** The next listed departure at or after [now], or null when the last one has left. */
fun nextDeparture(departures: List<Departure>, now: LocalTime): Departure? =
    departures.filter { it.time >= now.truncatedTo(ChronoUnit.MINUTES) }.minByOrNull { it.time }

/** Minutes from [now] until [departureTime], floored at 0. */
fun minutesUntil(departureTime: LocalTime, now: LocalTime): Long =
    ChronoUnit.MINUTES.between(now.truncatedTo(ChronoUnit.MINUTES), departureTime).coerceAtLeast(0L)

/** True when a scheduled departure on today's timetable has already passed. */
fun isPastDeparture(departureTime: LocalTime, now: LocalTime): Boolean =
    departureTime.isBefore(now.truncatedTo(ChronoUnit.MINUTES))

/**
 * True when a fresh live report is past half its freshness window and can still be confirmed
 * (BR22 / AC-50: > 15 min for arrivals, > 7.5 min for occupancy).
 */
fun needsStillTruePrompt(entry: LiveEntry): Boolean {
    if (entry.stale || entry.reportUuid == null) return false
    val halfWindow = when (entry.value.type) {
        "arrival" -> ARRIVAL_HALF_WINDOW_SECONDS
        "occupancy" -> OCCUPANCY_HALF_WINDOW_SECONDS
        else -> return false
    }
    return entry.ageSeconds > halfWindow
}

/** How long ago a report was made, rounded down to the largest whole unit. */
sealed interface Age {
    data object JustNow : Age
    data class Minutes(val count: Long) : Age
    data class Hours(val count: Long) : Age
    data class Days(val count: Long) : Age
}

fun ageOf(seconds: Long): Age = when {
    seconds < 60 -> Age.JustNow
    seconds < 3_600 -> Age.Minutes(seconds / 60)
    seconds < 86_400 -> Age.Hours(seconds / 3_600)
    else -> Age.Days(seconds / 86_400)
}

fun timeLabel(time: LocalTime): String =
    time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))

sealed interface Trip {
    /** One or both stops are not chosen yet. */
    data object Incomplete : Trip
    data object SameStop : Trip

    /** Each direction is its own route, so a trip cannot go backwards. */
    data object WrongDirection : Trip
    data class Valid(val boarding: Stop, val alighting: Stop) : Trip
}

fun trip(boarding: Stop?, alighting: Stop?): Trip = when {
    boarding == null || alighting == null -> Trip.Incomplete
    boarding.uuid == alighting.uuid -> Trip.SameStop
    boarding.rank > alighting.rank -> Trip.WrongDirection
    else -> Trip.Valid(boarding, alighting)
}

/** The listed fares for exactly this trip, one for each bus type that has one. */
fun faresFor(fares: List<Fare>, trip: Trip.Valid): List<Fare> = fares.filter {
    it.originStopUuid == trip.boarding.uuid && it.destinationStopUuid == trip.alighting.uuid
}
