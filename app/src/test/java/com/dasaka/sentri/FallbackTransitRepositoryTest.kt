package com.dasaka.sentri

import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.DemoTransitRepository
import com.dasaka.sentri.data.Departure
import com.dasaka.sentri.data.FallbackTransitRepository
import com.dasaka.sentri.data.Fare
import com.dasaka.sentri.data.LiveEntry
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.data.TransitRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FallbackTransitRepositoryTest {
    private val liveRoute = Route("live-1", "L1", "Live Ormoc–Baybay", "Ormoc", "Baybay")
    private val liveStops = listOf(Stop("ls1", "Live Stop 1", 1))

    private fun fakeApi(routes: List<Route>) = object : TransitRepository {
        override suspend fun routes(query: String) =
            routes.filter { it.name.contains(query, ignoreCase = true) }
        override suspend fun stops(routeUuid: String) = liveStops
        override suspend fun departures(routeUuid: String, dayType: DayType) = emptyList<Departure>()
        override suspend fun fares(routeUuid: String) = emptyList<Fare>()
        override suspend fun live(routeUuid: String) = emptyList<LiveEntry>()
    }

    @Test
    fun fallsBackToDemoRoutesStopsAndFaresWhenLiveApiIsEmpty() = runTest {
        val repo = FallbackTransitRepository(fakeApi(emptyList()), DemoTransitRepository())

        val routes = repo.routes("")

        assertTrue(repo.usingDemo.value)
        assertEquals(2, routes.size)
        val stops = repo.stops(routes.first().uuid)
        assertEquals(listOf("Ormoc Terminal", "Albuera", "VSU Main Gate", "Baybay Terminal"), stops.map { it.name })
        assertTrue(repo.fares(routes.first().uuid).isNotEmpty())
        assertTrue(repo.departures(routes.first().uuid, DayType.WEEKDAY).isNotEmpty())
    }

    @Test
    fun usesLiveApiWithoutDemoFlagWhenLiveRoutesExist() = runTest {
        val repo = FallbackTransitRepository(fakeApi(listOf(liveRoute)), DemoTransitRepository())

        val routes = repo.routes("")

        assertFalse(repo.usingDemo.value)
        assertEquals(listOf(liveRoute), routes)
        assertEquals(liveStops, repo.stops(liveRoute.uuid))
    }
}
