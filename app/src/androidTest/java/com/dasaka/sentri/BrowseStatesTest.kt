package com.dasaka.sentri

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.Departure
import com.dasaka.sentri.data.Fare
import com.dasaka.sentri.data.LiveEntry
import com.dasaka.sentri.data.LiveValue
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.data.TransitRepository
import com.dasaka.sentri.ui.browse.ALIGHTING_TAG
import com.dasaka.sentri.ui.browse.BOARDING_TAG
import com.dasaka.sentri.ui.browse.BrowseScreen
import com.dasaka.sentri.ui.browse.BrowseViewModel
import com.dasaka.sentri.ui.browse.ROUTE_DETAIL_TAG
import java.io.IOException
import java.time.LocalTime
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Loading, empty, failed, retry and accessibility states, with fake data. */
@RunWith(AndroidJUnit4::class)
class BrowseStatesTest {
    @get:Rule
    val compose = createComposeRule()

    private class FakeRepository : TransitRepository {
        var routes: suspend () -> List<Route> = {
            listOf(Route("r1", "C", "Test route", "A", "B"))
        }
        var stops: suspend () -> List<Stop> = {
            listOf(Stop("s1", "Start stop", 1), Stop("s2", "End stop", 2))
        }
        var departures: () -> List<Departure> = {
            listOf(Departure("d1", null, null, LocalTime.of(6, 0)))
        }
        var fares: () -> List<Fare> = {
            listOf(Fare("f1", "s1", "s2", "Ordinary", "25.00", "20.00"))
        }
        var live: () -> List<LiveEntry> = { emptyList() }

        override suspend fun routes(query: String) = routes.invoke()
        override suspend fun stops(routeUuid: String) = stops.invoke()
        override suspend fun departures(routeUuid: String, dayType: DayType) = departures.invoke()
        override suspend fun fares(routeUuid: String) = fares.invoke()
        override suspend fun live(routeUuid: String) = live.invoke()
    }

    private val repository = FakeRepository()
    private val offline = "Cannot reach the server. Check your connection."

