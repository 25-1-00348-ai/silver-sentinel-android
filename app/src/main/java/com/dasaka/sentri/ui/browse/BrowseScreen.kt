package com.dasaka.sentri.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.dasaka.sentri.R

/** Guest browsing: search the routes, then see one route's stops, departures and fares. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(state: BrowseState, actions: BrowseActions) {
    val selected = state.selected
    BackHandler(enabled = selected != null, onBack = actions::closeRoute)
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(selected?.name ?: stringResource(R.string.routes_title)) },
                navigationIcon = {
                    if (selected != null) {
                        TextButton(onClick = actions::closeRoute) {
                            Text(stringResource(R.string.back))
                        }
                    }
                }
            )
        }
    ) { insets ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(insets)
            .imePadding()
        if (selected == null) {
            RouteList(state, actions, modifier)
        } else {
            RouteDetail(selected, state, actions, modifier)
        }
    }
}

@Composable
private fun RouteList(state: BrowseState, actions: BrowseActions, modifier: Modifier) {
    Column(modifier) {
        SearchBar(state, actions)
        LazyColumn(Modifier.fillMaxSize()) {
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
                                actions.openRoute(route)
                            }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchBar(state: BrowseState, actions: BrowseActions) {
    val focus = LocalFocusManager.current
    val search = {
        focus.clearFocus()
        actions.search()
    }
    // The button sits below the field, so large text has the full width.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.End
    ) {
        OutlinedTextField(
            value = state.query,
            onValueChange = actions::changeQuery,
            label = { Text(stringResource(R.string.search_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }),
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = search) { Text(stringResource(R.string.search)) }
    }
}
