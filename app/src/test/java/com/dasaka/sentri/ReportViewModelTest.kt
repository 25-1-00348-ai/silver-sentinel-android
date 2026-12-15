package com.dasaka.sentri

import com.dasaka.sentri.data.ApiException
import com.dasaka.sentri.data.BusType
import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.Departure
import com.dasaka.sentri.data.Fare
import com.dasaka.sentri.data.FareClass
import com.dasaka.sentri.data.LiveEntry
import com.dasaka.sentri.data.LiveValue
import com.dasaka.sentri.data.LocationResult
import com.dasaka.sentri.data.LocationSource
import com.dasaka.sentri.data.MemoryTransitCache
import com.dasaka.sentri.data.ReportDraft
import com.dasaka.sentri.data.ReportLocation
import com.dasaka.sentri.data.ReportType
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.data.TransitRepository
import com.dasaka.sentri.ui.account.SessionExpiredException
import com.dasaka.sentri.ui.report.ReportProblem
import com.dasaka.sentri.ui.report.ReportViewModel
import com.dasaka.sentri.ui.report.SendState
import java.io.IOException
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
class ReportViewModelTest {
    private val route = Route("r-ob", "OB", "Ormoc to Baybay", "Ormoc", "Baybay")
    private val stops = listOf(
        Stop("s1", "Ormoc Terminal", 1),
        Stop("s2", "Albuera", 2),
        Stop("s3", "Baybay Terminal", 3)
    )
    private val fares = listOf(
        Fare("f1", "s1", "s2", "Ordinary", "35.00", "28.00")
    )
    private val busTypes = listOf(
        BusType("bt1", "Ordinary"),
        BusType("bt2", "Air-conditioned")
    )

    private val transit = object : TransitRepository {
        override suspend fun routes(query: String) = listOf(route)
        override suspend fun stops(routeUuid: String) = stops
        override suspend fun departures(routeUuid: String, dayType: DayType) = emptyList<Departure>()
        override suspend fun fares(routeUuid: String) = fares
        override suspend fun live(routeUuid: String) = emptyList<LiveEntry>()
        override suspend fun busTypes() = busTypes
    }

    private var locationResult: LocationResult =
        LocationResult.Fix(ReportLocation(11.005, 124.607, 15.0))
    private var locationCalls = 0
    private val location = object : LocationSource {
        override suspend fun current(): LocationResult {
            locationCalls++
            return locationResult
        }
    }

    private var clockMillis = 1_000_000L
    private var nextUuid = 1
    private val sent = mutableListOf<ReportDraft>()
    private var sendAction: (ReportDraft) -> Unit = { sent += it }

    private fun viewModel() = ReportViewModel(
        transit = transit,
        location = location,
        send = { sendAction(it) },
        nowMillis = { clockMillis },
        mintUuid = { "uuid-${nextUuid++}" }
    )

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun arrivalReportRequiresSelectionAndSendsVerifiedLocation() {
        val vm = viewModel()
        vm.open(route, stops, fares)

        assertFalse(vm.state.value.canSubmit)
        vm.chooseArrival(LiveValue.ARRIVED_NOW)
        assertTrue(vm.state.value.canSubmit)

        vm.submit(useLocation = true)

        assertEquals(SendState.Sent(locationVerified = true), vm.state.value.sendState)
        val draft = sent.single()
        assertEquals("uuid-1", draft.uuid)
        assertEquals(ReportType.ARRIVAL, draft.type)
        assertEquals("bt1", draft.busTypeUuid)
        assertEquals("s1", draft.stopUuid)
        assertEquals(LiveValue.ARRIVED_NOW, draft.arrivalStatus)
        assertNull(draft.occupancyLevel)
        assertEquals(15.0, draft.location?.accuracyM ?: 0.0, 0.01)
    }

    @Test
    fun inaccurateGpsAsksForRetryOrStopListFallback() {
        locationResult = LocationResult.Fix(ReportLocation(11.0, 124.6, 85.0))
        val vm = viewModel()
        vm.open(route, stops, fares)
        vm.chooseArrival(LiveValue.DELAYED)

        vm.submit(useLocation = true)

        assertEquals(
            SendState.Failed(ReportProblem.LOCATION_INACCURATE),
            vm.state.value.sendState
        )
        assertTrue(sent.isEmpty())

        vm.submit(useLocation = false)

        assertEquals(SendState.Sent(locationVerified = false), vm.state.value.sendState)
        assertNull(sent.single().location)
    }

