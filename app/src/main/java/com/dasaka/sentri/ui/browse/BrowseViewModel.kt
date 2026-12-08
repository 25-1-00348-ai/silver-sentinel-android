package com.dasaka.sentri.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasaka.sentri.data.ApiException
import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.Departure
import com.dasaka.sentri.data.Fare
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.data.TransitRepository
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

    /** [message] is the server's text, or null when the server could not be reached. */
    data class Failed(val message: String?) : Loadable<Nothing>
}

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
    val boarding: Stop? = null,
    val alighting: Stop? = null
)

/** What the rider can do on the screen. */
interface BrowseActions {
    fun changeQuery(query: String)
    fun search()
    fun clearSearch()
    fun loadRoutes()
    fun openRoute(route: Route)
    fun closeRoute()
    fun loadStops()
    fun chooseDayType(dayType: DayType)
    fun loadDepartures()
    fun loadFares()
    fun chooseBoarding(stop: Stop)
    fun chooseAlighting(stop: Stop)
}

class BrowseViewModel(
    private val repository: TransitRepository,
    private val today: () -> DayOfWeek = { LocalDate.now(ZoneId.of("Asia/Manila")).dayOfWeek }
) : ViewModel(), BrowseActions {
    private val mutableState = MutableStateFlow(BrowseState())
    val state: StateFlow<BrowseState> = mutableState.asStateFlow()

    // Each load cancels the one before it, so a slow old answer cannot replace a newer one.
    private var routesJob: Job? = null
    private var stopsJob: Job? = null
    private var departuresJob: Job? = null
    private var faresJob: Job? = null

    init {
        loadRoutes()
    }

    override fun changeQuery(query: String) {
        mutableState.update { it.copy(query = query.take(MAX_SEARCH_LENGTH)) }
    }

    override fun search() {
        mutableState.update { it.copy(searched = searchTerm(it.query)) }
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
            val routes = load { repository.routes(searched) }
            mutableState.update { it.copy(routes = routes) }
        }
    }

    override fun openRoute(route: Route) {
        mutableState.update {
            it.copy(
                selected = route,
                dayType = defaultDayType(today()),
                boarding = null,
                alighting = null
            )
        }
        loadStops()
        loadDepartures()
        loadFares()
    }

    override fun closeRoute() {
        stopsJob?.cancel()
        departuresJob?.cancel()
        faresJob?.cancel()
        mutableState.update { it.copy(selected = null) }
    }

    override fun loadStops() {
        val route = mutableState.value.selected ?: return
        stopsJob?.cancel()
        mutableState.update { it.copy(stops = Loadable.Loading) }
        stopsJob = viewModelScope.launch {
            val stops = load { repository.stops(route.uuid).sortedBy { it.rank } }
            mutableState.update { it.copy(stops = stops) }
        }
    }

    override fun chooseDayType(dayType: DayType) {
        mutableState.update { it.copy(dayType = dayType) }
        loadDepartures()
    }

    override fun loadDepartures() {
        val route = mutableState.value.selected ?: return
        val dayType = mutableState.value.dayType
        departuresJob?.cancel()
        mutableState.update { it.copy(departures = Loadable.Loading) }
        departuresJob = viewModelScope.launch {
            val departures = load { repository.departures(route.uuid, dayType) }
            mutableState.update { it.copy(departures = departures) }
        }
    }

    override fun loadFares() {
        val route = mutableState.value.selected ?: return
        faresJob?.cancel()
        mutableState.update { it.copy(fares = Loadable.Loading) }
        faresJob = viewModelScope.launch {
            val fares = load { repository.fares(route.uuid) }
            mutableState.update { it.copy(fares = fares) }
        }
    }

    override fun chooseBoarding(stop: Stop) {
        mutableState.update { it.copy(boarding = stop) }
    }

    override fun chooseAlighting(stop: Stop) {
        mutableState.update { it.copy(alighting = stop) }
    }

    private suspend fun <T> load(block: suspend () -> List<T>): Loadable<T> = try {
        Loadable.Loaded(block())
    } catch (e: ApiException) {
        Loadable.Failed(e.message)
    } catch (e: IOException) {
        Loadable.Failed(null)
    }
}
