package com.dasaka.sentri

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.Favorite
import com.dasaka.sentri.data.FavoriteTarget
import com.dasaka.sentri.data.IdTokenResult
import com.dasaka.sentri.data.IdTokenSource
import com.dasaka.sentri.data.LiveEntry
import com.dasaka.sentri.data.LiveValue
import com.dasaka.sentri.data.Profile
import com.dasaka.sentri.data.ResponseKind
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.ui.account.Account
import com.dasaka.sentri.ui.account.AccountActions
import com.dasaka.sentri.ui.account.AccountScreen
import com.dasaka.sentri.ui.account.PRIVACY_NOTICE_VERSION
import com.dasaka.sentri.ui.account.ReportAccess
import com.dasaka.sentri.ui.account.Reporting
import com.dasaka.sentri.ui.browse.BrowseActions
import com.dasaka.sentri.ui.browse.BrowseScreen
import com.dasaka.sentri.ui.browse.BrowseState
import com.dasaka.sentri.ui.browse.Loadable
import com.dasaka.sentri.ui.browse.RouteDetail
import com.dasaka.sentri.ui.favorites.FavoritesScreen
import com.dasaka.sentri.ui.theme.AppLocale
import com.dasaka.sentri.ui.theme.LocalizedApp
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Saved favorites, Flag response, half-window Still true? prompt, offline banner and en/fil/ceb UI switching. */
@RunWith(AndroidJUnit4::class)
class FavoritesAndLocaleScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val route = Route("r1", "OB", "Ormoc to Baybay", "Ormoc", "Baybay")

    private val noBrowseActions = object : BrowseActions {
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

    private val noAccountActions = object : AccountActions {
        override fun start(source: IdTokenSource) {}
        override fun signIn(source: IdTokenSource) {}
        override fun signOut(source: IdTokenSource) {}
        override fun acceptNotice(source: IdTokenSource) {}
        override fun deleteAccount(source: IdTokenSource) {}
        override fun respond(source: IdTokenSource, reportUuid: String, kind: ResponseKind) {}
    }

    private val unusedSource = object : IdTokenSource {
        override suspend fun get(silent: Boolean) = IdTokenResult.Cancelled
        override suspend fun clear() {}
    }

    @Test
    fun favoritesScreenShowsSavedRoutesAndStopsAndAllowsRemoval() {
        val removed = mutableListOf<String>()
        var opened: Route? = null
        val signedIn = Account.SignedIn(
            Profile("Rider", "contributor", "active", null, null, PRIVACY_NOTICE_VERSION, false)
        )
        compose.setContent {
            FavoritesScreen(
                account = signedIn,
                favorites = Loadable.Loaded(
                    listOf(
                        Favorite("f1", FavoriteTarget.ROUTE, "r1", null),
                        Favorite("f2", FavoriteTarget.STOP, null, "s1")
                    )
                ),
                error = null,
                routes = listOf(route),
                stopNames = mapOf("s1" to "VSU Main Gate"),
                onOpenRoute = { opened = it },
                onRemove = { removed += it },
                onRetry = {},
                onOpenAccount = {}
            )
        }

        compose.onNodeWithText("Ormoc to Baybay").performClick()
        assertEquals(route, opened)

        compose.onNodeWithContentDescription("Remove VSU Main Gate from saved").performClick()
        assertEquals(listOf("f2"), removed)
    }

    @Test
    fun liveCardShowsEqualResponseButtonsAndTopRightFlagAction() {
        val responses = mutableListOf<Pair<String, ResponseKind>>()
        val agedArrival = LiveEntry("l1", LiveValue.DELAYED, null, "Ordinary", false, false, 960, "rep-1")
        compose.setContent {
            RouteDetail(
                route = route,
                state = BrowseState(live = Loadable.Loaded(listOf(agedArrival))),
                actions = noBrowseActions,
                clock = { LocalDateTime.of(2026, 12, 14, 9, 0) },
                livePollMillis = Long.MAX_VALUE,
                reporting = Reporting(ReportAccess.ALLOWED, emptyMap()) { id, kind ->
                    responses += id to kind
                }
            )
        }

        compose.onNodeWithText("Still true").assertIsDisplayed()
        compose.onNodeWithText("Wrong").assertIsDisplayed()
        compose.onNodeWithText("Still true?").assertDoesNotExist()
        compose.onNodeWithContentDescription("Flag: Bus is delayed").performClick()

        assertEquals(listOf("rep-1" to ResponseKind.FLAG), responses)
    }

    @Test
    fun offlineBannerAppearsWhenServingCachedRoutes() {
        compose.setContent {
            BrowseScreen(
                state = BrowseState(
                    routes = Loadable.Loaded(listOf(route)),
                    offlineUpdatedAtMillis = 1_000_000L
                ),
                actions = noBrowseActions,
                nowMillis = { 1_180_000L }
            )
        }

        compose.onNodeWithText("Offline — last updated 3 min ago").assertIsDisplayed()
        compose.onAllNodesWithText("Saved").assertCountEquals(0)
    }

    @Test
    fun switchingLocaleChangesLabelsAcrossEnglishFilipinoAndBisaya() {
        var locale by mutableStateOf(AppLocale.EN)
        var theme by mutableStateOf(com.dasaka.sentri.ui.theme.ThemeMode.SYSTEM)
        compose.setContent {
            LocalizedApp(locale) {
                AccountScreen(
                    state = Account.SignedOut(),
                    actions = noAccountActions,
                    source = unusedSource,
                    locale = locale,
                    onChooseLocale = { locale = it },
                    themeMode = theme,
                    onChooseTheme = { theme = it }
                )
            }
        }

        compose.onNodeWithText("Sign in with Google").assertIsDisplayed()
        compose.onNodeWithText("Light").performClick()
        assertEquals(com.dasaka.sentri.ui.theme.ThemeMode.LIGHT, theme)

        compose.onNodeWithText("Filipino").performClick()
        compose.onNodeWithText("Mag-sign in gamit ang Google").assertIsDisplayed()
        compose.onNodeWithText("Madilim").performClick()
        assertEquals(com.dasaka.sentri.ui.theme.ThemeMode.DARK, theme)

        compose.onNodeWithText("Bisaya").performClick()
        compose.onNodeWithText("Pag-sign in gamit ang Google").assertIsDisplayed()
    }

    @Test
    fun tappingASavedStopOpensItsParentRoute() {
        var opened: Route? = null
        val savedStop = Favorite("f-stop", FavoriteTarget.STOP, null, "s2")
        val signedIn = Account.SignedIn(
            Profile("Rider", "contributor", "active", null, null, PRIVACY_NOTICE_VERSION, false)
        )
        compose.setContent {
            FavoritesScreen(
                account = signedIn,
                favorites = Loadable.Loaded(listOf(savedStop)),
                error = null,
                routes = listOf(route),
                stopNames = mapOf("s2" to "VSU Main Gate"),
                stopRoutes = mapOf("s2" to route),
                onOpenRoute = { opened = it },
                onRemove = {},
                onRetry = {},
                onOpenAccount = {}
            )
        }

        compose.onNodeWithText("VSU Main Gate").performClick()
        assertEquals(route, opened)
    }

    @Test
    fun emptyFavoritesScreenExplainsHowToSaveRoutesAndStops() {
        val signedIn = Account.SignedIn(
            Profile("Rider", "contributor", "active", null, null, PRIVACY_NOTICE_VERSION, false)
        )
        compose.setContent {
            FavoritesScreen(
                account = signedIn,
                favorites = Loadable.Loaded(emptyList()),
                error = null,
                routes = listOf(route),
                stopNames = emptyMap(),
                onOpenRoute = {},
                onRemove = {},
                onRetry = {},
                onOpenAccount = {}
            )
        }

        compose.onNodeWithText("No saved routes or stops yet").assertIsDisplayed()
        compose.onNodeWithText("Tap the star icon", substring = true).assertIsDisplayed()
    }
}
