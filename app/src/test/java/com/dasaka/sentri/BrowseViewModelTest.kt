package com.dasaka.sentri

import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.data.TransitRepository
import com.dasaka.sentri.ui.browse.BrowseViewModel
import com.dasaka.sentri.ui.browse.Loadable
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BrowseViewModelTest {
    private val route = Route("r1", "C", "Route", "A", "B")

    private class FakeRepository(var routes: () -> List<Route>) : TransitRepository {
        override suspend fun routes() = routes.invoke()
        override suspend fun stops(routeUuid: String) =
            listOf(Stop("s2", "Second", 2), Stop("s1", "First", 1))
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun failureCanBeRetried() {
        val repository = FakeRepository { throw IOException("offline") }
        val viewModel = BrowseViewModel(repository)
        assertEquals(Loadable.Failed(null), viewModel.state.value.routes)

        repository.routes = { listOf(route) }
        viewModel.loadRoutes()

        assertEquals(Loadable.Loaded(listOf(route)), viewModel.state.value.routes)
    }

    @Test
    fun openingARouteShowsItsStopsInRankOrder() {
        val viewModel = BrowseViewModel(FakeRepository { listOf(route) })

        viewModel.openRoute(route)

        val stops = viewModel.state.value.stops as Loadable.Loaded
        assertEquals(listOf("First", "Second"), stops.items.map { it.name })

        viewModel.closeRoute()
        assertEquals(null, viewModel.state.value.selected)
    }
}
