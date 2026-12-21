package com.dasaka.sentri.ui.favorites

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dasaka.sentri.R
import com.dasaka.sentri.data.Favorite
import com.dasaka.sentri.data.FavoriteTarget
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.ui.account.Account
import com.dasaka.sentri.ui.account.SignInError
import com.dasaka.sentri.ui.account.SignInProblem
import com.dasaka.sentri.ui.browse.FailedBlock
import com.dasaka.sentri.ui.browse.Loadable
import com.dasaka.sentri.ui.browse.LoadingBlock
import com.dasaka.sentri.ui.browse.RouteSummary
import com.dasaka.sentri.ui.browse.nextDeparture
import com.dasaka.sentri.ui.browse.timeLabel
import com.dasaka.sentri.ui.theme.SentriThemeDefaults
import java.time.LocalTime
import java.time.ZoneId

/** Everything BrowseScreen and RouteDetail need to show bookmark toggles on routes and stops. */
data class FavoriteActions(
    val signedIn: Boolean,
    val items: List<Favorite>,
    val onToggleRoute: (routeUuid: String) -> Unit,
    val onToggleStop: (stopUuid: String) -> Unit
) {
    fun isRouteSaved(routeUuid: String): Boolean =
        items.any { it.targetType == FavoriteTarget.ROUTE && it.routeUuid == routeUuid }

    fun isStopSaved(stopUuid: String): Boolean =
        items.any { it.targetType == FavoriteTarget.STOP && it.stopUuid == stopUuid }
}

