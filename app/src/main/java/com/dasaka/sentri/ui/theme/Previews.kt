package com.dasaka.sentri.ui.theme

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.dasaka.sentri.data.BusType
import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.Departure
import com.dasaka.sentri.data.Favorite
import com.dasaka.sentri.data.FavoriteTarget
import com.dasaka.sentri.data.IdTokenResult
import com.dasaka.sentri.data.IdTokenSource
import com.dasaka.sentri.data.LiveEntry
import com.dasaka.sentri.data.LiveValue
import com.dasaka.sentri.data.Profile
import com.dasaka.sentri.data.ReportType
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
import com.dasaka.sentri.ui.browse.RouteSummary
import com.dasaka.sentri.ui.favorites.FavoriteActions
import com.dasaka.sentri.ui.favorites.FavoritesScreen
import com.dasaka.sentri.ui.report.ReportActions
import com.dasaka.sentri.ui.report.ReportScreen
import com.dasaka.sentri.ui.report.ReportState
import java.time.LocalDateTime
import java.time.LocalTime

private val PREVIEW_ROUTES = listOf(
    Route("r-ob", "OB", "Ormoc to Baybay", "Ormoc", "Baybay"),
    Route("r-bo", "BO", "Baybay to Ormoc", "Baybay", "Ormoc")
)

private val PREVIEW_STOPS = listOf(
    Stop("s1", "Ormoc Terminal", 1),
    Stop("s2", "Albuera", 2),
    Stop("s3", "VSU Main Gate", 3),
    Stop("s4", "Baybay Terminal", 4)
)

private val PREVIEW_BUS_TYPES = listOf(
    BusType("bt1", "Ordinary"),
    BusType("bt2", "Air-conditioned")
)

