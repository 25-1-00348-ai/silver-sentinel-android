package com.dasaka.sentri

import com.dasaka.sentri.data.DemoTransitRepository
import com.dasaka.sentri.data.FareClass
import com.dasaka.sentri.data.LiveValue
import com.dasaka.sentri.data.ReportDraft
import com.dasaka.sentri.data.ReportLocation
import com.dasaka.sentri.data.ReportType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class DemoTransitRepositoryTest {
    private val repository = DemoTransitRepository()

    @Test
    fun eachDirectionListsTheStopsInItsOwnOrder() = runTest {
        val (there, back) = repository.routes().map { route ->
            repository.stops(route.uuid).map { it.name }
        }

        assertEquals(there.reversed(), back)
    }

    @Test
    fun everyForwardTripHasAFareForBothBusTypes() = runTest {
        repository.routes().forEach { route ->
            val stops = repository.stops(route.uuid)
            val fares = repository.fares(route.uuid)
            stops.forEachIndexed { index, from ->
                stops.drop(index + 1).forEach { to ->
                    val matching = fares.count {
                        it.originStopUuid == from.uuid && it.destinationStopUuid == to.uuid
                    }
                    assertEquals(2, matching)
                }
            }
        }
    }

    @Test
    fun oneDirectionHasLiveReportsIncludingAStaleOneLast() = runTest {
        val live = repository.live("demo-ob")

        assertEquals(true, live.last().stale)
        assertEquals(false, live.first().stale)
        assertEquals(emptyList<Any>(), repository.live("demo-bo"))
    }

    @Test
    fun searchMatchesTheRouteName() = runTest {
        assertEquals(listOf("demo-bo"), repository.routes("baybay to").map { it.uuid })
    }

    @Test
    fun recordedLiveReportSupersedesMatchingSeedAndAppearsFirst() = runTest {
        var clock = 10_000L
        val timed = DemoTransitRepository(nowMillis = { clock })

        timed.recordReport(
            ReportDraft(
                uuid = "r-new",
                type = ReportType.ARRIVAL,
                routeUuid = "demo-ob",
                busTypeUuid = "demo-bus-ac",
                stopUuid = "ormoc",
                arrivalStatus = LiveValue.ARRIVED_NOW,
                location = ReportLocation(11.0, 124.6, 12.0)
            )
        )
        clock += 30_000L

        val live = timed.live("demo-ob")
        assertEquals(3, live.size)
        assertEquals(LiveValue.ARRIVED_NOW, live.first().value)
        assertEquals("ormoc", live.first().stopUuid)
        assertEquals("Air-conditioned", live.first().busType)
        assertEquals(true, live.first().verified)
        assertEquals(30L, live.first().ageSeconds)
    }

    @Test
    fun recordedFareReportUpdatesListedFareInMemory() = runTest {
        repository.recordReport(
            ReportDraft(
                uuid = "f-1",
                type = ReportType.FARE,
                routeUuid = "demo-ob",
                busTypeUuid = "demo-bus-ordinary",
                fareOriginStopUuid = "ormoc",
                fareDestinationStopUuid = "baybay",
                fareAmount = "125",
                fareClass = FareClass.REGULAR
            )
        )

        val updated = repository.fares("demo-ob").first {
            it.originStopUuid == "ormoc" && it.destinationStopUuid == "baybay" && it.busType == "Ordinary"
        }
        assertEquals("125.00", updated.regularAmount)
    }
}
