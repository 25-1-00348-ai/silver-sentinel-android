package com.dasaka.sentri.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dasaka.sentri.R
import com.dasaka.sentri.data.LiveEntry
import com.dasaka.sentri.data.LiveValue
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.ui.about.AboutScreen
import com.dasaka.sentri.ui.account.Reporting
import com.dasaka.sentri.ui.favorites.FavoriteActions
import com.dasaka.sentri.ui.theme.SentriLogoBadge
import com.dasaka.sentri.ui.theme.SentriThemeDefaults
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Page { Home, Saved, Account, About }

/** The pilot area's clock, whatever the phone is set to. */
private fun manilaNow(): LocalDateTime = LocalDateTime.now(ZoneId.of("Asia/Manila"))

/**
 * Guest browsing. Home searches the routes; a route opens its live info, times, fare and stops.
 * [demoData] shows a compact notice that the information is invented.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    state: BrowseState,
    actions: BrowseActions,
    demoData: Boolean = false,
    clock: () -> LocalDateTime = ::manilaNow,
    livePollMillis: Long = LIVE_POLL_MILLIS,
    /** The Account page. Without it there is no Account tab. */
    account: (@Composable () -> Unit)? = null,
    /** "Still true", "Wrong", and "Flag" on live entries. Without it the live cards only show. */
    reporting: Reporting? = null,
    /** The Saved favorites page. Without it there is no Saved tab. */
    saved: (@Composable (onOpenAccount: () -> Unit) -> Unit)? = null,
    /** Bookmark toggles on the route top bar and stop rows. */
    favorites: FavoriteActions? = null,
    /** The Submit Report page when [reportOpen] is true. */
    report: (@Composable (onOpenAccount: () -> Unit, onDone: () -> Unit) -> Unit)? = null,
    reportOpen: Boolean = false,
    onOpenReport: (() -> Unit)? = null,
    onOpenFareReport: ((origin: Stop?, destination: Stop?) -> Unit)? = null,
    onCloseReport: (() -> Unit)? = null,
    nowMillis: () -> Long = System::currentTimeMillis,
    homeResetKey: Int = 0
) {
    val selected = state.selected
    var page by rememberSaveable { mutableStateOf(Page.Home) }
    LaunchedEffect(homeResetKey) {
        if (homeResetKey > 0) page = Page.Home
    }
    var initialRouteTab by rememberSaveable { mutableIntStateOf(0) }
    var routeOpenSeq by rememberSaveable { mutableIntStateOf(0) }
    val showReport = reportOpen && report != null
    val openAccount = {
        onCloseReport?.invoke()
        actions.closeRoute()
        if (account != null) page = Page.Account
    }
    BackHandler(enabled = showReport) { onCloseReport?.invoke() }
    BackHandler(enabled = !showReport && selected != null, onBack = actions::closeRoute)
    BackHandler(enabled = !showReport && selected == null && page != Page.Home) {
        page = Page.Home
    }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    val title = when {
                        showReport -> stringResource(R.string.report_title)
                        selected != null -> selected.name
                        page == Page.Saved -> stringResource(R.string.nav_saved)
                        page == Page.About -> stringResource(R.string.nav_about)
                        page == Page.Account -> stringResource(R.string.nav_account)
                        else -> stringResource(R.string.app_name)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!showReport && selected == null && page == Page.Home) {
                            SentriLogoBadge(size = 34.dp)
                        }
                        Text(
                            title,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    if (showReport) {
                        TopBarCircleAction(
                            iconRes = R.drawable.ic_back,
                            contentDescription = stringResource(R.string.back),
                            onClick = { onCloseReport?.invoke() }
                        )
                    } else if (selected != null) {
                        TopBarCircleAction(
                            iconRes = R.drawable.ic_back,
                            contentDescription = stringResource(R.string.back),
                            onClick = actions::closeRoute
                        )
                    }
                },
                actions = {
                    if (!showReport && selected != null && favorites != null && favorites.signedIn) {
                        val isSaved = favorites.isRouteSaved(selected.uuid)
                        TopBarCircleAction(
                            iconRes = if (isSaved) R.drawable.ic_bookmark else R.drawable.ic_bookmark_outline,
                            contentDescription = stringResource(
                                if (isSaved) R.string.saved_remove_for else R.string.saved_add_for,
                                selected.name
                            ),
                            highlighted = isSaved,
                            onClick = { favorites.onToggleRoute(selected.uuid) }
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.primary
                )
            )
        },
        bottomBar = {
            // Floating glassmorphism island navigation bar; hidden on sub-screens.
            if (!showReport && selected == null) {
                FloatingBottomBar(
                    page = page,
                    hasSaved = saved != null,
                    hasAccount = account != null
                ) { page = it }
            }
        }
    ) { insets ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(insets)
                .consumeWindowInsets(insets)
                .imePadding()
        ) {
            if (demoData) DemoBanner()
            state.offlineUpdatedAtMillis?.let { updatedAt ->
                OfflineBanner(updatedAtMillis = updatedAt, nowMillis = nowMillis())
            }
            when {
                showReport -> report.invoke(openAccount) {
                    onCloseReport?.invoke()
                    actions.loadLive()
                    actions.loadFares()
                    actions.loadRouteSummaries()
                }
                selected != null -> RouteDetail(
                    route = selected,
                    state = state,
                    actions = actions,
                    clock = clock,
                    livePollMillis = livePollMillis,
                    reporting = reporting,
                    onReport = onOpenReport,
                    favorites = favorites,
                    onReportFare = onOpenFareReport,
                    initialTab = initialRouteTab,
                    openKey = routeOpenSeq,
                    demoData = demoData
                )
                page == Page.Saved && saved != null -> saved(openAccount)
                page == Page.About -> AboutScreen()
                page == Page.Account && account != null -> account()
                else -> Home(state, actions, clock) { route, tab ->
                    initialRouteTab = tab
                    routeOpenSeq++
                    actions.openRoute(route)
                }
            }
        }
    }
}

