package com.dasaka.sentri

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.data.TransitRepository
import com.dasaka.sentri.ui.browse.BrowseScreen
import com.dasaka.sentri.ui.browse.BrowseViewModel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Uses fake data, so it never touches the live API. */
@RunWith(AndroidJUnit4::class)
class BrowseScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun tappingARouteShowsItsStops() {
        val viewModel = BrowseViewModel(object : TransitRepository {
            override suspend fun routes() = listOf(Route("r1", "C", "Test route", "A", "B"))
            override suspend fun stops(routeUuid: String) = listOf(Stop("s1", "Test stop", 1))
        })
        compose.setContent {
            val state by viewModel.state.collectAsState()
            BrowseScreen(
                state = state,
                onOpenRoute = viewModel::openRoute,
                onBack = viewModel::closeRoute,
                onRetryRoutes = viewModel::loadRoutes,
                onRetryStops = viewModel::retryStops
            )
        }

        compose.onNodeWithText("Test route").performClick()

        compose.onNodeWithText("Test stop").assertIsDisplayed()
    }
}