    @Test
    fun deniedLocationPermissionOffersStopListFallback() {
        locationResult = LocationResult.NoPermission
        val vm = viewModel()
        vm.open(route, stops, fares)
        vm.chooseType(ReportType.OCCUPANCY)
        vm.chooseOccupancy(LiveValue.FULL)

        vm.submit(useLocation = true)

        assertEquals(SendState.Failed(ReportProblem.NO_PERMISSION), vm.state.value.sendState)
    }

    @Test
    fun fareReportUsesFixedButtonsAndFormatsTwoDecimals() {
        val vm = viewModel()
        vm.open(route, stops, fares)
        vm.chooseType(ReportType.FARE)
        // Auto-suggested from listed Ordinary fare between s1 and s2 (35.00).
        assertEquals(35, vm.state.value.farePesos)

        vm.chooseFareClass(FareClass.DISCOUNTED)
        assertEquals(28, vm.state.value.farePesos)
        vm.adjustFarePesos(2)
        assertEquals(30, vm.state.value.farePesos)

        vm.submit(useLocation = false)

        val draft = sent.single()
        assertEquals(ReportType.FARE, draft.type)
        assertEquals("s1", draft.fareOriginStopUuid)
        assertEquals("s2", draft.fareDestinationStopUuid)
        assertEquals("30.00", draft.fareAmount)
        assertEquals(FareClass.DISCOUNTED, draft.fareClass)
    }

    @Test
    fun openingDirectlyForAFarePrefillsTypeStopsAndSuggestedAmount() {
        val vm = viewModel()
        vm.open(
            route = route,
            stops = stops,
            fares = fares,
            initialType = ReportType.FARE,
            initialOrigin = stops[0],
            initialDestination = stops[1]
        )

        assertEquals(ReportType.FARE, vm.state.value.type)
        assertEquals(stops[0], vm.state.value.fareOrigin)
        assertEquals(stops[1], vm.state.value.fareDestination)
        assertEquals(35, vm.state.value.farePesos)
        assertTrue(vm.state.value.canSubmit)
    }

    @Test
    fun offlineReportQueuesAndRetriesWithLocationCheckSameUuidAndQueuedSeconds() {
        sendAction = { throw IOException("offline") }
        val vm = viewModel()
        vm.open(route, stops, fares)
        vm.chooseArrival(LiveValue.ARRIVED_NOW)

        vm.submit(useLocation = true)

        val waiting = vm.state.value.sendState as SendState.WaitingForSignal
        assertEquals("uuid-1", waiting.draft.uuid)
        assertEquals(1, locationCalls)

        val freshFix = ReportLocation(11.012, 124.614, 10.0)
        locationResult = LocationResult.Fix(freshFix)
        clockMillis += 120_000L
        sendAction = { sent += it }
        vm.retryQueued()

        assertEquals(2, locationCalls)
        assertEquals(SendState.Sent(locationVerified = true), vm.state.value.sendState)
        assertEquals("uuid-1", sent.single().uuid)
        assertEquals(120, sent.single().queuedSeconds)
        assertEquals(freshFix, sent.single().location)
    }

    @Test
    fun queuedReportRetryWithWeakGpsAllowsStopListFallbackWithSameUuid() {
        sendAction = { throw IOException("offline") }
        val vm = viewModel()
        vm.open(route, stops, fares)
        vm.chooseArrival(LiveValue.ARRIVED_NOW)

        vm.submit(useLocation = true)
        assertTrue(vm.state.value.sendState is SendState.WaitingForSignal)

        clockMillis += 90_000L
        locationResult = LocationResult.Unavailable
        sendAction = { sent += it }
        vm.retryQueued()

        assertEquals(
            SendState.Failed(ReportProblem.LOCATION_INACCURATE),
            vm.state.value.sendState
        )
        assertTrue(sent.isEmpty())

        vm.submit(useLocation = false)

        assertEquals(SendState.Sent(locationVerified = false), vm.state.value.sendState)
        assertEquals("uuid-1", sent.single().uuid)
        assertEquals(90, sent.single().queuedSeconds)
        assertNull(sent.single().location)
    }

