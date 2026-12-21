package com.dasaka.sentri.ui.browse

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.dasaka.sentri.R
import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.Departure
import com.dasaka.sentri.data.Fare
import com.dasaka.sentri.data.LiveEntry
import com.dasaka.sentri.data.LiveValue
import com.dasaka.sentri.data.ResponseKind
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.ui.account.ReportAccess
import com.dasaka.sentri.ui.account.Reporting
import com.dasaka.sentri.ui.account.ResponseProblem
import com.dasaka.sentri.ui.account.ResponseStatus
import com.dasaka.sentri.ui.favorites.FavoriteActions
import com.dasaka.sentri.ui.theme.SentriThemeDefaults
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Tags for the screen test. */
const val ROUTE_DETAIL_TAG = "route_detail"
const val BOARDING_TAG = "boarding"
const val ALIGHTING_TAG = "alighting"

/** Live entries refresh this often while the Live tab is open (the spec asks for 30 to 60 s). */
const val LIVE_POLL_MILLIS = 45_000L

private val TABS = listOf(R.string.tab_live, R.string.tab_times, R.string.tab_fare, R.string.tab_stops)

/** Each tab is one scrolling list, so large text and small screens can reach everything. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteDetail(
    route: Route,
    state: BrowseState,
    actions: BrowseActions,
    clock: () -> LocalDateTime,
    livePollMillis: Long = LIVE_POLL_MILLIS,
    reporting: Reporting? = null,
    onReport: (() -> Unit)? = null,
    favorites: FavoriteActions? = null,
    onReportFare: ((origin: Stop?, destination: Stop?) -> Unit)? = null,
    initialTab: Int = 0,
    openKey: Int = 0,
    demoData: Boolean = false
) {
    var tab by rememberSaveable(openKey) {
        mutableIntStateOf(initialTab.coerceIn(0, TABS.lastIndex))
    }
    val now by produceState(clock()) {
        while (true) {
            delay(30_000)
            value = clock()
        }
    }
    if (tab == 0) PollWhileVisible(livePollMillis, actions::refreshLive)
    val showPinnedReportBar = tab == 0 && onReport != null && reporting?.access != ReportAccess.NONE

    Column(Modifier.fillMaxSize()) {
        SegmentedRouteTabs(selectedIndex = tab, onSelect = { tab = it })
        key(tab) {
            val listBottomPadding = if (showPinnedReportBar) 96.dp else 24.dp
            val list: @Composable () -> Unit = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(ROUTE_DETAIL_TAG),
                    contentPadding = PaddingValues(bottom = listBottomPadding)
                ) {
                    when (tab) {
                        0 -> liveSection(
                            state = state,
                            actions = actions,
                            now = now,
                            reporting = reporting,
                            onOpenTimes = { tab = 1 }
                        )
                        1 -> departuresSection(route, state, actions, now)
                        2 -> fareSection(state, actions, reporting, onReportFare)
                        else -> stopsSection(state, actions, favorites)
                    }
                }
            }
            if (tab == 0) {
                Box(Modifier.fillMaxSize()) {
                    var manualRefresh by remember { mutableStateOf(false) }
                    val pullState = rememberPullToRefreshState()
                    val scope = rememberCoroutineScope()
                    val refreshing = manualRefresh || state.refreshingLive
                    PullToRefreshBox(
                        isRefreshing = refreshing,
                        onRefresh = {
                            if (manualRefresh) return@PullToRefreshBox
                            manualRefresh = true
                            actions.pullRefreshLive()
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
                    ) { list() }

                    if (showPinnedReportBar && onReport != null) {
                        PinnedReportBar(
                            onReport = onReport,
                            demoData = demoData,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            } else {
                list()
            }
        }
    }
}

@Composable
private fun PinnedReportBar(
    onReport: () -> Unit,
    modifier: Modifier = Modifier,
    demoData: Boolean = false
) {
    val ext = SentriThemeDefaults.colors
    Surface(
        color = ext.glassSurface,
        border = BorderStroke(ext.borderWidth, ext.glassBorder),
        shadowElevation = if (ext.highContrast) 0.dp else 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (demoData) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = ext.warningContainer,
                    border = BorderStroke(ext.borderWidth, ext.warning.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_status_warn),
                            contentDescription = null,
                            tint = ext.warning,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            stringResource(R.string.report_unavailable_title),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = ext.onWarningContainer
                        )
                    }
                }
            }
            Button(
                onClick = onReport,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 50.dp)
            ) {
                Icon(
                    painterResource(R.drawable.ic_add),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.report_action_new), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SegmentedRouteTabs(selectedIndex: Int, onSelect: (Int) -> Unit) {
    val ext = SentriThemeDefaults.colors
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = scheme.surface,
        border = SentriThemeDefaults.cardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TABS.forEachIndexed { index, labelRes ->
                val isSelected = selectedIndex == index
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = if (isSelected) scheme.primary else Color.Transparent,
                    border = if (isSelected && ext.highContrast) {
                        BorderStroke(2.dp, scheme.outline)
                    } else null,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .semantics { selected = isSelected }
                        .clickable(role = Role.Tab) { onSelect(index) }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                        Text(
                            text = stringResource(labelRes),
                            color = if (isSelected) scheme.onPrimary else scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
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

/** Reloads on a timer, only while the screen is visible, so nothing runs in the background. */
@Composable
private fun PollWhileVisible(intervalMillis: Long, refresh: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latest by rememberUpdatedState(refresh)
    LaunchedEffect(lifecycle, intervalMillis) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(intervalMillis)
                latest()
            }
        }
    }
}