    private fun show(fontScale: Float = 1f) {
        val viewModel = BrowseViewModel(repository)
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                val state by viewModel.state.collectAsState()
                BrowseScreen(state, viewModel)
            }
        }
    }

    /** The route opens on the Live tab; most tests here are about the Times tab. */
    private fun openRoute() {
        compose.onNodeWithText("Test route").performClick()
        compose.onNodeWithText("Times").performClick()
    }

    private fun openTab(name: String) = compose.onNodeWithText(name).performClick()

    private fun scrollTo(text: String) {
        compose.onNodeWithTag(ROUTE_DETAIL_TAG).performScrollToNode(hasText(text))
    }

    private fun choose(picker: String, stopUuid: String) {
        compose.onNodeWithTag(picker).performClick()
        compose.onNodeWithTag("$picker-$stopUuid").performClick()
    }

    private fun chooseTrip() {
        openTab("Fare")
        scrollTo("Get off at: choose a stop")
        choose(BOARDING_TAG, "s1")
        choose(ALIGHTING_TAG, "s2")
    }

    private fun SemanticsNodeInteraction.assertTouchTarget() {
        val minimum = with(compose.density) { 48.dp.toPx() }
        val height = fetchSemanticsNode().touchBoundsInRoot.height
        // Allows for rounding to whole pixels.
        assertTrue("Touch height $height is under $minimum", height >= minimum - 1)
    }

    @Test
    fun loadingHasASpokenLabel() {
        repository.routes = { awaitCancellation() }
        show()

        compose.onNodeWithContentDescription("Loading").assertIsDisplayed()
    }

    @Test
    fun anEmptyRouteListOffersRetry() {
        repository.routes = { emptyList() }
        show()
        compose.onNodeWithText("No routes yet.").assertIsDisplayed()

        repository.routes = { listOf(Route("r1", "C", "Test route", "A", "B")) }
        compose.onNodeWithText("Try again").performClick()

        compose.onNodeWithText("Test route").assertIsDisplayed()
    }

    @Test
    fun aFailedRouteRequestCanBeRetried() {
        repository.routes = { throw IOException("offline") }
        show()
        compose.onNodeWithText(offline).assertIsDisplayed()

        repository.routes = { listOf(Route("r1", "C", "Test route", "A", "B")) }
        compose.onNodeWithText("Try again").performClick()

        compose.onNodeWithText("Test route").assertIsDisplayed()
    }

    private val noReports =
        "No rider reports right now. Check the listed times on the Times tab."

    @Test
    fun aRouteWithNoReportsSaysSoAndCanBeReloaded() {
        show()
        compose.onNodeWithText("Test route").performClick()
        compose.onNodeWithText(noReports).assertIsDisplayed()

        repository.live = {
            listOf(LiveEntry("l1", LiveValue.DELAYED, "s1", null, true, false, 30))
        }
        compose.onNodeWithText("Try again").performClick()

        compose.onNodeWithText("Bus is delayed").assertIsDisplayed()
    }

    @Test
    fun aFailedLiveRequestCanBeRetried() {
        repository.live = { throw IOException("offline") }
        show()
        compose.onNodeWithText("Test route").performClick()
        compose.onNodeWithText(offline).assertIsDisplayed()

        repository.live = { emptyList() }
        compose.onNodeWithText("Try again").performClick()

        compose.onNodeWithText(noReports).assertIsDisplayed()
    }

    @Test
    fun aFailedFareRequestCanBeRetried() {
        val working = repository.fares
        repository.fares = { throw IOException("offline") }
        show()
        openRoute()
        openTab("Fare")
        scrollTo(offline)

        repository.fares = working
        compose.onNodeWithText("Try again").performClick()
        chooseTrip()

        scrollTo("Listed fare. It does not include rider reports.")
        compose.onNodeWithText("Regular: ₱25.00", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun missingStopsDeparturesAndFaresAreExplained() {
        repository.departures = { emptyList() }
        repository.fares = { emptyList() }
        show()
        openRoute()

        scrollTo("No departure times listed for this day.")
        chooseTrip()
        scrollTo("No fare listed for this trip.")
        compose.onNodeWithText("No fare listed for this trip.").assertIsDisplayed()
    }

    @Test
    fun aRouteWithoutStopsSaysSo() {
        repository.stops = { emptyList() }
        show()
        openRoute()

        openTab("Stops")
        compose.onNodeWithText("No stops on this route yet.").assertIsDisplayed()
        openTab("Fare")
        scrollTo("Fares appear when the stops are loaded.")
    }

    private val noDepartures = "No departure times listed for this day."

    /** A departure tied to the first stop, which cannot be recognised without the stops. */
    private fun departFromFirstStop() {
        repository.departures = { listOf(Departure("d1", "s1", null, LocalTime.of(6, 0))) }
    }

    @Test
    fun departuresWaitForTheStops() {
        departFromFirstStop()
        repository.stops = { awaitCancellation() }
        show()
        openRoute()

        compose.onNodeWithContentDescription("Loading").assertIsDisplayed()
        compose.onNodeWithText(noDepartures).assertDoesNotExist()
    }

    @Test
    fun departuresAppearAfterFailedStopsAreRetried() {
        departFromFirstStop()
        val working = repository.stops
        repository.stops = { throw IOException("offline") }
        show()
        openRoute()
        scrollTo(offline)
        compose.onNodeWithText(noDepartures).assertDoesNotExist()

        repository.stops = working
        compose.onNodeWithText("Try again").performClick()

        scrollTo("6:00 AM")
        compose.onNodeWithText("6:00 AM").assertIsDisplayed()
    }

    @Test
    fun theFareIsReachableAtDoubleTextSize() {
        show(fontScale = 2f)
        openRoute()
        chooseTrip()

        scrollTo("Listed fare. It does not include rider reports.")
        scrollTo("Ordinary")
        compose.onNodeWithText("Regular: ₱25.00", useUnmergedTree = true).assertExists()
    }

    @Test
    fun controlsAreLargeEnoughAndSectionsAreHeadings() {
        show()
        compose.onNodeWithContentDescription("Search").assertTouchTarget()
        openRoute()
        compose.onNodeWithContentDescription("Back").assertTouchTarget()
        listOf("Live", "Times", "Fare", "Stops").forEach {
            compose.onNodeWithText(it).assertTouchTarget()
        }
        compose.onNodeWithText("Departures from A")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))

        scrollTo("Weekday")
        compose.onNodeWithText("Weekday").assertTouchTarget()
        openTab("Fare")
        scrollTo("Get off at: choose a stop")
        compose.onNodeWithTag(BOARDING_TAG).assertTouchTarget()
        compose.onNodeWithTag(ALIGHTING_TAG).assertTouchTarget()

        // The fare result sits in a live region, so a screen reader announces it.
        scrollTo("Choose where you get on and off to see the fare.")
        compose.onNode(
            hasText("Choose where you get on and off to see the fare.") and
                hasAnyAncestor(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)),
            useUnmergedTree = true
        ).assertExists()
    }
}
