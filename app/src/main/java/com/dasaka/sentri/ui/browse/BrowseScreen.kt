package com.dasaka.sentri.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dasaka.sentri.R
import com.dasaka.sentri.data.Route

/** Guest browsing: the route list, then the stops of the chosen route. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    state: BrowseState,
    onOpenRoute: (Route) -> Unit,
    onBack: () -> Unit,
    onRetryRoutes: () -> Unit,
    onRetryStops: () -> Unit
) {
    val selected = state.selected
    BackHandler(enabled = selected != null, onBack = onBack)
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(selected?.name ?: stringResource(R.string.routes_title)) },
                navigationIcon = {
                    if (selected != null) {
                        TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
                    }
                }
            )
        }
    ) { insets ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(insets)
        if (selected == null) {
            Content(state.routes, R.string.routes_empty, onRetryRoutes, modifier) { routes ->
                LazyColumn(modifier) {
                    items(routes, key = { it.uuid }) { route ->
                        ListItem(
                            headlineContent = { Text(route.name) },
                            supportingContent = {
                                Text(
                                    stringResource(
                                        R.string.route_direction,
                                        route.originName,
                                        route.destinationName
                                    )
                                )
                            },
                            modifier = Modifier.clickable(role = Role.Button) {
                                onOpenRoute(route)
                            }
                        )
                        HorizontalDivider()
                    }
                }
            }
        } else {
            Content(state.stops, R.string.stops_empty, onRetryStops, modifier) { stops ->
                LazyColumn(modifier) {
                    items(stops, key = { it.uuid }) { stop ->
                        ListItem(
                            headlineContent = { Text(stop.name) },
                            leadingContent = { Text(stop.rank.toString()) }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

/** The loading, failed and empty states shared by both lists. */
@Composable
private fun <T> Content(
    value: Loadable<T>,
    emptyText: Int,
    onRetry: () -> Unit,
    modifier: Modifier,
    list: @Composable (List<T>) -> Unit
) {
    when (value) {
        Loadable.Loading -> Centered(modifier) {
            val label = stringResource(R.string.loading)
            CircularProgressIndicator(Modifier.semantics { contentDescription = label })
        }

        is Loadable.Failed -> Centered(modifier) {
            Text(
                value.message ?: stringResource(R.string.error_offline),
                textAlign = TextAlign.Center
            )
            Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
        }

        is Loadable.Loaded -> if (value.items.isEmpty()) {
            Centered(modifier) {
                Text(stringResource(emptyText))
                Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
            }
        } else {
            list(value.items)
        }
    }
}

@Composable
private fun Centered(modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        content()
    }
}
