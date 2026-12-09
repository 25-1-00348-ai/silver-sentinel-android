package com.dasaka.sentri

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.Departure
import com.dasaka.sentri.data.Fare
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.data.TransitRepository
import com.dasaka.sentri.ui.browse.ALIGHTING_TAG
import com.dasaka.sentri.ui.browse.BOARDING_TAG
import com.dasaka.sentri.ui.browse.BrowseScreen
import com.dasaka.sentri.ui.browse.BrowseViewModel
import com.dasaka.sentri.ui.browse.ROUTE_DETAIL_TAG
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Uses fake data, so it never touches the live API. */
@RunWith(AndroidJUnit4::class)
class BrowseScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private object FakeRepository : TransitRepository {
        private val route = Route("r1", "C", "Test route", "A", "B")

        override suspend fun routes(query: String) =
            if (route.name.contains(query, ignoreCase = true)) listOf(route) else emptyList()

        override suspend fun stops(routeUuid: String) =
            listOf(Stop("s1", "Start stop", 1), Stop("s2", "End stop", 2))

        override suspend fun departures(routeUuid: String, dayType: DayType) =
            listOf(Departure("d1", null, null, LocalTime.of(6, 0)))

        override suspend fun fares(routeUuid: String) =
            listOf(Fare("f1", "s1", "s2", "Ordinary", "25.00", "20.00"))
    }

    private fun show() {
        val viewModel = BrowseViewModel(FakeRepository)
        compose.setContent {
            val state by viewModel.state.collectAsState()
            BrowseScreen(state, viewModel)
        }
    }

    private fun scrollTo(text: String) {
        compose.onNodeWithTag(ROUTE_DETAIL_TAG).performScrollToNode(hasText(text))
    }

    private fun choose(picker: String, stopUuid: String) {
        compose.onNodeWithTag(picker).performClick()
        compose.onNodeWithTag("$picker-$stopUuid").performClick()
    }

    @Test
    fun searchingARouteLeadsToItsDeparturesAndFare() {
        show()

        compose.onNodeWithText("Search routes").performTextInput("test")
        compose.onNodeWithText("Search").performClick()
        compose.onNodeWithText("Test route").performClick()

        scrollTo("6:00 AM")
        compose.onNodeWithText("6:00 AM").assertIsDisplayed()

        compose.onNodeWithText("Fare").performClick()
        scrollTo("Get off at: choose a stop")
        choose(BOARDING_TAG, "s1")
        choose(ALIGHTING_TAG, "s2")

        scrollTo("Listed fare. It does not include rider reports.")
        compose.onNodeWithText("Regular: ₱25.00", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Student, senior or PWD: ₱20.00", useUnmergedTree = true)
            .assertIsDisplayed()
    }

    @Test
    fun aSearchWithNoMatchCanBeCleared() {
        show()

        compose.onNodeWithText("Search routes").performTextInput("nowhere")
        compose.onNodeWithText("Search").performClick()
        compose.onNodeWithText("No routes match “nowhere”.").assertIsDisplayed()

        compose.onNodeWithText("Clear search").performClick()

        compose.onNodeWithText("Test route").assertIsDisplayed()
    }

    private fun showWithDemoNoticeAt(now: LocalDateTime) {
        val viewModel = BrowseViewModel(FakeRepository, today = { now.dayOfWeek })
        compose.setContent {
            val state by viewModel.state.collectAsState()
            BrowseScreen(state, viewModel, demoData = true, clock = { now })
        }
    }

    @Test
    fun theNextScheduledDepartureIsShownForToday() {
        // A Monday, before the 6:00 departure.
        showWithDemoNoticeAt(LocalDateTime.of(2026, 12, 7, 5, 30))
        compose.onNodeWithText("Test route").performClick()

        compose.onNodeWithText("Next scheduled: 6:00 AM").assertIsDisplayed()

        compose.onNodeWithText("Saturday").performClick()
        compose.onNodeWithText("Next scheduled: 6:00 AM").assertDoesNotExist()
    }

    @Test
    fun theDemoNoticeStaysOnEveryPage() {
        showWithDemoNoticeAt(LocalDateTime.of(2026, 12, 7, 5, 30))
        val notice = "Demo data. Not real times or fares."
        compose.onNodeWithText(notice).assertIsDisplayed()

        compose.onNodeWithText("About").performClick()
        compose.onNodeWithText("What Sentri does").assertIsDisplayed()
        compose.onNodeWithText(notice).assertIsDisplayed()

        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithText("Test route").performClick()
        compose.onNodeWithText(notice).assertIsDisplayed()
    }

    @Test
    fun choosingTheSameStopTwiceAsksForAnother() {
        show()
        compose.onNodeWithText("Test route").performClick()
        compose.onNodeWithText("Fare").performClick()
        scrollTo("Get off at: choose a stop")

        choose(BOARDING_TAG, "s1")
        choose(ALIGHTING_TAG, "s1")

        scrollTo("Choose two different stops.")
        compose.onNodeWithText("Choose two different stops.").assertIsDisplayed()
    }
}