/** Saved favorite routes and stops for the signed-in rider. */
@Composable
fun FavoritesScreen(
    account: Account,
    favorites: Loadable<Favorite>,
    error: SignInError?,
    routes: List<Route>,
    stopNames: Map<String, String> = emptyMap(),
    stopRoutes: Map<String, Route> = emptyMap(),
    routeSummaries: Map<String, RouteSummary> = emptyMap(),
    nowTime: LocalTime = LocalTime.now(ZoneId.of("Asia/Manila")),
    onOpenRoute: (Route) -> Unit,
    onRemove: (favoriteUuid: String) -> Unit,
    onRetry: () -> Unit,
    onOpenAccount: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                stringResource(R.string.saved_heading),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
        }
        when (account) {
            Account.Checking, Account.SigningIn, Account.SigningOut -> item { LoadingBlock() }
            is Account.SignedOut -> item {
                GateCard(
                    body = R.string.saved_sign_in_body,
                    action = R.string.report_open_account,
                    onAction = onOpenAccount
                )
            }
            is Account.SignedIn -> when {
                account.profile.suspended -> item {
                    GateCard(
                        body = R.string.account_suspended,
                        action = R.string.report_open_account,
                        onAction = onOpenAccount
                    )
                }
                account.profile.deletionRequested -> item {
                    GateCard(
                        body = R.string.account_deletion_pending,
                        action = R.string.report_open_account,
                        onAction = onOpenAccount
                    )
                }
                else -> {
                    error?.let { err ->
                        item { FavoriteErrorText(err) }
                    }
                    when (favorites) {
                        Loadable.Loading -> item { LoadingBlock() }
                        is Loadable.Failed -> item { FailedBlock(favorites, onRetry) }
                        is Loadable.Loaded -> if (favorites.items.isEmpty()) {
                            item { EmptyFavoritesCard() }
                        } else {
                            val routesById = routes.associateBy { it.uuid }
                            val routeFavorites = favorites.items.filter {
                                it.targetType == FavoriteTarget.ROUTE
                            }
                            val stopFavorites = favorites.items.filter {
                                it.targetType == FavoriteTarget.STOP
                            }
                            if (routeFavorites.isNotEmpty()) {
                                item {
                                    Text(
                                        stringResource(R.string.saved_routes_heading),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.semantics { heading() }
                                    )
                                }
                                items(routeFavorites, key = { "fav-route-${it.uuid}" }) { fav ->
                                    val route = fav.routeUuid?.let(routesById::get)
                                    val nextDep = route?.uuid
                                        ?.let(routeSummaries::get)
                                        ?.let { nextDeparture(it.departures, nowTime) }
                                    SavedRouteCard(
                                        title = route?.name
                                            ?: stringResource(R.string.saved_unknown_route),
                                        subtitle = route?.let {
                                            stringResource(
                                                R.string.route_direction,
                                                it.originName,
                                                it.destinationName
                                            )
                                        },
                                        nextDepartureLabel = nextDep?.let {
                                            stringResource(R.string.route_card_next_bus, timeLabel(it.time))
                                        },
                                        onOpen = route?.let { { onOpenRoute(it) } },
                                        onRemove = { onRemove(fav.uuid) }
                                    )
                                }
                            }
                            if (stopFavorites.isNotEmpty()) {
                                item {
                                    Text(
                                        stringResource(R.string.saved_stops_heading),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.semantics { heading() }
                                    )
                                }
                                items(stopFavorites, key = { "fav-stop-${it.uuid}" }) { fav ->
                                    val name = fav.stopUuid?.let(stopNames::get)
                                        ?: stringResource(R.string.saved_unknown_stop)
                                    val parentRoute = fav.stopUuid?.let(stopRoutes::get)
                                    val summary = parentRoute?.uuid?.let(routeSummaries::get)
                                    val nextDep = summary?.let { nextDeparture(it.departures, nowTime) }
                                    val nextLabel = when {
                                        nextDep != null -> stringResource(
                                            R.string.route_card_next_bus,
                                            timeLabel(nextDep.time)
                                        )
                                        summary != null && summary.departures.isNotEmpty() ->
                                            stringResource(R.string.next_departure_none)
                                        else -> null
                                    }
                                    SavedStopCard(
                                        name = name,
                                        subtitle = parentRoute?.name,
                                        nextDepartureLabel = nextLabel,
                                        onOpen = parentRoute?.let { { onOpenRoute(it) } },
                                        onRemove = { onRemove(fav.uuid) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyFavoritesCard() {
    val ext = SentriThemeDefaults.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = SentriThemeDefaults.cardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = ext.chipFill,
                border = if (ext.highContrast) BorderStroke(ext.borderWidth, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painterResource(R.drawable.ic_bookmark_outline),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                stringResource(R.string.saved_empty_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                stringResource(R.string.saved_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                stringResource(R.string.saved_empty_steps),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GateCard(body: Int, action: Int, onAction: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = SentriThemeDefaults.cardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(body))
            Button(
                onClick = onAction,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Text(stringResource(action))
            }
        }
    }
}

@Composable
private fun SavedRouteCard(
    title: String,
    subtitle: String?,
    nextDepartureLabel: String?,
    onOpen: (() -> Unit)?,
    onRemove: () -> Unit
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (subtitle != null && subtitle != title) {
                    Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (nextDepartureLabel != null) {
                    NextDeparturePill(nextDepartureLabel)
                }
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            ) {
                Icon(
                    painterResource(R.drawable.ic_bookmark),
                    contentDescription = stringResource(R.string.saved_remove_for, title),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    val border = SentriThemeDefaults.cardBorder()
    if (onOpen != null) {
        Card(onClick = onOpen, colors = colors, border = border, modifier = Modifier.fillMaxWidth()) {
            content()
        }
    } else {
        Card(colors = colors, border = border, modifier = Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
private fun SavedStopCard(
    name: String,
    subtitle: String? = null,
    nextDepartureLabel: String? = null,
    onOpen: (() -> Unit)? = null,
    onRemove: () -> Unit
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (subtitle != null) {
                    Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (nextDepartureLabel != null) {
                    NextDeparturePill(nextDepartureLabel)
                }
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            ) {
                Icon(
                    painterResource(R.drawable.ic_bookmark),
                    contentDescription = stringResource(R.string.saved_remove_for, name),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    val border = SentriThemeDefaults.cardBorder()
    if (onOpen != null) {
        Card(onClick = onOpen, colors = colors, border = border, modifier = Modifier.fillMaxWidth()) {
            content()
        }
    } else {
        Card(colors = colors, border = border, modifier = Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
private fun NextDeparturePill(label: String) {
    val ext = SentriThemeDefaults.colors
    Surface(
        shape = MaterialTheme.shapes.small,
        color = ext.warningContainer,
        contentColor = ext.onWarningContainer,
        border = BorderStroke(
            width = ext.borderWidth,
            color = if (ext.highContrast) MaterialTheme.colorScheme.outline else ext.warning.copy(alpha = 0.4f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                painterResource(R.drawable.ic_schedule),
                contentDescription = null,
                tint = ext.warning,
                modifier = Modifier.size(14.dp)
            )
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun FavoriteErrorText(error: SignInError) {
    val text = when (error.problem) {
        SignInProblem.OFFLINE -> stringResource(R.string.error_offline)
        SignInProblem.BAD_REPLY -> stringResource(R.string.error_bad_reply)
        SignInProblem.CONFLICT -> stringResource(R.string.saved_err_conflict)
        SignInProblem.UNAVAILABLE -> stringResource(R.string.report_err_unavailable)
        SignInProblem.SERVER -> error.message ?: stringResource(R.string.error_bad_reply)
        else -> stringResource(R.string.error_bad_reply)
    }
    Text(text, color = MaterialTheme.colorScheme.error)
}
