package com.dasaka.sentri.ui.report

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dasaka.sentri.R
import com.dasaka.sentri.data.FareClass
import com.dasaka.sentri.data.LiveValue
import com.dasaka.sentri.data.ReportType
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.ui.account.ReportAccess
import com.dasaka.sentri.ui.browse.FailedBlock
import com.dasaka.sentri.ui.browse.Loadable
import com.dasaka.sentri.ui.browse.LoadingBlock
import com.dasaka.sentri.ui.browse.Trip
import com.dasaka.sentri.ui.browse.trip
import com.dasaka.sentri.ui.theme.SentriThemeDefaults

const val REPORT_STOP_TAG = "report_stop"
const val REPORT_FARE_FROM_TAG = "report_fare_from"
const val REPORT_FARE_TO_TAG = "report_fare_to"

/**
 * Single-screen fixed-button reporting form (zero free-text input).
 * Bus type is required immediately after the pre-filled route.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportScreen(
    state: ReportState,
    access: ReportAccess,
    actions: ReportActions,
    onOpenAccount: () -> Unit,
    onDone: () -> Unit,
    routes: List<Route> = emptyList(),
    onChangeRoute: ((Route) -> Unit)? = null,
    /** Shown in demo mode so riders know adding reports is temporarily unavailable. */
    reportingUnavailable: Boolean = false,
    /** Disabled in tests that fake location without launching Android's permission sheet. */
    requestPermissionOnSend: Boolean = true
) {
    val route = state.route ?: return
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        // If denied, LocationSource returns NoPermission and offers the stop-list fallback.
        actions.submit(useLocation = true)
    }

    val sendWithLocation = {
        if (requestPermissionOnSend) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        } else {
            actions.submit(useLocation = true)
        }
    }

    val scrollState = rememberScrollState()
    LaunchedEffect(state.sendState) {
        if (state.sendState != SendState.Ready) {
            scrollState.animateScrollTo(0)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Pre-filled route context, with optional switcher when multiple corridor routes exist.
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = SentriThemeDefaults.cardBorder(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.report_route_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(route.name, style = MaterialTheme.typography.titleMedium)
                }
                if (routes.size > 1 && onChangeRoute != null) {
                    var routeMenuOpen by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { routeMenuOpen = true }) {
                            Text(stringResource(R.string.report_change_route))
                        }
                        DropdownMenu(
                            expanded = routeMenuOpen,
                            onDismissRequest = { routeMenuOpen = false }
                        ) {
                            routes.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.name) },
                                    onClick = {
                                        routeMenuOpen = false
                                        if (option.uuid != route.uuid) onChangeRoute(option)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (reportingUnavailable) {
            ReportingUnavailableCard(onBack = onDone)
            return
        }

        if (access != ReportAccess.ALLOWED) {
            AccessGate(access, onOpenAccount)
            return
        }

        // Keep send status above the fold so riders never miss progress or errors.
        SendStatusBanner(
            sendState = state.sendState,
            onRetryLocation = sendWithLocation,
            onSubmitWithStopList = { actions.submit(useLocation = false) },
            onRetryQueued = sendWithLocation,
            onOpenAccount = onOpenAccount,
            onReset = actions::resetForAnother,
            onDone = onDone
        )

        // Bus type is required immediately after route.
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel(R.string.report_bus_type_label)
            when (val busTypes = state.busTypes) {
                Loadable.Loading -> LoadingBlock()
                is Loadable.Failed -> FailedBlock(busTypes, actions::loadBusTypes)
                is Loadable.Loaded -> {
                    if (busTypes.items.isEmpty()) {
                        Text(
                            stringResource(R.string.report_no_bus_types),
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            busTypes.items.forEach { busType ->
                                FilterChip(
                                    selected = state.busType?.uuid == busType.uuid,
                                    onClick = { actions.chooseBusType(busType) },
                                    label = { Text(busType.name) },
                                    colors = SentriThemeDefaults.chipColors(),
                                    border = SentriThemeDefaults.chipBorder(
                                        selected = state.busType?.uuid == busType.uuid
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // Report type selector.
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel(R.string.report_type_label)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportType.entries.forEach { reportType ->
                    val label = when (reportType) {
                        ReportType.ARRIVAL -> R.string.report_type_arrival
                        ReportType.OCCUPANCY -> R.string.report_type_occupancy
                        ReportType.FARE -> R.string.report_type_fare
                    }
                    FilterChip(
                        selected = state.type == reportType,
                        onClick = { actions.chooseType(reportType) },
                        label = { Text(stringResource(label)) },
                        colors = SentriThemeDefaults.chipColors(),
                        border = SentriThemeDefaults.chipBorder(selected = state.type == reportType)
                    )
                }
            }
        }

        when (state.type) {
            ReportType.ARRIVAL -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(R.string.report_stop_label)
                    StopSelector(
                        label = R.string.report_stop_choice,
                        chosen = state.stop,
                        stops = state.stops,
                        tag = REPORT_STOP_TAG,
                        onChoose = actions::chooseStop
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(R.string.report_arrival_label)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            LiveValue.ARRIVED_NOW to R.string.live_arrived_now,
                            LiveValue.DELAYED to R.string.live_delayed,
                            LiveValue.NOT_COMING to R.string.live_not_coming
                        ).forEach { (value, label) ->
                            FilterChip(
                                selected = state.arrivalValue == value,
                                onClick = { actions.chooseArrival(value) },
                                label = { Text(stringResource(label)) },
                                colors = SentriThemeDefaults.chipColors(),
                                border = SentriThemeDefaults.chipBorder(
                                    selected = state.arrivalValue == value
                                )
                            )
                        }
                    }
                }
            }

            ReportType.OCCUPANCY -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(R.string.report_stop_label)
                    StopSelector(
                        label = R.string.report_stop_choice,
                        chosen = state.stop,
                        stops = state.stops,
                        tag = REPORT_STOP_TAG,
                        onChoose = actions::chooseStop
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(R.string.report_occupancy_label)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            LiveValue.SEATS_AVAILABLE to R.string.live_seats_available,
                            LiveValue.STANDING_ROOM_ONLY to R.string.live_standing_room_only,
                            LiveValue.FULL to R.string.live_full
                        ).forEach { (value, label) ->
                            FilterChip(
                                selected = state.occupancyValue == value,
                                onClick = { actions.chooseOccupancy(value) },
                                label = { Text(stringResource(label)) },
                                colors = SentriThemeDefaults.chipColors(),
                                border = SentriThemeDefaults.chipBorder(
                                    selected = state.occupancyValue == value
                                )
                            )
                        }
                    }
                }
            }

            ReportType.FARE -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(R.string.report_fare_trip_label)
                    StopSelector(
                        label = R.string.boarding,
                        chosen = state.fareOrigin,
                        stops = state.stops,
                        tag = REPORT_FARE_FROM_TAG,
                        onChoose = actions::chooseFareOrigin
                    )
                    StopSelector(
                        label = R.string.alighting,
                        chosen = state.fareDestination,
                        stops = state.stops,
                        tag = REPORT_FARE_TO_TAG,
                        onChoose = actions::chooseFareDestination
                    )
                    when (trip(state.fareOrigin, state.fareDestination)) {
                        Trip.SameStop -> Text(
                            stringResource(R.string.fare_same_stop),
                            color = MaterialTheme.colorScheme.error
                        )
                        Trip.WrongDirection -> Text(
                            stringResource(R.string.fare_wrong_direction),
                            color = MaterialTheme.colorScheme.error
                        )
                        else -> Unit
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(R.string.report_fare_class_label)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.fareClass == FareClass.REGULAR,
                            onClick = { actions.chooseFareClass(FareClass.REGULAR) },
                            label = { Text(stringResource(R.string.report_fare_regular)) },
                            colors = SentriThemeDefaults.chipColors(),
                            border = SentriThemeDefaults.chipBorder(
                                selected = state.fareClass == FareClass.REGULAR
                            )
                        )
                        FilterChip(
                            selected = state.fareClass == FareClass.DISCOUNTED,
                            onClick = { actions.chooseFareClass(FareClass.DISCOUNTED) },
                            label = { Text(stringResource(R.string.report_fare_discounted)) },
                            colors = SentriThemeDefaults.chipColors(),
                            border = SentriThemeDefaults.chipBorder(
                                selected = state.fareClass == FareClass.DISCOUNTED
                            )
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(R.string.report_fare_amount_label)
                    Text(
                        state.farePesos?.let { stringResource(R.string.report_fare_selected, it) }
                            ?: stringResource(R.string.report_fare_pick_amount),
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.farePresets().forEach { pesos ->
                            FilterChip(
                                selected = state.farePesos == pesos,
                                onClick = { actions.chooseFarePesos(pesos) },
                                label = { Text(stringResource(R.string.report_peso_chip, pesos)) },
                                colors = SentriThemeDefaults.chipColors(),
                                border = SentriThemeDefaults.chipBorder(
                                    selected = state.farePesos == pesos
                                )
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(-5, -1, 1, 5).forEach { delta ->
                            val text = if (delta > 0) "+₱$delta" else "-₱${-delta}"
                            OutlinedButton(onClick = { actions.adjustFarePesos(delta) }) {
                                Text(text)
                            }
                        }
                    }
                }
            }
        }

        Text(
            stringResource(R.string.report_location_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        val busy = state.sendState == SendState.CheckingLocation ||
            state.sendState == SendState.Sending
        val bannerOwnsActions = state.sendState is SendState.Sent ||
            state.sendState is SendState.WaitingForSignal ||
            state.sendState is SendState.Discarded ||
            (state.sendState is SendState.Failed &&
                state.sendState.problem in setOf(
                    ReportProblem.TOO_FAR,
                    ReportProblem.LOCATION_INACCURATE,
                    ReportProblem.NO_PERMISSION
                ))
        if (!bannerOwnsActions) {
            Button(
                onClick = sendWithLocation,
                enabled = state.canSubmit && !busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.report_send))
            }
        }
    }
}

