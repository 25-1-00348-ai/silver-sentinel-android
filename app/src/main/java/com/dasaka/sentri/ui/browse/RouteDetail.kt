package com.dasaka.sentri.ui.browse

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.dasaka.sentri.R
import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.Departure
import com.dasaka.sentri.data.Fare
import com.dasaka.sentri.data.LiveEntry
import com.dasaka.sentri.data.ResponseKind
import com.dasaka.sentri.ui.account.ReportAccess
import com.dasaka.sentri.ui.account.Reporting
import com.dasaka.sentri.ui.account.ResponseProblem
import com.dasaka.sentri.ui.account.ResponseStatus
import com.dasaka.sentri.ui.favorites.FavoriteActions
import com.dasaka.sentri.data.LiveValue
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import java.time.LocalDateTime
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
    onReportFare: ((origin: Stop?, destination: Stop?) -> Unit)? = null
) {
    var tab by rememberSaveable(route.uuid) { mutableIntStateOf(0) }
    // Moves on while the screen is open, so a departed bus stops being "next".
    val now by produceState(clock()) {
        while (true) {
            delay(30_000)
            value = clock()
        }
    }
    if (tab == 0) PollWhileVisible(livePollMillis, actions::refreshLive)
    Column(Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
            TABS.forEachIndexed { index, label ->
                Tab(
                    selected = tab == index,
                    onClick = { tab = index },
                    text = { Text(stringResource(label)) }
                )
            }
        }
        // A separate list for each tab, so each starts at its own top.
        key(tab) {
            val list: @Composable () -> Unit = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(ROUTE_DETAIL_TAG),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    when (tab) {
                        0 -> liveSection(
                            state = state,
                            actions = actions,
                            now = now,
                            reporting = reporting,
                            onReport = onReport,
                            onOpenTimes = { tab = 1 }
                        )
                        1 -> departuresSection(route, state, actions, now)
                        2 -> fareSection(state, actions, reporting, onReportFare)
                        else -> stopsSection(state, actions, favorites)
                    }
                }
            }
            if (tab == 0) {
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
                            // Keep the indicator visible briefly even when instant demo data finishes in <1 ms.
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
            } else {
                list()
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
    onReport: (() -> Unit)?,
    onOpenTimes: () -> Unit
) {
    item {
        Heading(stringResource(R.string.live_title))
        Note(stringResource(R.string.live_note))
        if (onReport != null && reporting?.access != ReportAccess.NONE) {
            Button(
                onClick = onReport,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Text(stringResource(R.string.report_action_new))
            }
        }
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
private fun ScheduleFallbackCard(nextScheduled: Departure?, onOpenTimes: () -> Unit) {
    Card(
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
            OutlinedButton(onClick = onOpenTimes, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.live_view_schedules))
            }
        }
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
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            // One item for a screen reader, instead of a handful of loose texts.
            .semantics(mergeDescendants = true) {}
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(liveLabel(entry.value)),
                style = MaterialTheme.typography.titleMedium
            )
            val where = listOfNotNull(
                stopName?.let { stringResource(R.string.live_at, it) },
                entry.busType
            )
            if (where.isNotEmpty()) Text(where.joinToString(" · "))
            Text(
                stringResource(R.string.live_reported, ageText(ageOf(entry.ageSeconds))),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // Words, not only color, say how far to trust an entry.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (entry.verified) {
                    Badge(R.string.live_verified, filled = true)
                } else {
                    Badge(R.string.live_unconfirmed, filled = false)
                }
                if (entry.stale) Badge(R.string.live_stale, filled = false)
            }
            if (entry.stale) {
                Text(stringResource(R.string.live_stale_note))
                nextScheduled?.let { dep ->
                    val text = dep.busType?.let {
                        stringResource(R.string.live_next_scheduled_bus, timeLabel(dep.time), it)
                    } ?: stringResource(R.string.live_next_scheduled, timeLabel(dep.time))
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
                if (onOpenTimes != null) {
                    OutlinedButton(onClick = onOpenTimes) {
                        Text(stringResource(R.string.live_view_schedules))
                    }
                }
            }
            val reportUuid = entry.reportUuid
            // A stale entry is not worth confirming, and a card with no report cannot be answered.
            if (reporting != null && reportUuid != null && !entry.stale) {
                Respond(
                    reporting = reporting,
                    reportUuid = reportUuid,
                    what = stringResource(liveLabel(entry.value)),
                    promptStillTrue = needsStillTruePrompt(entry)
                )
            }
        }
    }
}

