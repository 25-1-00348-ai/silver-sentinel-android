package com.dasaka.sentri

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dasaka.sentri.data.AndroidLocationSource
import com.dasaka.sentri.data.AppData
import com.dasaka.sentri.data.FavoriteTarget
import com.dasaka.sentri.data.GoogleIdTokenSource
import com.dasaka.sentri.data.IdTokenSource
import com.dasaka.sentri.data.ReportType
import com.dasaka.sentri.ui.account.Account
import com.dasaka.sentri.ui.account.AccountBusyAction
import com.dasaka.sentri.ui.account.AccountScreen
import com.dasaka.sentri.ui.account.AccountViewModel
import com.dasaka.sentri.ui.account.Reporting
import com.dasaka.sentri.ui.account.reportAccess
import com.dasaka.sentri.ui.browse.BrowseScreen
import com.dasaka.sentri.ui.browse.BrowseViewModel
import com.dasaka.sentri.ui.browse.Loadable
import com.dasaka.sentri.ui.favorites.FavoriteActions
import com.dasaka.sentri.ui.favorites.FavoritesScreen
import com.dasaka.sentri.ui.report.ReportScreen
import com.dasaka.sentri.ui.report.ReportViewModel
import com.dasaka.sentri.ui.theme.ActionLoadingOverlay
import com.dasaka.sentri.ui.theme.AppLocale
import com.dasaka.sentri.ui.theme.LocalizedApp
import com.dasaka.sentri.ui.theme.SentriTheme
import com.dasaka.sentri.ui.theme.SentriWelcomeGate
import com.dasaka.sentri.ui.theme.TextSizeOption
import com.dasaka.sentri.ui.theme.ThemeMode
import com.dasaka.sentri.ui.theme.isDark

class MainActivity : ComponentActivity() {
    private val transit by lazy { AppData.repository() }

    private val viewModel: BrowseViewModel by viewModels {
        viewModelFactory {
            initializer {
                BrowseViewModel(
                    repository = transit,
                    saved = createSavedStateHandle(),
                    cache = AppData.cache(applicationContext)
                )
            }
        }
    }

    private val accountViewModel: AccountViewModel by viewModels {
        viewModelFactory { initializer { AccountViewModel(AppData.accounts()) } }
    }

    private val reportViewModel: ReportViewModel by viewModels {
        viewModelFactory {
            initializer {
                ReportViewModel(
                    transit = transit,
                    location = AndroidLocationSource(applicationContext),
                    send = { draft ->
                        val source = idTokens
                            ?: error("IdTokenSource must be initialized in onCreate")
                        accountViewModel.submitReport(source, draft)
                    },
                    cache = AppData.cache(applicationContext)
                )
            }
        }
    }

