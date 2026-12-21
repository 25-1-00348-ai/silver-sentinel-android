package com.dasaka.sentri.ui.browse

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasaka.sentri.data.ApiException
import com.dasaka.sentri.data.BadReplyException
import com.dasaka.sentri.data.CachedList
import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.Departure
import com.dasaka.sentri.data.Fare
import com.dasaka.sentri.data.LiveEntry
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.data.TransitCache
import com.dasaka.sentri.data.TransitRepository
import com.dasaka.sentri.data.freshestFirst
import java.io.IOException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Loaded<T>(val items: List<T>) : Loadable<T>

    /**
     * [message] is the server's text. Without one, [badReply] tells an unreadable reply apart
     * from a server that could not be reached.
     */
    data class Failed(val message: String?, val badReply: Boolean = false) : Loadable<Nothing>
}

/** Lightweight summary shown on Home route cards and Saved stops. */
data class RouteSummary(
    val departures: List<Departure> = emptyList(),
    val startingFare: String? = null,
    val latestLive: LiveEntry? = null
)

data class BrowseState(
    val routes: Loadable<Route> = Loadable.Loading,
    /** What is typed in the search box. */
    val query: String = "",
    /** The search that [routes] answers; empty for all routes. */
    val searched: String = "",
    val selected: Route? = null,
    val stops: Loadable<Stop> = Loadable.Loading,
    val dayType: DayType = DayType.WEEKDAY,
    val departures: Loadable<Departure> = Loadable.Loading,
    val fares: Loadable<Fare> = Loadable.Loading,
    val live: Loadable<LiveEntry> = Loadable.Loading,
    val boarding: Stop? = null,
    val alighting: Stop? = null,
    /** Non-null when offline and showing cached catalog data from this timestamp. */
    val offlineUpdatedAtMillis: Long? = null,
    /** Stop names seen across opened routes, used to label saved stop favorites. */
    val knownStopNames: Map<String, String> = emptyMap(),
    /** Parent route for each known stop uuid, so tapping a saved stop opens its route. */
    val knownStopRoutes: Map<String, Route> = emptyMap(),
    /** Today's departures, lowest starting fare, and freshest live entry per route uuid. */
    val routeSummaries: Map<String, RouteSummary> = emptyMap(),
    /** True while a manual pull-to-refresh of routes is in flight. */
    val refreshingRoutes: Boolean = false,
    /** True while a manual pull-to-refresh of live entries is in flight. */
    val refreshingLive: Boolean = false
)

/** What the rider can do on the screen. */
interface BrowseActions {
    fun changeQuery(query: String)
    fun search()
    fun clearSearch()
    fun loadRoutes()

    /** Pull-to-refresh on Home: keeps loaded routes visible if the refresh fails. */
    fun refreshRoutes() { loadRoutes() }
    fun openRoute(route: Route)
    fun closeRoute()
    fun loadStops()
    fun chooseDayType(dayType: DayType)
    fun loadDepartures()
    fun loadFares()
    fun loadLive()

    /** Reloads without showing the loading state, and keeps what is shown if it fails. */
    fun refreshLive()

    /** Pull-to-refresh on the Live tab, showing the refresh indicator while loading. */
    fun pullRefreshLive() { refreshLive() }

    /** Ensures saved stop favorites have names and parent routes even before opening each route. */
    fun resolveStopFavorites(stopUuids: Set<String>) {}

    /** Loads lightweight next-departure, starting-fare, and latest-live summaries for Home cards. */
    fun loadRouteSummaries() {}

    /** Swaps boarding/alighting and switches to the reverse corridor route direction when available. */
    fun swapFareDirection() {}
    fun chooseBoarding(stop: Stop)
    fun chooseAlighting(stop: Stop)
}

