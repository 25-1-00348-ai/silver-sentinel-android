package com.dasaka.sentri

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.then
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.Departure
import com.dasaka.sentri.data.Fare
import com.dasaka.sentri.data.LiveEntry
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.data.TransitRepository
import com.dasaka.sentri.ui.browse.ALIGHTING_TAG
import com.dasaka.sentri.ui.browse.BOARDING_TAG
import com.dasaka.sentri.ui.browse.BrowseScreen
import com.dasaka.sentri.ui.browse.BrowseViewModel
import com.dasaka.sentri.ui.browse.ROUTE_DETAIL_TAG
import java.time.LocalTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The journey inside a forced small and large layout size. This imitates the screen size only;
 * it does not replace testing on a device or emulator of that size.
 */
@RunWith(AndroidJUnit4::class)
class ScreenSizeTest {
    @get:Rule
    val compose = createComposeRule()

    private object FakeRepository : TransitRepository {
        override suspend fun routes(query: String) =
            listOf(Route("r1", "C", "Test route", "A", "B"))

        override suspend fun stops(routeUuid: String) =
            (1..12).map { Stop("s$it", "Stop $it", it) }

        override suspend fun departures(routeUuid: String, dayType: DayType) =
            (6..18).map { Departure("d$it", null, null, LocalTime.of(it, 0)) }

        override suspend fun fares(routeUuid: String) =
            listOf(Fare("f1", "s1", "s2", "Ordinary", "25.00", "20.00"))

        override suspend fun live(routeUuid: String) = emptyList<LiveEntry>()
    }

    private fun fareIsReachableAt(size: DpSize) {
        val viewModel = BrowseViewModel(FakeRepository)
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(size)) {
                val state by viewModel.state.collectAsState()
                BrowseScreen(state, viewModel)
            }
        }
        compose.onNodeWithText("Test route").performClick()

        compose.onNodeWithText("Fare").performClick()
        compose.onNodeWithTag(ROUTE_DETAIL_TAG)
            .performScrollToNode(hasText("Get off at: choose a stop"))
        compose.onNodeWithTag(BOARDING_TAG).performClick()
        compose.onNodeWithTag("$BOARDING_TAG-s1").performClick()
        compose.onNodeWithTag(ALIGHTING_TAG).performClick()
        compose.onNodeWithTag("$ALIGHTING_TAG-s2").performClick()

        compose.onNodeWithTag(ROUTE_DETAIL_TAG)
            .performScrollToNode(hasText("Listed fare. It does not include rider reports."))
        compose.onNodeWithText("Regular: ₱25.00", useUnmergedTree = true).assertIsDisplayed()
    }

    /** Beside the button the label wrapped onto two lines and was cut off. */
    @Test
    fun theSearchLabelStaysOnOneLineWithLargeText() {
        val viewModel = BrowseViewModel(FakeRepository)
        compose.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(360.dp, 640.dp)) then
                    DeviceConfigurationOverride.FontScale(2f)
            ) {
                val state by viewModel.state.collectAsState()
                BrowseScreen(state, viewModel)
            }
        }

        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("Search routes", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }

        assertEquals(1, layouts.single().lineCount)
    }

    @Test
    fun smallScreen() = fareIsReachableAt(DpSize(320.dp, 480.dp))

    @Test
    fun largeScreen() = fareIsReachableAt(DpSize(800.dp, 1280.dp))
}
