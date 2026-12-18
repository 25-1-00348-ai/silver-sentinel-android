package com.dasaka.sentri.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
    nowMillis: () -> Long = System::currentTimeMillis
) {
    val selected = state.selected
    var page by rememberSaveable { mutableStateOf(Page.Home) }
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
                            SentriLogoBadge(size = 30.dp)
                        }
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    if (showReport) {
                        IconButton(onClick = { onCloseReport?.invoke() }) {
                            Icon(
                                painterResource(R.drawable.ic_back),
                                contentDescription = stringResource(R.string.back)
                            )
                        }
                    } else if (selected != null) {
                        IconButton(onClick = actions::closeRoute) {
                            Icon(
                                painterResource(R.drawable.ic_back),
                                contentDescription = stringResource(R.string.back)
                            )
                        }
                    }
                },
                actions = {
                    if (!showReport && selected != null && favorites != null && favorites.signedIn) {
                        val isSaved = favorites.isRouteSaved(selected.uuid)
                        IconButton(onClick = { favorites.onToggleRoute(selected.uuid) }) {
                            Icon(
                                painterResource(
                                    if (isSaved) R.drawable.ic_bookmark
                                    else R.drawable.ic_bookmark_outline
                                ),
                                contentDescription = stringResource(
                                    if (isSaved) R.string.saved_remove_for
                                    else R.string.saved_add_for,
                                    selected.name
                                )
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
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
                    onReportFare = onOpenFareReport
                )
                page == Page.Saved && saved != null -> saved(openAccount)
                page == Page.About -> AboutScreen()
                page == Page.Account && account != null -> account()
                else -> Home(state, actions, clock)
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
            shape = RoundedCornerShape(24.dp),
            color = ext.glassSurface,
            border = BorderStroke(ext.borderWidth, ext.glassBorder),
            shadowElevation = if (ext.highContrast) 0.dp else 8.dp,
            tonalElevation = if (ext.highContrast) 0.dp else 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { (target, labelRes, iconRes) ->
                    val isSelected = page == target
                    val pillColor by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else Color.Transparent,
                        animationSpec = tween(180),
                        label = "navPill"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(180),
                        label = "navContent"
                    )
                    val label = stringResource(labelRes)
                    Surface(
                        color = pillColor,
                        shape = RoundedCornerShape(18.dp),
                        border = if (isSelected && ext.highContrast) {
                            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .semantics { selected = isSelected }
                            .clickable(role = Role.Tab) { onChoose(target) }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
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
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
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
    clock: () -> LocalDateTime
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
                            nowTime = nowTime
                        ) { actions.openRoute(route) }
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
    onOpen: () -> Unit
) {
    val ext = SentriThemeDefaults.colors
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = SentriThemeDefaults.cardBorder(),
        elevation = CardDefaults.cardElevation(defaultElevation = if (ext.highContrast) 0.dp else 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        route.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val direction = stringResource(
                        R.string.route_direction,
                        route.originName,
                        route.destinationName
                    )
                    if (direction != route.name) {
                        Text(direction, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Icon(
                    painterResource(R.drawable.ic_chevron),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            if (summary != null) {
                val nextDep = nextDeparture(summary.departures, nowTime)
                val hasMeta = nextDep != null || summary.startingFare != null || summary.latestLive != null
                if (hasMeta) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
                                containerColor = ext.chipFill,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                iconTint = MaterialTheme.colorScheme.primary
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
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                iconTint = MaterialTheme.colorScheme.primary
                            )
                        }
                        summary.latestLive?.let { live ->
                            LiveSummaryPill(live)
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
