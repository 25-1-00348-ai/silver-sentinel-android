package com.dasaka.sentri

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dasaka.sentri.data.LiveEntry
import com.dasaka.sentri.data.LiveValue
import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.ResponseKind
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.ui.browse.BrowseActions
import com.dasaka.sentri.ui.account.ReportAccess
import com.dasaka.sentri.ui.account.Reporting
import com.dasaka.sentri.ui.account.ResponseProblem
import com.dasaka.sentri.ui.account.ResponseStatus
import com.dasaka.sentri.ui.browse.BrowseState
import com.dasaka.sentri.ui.browse.Loadable
import com.dasaka.sentri.ui.browse.RouteDetail
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** "Still true" and "Wrong" on the Live tab, for each thing the rider can be told. */
@RunWith(AndroidJUnit4::class)
class ReportingTest {
    @get:Rule
    val compose = createComposeRule()

    private companion object {
        val ROUTE = Route("r1", "C", "Test route", "A", "B")

        /** Nothing in these tests loads data, so every action does nothing. */
        val NO_ACTIONS = object : BrowseActions {
            override fun changeQuery(query: String) {}
            override fun search() {}
            override fun clearSearch() {}
            override fun loadRoutes() {}
            override fun openRoute(route: Route) {}
            override fun closeRoute() {}
            override fun loadStops() {}
            override fun chooseDayType(dayType: DayType) {}
            override fun loadDepartures() {}
            override fun loadFares() {}
            override fun loadLive() {}
            override fun refreshLive() {}
            override fun chooseBoarding(stop: Stop) {}
            override fun chooseAlighting(stop: Stop) {}
            override fun swapFareDirection() {}
        }
    }

    private val calls = mutableListOf<Pair<String, ResponseKind>>()
    private val fresh = LiveEntry("l1", LiveValue.SEATS_AVAILABLE, null, null, true, false, 60, "r1")

    private fun show(
        access: ReportAccess,
        entry: LiveEntry = fresh,
        responses: Map<String, ResponseStatus> = emptyMap()
    ) {
        val reporting = Reporting(access, responses) { id, kind -> calls += id to kind }
        compose.setContent {
            RouteDetail(
                route = ROUTE,
                state = BrowseState(live = Loadable.Loaded(listOf(entry))),
                actions = NO_ACTIONS,
                clock = { LocalDateTime.of(2026, 12, 9, 9, 0) },
                livePollMillis = Long.MAX_VALUE,
                reporting = reporting
            )
        }
    }

    @Test
    fun anAllowedRiderCanSayStillTrueOrWrong() {
        show(ReportAccess.ALLOWED)

        compose.onNodeWithContentDescription("Still true: Seats available").performClick()
        compose.onNodeWithContentDescription("Wrong: Seats available").performClick()

        assertEquals(listOf("r1" to ResponseKind.CONFIRM, "r1" to ResponseKind.DISPUTE), calls)
    }

    @Test
    fun aGuestIsToldToSignIn() {
        show(ReportAccess.SIGN_IN)

        compose.onNodeWithText("Sign in from the Account tab", substring = true).assertIsDisplayed()
        compose.onAllNodesWithText("Still true").assertCountEquals(0)
    }

    @Test
    fun aRiderWhoHasNotAcceptedTheNoticeIsToldToAcceptIt() {
        show(ReportAccess.NOTICE)

        compose.onNodeWithText("Accept the privacy notice", substring = true).assertIsDisplayed()
        compose.onAllNodesWithText("Still true").assertCountEquals(0)
    }

    @Test
    fun aSuspendedOrCheckingAccountSeesNothing() {
        show(ReportAccess.NONE)

        compose.onNodeWithText("Seats available").assertIsDisplayed()
        compose.onAllNodesWithText("Still true").assertCountEquals(0)
        compose.onAllNodesWithText("Sign in from the Account tab", substring = true)
            .assertCountEquals(0)
    }

    @Test
    fun anEntryWithNoReportOrThatIsStaleCannotBeAnswered() {
        show(ReportAccess.ALLOWED, fresh.copy(reportUuid = null))
        compose.onAllNodesWithText("Still true").assertCountEquals(0)
    }

    @Test
    fun aStaleEntryCannotBeAnswered() {
        show(ReportAccess.ALLOWED, fresh.copy(stale = true))

        compose.onAllNodesWithText("Still true").assertCountEquals(0)
    }

    @Test
    fun whileSendingTheButtonsAreOff() {
        show(ReportAccess.ALLOWED, responses = mapOf("r1" to ResponseStatus.Sending))

        compose.onNodeWithContentDescription("Still true: Seats available").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Wrong: Seats available").assertIsNotEnabled()
    }

    @Test
    fun afterAnswerTheRiderSeesWhatTheySaidAndNoButtons() {
        show(ReportAccess.ALLOWED, responses = mapOf("r1" to ResponseStatus.Done(ResponseKind.DISPUTE)))

        compose.onNodeWithText("Thanks. You said this is wrong.").assertIsDisplayed()
        compose.onAllNodesWithText("Still true").assertCountEquals(0)
    }

    @Test
    fun aProblemThatCannotBeFixedHidesTheButtons() {
        show(
            ReportAccess.ALLOWED,
            responses = mapOf("r1" to ResponseStatus.Problem(ResponseProblem.OWN_REPORT))
        )

        compose.onNodeWithText("You sent this report", substring = true).assertIsDisplayed()
        compose.onAllNodesWithText("Still true").assertCountEquals(0)
    }

    @Test
    fun aProblemThatCanBeRetriedKeepsTheButtons() {
        show(
            ReportAccess.ALLOWED,
            responses = mapOf("r1" to ResponseStatus.Problem(ResponseProblem.OFFLINE))
        )

        compose.onNodeWithText("Cannot reach the server. Check your connection.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Still true: Seats available").performClick()
        assertEquals(listOf("r1" to ResponseKind.CONFIRM), calls)
    }
}