/**
 * Floating island bottom navigation bar with subtle glassmorphism, crisp borders, and
 * adaptive wrapping so labels fit at 200% font size in all three languages.
 */
@Composable
private fun FloatingBottomBar(
    page: Page,
    hasSaved: Boolean,
    hasAccount: Boolean,
    onChoose: (Page) -> Unit
) {
    val ext = SentriThemeDefaults.colors
    val items = listOfNotNull(
        Triple(Page.Home, R.string.nav_home, R.drawable.ic_home),
        if (hasSaved) Triple(Page.Saved, R.string.nav_saved, R.drawable.ic_bookmark) else null,
        if (hasAccount) Triple(Page.Account, R.string.nav_account, R.drawable.ic_person) else null,
        Triple(Page.About, R.string.nav_about, R.drawable.ic_info)
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = ext.glassSurface,
            border = BorderStroke(ext.borderWidth, ext.glassBorder),
            shadowElevation = if (ext.highContrast) 0.dp else 10.dp,
            tonalElevation = if (ext.highContrast) 0.dp else 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { (target, labelRes, iconRes) ->
                    val isSelected = page == target
                    val pillColor by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.primary
                        else Color.Transparent,
                        animationSpec = tween(180),
                        label = "navPill"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(180),
                        label = "navContent"
                    )
                    val label = stringResource(labelRes)
                    Surface(
                        color = pillColor,
                        shape = RoundedCornerShape(24.dp),
                        border = if (isSelected && ext.highContrast) {
                            BorderStroke(2.dp, MaterialTheme.colorScheme.outline)
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .semantics { selected = isSelected }
                            .clickable(role = Role.Tab) { onChoose(target) }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                painterResource(iconRes),
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = contentColor,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBarCircleAction(
    iconRes: Int,
    contentDescription: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val ext = SentriThemeDefaults.colors
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (highlighted) scheme.primaryContainer else scheme.surfaceVariant,
        border = BorderStroke(
            width = ext.borderWidth,
            color = if (highlighted) ext.accent else scheme.outlineVariant
        ),
        modifier = Modifier.padding(horizontal = 4.dp)
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
        ) {
            Icon(
                painterResource(iconRes),
                contentDescription = contentDescription,
                tint = if (highlighted) ext.accent else scheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** Slim compact chip strip indicating invented demo data. */
@Composable
private fun DemoBanner() {
    val ext = SentriThemeDefaults.colors
    Surface(
        color = ext.warningContainer,
        contentColor = ext.onWarningContainer,
        border = if (ext.highContrast) BorderStroke(ext.borderWidth, ext.warning) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painterResource(R.drawable.ic_status_warn),
                contentDescription = null,
                tint = ext.warning,
                modifier = Modifier.size(16.dp)
            )
            Text(
                stringResource(R.string.demo_banner),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun OfflineBanner(updatedAtMillis: Long, nowMillis: Long) {
    val ageSeconds = ((nowMillis - updatedAtMillis) / 1_000L).coerceAtLeast(0L)
    val label = when (val age = ageOf(ageSeconds)) {
        Age.JustNow -> stringResource(R.string.age_just_now)
        is Age.Minutes -> stringResource(R.string.age_minutes, age.count)
        is Age.Hours -> stringResource(R.string.age_hours, age.count)
        is Age.Days -> stringResource(R.string.age_days, age.count)
    }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    painterResource(R.drawable.ic_status_warn),
                    contentDescription = null,
                    tint = SentriThemeDefaults.colors.warning,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    stringResource(R.string.offline_banner, label),
                    style = MaterialTheme.typography.labelLarge
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Home(
    state: BrowseState,
    actions: BrowseActions,
    clock: () -> LocalDateTime,
    onOpenRouteTab: (Route, Int) -> Unit
) {
    var manualRefresh by remember { mutableStateOf(false) }
    val pullState = rememberPullToRefreshState()
    val scope = rememberCoroutineScope()
    val refreshing = manualRefresh || state.refreshingRoutes
    val nowTime = remember(state.routes, state.routeSummaries) { clock().toLocalTime() }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            if (manualRefresh) return@PullToRefreshBox
            manualRefresh = true
            actions.refreshRoutes()
            actions.loadRouteSummaries()
            scope.launch {
                delay(350)
                manualRefresh = false
            }
        },
        state = pullState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                modifier = Modifier.align(Alignment.TopCenter),
                isRefreshing = refreshing,
                state = pullState,
                containerColor = MaterialTheme.colorScheme.surface,
                color = MaterialTheme.colorScheme.primary
            )
        },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(R.string.home_heading),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        stringResource(R.string.home_subheading),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item { SearchBar(state, actions) }
            when (val routes = state.routes) {
                Loadable.Loading -> item { LoadingBlock() }
                is Loadable.Failed -> item { FailedBlock(routes, actions::loadRoutes) }
                is Loadable.Loaded -> if (routes.items.isEmpty()) {
                    item {
                        if (state.searched.isEmpty()) {
                            MessageBlock(
                                stringResource(R.string.routes_empty),
                                stringResource(R.string.retry),
                                actions::loadRoutes
                            )
                        } else {
                            MessageBlock(
                                stringResource(R.string.routes_no_match, state.searched),
                                stringResource(R.string.search_clear),
                                actions::clearSearch
                            )
                        }
                    }
                } else {
                    items(routes.items, key = { it.uuid }) { route ->
                        RouteCard(
                            route = route,
                            summary = state.routeSummaries[route.uuid],
                            nowTime = nowTime,
                            onOpen = { onOpenRouteTab(route, 0) },
                            onOpenTab = { tab -> onOpenRouteTab(route, tab) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RouteCard(
    route: Route,
    summary: RouteSummary?,
    nowTime: java.time.LocalTime,
    onOpen: () -> Unit,
    onOpenTab: (Int) -> Unit
) {
    val ext = SentriThemeDefaults.colors
    val scheme = MaterialTheme.colorScheme
    Card(
        onClick = onOpen,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        border = SentriThemeDefaults.cardBorder(),
        elevation = CardDefaults.cardElevation(defaultElevation = if (ext.highContrast) 0.dp else 3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    route.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = scheme.primary,
                    contentColor = scheme.onPrimary
                ) {
                    Text(
                        stringResource(R.string.route_view_live),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // From -> curved dashed bus line -> To (inspired by dark journey card)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.route_from_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant
                    )
                    Text(
                        route.originName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        stringResource(R.string.route_to_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant
                    )
                    Text(
                        route.destinationName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val midY = size.height * 0.5f
                    val path = Path().apply {
                        moveTo(14.dp.toPx(), midY)
                        cubicTo(
                            size.width * 0.30f, midY + 12.dp.toPx(),
                            size.width * 0.70f, midY - 12.dp.toPx(),
                            size.width - 14.dp.toPx(), midY
                        )
                    }
                    drawPath(
                        path = path,
                        color = scheme.primary.copy(alpha = if (ext.highContrast) 1f else 0.7f),
                        style = Stroke(
                            width = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                        )
                    )
                    drawCircle(scheme.primary, radius = 5.dp.toPx(), center = Offset(10.dp.toPx(), midY))
                    drawCircle(scheme.surface, radius = 2.dp.toPx(), center = Offset(10.dp.toPx(), midY))
                    drawCircle(ext.accent, radius = 5.dp.toPx(), center = Offset(size.width - 10.dp.toPx(), midY))
                    drawCircle(scheme.surface, radius = 2.dp.toPx(), center = Offset(size.width - 10.dp.toPx(), midY))
                }
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = scheme.primaryContainer,
                    border = BorderStroke(1.dp, scheme.primary),
                    modifier = Modifier.size(26.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
                        Image(
                            painterResource(R.drawable.ic_sentri_logo),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            if (summary != null) {
                val nextDep = nextDeparture(summary.departures, nowTime)
                val hasMeta = nextDep != null || summary.startingFare != null || summary.latestLive != null
                if (hasMeta) {
                    HorizontalDivider(color = scheme.outlineVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (nextDep != null) {
                            RouteMetaPill(
                                iconRes = R.drawable.ic_schedule,
                                text = stringResource(
                                    R.string.route_card_next_bus,
                                    timeLabel(nextDep.time)
                                ),
                                containerColor = ext.warningContainer,
                                contentColor = ext.onWarningContainer,
                                iconTint = ext.warning
                            )
                        }
                        if (summary.startingFare != null) {
                            RouteMetaPill(
                                iconRes = null,
                                text = stringResource(
                                    R.string.route_card_from_fare,
                                    summary.startingFare
                                ),
                                containerColor = ext.chipFill,
                                contentColor = scheme.onSurface,
                                iconTint = scheme.primary
                            )
                        }
                        summary.latestLive?.let { live ->
                            LiveSummaryPill(live)
                        }
                    }
                }
            }

            // Direct one-tap shortcuts to Times, Fare, and default Stops pages.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    1 to R.string.tab_times,
                    2 to R.string.tab_fare,
                    3 to R.string.tab_stops
                ).forEach { (tabIndex, labelRes) ->
                    Surface(
                        onClick = { onOpenTab(tabIndex) },
                        shape = RoundedCornerShape(14.dp),
                        color = ext.chipFill,
                        contentColor = scheme.onSurface,
                        border = BorderStroke(ext.borderWidth, scheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RouteMetaPill(
    iconRes: Int?,
    text: String,
    containerColor: Color,
    contentColor: Color,
    iconTint: Color
) {
    val ext = SentriThemeDefaults.colors
    Surface(
        shape = MaterialTheme.shapes.small,
        color = containerColor,
        contentColor = contentColor,
        border = if (ext.highContrast) BorderStroke(ext.borderWidth, MaterialTheme.colorScheme.outline) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (iconRes != null) {
                Icon(
                    painterResource(iconRes),
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun LiveSummaryPill(entry: LiveEntry) {
    val ext = SentriThemeDefaults.colors
    val (iconRes, bg, fg, tint) = when {
        entry.stale -> Quad(
            R.drawable.ic_schedule,
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        entry.value == LiveValue.ARRIVED_NOW || entry.value == LiveValue.SEATS_AVAILABLE -> Quad(
            R.drawable.ic_status_ok,
            ext.successContainer,
            ext.onSuccessContainer,
            ext.success
        )
        entry.value == LiveValue.DELAYED || entry.value == LiveValue.STANDING_ROOM_ONLY -> Quad(
            R.drawable.ic_status_warn,
            ext.warningContainer,
            ext.onWarningContainer,
            ext.warning
        )
        else -> Quad(
            R.drawable.ic_status_danger,
            ext.dangerContainer,
            ext.onDangerContainer,
            ext.danger
        )
    }
    val label = if (entry.stale) {
        stringResource(R.string.live_stale_short, routeAgeShort(ageOf(entry.ageSeconds)))
    } else {
        stringResource(homeLiveLabel(entry.value))
    }
    RouteMetaPill(iconRes, label, bg, fg, tint)
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

private fun homeLiveLabel(value: LiveValue): Int = when (value) {
    LiveValue.ARRIVED_NOW -> R.string.live_arrived_now
    LiveValue.DELAYED -> R.string.live_delayed
    LiveValue.NOT_COMING -> R.string.live_not_coming
    LiveValue.SEATS_AVAILABLE -> R.string.live_seats_available
    LiveValue.STANDING_ROOM_ONLY -> R.string.live_standing_room_only
    LiveValue.FULL -> R.string.live_full
}

@Composable
private fun routeAgeShort(age: Age): String = when (age) {
    Age.JustNow -> stringResource(R.string.age_just_now)
    is Age.Minutes -> stringResource(R.string.age_minutes, age.count)
    is Age.Hours -> stringResource(R.string.age_hours, age.count)
    is Age.Days -> stringResource(R.string.age_days, age.count)
}

@Composable
private fun SearchBar(state: BrowseState, actions: BrowseActions) {
    val focus = LocalFocusManager.current
    val search = {
        focus.clearFocus()
        actions.search()
    }
    OutlinedTextField(
        value = state.query,
        onValueChange = actions::changeQuery,
        label = { Text(stringResource(R.string.search_label)) },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        leadingIcon = {
            IconButton(onClick = search) {
                Icon(
                    painterResource(R.drawable.ic_search),
                    contentDescription = stringResource(R.string.search),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        },
        trailingIcon = if (state.query.isNotEmpty() || state.searched.isNotEmpty()) {
            {
                IconButton(onClick = {
                    focus.clearFocus()
                    actions.clearSearch()
                }) {
                    Icon(
                        painterResource(R.drawable.ic_clear),
                        contentDescription = stringResource(R.string.search_clear)
                    )
                }
            }
        } else null,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { search() }),
        modifier = Modifier.fillMaxWidth()
    )
}
