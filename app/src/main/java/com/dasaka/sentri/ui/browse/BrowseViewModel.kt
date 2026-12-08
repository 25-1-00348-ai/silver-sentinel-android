package com.dasaka.sentri.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasaka.sentri.data.ApiException
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.data.TransitRepository
import java.io.IOException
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
    val selected: Route? = null,
    val stops: Loadable<Stop> = Loadable.Loading
)

class BrowseViewModel(private val repository: TransitRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(BrowseState())
    val state: StateFlow<BrowseState> = mutableState.asStateFlow()

    private var stopsJob: Job? = null

    init {
        loadRoutes()
    }

    fun loadRoutes() {
        mutableState.update { it.copy(routes = Loadable.Loading) }
        viewModelScope.launch {
            val routes = load { repository.routes() }
            mutableState.update { it.copy(routes = routes) }
        }
    }

    fun openRoute(route: Route) {
        // A slow answer for an earlier route must not replace this one's stops.
        stopsJob?.cancel()
        mutableState.update { it.copy(selected = route, stops = Loadable.Loading) }
        stopsJob = viewModelScope.launch {
            val stops = load { repository.stops(route.uuid).sortedBy { it.rank } }
            mutableState.update { it.copy(stops = stops) }
        }
    }

    fun retryStops() {
        mutableState.value.selected?.let(::openRoute)
    }

    fun closeRoute() {
        stopsJob?.cancel()
        mutableState.update { it.copy(selected = null) }
    }

    private suspend fun <T> load(block: suspend () -> List<T>): Loadable<T> = try {
        Loadable.Loaded(block())
    } catch (e: ApiException) {
        Loadable.Failed(e.message)
    } catch (e: IOException) {
        Loadable.Failed(null)
    }
}