private fun LazyListScope.liveSection(
    state: BrowseState,
    actions: BrowseActions,
    now: LocalDateTime,
    reporting: Reporting?,
    onOpenTimes: () -> Unit
) {
    val stops = (state.stops as? Loadable.Loaded)?.items.orEmpty()
    if (stops.size >= 2) {
        val activeStopUuid = (state.live as? Loadable.Loaded)?.items
            ?.firstOrNull { !it.stale }?.stopUuid
        item { CorridorTrackVisualCard(stops = stops, activeStopUuid = activeStopUuid) }
    }
    item {
        Heading(stringResource(R.string.live_title))
        Note(stringResource(R.string.live_note))
    }
    val nextScheduled = nextScheduledFallback(state, now)
    when (val live = state.live) {
        Loadable.Loading -> item { LoadingBlock() }
        is Loadable.Failed -> item { FailedBlock(live, actions::loadLive) }
        is Loadable.Loaded -> if (live.items.isEmpty()) {
            item {
                MessageBlock(
                    stringResource(R.string.live_empty),
                    stringResource(R.string.retry),
                    actions::loadLive
                )
            }
            item { ScheduleFallbackCard(nextScheduled, onOpenTimes) }
        } else {
            val stopNames = (state.stops as? Loadable.Loaded)?.items.orEmpty()
                .associate { it.uuid to it.name }
            items(live.items, key = { "live-${it.uuid}" }) { entry ->
                LiveCard(
                    entry = entry,
                    stopName = entry.stopUuid?.let(stopNames::get),
                    reporting = reporting,
                    nextScheduled = if (entry.stale) nextScheduled else null,
                    onOpenTimes = onOpenTimes
                )
            }
        }
    }
}

private fun nextScheduledFallback(state: BrowseState, now: LocalDateTime): Departure? {
    if (state.dayType != defaultDayType(now.dayOfWeek)) return null
    val departures = (state.departures as? Loadable.Loaded)?.items ?: return null
    val stops = (state.stops as? Loadable.Loaded)?.items ?: return null
    return nextDeparture(originDepartures(departures, stops), now.toLocalTime())
}