class BrowseViewModel(
    private val repository: TransitRepository,
    // Brings the rider back to the same place after Android ends the app in the background.
    private val saved: SavedStateHandle = SavedStateHandle(),
    private val today: () -> DayOfWeek = { LocalDate.now(ZoneId.of("Asia/Manila")).dayOfWeek },
    private val cache: TransitCache? = null,
    private val nowMillis: () -> Long = System::currentTimeMillis
) : ViewModel(), BrowseActions {
    private val mutableState = MutableStateFlow(restore())
    val state: StateFlow<BrowseState> = mutableState.asStateFlow()

    // Each load cancels the one before it, so a slow old answer cannot replace a newer one.
    private var routesJob: Job? = null
    private var stopsJob: Job? = null
    private var departuresJob: Job? = null
    private var faresJob: Job? = null
    private var liveJob: Job? = null
    private var summariesJob: Job? = null
    private var pendingSwappedTrip: Pair<Stop?, Stop?>? = null

    init {
        loadRoutes()
        if (mutableState.value.selected != null) loadRoute()
    }

    override fun changeQuery(query: String) {
        change { it.copy(query = query.take(MAX_SEARCH_LENGTH)) }
    }

    override fun search() {
        change { it.copy(searched = searchTerm(it.query)) }
        loadRoutes()
    }

    override fun clearSearch() {
        changeQuery("")
        search()
    }

    override fun loadRoutes() {
        routesJob?.cancel()
        val searched = mutableState.value.searched
        mutableState.update { it.copy(routes = Loadable.Loading) }
        routesJob = viewModelScope.launch {
            val (routes, cachedAt) = fetchRoutes(searched)
            val (cachedNames, cachedRoutes) = if (routes is Loadable.Loaded) {
                cachedStopCatalog(routes.items)
            } else {
                emptyMap<String, String>() to emptyMap<String, Route>()
            }
            mutableState.update {
                it.copy(
                    routes = routes,
                    offlineUpdatedAtMillis = if (routes is Loadable.Loaded) cachedAt else it.offlineUpdatedAtMillis,
                    knownStopNames = cachedNames + it.knownStopNames,
                    knownStopRoutes = cachedRoutes + it.knownStopRoutes
                )
            }
        }
    }

    override fun refreshRoutes() {
        routesJob?.cancel()
        val searched = mutableState.value.searched
        mutableState.update { it.copy(refreshingRoutes = true) }
        routesJob = viewModelScope.launch {
            try {
                val (routes, cachedAt) = fetchRoutes(searched)
                mutableState.update {
                    if (routes is Loadable.Failed && it.routes is Loadable.Loaded) {
                        it.copy(refreshingRoutes = false)
                    } else {
                        it.copy(
                            routes = routes,
                            offlineUpdatedAtMillis = if (routes is Loadable.Loaded) cachedAt else it.offlineUpdatedAtMillis,
                            refreshingRoutes = false
                        )
                    }
                }
            } finally {
                mutableState.update { it.copy(refreshingRoutes = false) }
            }
        }
    }

    private suspend fun fetchRoutes(searched: String) = loadWithCache(
        fetch = { repository.routes(searched) },
        onSave = { items -> if (searched.isEmpty()) cache?.saveRoutes(items, nowMillis()) },
        onFallback = {
            cache?.routes()?.let { cached ->
                val matched = if (searched.isEmpty()) cached.items
                else cached.items.filter { it.name.contains(searched, ignoreCase = true) }
                CachedList(matched, cached.updatedAtMillis)
            }
        }
    )

    override fun openRoute(route: Route) {
        change {
            it.copy(
                selected = route,
                dayType = defaultDayType(today()),
                boarding = null,
                alighting = null
            )
        }
        loadRoute()
    }

    private fun loadRoute() {
        loadStops()
        loadDepartures()
        loadFares()
        loadLive()
    }

    override fun closeRoute() {
        liveJob?.cancel()
        stopsJob?.cancel()
        departuresJob?.cancel()
        faresJob?.cancel()
        change { it.copy(selected = null) }
    }

    override fun loadStops() {
        val route = mutableState.value.selected ?: return
        stopsJob?.cancel()
        mutableState.update { it.copy(stops = Loadable.Loading) }
        stopsJob = viewModelScope.launch {
            val (stops, cachedAt) = loadWithCache(
                fetch = { repository.stops(route.uuid).sortedBy { it.rank } },
                onSave = { items -> cache?.saveStops(route.uuid, items, nowMillis()) },
                onFallback = { cache?.stops(route.uuid) }
            )
            change { state ->
                if (stops !is Loadable.Loaded) return@change state.copy(stops = stops)
                val swapped = pendingSwappedTrip
                pendingSwappedTrip = null
                val nextBoarding = if (swapped != null) {
                    matchStop(stops.items, swapped.first)
                } else {
                    stops.items.find { it.uuid == state.boarding?.uuid }
                }
                val nextAlighting = if (swapped != null) {
                    matchStop(stops.items, swapped.second)
                } else {
                    stops.items.find { it.uuid == state.alighting?.uuid }
                }
                // A chosen stop that is no longer on the route is cleared.
                state.copy(
                    stops = stops,
                    boarding = nextBoarding,
                    alighting = nextAlighting,
                    offlineUpdatedAtMillis = cachedAt,
                    knownStopNames = state.knownStopNames + stops.items.associate { it.uuid to it.name },
                    knownStopRoutes = state.knownStopRoutes + stops.items.associate { it.uuid to route }
                )
            }
        }
    }

    override fun resolveStopFavorites(stopUuids: Set<String>) {
        if (stopUuids.isEmpty()) return
        val routes = (mutableState.value.routes as? Loadable.Loaded)?.items.orEmpty()
        if (routes.isEmpty()) return
        val missing = stopUuids - mutableState.value.knownStopNames.keys
        if (missing.isEmpty()) return
        viewModelScope.launch {
            val foundNames = mutableMapOf<String, String>()
            val foundRoutes = mutableMapOf<String, Route>()
            for (route in routes) {
                if (missing.all { it in foundNames }) break
                val stops = cache?.stops(route.uuid)?.items ?: try {
                    repository.stops(route.uuid).sortedBy { it.rank }.also {
                        cache?.saveStops(route.uuid, it, nowMillis())
                    }
                } catch (_: Exception) {
                    continue
                }
                stops.forEach { stop ->
                    foundNames[stop.uuid] = stop.name
                    foundRoutes.putIfAbsent(stop.uuid, route)
                }
            }
            if (foundNames.isNotEmpty()) {
                mutableState.update { state ->
                    state.copy(
                        knownStopNames = state.knownStopNames + foundNames,
                        knownStopRoutes = state.knownStopRoutes + foundRoutes
                    )
                }
            }
        }
    }

    override fun loadRouteSummaries() {
        val routes = (mutableState.value.routes as? Loadable.Loaded)?.items.orEmpty()
        if (routes.isEmpty()) return
        val dayType = defaultDayType(today())
        summariesJob?.cancel()
        summariesJob = viewModelScope.launch {
            val updated = mutableMapOf<String, RouteSummary>()
            val foundNames = mutableMapOf<String, String>()
            val foundRoutes = mutableMapOf<String, Route>()
            for (route in routes) {
                val stops = runCatching {
                    repository.stops(route.uuid).sortedBy { it.rank }.also {
                        cache?.saveStops(route.uuid, it, nowMillis())
                    }
                }.getOrElse { cache?.stops(route.uuid)?.items.orEmpty() }
                stops.forEach { stop ->
                    foundNames[stop.uuid] = stop.name
                    foundRoutes.putIfAbsent(stop.uuid, route)
                }
                val rawDepartures = runCatching { repository.departures(route.uuid, dayType) }
                    .getOrElse { cache?.departures(route.uuid, dayType)?.items.orEmpty() }
                val departures = if (stops.isNotEmpty()) {
                    originDepartures(rawDepartures, stops)
                } else {
                    rawDepartures.sortedBy { it.time }
                }
                val fares = runCatching { repository.fares(route.uuid) }
                    .getOrElse { cache?.fares(route.uuid)?.items.orEmpty() }
                val live = runCatching { repository.live(route.uuid) }.getOrElse { emptyList() }
                val startingFare = fares
                    .minByOrNull { it.regularAmount.toDoubleOrNull() ?: Double.MAX_VALUE }
                    ?.regularAmount
                val latestLive = live.freshestFirst().firstOrNull()
                updated[route.uuid] = RouteSummary(
                    departures = departures,
                    startingFare = startingFare,
                    latestLive = latestLive
                )
            }
            mutableState.update {
                it.copy(
                    routeSummaries = it.routeSummaries + updated,
                    knownStopNames = it.knownStopNames + foundNames,
                    knownStopRoutes = it.knownStopRoutes + foundRoutes
                )
            }
        }
    }

    override fun swapFareDirection() {
        val current = mutableState.value
        val reverse = findReverseRoute(current)
        if (reverse != null) {
            pendingSwappedTrip = current.alighting to current.boarding
            openRoute(reverse)
        } else if (current.boarding != null && current.alighting != null &&
            current.boarding.rank > current.alighting.rank
        ) {
            change { it.copy(boarding = it.alighting, alighting = it.boarding) }
        }
    }

    private fun findReverseRoute(current: BrowseState): Route? {
        val selected = current.selected ?: return null
        val routes = (current.routes as? Loadable.Loaded)?.items.orEmpty()
        return routes.find {
            it.uuid != selected.uuid &&
                it.originName.equals(selected.destinationName, ignoreCase = true) &&
                it.destinationName.equals(selected.originName, ignoreCase = true)
        } ?: routes.find { it.uuid != selected.uuid }
    }

    private fun matchStop(stops: List<Stop>, target: Stop?): Stop? {
        if (target == null) return null
        return stops.find { it.uuid == target.uuid }
            ?: stops.find { it.name.equals(target.name, ignoreCase = true) }
    }

    private fun cachedStopCatalog(routes: List<Route>): Pair<Map<String, String>, Map<String, Route>> {
        val names = mutableMapOf<String, String>()
        val stopRoutes = mutableMapOf<String, Route>()
        routes.forEach { route ->
            cache?.stops(route.uuid)?.items?.forEach { stop ->
                names[stop.uuid] = stop.name
                stopRoutes.putIfAbsent(stop.uuid, route)
            }
        }
        return names to stopRoutes
    }

    override fun chooseDayType(dayType: DayType) {
        change { it.copy(dayType = dayType) }
        loadDepartures()
    }

    override fun loadDepartures() {
        val route = mutableState.value.selected ?: return
        val dayType = mutableState.value.dayType
        departuresJob?.cancel()
        mutableState.update { it.copy(departures = Loadable.Loading) }
        departuresJob = viewModelScope.launch {
            val (departures, cachedAt) = loadWithCache(
                fetch = { repository.departures(route.uuid, dayType) },
                onSave = { items -> cache?.saveDepartures(route.uuid, dayType, items, nowMillis()) },
                onFallback = { cache?.departures(route.uuid, dayType) }
            )
            mutableState.update {
                it.copy(
                    departures = departures,
                    offlineUpdatedAtMillis = cachedAt ?: it.offlineUpdatedAtMillis.takeIf { departures !is Loadable.Loaded }
                )
            }
        }
    }

    override fun loadFares() {
        val route = mutableState.value.selected ?: return
        faresJob?.cancel()
        mutableState.update { it.copy(fares = Loadable.Loading) }
        faresJob = viewModelScope.launch {
            val (fares, cachedAt) = loadWithCache(
                fetch = { repository.fares(route.uuid) },
                onSave = { items -> cache?.saveFares(route.uuid, items, nowMillis()) },
                onFallback = { cache?.fares(route.uuid) }
            )
            mutableState.update {
                it.copy(
                    fares = fares,
                    offlineUpdatedAtMillis = cachedAt ?: it.offlineUpdatedAtMillis.takeIf { fares !is Loadable.Loaded }
                )
            }
        }
    }

    override fun loadLive() {
        val route = mutableState.value.selected ?: return
        liveJob?.cancel()
        mutableState.update { it.copy(live = Loadable.Loading) }
        liveJob = viewModelScope.launch {
            val live = load { repository.live(route.uuid) }
            mutableState.update { it.copy(live = live) }
        }
    }

    override fun refreshLive() = reloadLive(showIndicator = false)

    override fun pullRefreshLive() = reloadLive(showIndicator = true)

    private fun reloadLive(showIndicator: Boolean) {
        val route = mutableState.value.selected ?: return
        liveJob?.cancel()
        if (showIndicator) mutableState.update { it.copy(refreshingLive = true) }
        liveJob = viewModelScope.launch {
            try {
                val live = load { repository.live(route.uuid) }
                // A failed refresh should not wipe out entries the rider is reading.
                mutableState.update {
                    if (live is Loadable.Failed && it.live is Loadable.Loaded) {
                        it.copy(refreshingLive = false)
                    } else {
                        it.copy(live = live, refreshingLive = false)
                    }
                }
            } finally {
                if (showIndicator) mutableState.update { it.copy(refreshingLive = false) }
            }
        }
    }

    override fun chooseBoarding(stop: Stop) {
        updateTripStops(boarding = stop, alighting = mutableState.value.alighting)
    }

    override fun chooseAlighting(stop: Stop) {
        updateTripStops(boarding = mutableState.value.boarding, alighting = stop)
    }

    /**
     * Updates boarding/alighting stops. If the rider picks a boarding stop that comes after
     * their alighting stop on this direction, automatically switches to the reverse corridor
     * route (when available) so they immediately see the fare instead of a direction error.
     */
    private fun updateTripStops(boarding: Stop?, alighting: Stop?) {
        if (boarding != null && alighting != null && boarding.rank > alighting.rank) {
            val reverse = findReverseRoute(mutableState.value)
            if (reverse != null) {
                pendingSwappedTrip = boarding to alighting
                openRoute(reverse)
                return
            }
        }
        change { it.copy(boarding = boarding, alighting = alighting) }
    }

    /** Updates the state and remembers the rider's choices. */
    private fun change(transform: (BrowseState) -> BrowseState) {
        mutableState.update(transform)
        val state = mutableState.value
        saved["query"] = state.query
        saved["searched"] = state.searched
        saved["route"] = state.selected?.run {
            arrayListOf(uuid, code, name, originName, destinationName)
        }
        saved["dayType"] = state.dayType.name
        saved["boarding"] = state.boarding?.saved()
        saved["alighting"] = state.alighting?.saved()
    }

    private fun restore() = BrowseState(
        query = saved["query"] ?: "",
        searched = saved["searched"] ?: "",
        selected = saved.get<ArrayList<String>>("route")?.let {
            Route(it[0], it[1], it[2], it[3], it[4])
        },
        dayType = saved.get<String>("dayType")?.let(DayType::valueOf) ?: DayType.WEEKDAY,
        boarding = stop("boarding"),
        alighting = stop("alighting")
    )

    private fun Stop.saved() = arrayListOf(uuid, name, rank.toString())

    private fun stop(key: String): Stop? =
        saved.get<ArrayList<String>>(key)?.let { Stop(it[0], it[1], it[2].toInt()) }

    private suspend fun <T> load(block: suspend () -> List<T>): Loadable<T> = try {
        Loadable.Loaded(block())
    } catch (e: ApiException) {
        Loadable.Failed(e.message)
    } catch (e: BadReplyException) {
        Loadable.Failed(null, badReply = true)
    } catch (e: IOException) {
        Loadable.Failed(null)
    }

    private suspend fun <T> loadWithCache(
        fetch: suspend () -> List<T>,
        onSave: (List<T>) -> Unit,
        onFallback: () -> CachedList<T>?
    ): Pair<Loadable<T>, Long?> = try {
        val items = fetch()
        onSave(items)
        Loadable.Loaded(items) to null
    } catch (e: ApiException) {
        Loadable.Failed(e.message) to null
    } catch (e: BadReplyException) {
        Loadable.Failed(null, badReply = true) to null
    } catch (e: IOException) {
        val cached = onFallback()
        if (cached != null) Loadable.Loaded(cached.items) to cached.updatedAtMillis
        else Loadable.Failed(null) to null
    }
}