    // Active token source: Google Credential Manager, or debug demo source when testing locally.
    private var idTokens: IdTokenSource? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val tokens = GoogleIdTokenSource(this, BuildConfig.GOOGLE_WEB_CLIENT_ID)
        val demoTokens = AppData.demoIdTokens()
        idTokens = tokens
        accountViewModel.start(tokens)
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedLocale = AppLocale.fromCode(prefs.getString(KEY_LOCALE, null))
        val savedTheme = ThemeMode.fromPref(prefs.getString(KEY_THEME, null))
        val savedTextSize = TextSizeOption.fromPref(prefs.getString(KEY_TEXT_SIZE, null))
        val savedHighContrast = prefs.getBoolean(KEY_HIGH_CONTRAST, false)
        setContent {
            var locale by rememberSaveable { mutableStateOf(savedLocale) }
            var themeMode by rememberSaveable { mutableStateOf(savedTheme) }
            var textSize by rememberSaveable { mutableStateOf(savedTextSize) }
            var highContrast by rememberSaveable { mutableStateOf(savedHighContrast) }
            var showWelcome by rememberSaveable { mutableStateOf(true) }
            var welcomeSkipIntro by rememberSaveable { mutableStateOf(false) }
            var wasSignedIn by rememberSaveable { mutableStateOf(false) }
            var homeResetKey by rememberSaveable { mutableIntStateOf(0) }
            var usingDemoAccount by rememberSaveable { mutableStateOf(false) }
            val activeTokens: IdTokenSource =
                if (usingDemoAccount && demoTokens != null) demoTokens else tokens
            idTokens = activeTokens
            val darkTheme = themeMode.isDark()
            val state by viewModel.state.collectAsState()
            val account by accountViewModel.state.collectAsState()
            val responses by accountViewModel.responses.collectAsState()
            val favorites by accountViewModel.favorites.collectAsState()
            val favoriteError by accountViewModel.favoriteError.collectAsState()
            val reportState by reportViewModel.state.collectAsState()
            val usingDemoData by AppData.usingDemoData().collectAsState()

            // Reset demo flag when signed out, and return to the Start Riding screen + Home tab.
            LaunchedEffect(account) {
                when (val current = account) {
                    is Account.SignedIn -> {
                        wasSignedIn = true
                        if (!prefs.contains(KEY_LOCALE)) {
                            locale = AppLocale.fromCode(current.profile.locale)
                        }
                    }
                    is Account.SignedOut -> {
                        usingDemoAccount = false
                        if (wasSignedIn) {
                            wasSignedIn = false
                            reportViewModel.close()
                            viewModel.closeRoute()
                            homeResetKey++
                            welcomeSkipIntro = true
                            showWelcome = true
                        }
                    }
                    else -> Unit
                }
            }

            // Match system bar icons to the midnight-teal dark canvas or deep-teal light canvas.
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            val chooseLocale: (AppLocale) -> Unit = { chosen ->
                locale = chosen
                prefs.edit { putString(KEY_LOCALE, chosen.apiValue) }
                accountViewModel.updateLocale(activeTokens, chosen.apiValue)
            }

            val chooseTheme: (ThemeMode) -> Unit = { chosen ->
                themeMode = chosen
                prefs.edit { putString(KEY_THEME, chosen.prefValue) }
            }

            val chooseTextSize: (TextSizeOption) -> Unit = { chosen ->
                textSize = chosen
                prefs.edit { putString(KEY_TEXT_SIZE, chosen.prefValue) }
            }

            val toggleHighContrast: (Boolean) -> Unit = { enabled ->
                highContrast = enabled
                prefs.edit { putBoolean(KEY_HIGH_CONTRAST, enabled) }
            }

            val loadedRoutes = (state.routes as? Loadable.Loaded)?.items.orEmpty()
            LaunchedEffect(loadedRoutes) {
                if (loadedRoutes.isNotEmpty()) {
                    viewModel.loadRouteSummaries()
                }
            }

            val favoriteItems = (favorites as? Loadable.Loaded)?.items.orEmpty()
            LaunchedEffect(favoriteItems, loadedRoutes) {
                val savedStopIds = favoriteItems
                    .filter { it.targetType == FavoriteTarget.STOP }
                    .mapNotNull { it.stopUuid }
                    .toSet()
                if (savedStopIds.isNotEmpty()) {
                    viewModel.resolveStopFavorites(savedStopIds)
                }
            }
            val canFavorite = account is Account.SignedIn &&
                !(account as Account.SignedIn).profile.suspended &&
                !(account as Account.SignedIn).profile.deletionRequested
            val favoriteActions = FavoriteActions(
                signedIn = canFavorite,
                items = favoriteItems,
                onToggleRoute = { routeUuid ->
                    accountViewModel.toggleFavorite(activeTokens, FavoriteTarget.ROUTE, routeUuid)
                },
                onToggleStop = { stopUuid ->
                    accountViewModel.toggleFavorite(activeTokens, FavoriteTarget.STOP, stopUuid)
                }
            )

            LocalizedApp(locale) {
                SentriTheme(
                    darkTheme = darkTheme,
                    highContrast = highContrast,
                    textSize = textSize
                ) {
                    Box(Modifier.fillMaxSize()) {
                        BrowseScreen(
                            state = state,
                            actions = viewModel,
                            demoData = usingDemoData,
                            account = {
                                AccountScreen(
                                    state = account,
                                    actions = accountViewModel,
                                    source = activeTokens,
                                    locale = locale,
                                    onChooseLocale = chooseLocale,
                                    themeMode = themeMode,
                                    onChooseTheme = chooseTheme,
                                    textSize = textSize,
                                    onChooseTextSize = chooseTextSize,
                                    highContrast = highContrast,
                                    onToggleHighContrast = toggleHighContrast,
                                    onDemoSignIn = demoTokens?.let { demo ->
                                        {
                                            usingDemoAccount = true
                                            idTokens = demo
                                            accountViewModel.signIn(demo)
                                        }
                                    }
                                )
                            },
                            reporting = Reporting(account.reportAccess(), responses) { id, kind ->
                                accountViewModel.respond(activeTokens, id, kind)
                            },
                            saved = { onOpenAccount ->
                                FavoritesScreen(
                                    account = account,
                                    favorites = favorites,
                                    error = favoriteError,
                                    routes = loadedRoutes,
                                    stopNames = state.knownStopNames,
                                    stopRoutes = state.knownStopRoutes,
                                    routeSummaries = state.routeSummaries,
                                    onOpenRoute = { route -> viewModel.openRoute(route) },
                                    onRemove = { uuid ->
                                        accountViewModel.removeFavorite(activeTokens, uuid)
                                    },
                                    onRetry = { accountViewModel.loadFavorites(activeTokens) },
                                    onOpenAccount = onOpenAccount
                                )
                            },
                            favorites = favoriteActions,
                            report = { onOpenAccount, onDone ->
                                ReportScreen(
                                    state = reportState,
                                    access = account.reportAccess(),
                                    actions = reportViewModel,
                                    onOpenAccount = onOpenAccount,
                                    onDone = onDone,
                                    routes = loadedRoutes,
                                    reportingUnavailable = usingDemoData,
                                    onChangeRoute = { chosen ->
                                        viewModel.openRoute(chosen)
                                        reportViewModel.open(
                                            route = chosen,
                                            stops = emptyList(),
                                            fares = emptyList(),
                                            initialType = reportState.type
                                        )
                                    }
                                )
                            },
                            reportOpen = reportState.route != null,
                            onOpenReport = {
                                val selected = state.selected ?: return@BrowseScreen
                                reportViewModel.open(
                                    route = selected,
                                    stops = (state.stops as? Loadable.Loaded)?.items.orEmpty(),
                                    fares = (state.fares as? Loadable.Loaded)?.items.orEmpty()
                                )
                            },
                            onOpenFareReport = { origin, destination ->
                                val selected = state.selected ?: return@BrowseScreen
                                reportViewModel.open(
                                    route = selected,
                                    stops = (state.stops as? Loadable.Loaded)?.items.orEmpty(),
                                    fares = (state.fares as? Loadable.Loaded)?.items.orEmpty(),
                                    initialType = ReportType.FARE,
                                    initialOrigin = origin,
                                    initialDestination = destination
                                )
                            },
                            onCloseReport = {
                                reportViewModel.close()
                                viewModel.refreshLive()
                                viewModel.loadRouteSummaries()
                            },
                            homeResetKey = homeResetKey
                        )

                        SentriWelcomeGate(
                            visible = showWelcome,
                            account = account,
                            onGoogleSignIn = {
                                usingDemoAccount = false
                                idTokens = tokens
                                accountViewModel.signIn(tokens)
                            },
                            onContinueGuest = { showWelcome = false },
                            onDemoSignIn = demoTokens?.let { demo ->
                                {
                                    usingDemoAccount = true
                                    idTokens = demo
                                    accountViewModel.signIn(demo)
                                }
                            },
                            onAcceptNotice = { accountViewModel.acceptNotice(activeTokens) },
                            demoData = usingDemoData,
                            onDismiss = { showWelcome = false },
                            skipIntro = welcomeSkipIntro
                        )

                        val loadingMessage = when (val current = account) {
                            Account.SigningIn -> stringResource(R.string.account_signing_in)
                            Account.SigningOut -> stringResource(R.string.account_signing_out)
                            is Account.SignedIn -> if (current.busy) {
                                when (current.busyAction) {
                                    AccountBusyAction.DELETING_ACCOUNT ->
                                        stringResource(R.string.account_deleting)
                                    else -> stringResource(R.string.loading)
                                }
                            } else null
                            else -> null
                        }
                        ActionLoadingOverlay(
                            visible = loadingMessage != null,
                            message = loadingMessage.orEmpty()
                        )
                    }
                }
            }
        }
    }

    private companion object {
        const val PREFS_NAME = "sentri_ui_prefs"
        const val KEY_LOCALE = "locale"
        const val KEY_THEME = "theme"
        const val KEY_TEXT_SIZE = "text_size"
        const val KEY_HIGH_CONTRAST = "high_contrast"
    }
}
