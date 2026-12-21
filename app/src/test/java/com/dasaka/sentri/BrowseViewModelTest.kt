package com.dasaka.sentri

import androidx.lifecycle.SavedStateHandle
import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.Departure
import com.dasaka.sentri.data.Fare
import com.dasaka.sentri.data.LiveEntry
import com.dasaka.sentri.data.LiveValue
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.data.TransitRepository
import com.dasaka.sentri.ui.browse.BrowseViewModel
import com.dasaka.sentri.ui.browse.Loadable
import java.io.IOException
import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BrowseViewModelTest {
    private val route = Route("r1", "C", "Route", "A", "B")

    private class FakeRepository(var routes: (String) -> List<Route>) : TransitRepository {
        val days = mutableListOf<DayType>()
        var fares: () -> List<Fare> = { emptyList() }
        var live: () -> List<LiveEntry> = { emptyList() }

        override suspend fun routes(query: String) = routes.invoke(query)
        override suspend fun stops(routeUuid: String) =
            listOf(Stop("s2", "Second", 2), Stop("s1", "First", 1))

        override suspend fun departures(routeUuid: String, dayType: DayType): List<Departure> {
            days += dayType
            return emptyList()
        }

        override suspend fun fares(routeUuid: String) = fares.invoke()
        override suspend fun live(routeUuid: String) = live.invoke()
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun failureCanBeRetried() {
        val repository = FakeRepository { throw IOException("offline") }
        val viewModel = BrowseViewModel(repository)
        assertEquals(Loadable.Failed(null), viewModel.state.value.routes)

        repository.routes = { listOf(route) }
        viewModel.loadRoutes()

        assertEquals(Loadable.Loaded(listOf(route)), viewModel.state.value.routes)
    }

    @Test
    fun openingARouteShowsItsStopsInRankOrder() {
        val viewModel = BrowseViewModel(FakeRepository { listOf(route) })

        viewModel.openRoute(route)

        val stops = viewModel.state.value.stops as Loadable.Loaded
        assertEquals(listOf("First", "Second"), stops.items.map { it.name })

        viewModel.closeRoute()
        assertEquals(null, viewModel.state.value.selected)
    }

    private val reported = LiveEntry("l1", LiveValue.FULL, null, null, true, false, 30)

    @Test
    fun aFailedLiveRefreshKeepsWhatTheRiderIsReading() {
        val repository = FakeRepository { listOf(route) }
        repository.live = { listOf(reported) }
        val viewModel = BrowseViewModel(repository)
        viewModel.openRoute(route)
        assertEquals(Loadable.Loaded(listOf(reported)), viewModel.state.value.live)

        repository.live = { throw IOException("offline") }
        viewModel.refreshLive()
        assertEquals(Loadable.Loaded(listOf(reported)), viewModel.state.value.live)

        // A deliberate reload does show the failure.
        viewModel.loadLive()
        assertEquals(Loadable.Failed(null), viewModel.state.value.live)
    }

    @Test
    fun aLiveRefreshShowsNewEntries() {
        val repository = FakeRepository { listOf(route) }
        val viewModel = BrowseViewModel(repository)
        viewModel.openRoute(route)
        assertEquals(Loadable.Loaded(emptyList<LiveEntry>()), viewModel.state.value.live)

        repository.live = { listOf(reported) }
        viewModel.refreshLive()

        assertEquals(Loadable.Loaded(listOf(reported)), viewModel.state.value.live)
    }

    @Test
    fun searchAsksForMatchesAndClearingBringsEveryRouteBack() {
        val viewModel = BrowseViewModel(
            FakeRepository { query -> if (query.isEmpty()) listOf(route) else emptyList() }
        )

        viewModel.changeQuery("  nowhere ")
        viewModel.search()
        assertEquals("nowhere", viewModel.state.value.searched)
        assertEquals(Loadable.Loaded(emptyList<Route>()), viewModel.state.value.routes)

        viewModel.clearSearch()
        assertEquals(Loadable.Loaded(listOf(route)), viewModel.state.value.routes)
    }

    @Test
    fun departuresStartOnTodayAndFollowTheChosenDay() {
        val repository = FakeRepository { listOf(route) }
        val viewModel = BrowseViewModel(repository, today = { DayOfWeek.SATURDAY })

        viewModel.openRoute(route)
        viewModel.chooseDayType(DayType.WEEKDAY)

        assertEquals(listOf(DayType.SATURDAY, DayType.WEEKDAY), repository.days)
    }

    @Test
    fun theRidersPlaceSurvivesTheAppBeingEnded() {
        val saved = SavedStateHandle()
        val repository = FakeRepository { listOf(route) }
        BrowseViewModel(repository, saved).apply {
            changeQuery("rou")
            search()
            openRoute(route)
            chooseDayType(DayType.SUNDAY_HOLIDAY)
            chooseBoarding(Stop("s1", "First", 1))
            chooseAlighting(Stop("s2", "Second", 2))
        }

        // A new view model with the same saved values, as after process death.
        val restored = BrowseViewModel(repository, saved).state.value

        assertEquals("rou" to "rou", restored.query to restored.searched)
        assertEquals(route, restored.selected)
        assertEquals(DayType.SUNDAY_HOLIDAY, restored.dayType)
        assertEquals("s1" to "s2", restored.boarding?.uuid to restored.alighting?.uuid)
        assertEquals(DayType.SUNDAY_HOLIDAY, repository.days.last())
    }

    @Test
    fun aSlowOldSearchCannotReplaceANewerOne() {
        val slow = CompletableDeferred<List<Route>>()
        val newer = Route("r2", "D", "Newer", "A", "B")
        val repository = object : TransitRepository by FakeRepository({ emptyList() }) {
            override suspend fun routes(query: String) =
                if (query.isEmpty()) slow.await() else listOf(newer)
        }
        val viewModel = BrowseViewModel(repository)

        viewModel.changeQuery("new")
        viewModel.search()
        slow.complete(listOf(route))

        assertEquals(Loadable.Loaded(listOf(newer)), viewModel.state.value.routes)
    }

    @Test
    fun failedFaresCanBeRetriedWithoutLosingTheChosenStops() {
        val repository = FakeRepository { listOf(route) }
        repository.fares = { throw IOException("offline") }
        val viewModel = BrowseViewModel(repository)
        val boarding = Stop("s1", "First", 1)

        viewModel.openRoute(route)
        viewModel.chooseBoarding(boarding)
        assertEquals(Loadable.Failed(null), viewModel.state.value.fares)

        repository.fares = { emptyList() }
        viewModel.loadFares()

        assertEquals(Loadable.Loaded(emptyList<Fare>()), viewModel.state.value.fares)
        assertEquals(boarding, viewModel.state.value.boarding)
    }

    @Test
    fun resolveStopFavoritesPopulatesNamesAndParentRoutes() {
        val repository = FakeRepository { listOf(route) }
        val viewModel = BrowseViewModel(repository)

        assertTrue(viewModel.state.value.knownStopNames.isEmpty())
        viewModel.resolveStopFavorites(setOf("s1"))

        assertEquals("First", viewModel.state.value.knownStopNames["s1"])
        assertEquals(route, viewModel.state.value.knownStopRoutes["s1"])
    }

    @Test
    fun loadRouteSummariesPopulatesDeparturesStartingFareAndLatestLive() {
        val repository = object : TransitRepository {
            override suspend fun routes(query: String) = listOf(route)
            override suspend fun stops(routeUuid: String) =
                listOf(Stop("s1", "First", 1), Stop("s2", "Second", 2))
            override suspend fun departures(routeUuid: String, dayType: DayType) =
                listOf(
                    Departure("d1", "s1", "Ordinary", LocalTime.of(7, 0)),
                    Departure("d2", "s2", "Ordinary", LocalTime.of(7, 15))
                )
            override suspend fun fares(routeUuid: String) = listOf(
                Fare("f1", "s1", "s2", "Air-conditioned", "45.00", "36.00"),
                Fare("f2", "s1", "s2", "Ordinary", "25.00", "20.00")
            )
            override suspend fun live(routeUuid: String) = listOf(reported)
        }
        val viewModel = BrowseViewModel(repository)

        viewModel.loadRouteSummaries()

        val summary = viewModel.state.value.routeSummaries[route.uuid]
        assertEquals(listOf("d1"), summary?.departures?.map { it.uuid })
        assertEquals("25.00", summary?.startingFare)
        assertEquals(reported, summary?.latestLive)
    }

    @Test
    fun swapFareDirectionSwitchesToReverseCorridorRouteAndSwapsStops() {
        val outbound = Route("r-ob", "OB", "Ormoc to Baybay", "Ormoc", "Baybay")
        val inbound = Route("r-bo", "BO", "Baybay to Ormoc", "Baybay", "Ormoc")
        val repository = object : TransitRepository {
            override suspend fun routes(query: String) = listOf(outbound, inbound)
            override suspend fun stops(routeUuid: String) = if (routeUuid == outbound.uuid) {
                listOf(Stop("ob-1", "Ormoc Terminal", 1), Stop("ob-2", "Baybay Terminal", 2))
            } else {
                listOf(Stop("bo-1", "Baybay Terminal", 1), Stop("bo-2", "Ormoc Terminal", 2))
            }
            override suspend fun departures(routeUuid: String, dayType: DayType) = emptyList<Departure>()
            override suspend fun fares(routeUuid: String) = emptyList<Fare>()
            override suspend fun live(routeUuid: String) = emptyList<LiveEntry>()
        }
        val viewModel = BrowseViewModel(repository)

        viewModel.openRoute(outbound)
        viewModel.chooseBoarding(Stop("ob-1", "Ormoc Terminal", 1))
        viewModel.chooseAlighting(Stop("ob-2", "Baybay Terminal", 2))

        viewModel.swapFareDirection()

        val state = viewModel.state.value
        assertEquals(inbound, state.selected)
        assertEquals("Baybay Terminal", state.boarding?.name)
        assertEquals("Ormoc Terminal", state.alighting?.name)
    }

    @Test
    fun choosingReverseOrderStopsAutoSwitchesToReverseCorridorRoute() {
        val outbound = Route("r-ob", "OB", "Ormoc to Baybay", "Ormoc", "Baybay")
        val inbound = Route("r-bo", "BO", "Baybay to Ormoc", "Baybay", "Ormoc")
        val repository = object : TransitRepository {
            override suspend fun routes(query: String) = listOf(outbound, inbound)
            override suspend fun stops(routeUuid: String) = if (routeUuid == outbound.uuid) {
                listOf(
                    Stop("ormoc", "Ormoc Terminal", 1),
                    Stop("vsu", "VSU Main Gate", 2),
                    Stop("baybay", "Baybay Terminal", 3)
                )
            } else {
                listOf(
                    Stop("baybay", "Baybay Terminal", 1),
                    Stop("vsu", "VSU Main Gate", 2),
                    Stop("ormoc", "Ormoc Terminal", 3)
                )
            }
            override suspend fun departures(routeUuid: String, dayType: DayType) = emptyList<Departure>()
            override suspend fun fares(routeUuid: String) = emptyList<Fare>()
            override suspend fun live(routeUuid: String) = emptyList<LiveEntry>()
        }
        val viewModel = BrowseViewModel(repository)

        viewModel.openRoute(outbound)
        viewModel.chooseBoarding(Stop("baybay", "Baybay Terminal", 3))
        viewModel.chooseAlighting(Stop("vsu", "VSU Main Gate", 2))

        val state = viewModel.state.value
        assertEquals(inbound, state.selected)
        assertEquals("Baybay Terminal", state.boarding?.name)
        assertEquals("VSU Main Gate", state.alighting?.name)
    }
}