    @Test
    fun tooFarBlocksStopListFallback() {
        sendAction = { throw ApiException("TOO_FAR", "Too far") }
        val vm = viewModel()
        vm.open(route, stops, fares)
        vm.chooseArrival(LiveValue.ARRIVED_NOW)

        vm.submit(useLocation = true)
        assertEquals(SendState.Failed(ReportProblem.TOO_FAR, "Too far"), vm.state.value.sendState)

        sendAction = { sent += it }
        vm.submit(useLocation = false)

        assertTrue(sent.isEmpty())
        assertEquals(SendState.Failed(ReportProblem.TOO_FAR, "Too far"), vm.state.value.sendState)
    }

    @Test
    fun queuedReportPastFiveMinutesIsDiscarded() {
        sendAction = { throw IOException("offline") }
        val vm = viewModel()
        vm.open(route, stops, fares)
        vm.chooseArrival(LiveValue.NOT_COMING)
        vm.submit(useLocation = false)

        clockMillis += 301_000L
        vm.retryQueued()

        assertEquals(SendState.Discarded, vm.state.value.sendState)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun apiErrorCodesMapToReportProblems() {
        val cases = mapOf(
            "TOO_FAR" to ReportProblem.TOO_FAR,
            "LOCATION_INACCURATE" to ReportProblem.LOCATION_INACCURATE,
            "RATE_LIMITED" to ReportProblem.RATE_LIMITED,
            "DAILY_LIMIT" to ReportProblem.DAILY_LIMIT,
            "REPORT_STALE" to ReportProblem.REPORT_STALE,
            "CONSENT_REQUIRED" to ReportProblem.CONSENT_REQUIRED,
            "CONFLICT" to ReportProblem.CONFLICT,
            "SUSPENDED" to ReportProblem.SUSPENDED,
            "DELETION_PENDING" to ReportProblem.DELETION_PENDING,
            "UNAVAILABLE" to ReportProblem.UNAVAILABLE
        )
        cases.forEach { (opCode, expected) ->
            sendAction = { throw ApiException(opCode, "msg") }
            val vm = viewModel()
            vm.open(route, stops, fares)
            vm.chooseArrival(LiveValue.ARRIVED_NOW)
            vm.submit(useLocation = false)
            assertEquals(SendState.Failed(expected, "msg"), vm.state.value.sendState)
        }

        sendAction = { throw SessionExpiredException() }
        val vm = viewModel()
        vm.open(route, stops, fares)
        vm.chooseArrival(LiveValue.ARRIVED_NOW)
        vm.submit(useLocation = false)
        assertEquals(SendState.Failed(ReportProblem.SESSION_ENDED), vm.state.value.sendState)
    }

    @Test
    fun switchingRouteOfflineFallsBackToCachedStopsAndFares() {
        val cache = MemoryTransitCache()
        cache.saveStops("r-bo", stops, 1_000L)
        cache.saveFares("r-bo", fares, 1_000L)
        val offlineTransit = object : TransitRepository {
            override suspend fun routes(query: String) = throw IOException("offline")
            override suspend fun stops(routeUuid: String) = throw IOException("offline")
            override suspend fun departures(routeUuid: String, dayType: DayType) =
                throw IOException("offline")
            override suspend fun fares(routeUuid: String) = throw IOException("offline")
            override suspend fun live(routeUuid: String) = throw IOException("offline")
            override suspend fun busTypes() = busTypes
        }
        val vm = ReportViewModel(
            transit = offlineTransit,
            location = location,
            send = { sent += it },
            cache = cache
        )

        vm.open(
            route = Route("r-bo", "BO", "Baybay to Ormoc", "Baybay", "Ormoc"),
            stops = emptyList(),
            fares = emptyList()
        )

        assertEquals(stops, vm.state.value.stops)
        assertEquals(fares, vm.state.value.fares)
        assertEquals(35, vm.state.value.farePesos)
    }
}
