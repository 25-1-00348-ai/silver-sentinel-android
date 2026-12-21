package com.dasaka.sentri.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Uses the live API when routes are seeded, and falls back to [DemoTransitRepository] when the
 * live server returns an empty route list so riders can still explore default stops, schedules,
 * and fares (with the "Demo data" banner automatically turned on).
 */
class FallbackTransitRepository(
    private val primary: TransitRepository,
    private val fallback: DemoTransitRepository = DemoTransitRepository()
) : TransitRepository {
    private val mutableUsingDemo = MutableStateFlow(false)
    val usingDemo: StateFlow<Boolean> = mutableUsingDemo.asStateFlow()

    override suspend fun routes(query: String): List<Route> {
        val liveRoutes = primary.routes(query)
        if (liveRoutes.isNotEmpty()) {
            mutableUsingDemo.value = false
            return liveRoutes
        }
        if (query.isEmpty() || mutableUsingDemo.value) {
            mutableUsingDemo.value = true
            return fallback.routes(query)
        }
        return emptyList()
    }

    override suspend fun stops(routeUuid: String): List<Stop> =
        if (isDemoRoute(routeUuid)) fallback.stops(routeUuid) else primary.stops(routeUuid)

    override suspend fun departures(routeUuid: String, dayType: DayType): List<Departure> =
        if (isDemoRoute(routeUuid)) fallback.departures(routeUuid, dayType)
        else primary.departures(routeUuid, dayType)

    override suspend fun fares(routeUuid: String): List<Fare> =
        if (isDemoRoute(routeUuid)) fallback.fares(routeUuid) else primary.fares(routeUuid)

    override suspend fun live(routeUuid: String): List<LiveEntry> =
        if (isDemoRoute(routeUuid)) fallback.live(routeUuid) else primary.live(routeUuid)

    override suspend fun busTypes(): List<BusType> =
        if (mutableUsingDemo.value) fallback.busTypes() else primary.busTypes()

    private fun isDemoRoute(routeUuid: String): Boolean =
        mutableUsingDemo.value || routeUuid.startsWith(DemoTransitRepository.DEMO_ROUTE_PREFIX)
}
