package com.dasaka.sentri.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.dasaka.sentri.R
import com.dasaka.sentri.ui.account.Reporting
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.ui.about.AboutScreen
import java.time.LocalDateTime
import java.time.ZoneId

private enum class Page { Home, Account, About }

/** The pilot area's clock, whatever the phone is set to. */
private fun manilaNow(): LocalDateTime = LocalDateTime.now(ZoneId.of("Asia/Manila"))

/**
 * Guest browsing. Home searches the routes; a route opens its times, fare and stops.
 * [demoData] shows a notice that the information is invented.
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
    /** "Still true" and "Wrong" on live entries. Without it the live cards only show. */
    reporting: Reporting? = null
) {
    val selected = state.selected
    var page by rememberSaveable { mutableStateOf(Page.Home) }
    BackHandler(enabled = selected != null, onBack = actions::closeRoute)
    BackHandler(enabled = selected == null && page != Page.Home) { page = Page.Home }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        selected?.name ?: stringResource(
                            when (page) {
                                Page.Home -> R.string.app_name
                                Page.Account -> R.string.nav_account
                                Page.About -> R.string.nav_about
                            }
                        )
                    )
                },
                navigationIcon = {
                    if (selected != null) {
                        IconButton(onClick = actions::closeRoute) {
                            Icon(
                                painterResource(R.drawable.ic_back),
                                contentDescription = stringResource(R.string.back)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        bottomBar = {
            // A route uses the whole screen; Back returns here.
            if (selected == null) BottomBar(page, hasAccount = account != null) { page = it }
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
            when {
                selected != null -> RouteDetail(selected, state, actions, clock, livePollMillis, reporting)
                page == Page.About -> AboutScreen()
                page == Page.Account && account != null -> account()
                else -> Home(state, actions)
            }
        }
    }
}

@Composable
private fun BottomBar(page: Page, hasAccount: Boolean, onChoose: (Page) -> Unit) {
    NavigationBar {
        listOfNotNull(
            Triple(Page.Home, R.string.nav_home, R.drawable.ic_home),
            if (hasAccount) Triple(Page.Account, R.string.nav_account, R.drawable.ic_person) else null,
            Triple(Page.About, R.string.nav_about, R.drawable.ic_info)
        ).forEach { (target, label, icon) ->
            NavigationBarItem(
                selected = page == target,
                onClick = { onChoose(target) },
                icon = { Icon(painterResource(icon), contentDescription = null) },
                label = { Text(stringResource(label)) }
            )
        }
    }
}

@Composable
private fun DemoBanner() {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            stringResource(R.string.demo_banner),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun Home(state: BrowseState, actions: BrowseActions) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    stringResource(R.string.home_heading),
                    style = MaterialTheme.typography.headlineSmall,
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
                    RouteCard(route) { actions.openRoute(route) }
                }
            }
        }
    }
}

@Composable
private fun RouteCard(route: Route, onOpen: () -> Unit) {
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(route.name, style = MaterialTheme.typography.titleMedium)
                val direction = stringResource(
                    R.string.route_direction,
                    route.originName,
                    route.destinationName
                )
                // Many routes are named after their direction; do not say it twice.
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
        modifier = Modifier.fillMaxWidth(),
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
