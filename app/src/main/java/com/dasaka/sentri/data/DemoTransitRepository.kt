package com.dasaka.sentri.data

import java.time.LocalTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Built-in demo data for Ormoc–Baybay routes, default stops, schedules, fares, and seed live
 * reports. Used in debug demo builds and automatically as a fallback if the live API has no
 * routes seeded yet (always paired with the "Demo data" banner).
 */
class DemoTransitRepository(
    private val nowMillis: () -> Long = System::currentTimeMillis
) : TransitRepository {
    private class Place(val id: String, val name: String, val km: Int)

    private data class RecordedLive(
        val uuid: String,
        val routeUuid: String,
        val value: LiveValue,
        val stopUuid: String?,
        val busType: String?,
        val verified: Boolean,
        val recordedAtMillis: Long
    )

    private data class FareKey(
        val routeUuid: String,
        val originStopUuid: String,
        val destinationStopUuid: String,
        val busType: String,
        val fareClass: FareClass
    )

    private val lock = Any()
    private val recordedLive = mutableListOf<RecordedLive>()
    private val fareOverrides = mutableMapOf<FareKey, String>()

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

    private val busTypeList = listOf(
        BusType("demo-bus-ordinary", "Ordinary"),
        BusType("demo-bus-ac", "Air-conditioned")
    )

    /** Records a submitted demo report in memory so Live and Fare tabs update immediately. */
    fun recordReport(report: ReportDraft) {
        val busTypeName = busTypeList.find { it.uuid == report.busTypeUuid }?.name
        when (report.type) {
            ReportType.ARRIVAL, ReportType.OCCUPANCY -> {
                val liveValue = if (report.type == ReportType.ARRIVAL) {
                    report.arrivalStatus
                } else {
                    report.occupancyLevel
                } ?: return
                val recordedAt = nowMillis() - report.queuedSeconds.coerceAtLeast(0) * 1_000L
                val entry = RecordedLive(
                    uuid = report.uuid,
                    routeUuid = report.routeUuid,
                    value = liveValue,
                    stopUuid = report.stopUuid,
                    busType = busTypeName,
                    verified = report.location != null,
                    recordedAtMillis = recordedAt
                )
                synchronized(lock) {
                    recordedLive.removeAll { existing ->
                        existing.uuid == entry.uuid || (
                            existing.routeUuid == entry.routeUuid &&
                                existing.value.type == entry.value.type &&
                                existing.stopUuid == entry.stopUuid &&
                                existing.busType == entry.busType
                            )
                    }
                    recordedLive += entry
                }
            }
            ReportType.FARE -> {
                val origin = report.fareOriginStopUuid ?: return
                val destination = report.fareDestinationStopUuid ?: return
                val parsed = report.fareAmount?.toDoubleOrNull() ?: return
                val busType = busTypeName ?: return
                val fareClass = report.fareClass ?: FareClass.REGULAR
                synchronized(lock) {
                    fareOverrides[FareKey(report.routeUuid, origin, destination, busType, fareClass)] =
                        amount(parsed)
                }
            }
        }
    }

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
        val overrides = synchronized(lock) { fareOverrides.toMap() }
        return onRoute.flatMapIndexed { index, from ->
            onRoute.drop(index + 1).flatMap { to ->
                val base = 15 + 2 * abs(to.km - from.km)
                listOf("Ordinary" to 1.0, "Air-conditioned" to 1.25).map { (busType, factor) ->
                    val regular = (base * factor).roundToInt()
                    val regularOverride = overrides[
                        FareKey(routeUuid, from.id, to.id, busType, FareClass.REGULAR)
                    ]
                    val discountedOverride = overrides[
                        FareKey(routeUuid, from.id, to.id, busType, FareClass.DISCOUNTED)
                    ]
                    Fare(
                        uuid = "$routeUuid-${from.id}-${to.id}-$busType",
                        originStopUuid = from.id,
                        destinationStopUuid = to.id,
                        busType = busType,
                        regularAmount = regularOverride ?: amount(regular.toDouble()),
                        discountedAmount = discountedOverride ?: amount(regular * 0.8)
                    )
                }
            }
        }
    }

    override suspend fun live(routeUuid: String): List<LiveEntry> {
        val now = nowMillis()
        val recorded = synchronized(lock) {
            recordedLive.filter { it.routeUuid == routeUuid }
        }.map { entry ->
            val ageSeconds = ((now - entry.recordedAtMillis) / 1_000L).coerceAtLeast(0L)
            val freshnessWindow = if (entry.value.type == "arrival") 1_800L else 2_700L
            LiveEntry(
                uuid = "demo-live-${entry.uuid}",
                value = entry.value,
                stopUuid = entry.stopUuid,
                busType = entry.busType,
                verified = entry.verified,
                stale = ageSeconds >= freshnessWindow,
                ageSeconds = ageSeconds,
                reportUuid = "$DEMO_REPORT_PREFIX${entry.uuid}"
            )
        }
        // The other direction starts with no reports, to show the empty page until a rider posts.
        val seeds = if (routeUuid != "demo-ob") {
            emptyList()
        } else {
            listOf(
                LiveEntry("l1", LiveValue.SEATS_AVAILABLE, "albuera", "Ordinary", true, false, 180, "demo-report-1"),
                LiveEntry("l2", LiveValue.DELAYED, "ormoc", "Air-conditioned", false, false, 960, "demo-report-2"),
                LiveEntry("l3", LiveValue.FULL, "vsu", null, true, true, 2_400)
            )
        }
        val remainingSeeds = seeds.filterNot { seed ->
            recorded.any { fresh ->
                fresh.value.type == seed.value.type &&
                    fresh.stopUuid == seed.stopUuid &&
                    fresh.busType == seed.busType
            }
        }
        return (recorded + remainingSeeds).freshestFirst()
    }

    override suspend fun busTypes(): List<BusType> = busTypeList

    private fun amount(value: Double) = String.format(Locale.US, "%.2f", value)

    companion object {
        const val DEMO_ROUTE_PREFIX = "demo-"
        const val DEMO_REPORT_PREFIX = "demo-report-"
    }
}
