package com.dasaka.sentri.data

import java.time.LocalTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Invented data for trying out the screens. Not real transit information.
 * Mirrors silver-sentinel-specs/Development/seed/dummy-routes.sql.
 */
class DemoTransitRepository : TransitRepository {
    private class Place(val id: String, val name: String, val km: Int)

    private val places = listOf(
        Place("ormoc", "Ormoc Terminal", 0),
        Place("albuera", "Albuera", 12),
        Place("vsu", "VSU Main Gate", 38),
        Place("baybay", "Baybay Terminal", 47)
    )

    private val routes = listOf(
        Route("demo-ob", "DEMO-OB", "Ormoc to Baybay", "Ormoc", "Baybay"),
        Route("demo-bo", "DEMO-BO", "Baybay to Ormoc", "Baybay", "Ormoc")
    )

    private fun placesOn(routeUuid: String) =
        if (routeUuid == "demo-bo") places.reversed() else places

    override suspend fun routes(query: String): List<Route> =
        routes.filter { it.name.contains(query, ignoreCase = true) }

    override suspend fun stops(routeUuid: String): List<Stop> =
        placesOn(routeUuid).mapIndexed { index, place -> Stop(place.id, place.name, index + 1) }

    override suspend fun departures(routeUuid: String, dayType: DayType): List<Departure> =
        (6..18 step 2).map { hour ->
            Departure("$routeUuid-$hour", null, null, LocalTime.of(hour, 0))
        }

    override suspend fun fares(routeUuid: String): List<Fare> {
        val onRoute = placesOn(routeUuid)
        return onRoute.flatMapIndexed { index, from ->
            onRoute.drop(index + 1).flatMap { to ->
                val base = 15 + 2 * abs(to.km - from.km)
                listOf("Ordinary" to 1.0, "Air-conditioned" to 1.25).map { (busType, factor) ->
                    val regular = (base * factor).roundToInt()
                    Fare(
                        uuid = "$routeUuid-${from.id}-${to.id}-$busType",
                        originStopUuid = from.id,
                        destinationStopUuid = to.id,
                        busType = busType,
                        regularAmount = amount(regular.toDouble()),
                        discountedAmount = amount(regular * 0.8)
                    )
                }
            }
        }
    }

    override suspend fun live(routeUuid: String): List<LiveEntry> {
        // The other direction has no reports, to show the empty page.
        if (routeUuid != "demo-ob") return emptyList()
        return listOf(
            LiveEntry("l1", LiveValue.SEATS_AVAILABLE, "albuera", "Ordinary", true, false, 180, "demo-report-1"),
            LiveEntry("l2", LiveValue.DELAYED, "ormoc", "Air-conditioned", false, false, 960, "demo-report-2"),
            LiveEntry("l3", LiveValue.FULL, "vsu", null, true, true, 2_400)
        ).freshestFirst()
    }

    override suspend fun busTypes(): List<BusType> = listOf(
        BusType("demo-bus-ordinary", "Ordinary"),
        BusType("demo-bus-ac", "Air-conditioned")
    )

    private fun amount(value: Double) = String.format(Locale.US, "%.2f", value)
}