/** "Still true", "Wrong", and "Flag", or the reason they are not offered. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Respond(
    reporting: Reporting,
    reportUuid: String,
    what: String,
    promptStillTrue: Boolean
) {
    when (reporting.access) {
        ReportAccess.NONE -> Unit
        ReportAccess.SIGN_IN -> Note(stringResource(R.string.respond_sign_in))
        ReportAccess.NOTICE -> Note(stringResource(R.string.respond_notice))
        ReportAccess.ALLOWED -> {
            val status = reporting.responses[reportUuid]
            when {
                status is ResponseStatus.Done -> Note(
                    stringResource(
                        when (status.kind) {
                            ResponseKind.CONFIRM -> R.string.respond_done_true
                            ResponseKind.DISPUTE -> R.string.respond_done_wrong
                            ResponseKind.FLAG -> R.string.respond_done_flag
                        }
                    )
                )
                status is ResponseStatus.Problem && status.problem in FINAL_PROBLEMS ->
                    Note(problemText(status))
                else -> {
                    if (promptStillTrue) {
                        Text(
                            stringResource(R.string.respond_still_true_prompt),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    (status as? ResponseStatus.Problem)?.let {
                        Text(problemText(it), color = MaterialTheme.colorScheme.error)
                    }
                    val sending = status == ResponseStatus.Sending
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val stillTrue = stringResource(R.string.respond_still_true_for, what)
                        val wrong = stringResource(R.string.respond_wrong_for, what)
                        val flag = stringResource(R.string.respond_flag_for, what)
                        OutlinedButton(
                            onClick = { reporting.onRespond(reportUuid, ResponseKind.CONFIRM) },
                            enabled = !sending,
                            modifier = Modifier.semantics { contentDescription = stillTrue }
                        ) { Text(stringResource(R.string.respond_still_true)) }
                        OutlinedButton(
                            onClick = { reporting.onRespond(reportUuid, ResponseKind.DISPUTE) },
                            enabled = !sending,
                            modifier = Modifier.semantics { contentDescription = wrong }
                        ) { Text(stringResource(R.string.respond_wrong)) }
                        OutlinedButton(
                            onClick = { reporting.onRespond(reportUuid, ResponseKind.FLAG) },
                            enabled = !sending,
                            modifier = Modifier.semantics { contentDescription = flag }
                        ) { Text(stringResource(R.string.respond_flag)) }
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

@Composable
private fun Badge(label: Int, filled: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (filled) colors.primaryContainer else colors.surface,
        contentColor = if (filled) colors.onPrimaryContainer else colors.onSurface,
        border = if (filled) null else BorderStroke(1.dp, colors.outline)
    ) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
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
            items(stops.items, key = { "stop-${it.uuid}" }) { stop ->
                val saved = favorites?.isStopSaved(stop.uuid) == true
                ListItem(
                    headlineContent = { Text(stop.name) },
                    leadingContent = { RankBadge(stop.rank) },
                    trailingContent = if (favorites != null && favorites.signedIn) {
                        {
                            IconButton(onClick = { favorites.onToggleStop(stop.uuid) }) {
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
                    } else null
                )
                HorizontalDivider()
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
        // The stops say which departures leave from the start, so wait for them.
        is Loadable.Loaded -> when (val stops = state.stops) {
            Loadable.Loading -> item { LoadingBlock() }
            is Loadable.Failed -> item { FailedBlock(stops, actions::loadStops) }
            is Loadable.Loaded -> {
                val fromStart = originDepartures(departures.items, stops.items)
                // "Next" only means something for today's schedule.
                if (fromStart.isNotEmpty() && state.dayType == defaultDayType(now.dayOfWeek)) {
                    item { NextDeparture(nextDeparture(fromStart, now.toLocalTime())) }
                }
                departureRows(fromStart, actions)
            }
        }
    }
}

private fun LazyListScope.departureRows(fromStart: List<Departure>, actions: BrowseActions) {
    if (fromStart.isEmpty()) {
        item {
            MessageBlock(
                stringResource(R.string.departures_empty),
                stringResource(R.string.retry),
                actions::loadDepartures
            )
        }
    } else {
        items(fromStart, key = { "departure-${it.uuid}" }) { departure ->
            ListItem(
                headlineContent = { Text(timeLabel(departure.time)) },
                supportingContent = departure.busType?.let { name -> { Text(name) } }
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun NextDeparture(next: Departure?) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                next?.let { stringResource(R.string.next_departure, timeLabel(it.time)) }
                    ?: stringResource(R.string.next_departure_none),
                style = MaterialTheme.typography.titleLarge
            )
            Text(stringResource(R.string.next_departure_note))
        }
    }
}

@Composable
private fun RankBadge(rank: Int) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    ) {
        // Grows with the text size instead of clipping the number.
        Text(
            rank.toString(),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .defaultMinSize(minWidth = 32.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayChips(selected: DayType, onChoose: (DayType) -> Unit) {
    // Wraps onto more lines when the text is large.
    FlowRow(
        modifier = Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DayType.entries.forEach { day ->
            val label = when (day) {
                DayType.WEEKDAY -> R.string.day_weekday
                DayType.SATURDAY -> R.string.day_saturday
                DayType.SUNDAY_HOLIDAY -> R.string.day_sunday_holiday
            }
            FilterChip(
                selected = day == selected,
                onClick = { onChoose(day) },
                label = { Text(stringResource(label)) }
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
        StopPicker(R.string.boarding, state.boarding, stops, BOARDING_TAG, actions::chooseBoarding)
        StopPicker(
            R.string.alighting,
            state.alighting,
            stops,
            ALIGHTING_TAG,
            actions::chooseAlighting
        )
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
    // Announced by screen readers when the choice of stops changes the answer.
    Column(
        Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        when (val trip = trip(state.boarding, state.alighting)) {
            Trip.Incomplete -> Note(stringResource(R.string.fare_choose_stops))
            Trip.SameStop -> Note(stringResource(R.string.fare_same_stop), isError = true)
            Trip.WrongDirection ->
                Note(stringResource(R.string.fare_wrong_direction), isError = true)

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
                        ListItem(
                            headlineContent = {
                                Text(fare.busType ?: stringResource(R.string.bus_type_other))
                            },
                            supportingContent = {
                                Column {
                                    Text(
                                        stringResource(R.string.fare_regular, fare.regularAmount)
                                    )
                                    Text(
                                        fare.discountedAmount?.let {
                                            stringResource(R.string.fare_discounted, it)
                                        } ?: stringResource(R.string.fare_discounted_unlisted)
                                    )
                                }
                            }
                        )
                    }
                    Note(stringResource(R.string.fare_listed_note))
                }
                if (onReportFare != null) {
                    OutlinedButton(
                        onClick = { onReportFare(trip.boarding, trip.alighting) },
                        modifier = Modifier
                            .fillMaxWidth()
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
private fun StopPicker(
    label: Int,
    chosen: Stop?,
    stops: List<Stop>,
    tag: String,
    onChoose: (Stop) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(horizontal = 16.dp)) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier
                .fillMaxWidth()
                .testTag(tag)
        ) {
            Text(
                stringResource(
                    label,
                    chosen?.name ?: stringResource(R.string.choose_stop)
                )
            )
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
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp)
            .semantics { heading() }
    )
}

@Composable
private fun Note(text: String, isError: Boolean = false) {
    Text(
        text,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
    )
}