@Composable
private fun CorridorTrackVisualCard(stops: List<Stop>, activeStopUuid: String?) {
    val ext = SentriThemeDefaults.colors
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = scheme.surface,
        border = SentriThemeDefaults.cardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .height(124.dp)
    ) {
        Box(Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val gridColor = scheme.primary.copy(alpha = if (ext.highContrast) 0.16f else 0.08f)
                for (i in 1..6) {
                    val x = size.width * i / 7f
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                }
                for (j in 1..3) {
                    val y = size.height * j / 4f
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                }
                val visibleStops = stops.take(6)
                val count = visibleStops.size.coerceAtLeast(2)
                val points = visibleStops.mapIndexed { idx, _ ->
                    val t = idx.toFloat() / (count - 1).toFloat()
                    val x = size.width * (0.10f + 0.80f * t)
                    val y = size.height * (0.68f - 0.42f * t + if (idx % 2 == 1) -0.05f else 0.04f)
                    Offset(x, y)
                }
                val routePath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    points.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(
                    path = routePath,
                    color = scheme.primary.copy(alpha = 0.24f),
                    style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
                )
                drawPath(
                    path = routePath,
                    color = scheme.primary,
                    style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
                )
                visibleStops.forEachIndexed { idx, stop ->
                    val isHighlighted = stop.uuid == activeStopUuid || (activeStopUuid == null && idx == visibleStops.lastIndex)
                    val nodeColor = if (isHighlighted) ext.accent else scheme.primary
                    val radius = if (isHighlighted) 7.5.dp.toPx() else 5.5.dp.toPx()
                    drawCircle(nodeColor, radius = radius, center = points[idx])
                    drawCircle(scheme.surface, radius = 2.8.dp.toPx(), center = points[idx])
                }
            }
            val summary = stops.take(4).joinToString(" → ") { it.name }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = scheme.background.copy(alpha = 0.86f),
                border = BorderStroke(ext.borderWidth, scheme.outlineVariant),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = summary,
                    color = scheme.onBackground,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun ScheduleFallbackCard(nextScheduled: Departure?, onOpenTimes: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = SentriThemeDefaults.cardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            nextScheduled?.let { dep ->
                val text = dep.busType?.let {
                    stringResource(R.string.live_next_scheduled_bus, timeLabel(dep.time), it)
                } ?: stringResource(R.string.live_next_scheduled, timeLabel(dep.time))
                Text(text, style = MaterialTheme.typography.titleMedium)
            }
            OutlinedButton(
                onClick = onOpenTimes,
                border = SentriThemeDefaults.buttonBorder(),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Text(stringResource(R.string.live_view_schedules))
            }
        }
    }
}

private data class StatusVisual(
    val iconRes: Int,
    val accent: Color,
    val container: Color,
    val onContainer: Color
)

