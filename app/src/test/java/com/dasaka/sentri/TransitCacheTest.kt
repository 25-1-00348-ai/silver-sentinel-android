package com.dasaka.sentri

import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.Departure
import com.dasaka.sentri.data.Fare
import com.dasaka.sentri.data.FileTransitCache
import com.dasaka.sentri.data.LiveEntry
import com.dasaka.sentri.data.LiveValue
import com.dasaka.sentri.data.MemoryTransitCache
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.data.TransitRepository
import com.dasaka.sentri.ui.browse.BrowseViewModel
import com.dasaka.sentri.ui.browse.Loadable
import com.dasaka.sentri.ui.browse.needsStillTruePrompt
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransitCacheTest {
    private val route = Route("r1", "OB", "Ormoc to Baybay", "Ormoc", "Baybay")
    private val stops = listOf(Stop("s1", "Ormoc Terminal", 1), Stop("s2", "Baybay Terminal", 2))
    private val departures = listOf(Departure("d1", null, "Ordinary", LocalTime.of(7, 30)))
    private val fares = listOf(Fare("f1", "s1", "s2", "Ordinary", "100.00", "80.00"))

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun fileCacheRoundTripsCatalogAndIgnoresCorruptData() {
        val dir = Files.createTempDirectory("sentri-cache-test").toFile()
        try {
            val file = File(dir, "cache.json")
            val cache = FileTransitCache(file)

            cache.saveRoutes(listOf(route), 1_000L)
            cache.saveStops(route.uuid, stops, 2_000L)
            cache.saveDepartures(route.uuid, DayType.WEEKDAY, departures, 3_000L)
            cache.saveFares(route.uuid, fares, 4_000L)

            val reread = FileTransitCache(file)
            assertEquals(listOf(route), reread.routes()?.items)
            assertEquals(1_000L, reread.routes()?.updatedAtMillis)
            assertEquals(stops, reread.stops(route.uuid)?.items)
            assertEquals(departures, reread.departures(route.uuid, DayType.WEEKDAY)?.items)
            assertEquals(fares, reread.fares(route.uuid)?.items)

            file.writeText("{not valid json")
            assertNull(reread.routes())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun browseViewModelFallsBackToCacheWhenOfflineAndClearsBannerWhenOnline() {
        var offline = false
        val repo = object : TransitRepository {
            override suspend fun routes(query: String) =
                if (offline) throw IOException("offline") else listOf(route)
            override suspend fun stops(routeUuid: String) =
                if (offline) throw IOException("offline") else stops
            override suspend fun departures(routeUuid: String, dayType: DayType) =
                if (offline) throw IOException("offline") else departures
            override suspend fun fares(routeUuid: String) =
                if (offline) throw IOException("offline") else fares
            override suspend fun live(routeUuid: String) = emptyList<LiveEntry>()
        }
        val cache = MemoryTransitCache()
        var now = 5_000L
        val vm = BrowseViewModel(repo, cache = cache, nowMillis = { now })
        vm.openRoute(route)

        assertNull(vm.state.value.offlineUpdatedAtMillis)
        assertEquals(Loadable.Loaded(listOf(route)), vm.state.value.routes)

        offline = true
        now = 65_000L
        vm.loadRoutes()
        assertEquals(Loadable.Loaded(listOf(route)), vm.state.value.routes)
        assertEquals(5_000L, vm.state.value.offlineUpdatedAtMillis)

        offline = false
        vm.loadRoutes()
        assertNull(vm.state.value.offlineUpdatedAtMillis)
    }

    @Test
    fun halfWindowStillTruePromptTriggersOnlyPastHalfFreshnessWindow() {
        val freshArrival = LiveEntry("1", LiveValue.DELAYED, null, null, false, false, 900, "rep-1")
        val halfArrival = freshArrival.copy(ageSeconds = 901)
        val freshOccupancy = LiveEntry("2", LiveValue.FULL, null, null, false, false, 450, "rep-2")
        val halfOccupancy = freshOccupancy.copy(ageSeconds = 451)

        assertFalse(needsStillTruePrompt(freshArrival))
        assertTrue(needsStillTruePrompt(halfArrival))
        assertFalse(needsStillTruePrompt(freshOccupancy))
        assertTrue(needsStillTruePrompt(halfOccupancy))
        assertFalse(needsStillTruePrompt(halfArrival.copy(stale = true)))
        assertFalse(needsStillTruePrompt(halfArrival.copy(reportUuid = null)))
    }

    @Test
    fun pullToRefreshClearsSpinnersAndKeepsLoadedDataOnFailure() {
        var fail = false
        val entry = LiveEntry("l1", LiveValue.SEATS_AVAILABLE, "s1", "Ordinary", true, false, 60)
        val repo = object : TransitRepository {
            override suspend fun routes(query: String) =
                if (fail) throw IOException("offline") else listOf(route)
            override suspend fun stops(routeUuid: String) = stops
            override suspend fun departures(routeUuid: String, dayType: DayType) = departures
            override suspend fun fares(routeUuid: String) = fares
            override suspend fun live(routeUuid: String) =
                if (fail) throw IOException("offline") else listOf(entry)
        }
        val vm = BrowseViewModel(repo)
        vm.openRoute(route)

        fail = true
        vm.refreshRoutes()
        vm.pullRefreshLive()

        assertFalse(vm.state.value.refreshingRoutes)
        assertFalse(vm.state.value.refreshingLive)
        assertEquals(Loadable.Loaded(listOf(route)), vm.state.value.routes)
        assertEquals(Loadable.Loaded(listOf(entry)), vm.state.value.live)
    }
}
