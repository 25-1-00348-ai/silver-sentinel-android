package com.dasaka.sentri

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dasaka.sentri.data.ApiException
import com.dasaka.sentri.data.BusType
import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.Departure
import com.dasaka.sentri.data.Fare
import com.dasaka.sentri.data.LiveEntry
import com.dasaka.sentri.data.LocationResult
import com.dasaka.sentri.data.LocationSource
import com.dasaka.sentri.data.ReportDraft
import com.dasaka.sentri.data.ReportLocation
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.data.TransitRepository
import com.dasaka.sentri.ui.account.ReportAccess
import com.dasaka.sentri.ui.report.ReportScreen
import com.dasaka.sentri.ui.report.ReportViewModel
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Fixed-button reporting screen, access gates, location fallback and offline queue banners. */
@RunWith(AndroidJUnit4::class)
class ReportScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val route = Route("r1", "OB", "Ormoc to Baybay", "Ormoc", "Baybay")
    private val stops = listOf(Stop("s1", "Ormoc Terminal", 1), Stop("s2", "Albuera", 2))
    private val fares = listOf(Fare("f1", "s1", "s2", "Ordinary", "35.00", "28.00"))
    private val busTypes = listOf(BusType("bt1", "Ordinary"), BusType("bt2", "Air-conditioned"))

    private val transit = object : TransitRepository {
        override suspend fun routes(query: String) = listOf(route)
        override suspend fun stops(routeUuid: String) = stops
        override suspend fun departures(routeUuid: String, dayType: DayType) = emptyList<Departure>()
        override suspend fun fares(routeUuid: String) = fares
        override suspend fun live(routeUuid: String) = emptyList<LiveEntry>()
        override suspend fun busTypes() = busTypes
    }

    private fun show(
        access: ReportAccess = ReportAccess.ALLOWED,
        locationResult: LocationResult = LocationResult.Fix(ReportLocation(11.0, 124.6, 15.0)),
        onSend: (ReportDraft) -> Unit = {},
        onOpenAccount: () -> Unit = {}
    ): ReportViewModel {
        val vm = ReportViewModel(
            transit = transit,
            location = object : LocationSource {
                override suspend fun current() = locationResult
            },
            send = onSend
        )
        vm.open(route, stops, fares)
        compose.setContent {
            val state by vm.state.collectAsState()
            ReportScreen(
                state = state,
                access = access,
                actions = vm,
                onOpenAccount = onOpenAccount,
                onDone = {},
                requestPermissionOnSend = false
            )
        }
        return vm
    }

    @Test
    fun aGuestIsAskedToSignInFromAccount() {
        var openedAccount = false
        show(access = ReportAccess.SIGN_IN, onOpenAccount = { openedAccount = true })

        compose.onNodeWithText("Sign in from the Account tab", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Open Account").performClick()

        assertEquals(true, openedAccount)
    }

    @Test
    fun fixedButtonArrivalReportSendsAndShowsConfirmation() {
        val sent = mutableListOf<ReportDraft>()
        show(onSend = { sent += it })

        compose.onNodeWithText("Send report").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Bus has arrived").performScrollTo().performClick()
        compose.onNodeWithText("Send report").performScrollTo().assertIsEnabled().performClick()

        compose.onNodeWithText("Report sent.").performScrollTo().assertIsDisplayed()
        assertEquals(1, sent.size)
    }

    @Test
    fun weakGpsOffersStopListFallbackAndMarksLocationUnverified() {
        val sent = mutableListOf<ReportDraft>()
        show(
            locationResult = LocationResult.Fix(ReportLocation(11.0, 124.6, 95.0)),
            onSend = { sent += it }
        )

        compose.onNodeWithText("Bus is delayed").performScrollTo().performClick()
        compose.onNodeWithText("Send report").performScrollTo().performClick()

        compose.onNodeWithText("GPS signal is weak", substring = true)
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Retry location").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Submit using stop list").performScrollTo().performClick()

        compose.onNodeWithText("Report sent.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Saved as location not verified.")
            .performScrollTo().assertIsDisplayed()
        assertNull(sent.single().location)
    }

    @Test
    fun offlineSubmissionShowsWaitingForSignalBanner() {
        show(onSend = { throw IOException("offline") })

        compose.onNodeWithText("Bus has arrived").performScrollTo().performClick()
        compose.onNodeWithText("Send report").performScrollTo().performClick()

        compose.onNodeWithText("Waiting for signal").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun tooFarOffersOnlyRetryAndCancelWithoutStopListBypass() {
        show(onSend = { throw ApiException("TOO_FAR", "Too far") })

        compose.onNodeWithText("Bus has arrived").performScrollTo().performClick()
        compose.onNodeWithText("Send report").performScrollTo().performClick()

        compose.onNodeWithText("Move closer to retry, or cancel", substring = true)
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Retry location").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Cancel").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Submit using stop list").assertDoesNotExist()
    }

    @Test
    fun routeSwitcherAllowsChangingCorridorDirectionOnReportScreen() {
        val reverse = Route("r2", "BO", "Baybay to Ormoc", "Baybay", "Ormoc")
        var switchedTo: Route? = null
        val vm = ReportViewModel(
            transit = transit,
            location = object : LocationSource {
                override suspend fun current() =
                    LocationResult.Fix(ReportLocation(11.0, 124.6, 15.0))
            },
            send = {}
        )
        vm.open(route, stops, fares)
        compose.setContent {
            val state by vm.state.collectAsState()
            ReportScreen(
                state = state,
                access = ReportAccess.ALLOWED,
                actions = vm,
                onOpenAccount = {},
                onDone = {},
                routes = listOf(route, reverse),
                onChangeRoute = { switchedTo = it },
                requestPermissionOnSend = false
            )
        }

        compose.onNodeWithText("Change").performClick()
        compose.onNodeWithText("Baybay to Ormoc").performClick()

        assertEquals(reverse, switchedTo)
    }

    @Test
    fun reportingUnavailableInDemoModeShowsNoticeAndBlocksForm() {
        var backedOut = false
        val vm = ReportViewModel(
            transit = transit,
            location = object : LocationSource {
                override suspend fun current() =
                    LocationResult.Fix(ReportLocation(11.0, 124.6, 15.0))
            },
            send = {}
        )
        vm.open(route, stops, fares)
        compose.setContent {
            val state by vm.state.collectAsState()
            ReportScreen(
                state = state,
                access = ReportAccess.ALLOWED,
                actions = vm,
                onOpenAccount = {},
                onDone = { backedOut = true },
                reportingUnavailable = true,
                requestPermissionOnSend = false
            )
        }

        compose.onNodeWithText("Adding reports is currently unavailable").assertIsDisplayed()
        compose.onNodeWithText("Send report").assertDoesNotExist()
        compose.onNodeWithText("Back to route").performClick()
        assertEquals(true, backedOut)
    }
}