@Composable
private fun ReportingUnavailableCard(onBack: () -> Unit) {
    val ext = SentriThemeDefaults.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = ext.warningContainer),
        border = BorderStroke(ext.borderWidth, ext.warning),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    painterResource(R.drawable.ic_status_warn),
                    contentDescription = null,
                    tint = ext.warning
                )
                Text(
                    stringResource(R.string.report_unavailable_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = ext.onWarningContainer,
                    modifier = Modifier.semantics { heading() }
                )
            }
            Text(
                stringResource(R.string.report_unavailable_body),
                style = MaterialTheme.typography.bodyMedium,
                color = ext.onWarningContainer
            )
            OutlinedButton(
                onClick = onBack,
                border = SentriThemeDefaults.buttonBorder(color = ext.warning),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    stringResource(R.string.report_back_to_route),
                    color = ext.onWarningContainer,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun AccessGate(access: ReportAccess, onOpenAccount: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val message = when (access) {
                ReportAccess.SIGN_IN -> R.string.report_gate_sign_in
                ReportAccess.NOTICE -> R.string.report_gate_notice
                ReportAccess.NONE -> R.string.report_gate_unavailable
                ReportAccess.ALLOWED -> R.string.report_gate_unavailable
            }
            Text(stringResource(message))
            Button(onClick = onOpenAccount, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.report_open_account))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SendStatusBanner(
    sendState: SendState,
    onRetryLocation: () -> Unit,
    onSubmitWithStopList: () -> Unit,
    onRetryQueued: () -> Unit,
    onOpenAccount: () -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit
) {
    if (sendState == SendState.Ready) return
    val isError = sendState is SendState.Failed || sendState is SendState.Discarded
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (isError) MaterialTheme.colorScheme.errorContainer
        else MaterialTheme.colorScheme.surface,
        contentColor = if (isError) MaterialTheme.colorScheme.onErrorContainer
        else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (sendState) {
                SendState.Ready -> Unit
                SendState.CheckingLocation -> {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.report_checking_location))
                }
                SendState.Sending -> {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.report_sending))
                }
                is SendState.Sent -> {
                    Text(
                        stringResource(R.string.report_sent),
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (!sendState.locationVerified) {
                        Text(
                            stringResource(R.string.report_location_unverified),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onDone) { Text(stringResource(R.string.report_back_to_route)) }
                        OutlinedButton(onClick = onReset) {
                            Text(stringResource(R.string.report_send_another))
                        }
                    }
                }
                is SendState.WaitingForSignal -> {
                    Text(
                        stringResource(R.string.report_waiting_signal),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(stringResource(R.string.report_waiting_signal_note))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRetryQueued) { Text(stringResource(R.string.retry)) }
                        OutlinedButton(onClick = onReset) {
                            Text(stringResource(R.string.delete_cancel))
                        }
                    }
                }
                SendState.Discarded -> {
                    Text(stringResource(R.string.report_discarded))
                    OutlinedButton(onClick = onReset) {
                        Text(stringResource(R.string.report_send_another))
                    }
                }
                is SendState.Failed -> {
                    Text(reportProblemText(sendState))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (sendState.problem) {
                            ReportProblem.TOO_FAR -> {
                                Button(onClick = onRetryLocation) {
                                    Text(stringResource(R.string.report_retry_location))
                                }
                                OutlinedButton(onClick = onDone) {
                                    Text(stringResource(R.string.delete_cancel))
                                }
                            }
                            ReportProblem.LOCATION_INACCURATE,
                            ReportProblem.NO_PERMISSION -> {
                                OutlinedButton(onClick = onRetryLocation) {
                                    Text(stringResource(R.string.report_retry_location))
                                }
                                Button(onClick = onSubmitWithStopList) {
                                    Text(stringResource(R.string.report_submit_stop_list))
                                }
                            }
                            ReportProblem.CONSENT_REQUIRED,
                            ReportProblem.SUSPENDED,
                            ReportProblem.DELETION_PENDING,
                            ReportProblem.SESSION_ENDED -> {
                                Button(onClick = onOpenAccount) {
                                    Text(stringResource(R.string.report_open_account))
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun reportProblemText(failed: SendState.Failed): String = when (failed.problem) {
    ReportProblem.TOO_FAR -> stringResource(R.string.report_err_too_far)
    ReportProblem.LOCATION_INACCURATE -> stringResource(R.string.report_err_location_inaccurate)
    ReportProblem.NO_PERMISSION -> stringResource(R.string.report_err_no_permission)
    ReportProblem.RATE_LIMITED -> stringResource(R.string.report_err_rate_limited)
    ReportProblem.DAILY_LIMIT -> stringResource(R.string.report_err_daily_limit)
    ReportProblem.REPORT_STALE -> stringResource(R.string.report_err_stale)
    ReportProblem.CONSENT_REQUIRED -> stringResource(R.string.report_err_consent)
    ReportProblem.CONFLICT -> stringResource(R.string.report_err_conflict)
    ReportProblem.SUSPENDED -> stringResource(R.string.account_suspended)
    ReportProblem.DELETION_PENDING -> stringResource(R.string.account_deletion_pending)
    ReportProblem.UNAVAILABLE -> stringResource(R.string.report_err_unavailable)
    ReportProblem.SESSION_ENDED -> stringResource(R.string.sign_in_session_ended)
    ReportProblem.OTHER -> failed.message ?: stringResource(R.string.error_bad_reply)
}

@Composable
private fun SectionLabel(label: Int) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() }
    )
}

@Composable
private fun StopSelector(
    label: Int,
    chosen: Stop?,
    stops: List<Stop>,
    tag: String,
    onChoose: (Stop) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { open = true },
            enabled = stops.isNotEmpty(),
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = SentriThemeDefaults.colors.chipFill,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            border = SentriThemeDefaults.buttonBorder(enabled = stops.isNotEmpty()),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag(tag)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    stringResource(
                        label,
                        chosen?.name ?: stringResource(R.string.choose_stop)
                    ),
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    painterResource(R.drawable.ic_dropdown),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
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
