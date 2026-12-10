package com.dasaka.sentri

import com.dasaka.sentri.data.DemoTransitRepository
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
}
