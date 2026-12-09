package com.dasaka.sentri.ui.browse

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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dasaka.sentri.R
import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.Departure
import com.dasaka.sentri.data.Fare
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import java.time.LocalDateTime
import kotlinx.coroutines.delay

/** Tags for the screen test. */
const val ROUTE_DETAIL_TAG = "route_detail"
const val BOARDING_TAG = "boarding"
const val ALIGHTING_TAG = "alighting"

private val TABS = listOf(R.string.tab_times, R.string.tab_fare, R.string.tab_stops)

/** Each tab is one scrolling list, so large text and small screens can reach everything. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteDetail(
    route: Route,
    state: BrowseState,
    actions: BrowseActions,
    clock: () -> LocalDateTime
) {
    var tab by rememberSaveable(route.uuid) { mutableIntStateOf(0) }
    // Moves on while the screen is open, so a departed bus stops being "next".
    val now by produceState(clock()) {
        while (true) {
            delay(30_000)
            value = clock()
        }
    }
    Column(Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = tab) {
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(ROUTE_DETAIL_TAG),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                when (tab) {
                    0 -> departuresSection(route, state, actions, now)
                    1 -> fareSection(state, actions)
                    else -> stopsSection(state, actions)
                }
            }
        }
    }
}

private fun LazyListScope.stopsSection(state: BrowseState, actions: BrowseActions) {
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
                ListItem(
                    headlineContent = { Text(stop.name) },
                    leadingContent = { RankBadge(stop.rank) }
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

private fun LazyListScope.fareSection(state: BrowseState, actions: BrowseActions) {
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
            is Loadable.Loaded -> FareResult(state, fares, actions)
        }
    }
}

@Composable
private fun FareResult(
    state: BrowseState,
    fares: Loadable.Loaded<Fare>,
    actions: BrowseActions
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