@Composable
private fun statusVisualFor(entry: LiveEntry): StatusVisual {
    val ext = SentriThemeDefaults.colors
    return when {
        entry.stale -> StatusVisual(
            iconRes = R.drawable.ic_schedule,
            accent = MaterialTheme.colorScheme.onSurfaceVariant,
            container = MaterialTheme.colorScheme.surfaceVariant,
            onContainer = MaterialTheme.colorScheme.onSurfaceVariant
        )
        entry.value == LiveValue.ARRIVED_NOW || entry.value == LiveValue.SEATS_AVAILABLE -> StatusVisual(
            iconRes = R.drawable.ic_status_ok,
            accent = ext.success,
            container = ext.successContainer,
            onContainer = ext.onSuccessContainer
        )
        entry.value == LiveValue.DELAYED || entry.value == LiveValue.STANDING_ROOM_ONLY -> StatusVisual(
            iconRes = R.drawable.ic_status_warn,
            accent = ext.warning,
            container = ext.warningContainer,
            onContainer = ext.onWarningContainer
        )
        else -> StatusVisual(
            iconRes = R.drawable.ic_status_danger,
            accent = ext.danger,
            container = ext.dangerContainer,
            onContainer = ext.onDangerContainer
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveCard(
    entry: LiveEntry,
    stopName: String?,
    reporting: Reporting?,
    nextScheduled: Departure? = null,
    onOpenTimes: (() -> Unit)? = null
) {
    val ext = SentriThemeDefaults.colors
    val visual = statusVisualFor(entry)
    val what = stringResource(liveLabel(entry.value))
    val reportUuid = entry.reportUuid
    val status = reportUuid?.let { reporting?.responses?.get(it) }
    val canFlag = reporting != null &&
        reporting.access == ReportAccess.ALLOWED &&
        reportUuid != null &&
        !entry.stale &&
        status !is ResponseStatus.Done &&
        !(status is ResponseStatus.Problem && status.problem in FINAL_PROBLEMS)

    // Fade stale cards gently in standard mode; in high contrast, keep full opacity and explicit label.
    val cardAlpha = if (entry.stale && !ext.highContrast) 0.78f else 1f
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = SentriThemeDefaults.cardBorder(
            color = if (entry.stale) MaterialTheme.colorScheme.outlineVariant else visual.accent.copy(alpha = 0.45f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (ext.highContrast || entry.stale) 0.dp else 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .alpha(cardAlpha)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = visual.container,
                    border = if (ext.highContrast) BorderStroke(ext.borderWidth, visual.accent) else null,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(visual.iconRes),
                            contentDescription = null,
                            tint = visual.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        what,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val where = listOfNotNull(
                        stopName?.let { stringResource(R.string.live_at, it) },
                        entry.busType
                    )
                    if (where.isNotEmpty()) {
                        Text(where.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (canFlag && reportUuid != null) {
                    val sending = status == ResponseStatus.Sending
                    val flagDesc = stringResource(R.string.respond_flag_for, what)
                    IconButton(
                        onClick = { reporting?.onRespond(reportUuid, ResponseKind.FLAG) },
                        enabled = !sending,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .semantics { contentDescription = flagDesc }
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_flag),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (entry.stale) {
                // Stale reports omit the Verified badge and display "Stale · <age>" clearly.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusBadge(
                        iconRes = R.drawable.ic_schedule,
                        text = stringResource(
                            R.string.live_stale_short,
                            ageText(ageOf(entry.ageSeconds))
                        ),
                        container = MaterialTheme.colorScheme.surfaceVariant,
                        content = MaterialTheme.colorScheme.onSurfaceVariant,
                        borderColor = MaterialTheme.colorScheme.outline
                    )
                }
                Text(stringResource(R.string.live_stale_note))
                nextScheduled?.let { dep ->
                    val text = dep.busType?.let {
                        stringResource(R.string.live_next_scheduled_bus, timeLabel(dep.time), it)
                    } ?: stringResource(R.string.live_next_scheduled, timeLabel(dep.time))
                    Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
                if (onOpenTimes != null) {
                    OutlinedButton(
                        onClick = onOpenTimes,
                        border = SentriThemeDefaults.buttonBorder(),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(stringResource(R.string.live_view_schedules))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (entry.verified) {
                        StatusBadge(
                            iconRes = R.drawable.ic_status_ok,
                            text = stringResource(R.string.live_verified),
                            container = ext.successContainer,
                            content = ext.onSuccessContainer,
                            borderColor = ext.success
                        )
                    } else {
                        StatusBadge(
                            iconRes = R.drawable.ic_status_warn,
                            text = stringResource(R.string.live_unconfirmed),
                            container = ext.warningContainer,
                            content = ext.onWarningContainer,
                            borderColor = ext.warning
                        )
                    }
                    Text(
                        stringResource(R.string.live_reported, ageText(ageOf(entry.ageSeconds))),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (reporting != null && reportUuid != null && !entry.stale) {
                Respond(
                    reporting = reporting,
                    reportUuid = reportUuid,
                    what = what
                )
            }
        }
    }
}

@Composable
private fun StatusBadge(
    iconRes: Int,
    text: String,
    container: Color,
    content: Color,
    borderColor: Color
) {
    val ext = SentriThemeDefaults.colors
    Surface(
        shape = MaterialTheme.shapes.small,
        color = container,
        contentColor = content,
        border = BorderStroke(ext.borderWidth, if (ext.highContrast) borderColor else borderColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                painterResource(iconRes),
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(14.dp)
            )
            Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
    }
}

/** Two equal wide "Still true" and "Wrong" buttons, or the reason they are not offered. */
@Composable
private fun Respond(
    reporting: Reporting,
    reportUuid: String,
    what: String
) {
    val ext = SentriThemeDefaults.colors
    when (reporting.access) {
        ReportAccess.NONE -> Unit
        ReportAccess.SIGN_IN -> Note(stringResource(R.string.respond_sign_in))
        ReportAccess.NOTICE -> Note(stringResource(R.string.respond_notice))
        ReportAccess.ALLOWED -> {
            val status = reporting.responses[reportUuid]
            when {
                status is ResponseStatus.Done -> Text(
                    stringResource(
                        when (status.kind) {
                            ResponseKind.CONFIRM -> R.string.respond_done_true
                            ResponseKind.DISPUTE -> R.string.respond_done_wrong
                            ResponseKind.FLAG -> R.string.respond_done_flag
                        }
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                status is ResponseStatus.Problem && status.problem in FINAL_PROBLEMS ->
                    Text(
                        problemText(status),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                else -> {
                    (status as? ResponseStatus.Problem)?.let {
                        Text(problemText(it), color = MaterialTheme.colorScheme.error)
                    }
                    val sending = status == ResponseStatus.Sending
                    val stillTrue = stringResource(R.string.respond_still_true_for, what)
                    val wrong = stringResource(R.string.respond_wrong_for, what)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { reporting.onRespond(reportUuid, ResponseKind.CONFIRM) },
                            enabled = !sending,
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ext.chipFill,
                                contentColor = MaterialTheme.colorScheme.primary
                            ),
                            border = SentriThemeDefaults.buttonBorder(
                                enabled = !sending,
                                color = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .semantics { contentDescription = stillTrue }
                        ) {
                            Text(
                                stringResource(R.string.respond_still_true),
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                        }
                        OutlinedButton(
                            onClick = { reporting.onRespond(reportUuid, ResponseKind.DISPUTE) },
                            enabled = !sending,
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = SentriThemeDefaults.buttonBorder(enabled = !sending),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .semantics { contentDescription = wrong }
                        ) {
                            Text(
                                stringResource(R.string.respond_wrong),
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Trying again cannot help with these, so no buttons are shown. */
private val FINAL_PROBLEMS = setOf(
    ResponseProblem.OWN_REPORT,
    ResponseProblem.STALE,
    ResponseProblem.NOT_FOUND,
    ResponseProblem.SUSPENDED,
    ResponseProblem.DELETION_PENDING
)

@Composable
private fun problemText(status: ResponseStatus.Problem): String = when (status.problem) {
    ResponseProblem.OWN_REPORT -> stringResource(R.string.respond_own)
    ResponseProblem.STALE -> stringResource(R.string.respond_stale)
    ResponseProblem.OPPOSITE -> stringResource(R.string.respond_opposite)
    ResponseProblem.NOT_FOUND -> stringResource(R.string.respond_not_found)
    ResponseProblem.CONSENT -> stringResource(R.string.respond_consent)
    ResponseProblem.SUSPENDED -> stringResource(R.string.account_suspended)
    ResponseProblem.DELETION_PENDING -> stringResource(R.string.account_deletion_pending)
    ResponseProblem.UNAVAILABLE -> stringResource(R.string.report_err_unavailable)
    ResponseProblem.OFFLINE -> stringResource(R.string.error_offline)
    ResponseProblem.OTHER -> status.message ?: stringResource(R.string.error_bad_reply)
}

private fun liveLabel(value: LiveValue): Int = when (value) {
    LiveValue.ARRIVED_NOW -> R.string.live_arrived_now
    LiveValue.DELAYED -> R.string.live_delayed
    LiveValue.NOT_COMING -> R.string.live_not_coming
    LiveValue.SEATS_AVAILABLE -> R.string.live_seats_available
    LiveValue.STANDING_ROOM_ONLY -> R.string.live_standing_room_only
    LiveValue.FULL -> R.string.live_full
}

@Composable
private fun ageText(age: Age): String = when (age) {
    Age.JustNow -> stringResource(R.string.age_just_now)
    is Age.Minutes -> stringResource(R.string.age_minutes, age.count)
    is Age.Hours -> stringResource(R.string.age_hours, age.count)
    is Age.Days -> stringResource(R.string.age_days, age.count)
}

private fun LazyListScope.stopsSection(
    state: BrowseState,
    actions: BrowseActions,
    favorites: FavoriteActions?
) {
    item { Heading(stringResource(R.string.stops_title)) }
    when (val stops = state.stops) {
        Loadable.Loading -> item { LoadingBlock() }
        is Loadable.Failed -> item { FailedBlock(stops, actions::loadStops) }
        is Loadable.Loaded -> if (stops.items.isEmpty()) {
            item {
                MessageBlock(
                    stringResource(R.string.stops_empty),
                    stringResource(R.string.retry),
                    actions::loadStops
                )
            }
        } else {
            itemsIndexed(stops.items, key = { _, stop -> "stop-${stop.uuid}" }) { index, stop ->
                val saved = favorites?.isStopSaved(stop.uuid) == true
                StopTimelineRow(
                    stop = stop,
                    isFirst = index == 0,
                    isLast = index == stops.items.lastIndex,
                    saved = saved,
                    canSave = favorites != null && favorites.signedIn,
                    onToggleSave = { favorites?.onToggleStop(stop.uuid) }
                )
            }
        }
    }
}

/** Stop row with numbered circle connected by a vertical corridor line. */
@Composable
private fun StopTimelineRow(
    stop: Stop,
    isFirst: Boolean,
    isLast: Boolean,
    saved: Boolean,
    canSave: Boolean,
    onToggleSave: () -> Unit
) {
    val lineColor = MaterialTheme.colorScheme.primary.copy(
        alpha = if (SentriThemeDefaults.colors.highContrast) 1f else 0.45f
    )
    val lineWidth = if (SentriThemeDefaults.colors.highContrast) 3.dp else 2.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier
                .width(36.dp)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .width(lineWidth)
                    .weight(1f)
                    .background(if (isFirst) Color.Transparent else lineColor)
            )
            RankBadge(stop.rank)
            Box(
                modifier = Modifier
                    .width(lineWidth)
                    .weight(1f)
                    .background(if (isLast) Color.Transparent else lineColor)
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    stop.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isFirst || isLast) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                if (canSave) {
                    IconButton(
                        onClick = onToggleSave,
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            painterResource(
                                if (saved) R.drawable.ic_bookmark
                                else R.drawable.ic_bookmark_outline
                            ),
                            contentDescription = stringResource(
                                if (saved) R.string.saved_remove_for
                                else R.string.saved_add_for,
                                stop.name
                            ),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            if (!isLast) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

private fun LazyListScope.departuresSection(
    route: Route,
    state: BrowseState,
    actions: BrowseActions,
    now: LocalDateTime
) {
    item {
        Heading(stringResource(R.string.departures_title, route.originName))
        DayChips(state.dayType, actions::chooseDayType)
    }
    when (val departures = state.departures) {
        Loadable.Loading -> item { LoadingBlock() }
        is Loadable.Failed -> item { FailedBlock(departures, actions::loadDepartures) }
        is Loadable.Loaded -> when (val stops = state.stops) {
            Loadable.Loading -> item { LoadingBlock() }
            is Loadable.Failed -> item { FailedBlock(stops, actions::loadStops) }
            is Loadable.Loaded -> {
                val fromStart = originDepartures(departures.items, stops.items)
                val isToday = state.dayType == defaultDayType(now.dayOfWeek)
                val next = if (isToday) nextDeparture(fromStart, now.toLocalTime()) else null
                if (fromStart.isNotEmpty() && isToday) {
                    item { NextDepartureBanner(next, now.toLocalTime()) }
                }
                departureRows(
                    departures = fromStart,
                    isToday = isToday,
                    next = next,
                    nowTime = now.toLocalTime(),
                    actions = actions
                )
            }
        }
    }
}

private fun LazyListScope.departureRows(
    departures: List<Departure>,
    isToday: Boolean,
    next: Departure?,
    nowTime: LocalTime,
    actions: BrowseActions
) {
    if (departures.isEmpty()) {
        item {
            MessageBlock(
                stringResource(R.string.departures_empty),
                stringResource(R.string.retry),
                actions::loadDepartures
            )
        }
        return
    }
    items(departures, key = { "dep-${it.uuid}" }) { departure ->
        val isNext = isToday && departure.uuid == next?.uuid
        val isPast = isToday && isPastDeparture(departure.time, nowTime)
        DepartureRow(
            departure = departure,
            isNext = isNext,
            isPast = isPast,
            nowTime = nowTime
        )
    }
}

@Composable
private fun DepartureRow(
    departure: Departure,
    isNext: Boolean,
    isPast: Boolean,
    nowTime: LocalTime
) {
    val ext = SentriThemeDefaults.colors
    val rowAlpha = if (isPast && !ext.highContrast) 0.52f else 1f
    val containerColor = when {
        isNext -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val border = when {
        isNext -> BorderStroke(
            width = if (ext.highContrast) 2.dp else 1.5.dp,
            color = MaterialTheme.colorScheme.primary
        )
        else -> SentriThemeDefaults.cardBorder()
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .alpha(rowAlpha)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                painterResource(R.drawable.ic_schedule),
                contentDescription = null,
                tint = if (isNext) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    timeLabel(departure.time),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isNext) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isNext) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    departure.busType ?: stringResource(R.string.bus_type_other),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isNext) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isNext) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = ext.accent,
                    contentColor = ext.onAccent
                ) {
                    Text(
                        countdownLabel(minutesUntil(departure.time, nowTime)),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            } else if (isPast && ext.highContrast) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(ext.borderWidth, MaterialTheme.colorScheme.outline)
                ) {
                    Text(
                        stringResource(R.string.departures_past),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun countdownLabel(minutes: Long): String = when {
    minutes <= 0L -> stringResource(R.string.countdown_now)
    minutes < 60L -> stringResource(R.string.countdown_min, minutes)
    minutes % 60L == 0L -> stringResource(R.string.countdown_hr, minutes / 60L)
    else -> stringResource(R.string.countdown_hr_min, minutes / 60L, minutes % 60L)
}

@Composable
private fun NextDepartureBanner(next: Departure?, nowTime: LocalTime) {
    val ext = SentriThemeDefaults.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = SentriThemeDefaults.cardBorder(MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (next == null) stringResource(R.string.next_departure_none)
                    else stringResource(R.string.next_departure, timeLabel(next.time)),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                next?.busType?.let { Text(it) }
                Text(
                    stringResource(R.string.next_departure_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (next != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = ext.accent,
                    contentColor = ext.onAccent
                ) {
                    Text(
                        countdownLabel(minutesUntil(next.time, nowTime)),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayChips(chosen: DayType, onChoose: (DayType) -> Unit) {
    FlowRow(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        listOf(
            DayType.WEEKDAY to R.string.day_weekday,
            DayType.SATURDAY to R.string.day_saturday,
            DayType.SUNDAY_HOLIDAY to R.string.day_sunday_holiday
        ).forEach { (day, label) ->
            val selected = chosen == day
            FilterChip(
                selected = selected,
                onClick = { onChoose(day) },
                label = { Text(stringResource(label)) },
                colors = SentriThemeDefaults.chipColors(),
                border = SentriThemeDefaults.chipBorder(selected = selected)
            )
        }
    }
}

@Composable
private fun RankBadge(rank: Int) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.defaultMinSize(minWidth = 30.dp, minHeight = 30.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
            Text(
                rank.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun LazyListScope.fareSection(
    state: BrowseState,
    actions: BrowseActions,
    reporting: Reporting?,
    onReportFare: ((origin: Stop?, destination: Stop?) -> Unit)?
) {
    item { Heading(stringResource(R.string.fare_title)) }
    val stops = (state.stops as? Loadable.Loaded)?.items.orEmpty()
    if (stops.isEmpty()) {
        item { Note(stringResource(R.string.fare_needs_stops)) }
        return
    }
    item {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = SentriThemeDefaults.cardBorder(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StopDropdownField(
                    label = R.string.boarding,
                    chosen = state.boarding,
                    stops = stops,
                    tag = BOARDING_TAG,
                    onChoose = actions::chooseBoarding
                )
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    OutlinedButton(
                        onClick = actions::swapFareDirection,
                        border = SentriThemeDefaults.buttonBorder(),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SentriThemeDefaults.colors.chipFill,
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_swap),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.fare_swap_direction))
                    }
                }
                StopDropdownField(
                    label = R.string.alighting,
                    chosen = state.alighting,
                    stops = stops,
                    tag = ALIGHTING_TAG,
                    onChoose = actions::chooseAlighting
                )
            }
        }
    }
    item {
        when (val fares = state.fares) {
            Loadable.Loading -> LoadingBlock()
            is Loadable.Failed -> FailedBlock(fares, actions::loadFares)
            is Loadable.Loaded -> FareResult(
                state,
                fares,
                actions,
                if (reporting?.access == ReportAccess.NONE) null else onReportFare
            )
        }
    }
}

@Composable
private fun FareResult(
    state: BrowseState,
    fares: Loadable.Loaded<Fare>,
    actions: BrowseActions,
    onReportFare: ((origin: Stop?, destination: Stop?) -> Unit)?
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (val trip = trip(state.boarding, state.alighting)) {
            Trip.Incomplete -> {
                Note(stringResource(R.string.fare_choose_stops))
                val stops = (state.stops as? Loadable.Loaded)?.items.orEmpty()
                val firstStop = stops.firstOrNull()
                val stopNames = stops.associate { it.uuid to it.name }
                val originFares = if (firstStop != null) {
                    fares.items.filter { it.originStopUuid == firstStop.uuid }
                } else {
                    emptyList()
                }
                if (originFares.isNotEmpty() && firstStop != null) {
                    Heading(stringResource(R.string.fare_default_table_title))
                    Note(stringResource(R.string.fare_default_table_note))
                    originFares.groupBy { it.destinationStopUuid }.forEach { (destUuid, destFares) ->
                        val destName = stopNames[destUuid] ?: return@forEach
                        DefaultStopFareCard(
                            originName = firstStop.name,
                            destinationName = destName,
                            fares = destFares
                        )
                    }
                }
            }
            Trip.SameStop -> Note(stringResource(R.string.fare_same_stop), isError = true)
            Trip.WrongDirection -> {
                Note(stringResource(R.string.fare_wrong_direction), isError = true)
                OutlinedButton(
                    onClick = actions::swapFareDirection,
                    border = SentriThemeDefaults.buttonBorder(color = MaterialTheme.colorScheme.primary),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = SentriThemeDefaults.colors.chipFill,
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(horizontal = 16.dp)
                ) {
                    Icon(
                        painterResource(R.drawable.ic_swap),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.fare_swap_direction))
                }
            }

            is Trip.Valid -> {
                val found = faresFor(fares.items, trip)
                if (found.isEmpty()) {
                    MessageBlock(
                        stringResource(R.string.fare_empty),
                        stringResource(R.string.retry),
                        actions::loadFares
                    )
                } else {
                    found.forEach { fare ->
                        FarePriceCard(fare)
                    }
                    Note(stringResource(R.string.fare_listed_note))
                }
                if (onReportFare != null) {
                    OutlinedButton(
                        onClick = { onReportFare(trip.boarding, trip.alighting) },
                        border = SentriThemeDefaults.buttonBorder(color = MaterialTheme.colorScheme.primary),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SentriThemeDefaults.colors.chipFill,
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Text(stringResource(R.string.report_action_fare))
                    }
                }
            }
        }
    }
}

@Composable
private fun DefaultStopFareCard(
    originName: String,
    destinationName: String,
    fares: List<Fare>
) {
    val ext = SentriThemeDefaults.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = SentriThemeDefaults.cardBorder(),
        elevation = CardDefaults.cardElevation(defaultElevation = if (ext.highContrast) 0.dp else 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "$originName → $destinationName",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            fares.forEachIndexed { idx, fare ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            fare.busType ?: stringResource(R.string.bus_type_other),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            fare.discountedAmount?.let {
                                stringResource(R.string.fare_discounted, it)
                            } ?: stringResource(R.string.fare_discounted_unlisted),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        "₱${fare.regularAmount}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun FarePriceCard(fare: Fare) {
    val ext = SentriThemeDefaults.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = SentriThemeDefaults.cardBorder(),
        elevation = CardDefaults.cardElevation(defaultElevation = if (ext.highContrast) 0.dp else 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    fare.busType ?: stringResource(R.string.bus_type_other),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "₱${fare.regularAmount}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                stringResource(R.string.fare_regular, fare.regularAmount),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                fare.discountedAmount?.let {
                    stringResource(R.string.fare_discounted, it)
                } ?: stringResource(R.string.fare_discounted_unlisted),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StopDropdownField(
    label: Int,
    chosen: Stop?,
    stops: List<Stop>,
    tag: String,
    onChoose: (Stop) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val ext = SentriThemeDefaults.colors
    Box {
        OutlinedButton(
            onClick = { open = true },
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = ext.chipFill,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            border = SentriThemeDefaults.buttonBorder(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag(tag)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    stringResource(
                        label,
                        chosen?.name ?: stringResource(R.string.choose_stop)
                    ),
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    painterResource(R.drawable.ic_dropdown),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            stops.forEach { stop ->
                DropdownMenuItem(
                    text = { Text(stop.name) },
                    onClick = {
                        open = false
                        onChoose(stop)
                    },
                    modifier = Modifier.testTag("$tag-${stop.uuid}")
                )
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp)
            .semantics { heading() }
    )
}

@Composable
private fun Note(text: String, isError: Boolean = false) {
    Text(
        text,
        color = if (isError) MaterialTheme.colorScheme.error
        else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
    )
}