private val PREVIEW_BROWSE_ACTIONS = object : BrowseActions {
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

private val PREVIEW_REPORT_ACTIONS = object : ReportActions {
    override fun open(
        route: Route,
        stops: List<Stop>,
        fares: List<com.dasaka.sentri.data.Fare>,
        initialType: ReportType,
        initialOrigin: Stop?,
        initialDestination: Stop?
    ) {}
    override fun close() {}
    override fun loadBusTypes() {}
    override fun chooseBusType(busType: BusType) {}
    override fun chooseType(type: ReportType) {}
    override fun chooseStop(stop: Stop) {}
    override fun chooseArrival(value: LiveValue) {}
    override fun chooseOccupancy(value: LiveValue) {}
    override fun chooseFareOrigin(stop: Stop) {}
    override fun chooseFareDestination(stop: Stop) {}
    override fun chooseFareClass(fareClass: com.dasaka.sentri.data.FareClass) {}
    override fun chooseFarePesos(pesos: Int) {}
    override fun adjustFarePesos(delta: Int) {}
    override fun submit(useLocation: Boolean) {}
    override fun retryQueued() {}
    override fun resetForAnother() {}
}

private val PREVIEW_ACCOUNT_ACTIONS = object : AccountActions {
    override fun start(source: IdTokenSource) {}
    override fun signIn(source: IdTokenSource) {}
    override fun signOut(source: IdTokenSource) {}
    override fun acceptNotice(source: IdTokenSource) {}
    override fun deleteAccount(source: IdTokenSource) {}
    override fun respond(source: IdTokenSource, reportUuid: String, kind: ResponseKind) {}
}

private val PREVIEW_TOKEN_SOURCE = object : IdTokenSource {
    override suspend fun get(silent: Boolean) = IdTokenResult.Cancelled
    override suspend fun clear() {}
}

@Preview(name = "Opening Bus Animation (Dark)", showSystemUi = true)
@Composable
fun OpeningBusAnimationPreview() {
    SentriTheme(darkTheme = true) {
        SentriWelcomeGate(
            visible = true,
            account = Account.SignedOut(),
            onGoogleSignIn = {},
            onContinueGuest = {},
            onDemoSignIn = {},
            onDismiss = {},
            skipIntro = false
        )
    }
}

@Preview(name = "Welcome Launch (Dark)", showSystemUi = true)
@Composable
fun WelcomeGatePreview() {
    SentriTheme(darkTheme = true) {
        SentriWelcomeGate(
            visible = true,
            account = Account.SignedOut(),
            onGoogleSignIn = {},
            onContinueGuest = {},
            onDemoSignIn = {},
            onDismiss = {},
            skipIntro = true
        )
    }
}

@Preview(name = "Home (Midnight Teal Default)", showSystemUi = true)
@Composable
fun HomeScreenPreview() {
    SentriTheme(darkTheme = true) {
        BrowseScreen(
            state = BrowseState(
                routes = Loadable.Loaded(PREVIEW_ROUTES),
                routeSummaries = mapOf(
                    "r-ob" to RouteSummary(
                        departures = listOf(Departure("d1", "s1", "Ordinary", LocalTime.of(9, 45))),
                        startingFare = "25.00",
                        latestLive = LiveEntry("l1", LiveValue.SEATS_AVAILABLE, "s2", "Ordinary", true, false, 180)
                    )
                ),
                offlineUpdatedAtMillis = 1_000_000L
            ),
            actions = PREVIEW_BROWSE_ACTIONS,
            account = {},
            saved = {},
            clock = { LocalDateTime.of(2026, 12, 14, 9, 0) },
            nowMillis = { 1_180_000L }
        )
    }
}

@Preview(name = "Home (High Contrast Light)", showSystemUi = true)
@Composable
fun HomeScreenHighContrastPreview() {
    SentriTheme(darkTheme = false, highContrast = true, textSize = TextSizeOption.LARGE) {
        BrowseScreen(
            state = BrowseState(
                routes = Loadable.Loaded(PREVIEW_ROUTES),
                routeSummaries = mapOf(
                    "r-ob" to RouteSummary(
                        departures = listOf(Departure("d1", "s1", "Ordinary", LocalTime.of(9, 45))),
                        startingFare = "25.00",
                        latestLive = LiveEntry("l1", LiveValue.SEATS_AVAILABLE, "s2", "Ordinary", true, false, 180)
                    )
                )
            ),
            actions = PREVIEW_BROWSE_ACTIONS,
            account = {},
            saved = {},
            clock = { LocalDateTime.of(2026, 12, 14, 9, 0) }
        )
    }
}

@Preview(name = "Live Tab (Light)", showBackground = true)
@Preview(name = "Live Tab (Dark)", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun LiveDetailPreview() {
    SentriTheme {
        androidx.compose.material3.Surface(
            color = androidx.compose.material3.MaterialTheme.colorScheme.background
        ) {
            RouteDetail(
                route = PREVIEW_ROUTES.first(),
                state = BrowseState(
                    selected = PREVIEW_ROUTES.first(),
                    stops = Loadable.Loaded(PREVIEW_STOPS),
                    live = Loadable.Loaded(
                        listOf(
                            LiveEntry("l1", LiveValue.SEATS_AVAILABLE, "s2", "Ordinary", true, false, 180, "rep-1"),
                            LiveEntry("l2", LiveValue.DELAYED, "s1", "Air-conditioned", false, false, 960, "rep-2"),
                            LiveEntry("l3", LiveValue.FULL, "s3", null, true, true, 2_400)
                        )
                    )
                ),
                actions = PREVIEW_BROWSE_ACTIONS,
                clock = { LocalDateTime.of(2026, 12, 14, 9, 0) },
                livePollMillis = Long.MAX_VALUE,
                reporting = Reporting(ReportAccess.ALLOWED, emptyMap()) { _, _ -> },
                onReport = {},
                favorites = FavoriteActions(true, emptyList(), {}, {})
            )
        }
    }
}

@Preview(name = "Submit Report (Light)", showBackground = true)
@Preview(name = "Submit Report (Dark)", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun ReportScreenPreview() {
    SentriTheme {
        androidx.compose.material3.Surface(
            color = androidx.compose.material3.MaterialTheme.colorScheme.background
        ) {
            ReportScreen(
                state = ReportState(
                    route = PREVIEW_ROUTES.first(),
                    busTypes = Loadable.Loaded(PREVIEW_BUS_TYPES),
                    stops = PREVIEW_STOPS,
                    busType = PREVIEW_BUS_TYPES.first(),
                    type = ReportType.ARRIVAL,
                    stop = PREVIEW_STOPS[1],
                    arrivalValue = LiveValue.ARRIVED_NOW
                ),
                access = ReportAccess.ALLOWED,
                actions = PREVIEW_REPORT_ACTIONS,
                onOpenAccount = {},
                onDone = {},
                requestPermissionOnSend = false
            )
        }
    }
}

@Preview(name = "Saved Favorites (Light)", showBackground = true)
@Composable
fun FavoritesScreenPreview() {
    SentriTheme {
        androidx.compose.material3.Surface(
            color = androidx.compose.material3.MaterialTheme.colorScheme.background
        ) {
            FavoritesScreen(
                account = Account.SignedIn(
                    Profile("Maria", "contributor", "active", null, null, PRIVACY_NOTICE_VERSION, false)
                ),
                favorites = Loadable.Loaded(
                    listOf(
                        Favorite("f1", FavoriteTarget.ROUTE, "r-ob", null),
                        Favorite("f2", FavoriteTarget.STOP, null, "s3")
                    )
                ),
                error = null,
                routes = PREVIEW_ROUTES,
                stopNames = mapOf("s3" to "VSU Main Gate"),
                onOpenRoute = {},
                onRemove = {},
                onRetry = {},
                onOpenAccount = {}
            )
        }
    }
}

@Preview(name = "Account & Language (Light)", showBackground = true)
@Composable
fun AccountScreenPreview() {
    SentriTheme {
        androidx.compose.material3.Surface(
            color = androidx.compose.material3.MaterialTheme.colorScheme.background
        ) {
            AccountScreen(
                state = Account.SignedIn(
                    Profile("Maria", "contributor", "active", null, null, PRIVACY_NOTICE_VERSION, false)
                ),
                actions = PREVIEW_ACCOUNT_ACTIONS,
                source = PREVIEW_TOKEN_SOURCE,
                locale = AppLocale.EN,
                onChooseLocale = {},
                themeMode = ThemeMode.DARK,
                onChooseTheme = {}
            )
        }
    }
}
