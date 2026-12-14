package com.dasaka.sentri.ui.report

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasaka.sentri.data.ApiException
import com.dasaka.sentri.data.BadReplyException
import com.dasaka.sentri.data.BusType
import com.dasaka.sentri.data.Fare
import com.dasaka.sentri.data.FareClass
import com.dasaka.sentri.data.LiveValue
import com.dasaka.sentri.data.LocationResult
import com.dasaka.sentri.data.LocationSource
import com.dasaka.sentri.data.ReportDraft
import com.dasaka.sentri.data.ReportLocation
import com.dasaka.sentri.data.ReportType
import com.dasaka.sentri.data.Route
import com.dasaka.sentri.data.Stop
import com.dasaka.sentri.data.TransitCache
import com.dasaka.sentri.data.TransitRepository
import com.dasaka.sentri.ui.account.SessionExpiredException
import com.dasaka.sentri.ui.browse.Loadable
import com.dasaka.sentri.ui.browse.Trip
import com.dasaka.sentri.ui.browse.faresFor
import com.dasaka.sentri.ui.browse.trip
import java.io.IOException
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Maximum accuracy in meters accepted by the API before asking for retry or stop-list fallback. */
const val MAX_LOCATION_ACCURACY_METERS = 50.0

/** Queued offline reports older than 5 minutes are discarded rather than sent stale. */
const val MAX_QUEUE_SECONDS = 300L

/** Fixed peso presets shown when no listed fare exists yet for the chosen trip. */
val DEFAULT_FARE_PRESETS = listOf(15, 25, 40, 60, 80, 100, 120)

enum class ReportProblem {
    TOO_FAR,
    LOCATION_INACCURATE,
    NO_PERMISSION,
    RATE_LIMITED,
    DAILY_LIMIT,
    REPORT_STALE,
    CONSENT_REQUIRED,
    CONFLICT,
    SUSPENDED,
    DELETION_PENDING,
    UNAVAILABLE,
    SESSION_ENDED,
    OTHER
}

sealed interface SendState {
    data object Ready : SendState
    data object CheckingLocation : SendState
    data object Sending : SendState
    data class Sent(val locationVerified: Boolean) : SendState

    /** Held in memory while offline so the same uuid can be retried within 5 minutes. */
    data class WaitingForSignal(val draft: ReportDraft, val queuedAtMillis: Long) : SendState

    /** A queued report passed the 5-minute window and was discarded. */
    data object Discarded : SendState

    data class Failed(val problem: ReportProblem, val message: String? = null) : SendState
}

data class ReportState(
    val route: Route? = null,
    val busTypes: Loadable<BusType> = Loadable.Loading,
    val stops: List<Stop> = emptyList(),
    val fares: List<Fare> = emptyList(),
    val busType: BusType? = null,
    val type: ReportType = ReportType.ARRIVAL,
    val stop: Stop? = null,
    val arrivalValue: LiveValue? = null,
    val occupancyValue: LiveValue? = null,
    val fareOrigin: Stop? = null,
    val fareDestination: Stop? = null,
    val fareClass: FareClass = FareClass.REGULAR,
    val farePesos: Int? = null,
    val sendState: SendState = SendState.Ready
) {
    /** True when every required field for the chosen report type has a valid selection. */
    val canSubmit: Boolean
        get() {
            if (route == null || busType == null) return false
            return when (type) {
                ReportType.ARRIVAL -> stop != null && arrivalValue != null
                ReportType.OCCUPANCY -> stop != null && occupancyValue != null
                ReportType.FARE ->
                    trip(fareOrigin, fareDestination) is Trip.Valid &&
                        (farePesos ?: 0) > 0
            }
        }

    /** Preset peso buttons for the fare tab, starting from the listed fare if available. */
    fun farePresets(): List<Int> {
        val valid = trip(fareOrigin, fareDestination) as? Trip.Valid ?: return DEFAULT_FARE_PRESETS
        val match = faresFor(fares, valid).find { it.busType == busType?.name }
            ?: faresFor(fares, valid).firstOrNull()
        val listedText = when (fareClass) {
            FareClass.REGULAR -> match?.regularAmount
            FareClass.DISCOUNTED -> match?.discountedAmount ?: match?.regularAmount
        }
        val listed = listedText?.toDoubleOrNull()?.toInt() ?: return DEFAULT_FARE_PRESETS
        return listOf(listed - 10, listed - 5, listed, listed + 5, listed + 10)
            .filter { it >= 5 }
            .distinct()
    }
}

interface ReportActions {
    fun open(
        route: Route,
        stops: List<Stop>,
        fares: List<Fare>,
        initialType: ReportType = ReportType.ARRIVAL,
        initialOrigin: Stop? = null,
        initialDestination: Stop? = null
    )
    fun close()
    fun loadBusTypes()
    fun chooseBusType(busType: BusType)
    fun chooseType(type: ReportType)
    fun chooseStop(stop: Stop)
    fun chooseArrival(value: LiveValue)
    fun chooseOccupancy(value: LiveValue)
    fun chooseFareOrigin(stop: Stop)
    fun chooseFareDestination(stop: Stop)
    fun chooseFareClass(fareClass: FareClass)
    fun chooseFarePesos(pesos: Int)
    fun adjustFarePesos(delta: Int)

    /** Sends the report, optionally skipping GPS to submit with the chosen stop only. */
    fun submit(useLocation: Boolean = true)

    /** Retries a queued offline report with the same uuid, or discards it if over 5 minutes old. */
    fun retryQueued()

    /** Resets the form after a sent or discarded report so another can be submitted quickly. */
    fun resetForAnother()
}

class ReportViewModel(
    private val transit: TransitRepository,
    private val location: LocationSource,
    private val send: suspend (ReportDraft) -> Unit,
    private val cache: TransitCache? = null,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val mintUuid: () -> String = { UUID.randomUUID().toString() }
) : ViewModel(), ReportActions {
    private val mutableState = MutableStateFlow(ReportState())
    val state: StateFlow<ReportState> = mutableState.asStateFlow()
    private var pendingQueue: SendState.WaitingForSignal? = null

    override fun open(
        route: Route,
        stops: List<Stop>,
        fares: List<Fare>,
        initialType: ReportType,
        initialOrigin: Stop?,
        initialDestination: Stop?
    ) {
        pendingQueue = null
        mutableState.update { current ->
            val loadedTypes = (current.busTypes as? Loadable.Loaded)?.items
            val defaultStop = stops.firstOrNull()
            val defaultDest = stops.getOrNull(1)
            val updated = ReportState(
                route = route,
                busTypes = current.busTypes,
                stops = stops,
                fares = fares,
                busType = current.busType?.takeIf { chosen ->
                    loadedTypes?.any { it.uuid == chosen.uuid } == true
                } ?: loadedTypes?.firstOrNull(),
                type = initialType,
                stop = initialOrigin ?: defaultStop,
                fareOrigin = initialOrigin ?: defaultStop,
                fareDestination = initialDestination ?: defaultDest
            )
            updated.copy(farePesos = updated.suggestedFare())
        }
        if (mutableState.value.busTypes !is Loadable.Loaded) loadBusTypes()
        if (stops.isEmpty()) loadStopsFor(route.uuid)
        if (fares.isEmpty()) loadFaresFor(route.uuid)
    }

    private fun loadStopsFor(routeUuid: String) {
        viewModelScope.launch {
            val loaded = try {
                transit.stops(routeUuid).sortedBy { it.rank }.also {
                    cache?.saveStops(routeUuid, it, nowMillis())
                }
            } catch (_: IOException) {
                cache?.stops(routeUuid)?.items ?: return@launch
            }
            mutableState.update { current ->
                if (current.route?.uuid != routeUuid || current.stops.isNotEmpty()) return@update current
                val next = current.copy(
                    stops = loaded,
                    stop = current.stop ?: loaded.firstOrNull(),
                    fareOrigin = current.fareOrigin ?: loaded.firstOrNull(),
                    fareDestination = current.fareDestination ?: loaded.getOrNull(1)
                )
                next.copy(farePesos = next.farePesos ?: next.suggestedFare())
            }
        }
    }

    private fun loadFaresFor(routeUuid: String) {
        viewModelScope.launch {
            val loaded = try {
                transit.fares(routeUuid).also {
                    cache?.saveFares(routeUuid, it, nowMillis())
                }
            } catch (_: IOException) {
                cache?.fares(routeUuid)?.items ?: return@launch
            }
            mutableState.update { current ->
                if (current.route?.uuid != routeUuid || current.fares.isNotEmpty()) return@update current
                val next = current.copy(fares = loaded)
                next.copy(farePesos = next.farePesos ?: next.suggestedFare())
            }
        }
    }

    override fun close() {
        pendingQueue = null
        mutableState.update { it.copy(route = null, sendState = SendState.Ready) }
    }

    override fun loadBusTypes() {
        mutableState.update { it.copy(busTypes = Loadable.Loading) }
        viewModelScope.launch {
            val loaded = try {
                Loadable.Loaded(transit.busTypes())
            } catch (e: ApiException) {
                Loadable.Failed(e.message)
            } catch (e: BadReplyException) {
                Loadable.Failed(null, badReply = true)
            } catch (e: IOException) {
                Loadable.Failed(null)
            }
            mutableState.update { current ->
                val items = (loaded as? Loadable.Loaded)?.items
                val chosen = current.busType ?: items?.firstOrNull()
                val next = current.copy(busTypes = loaded, busType = chosen)
                next.copy(farePesos = next.farePesos ?: next.suggestedFare())
            }
        }
    }

    override fun chooseBusType(busType: BusType) {
        pendingQueue = null
        mutableState.update { current ->
            val next = current.copy(busType = busType, sendState = clearFailure(current.sendState))
            next.copy(farePesos = next.suggestedFare() ?: next.farePesos)
        }
    }

    override fun chooseType(type: ReportType) {
        pendingQueue = null
        mutableState.update { current ->
            val next = current.copy(type = type, sendState = clearFailure(current.sendState))
            next.copy(farePesos = next.farePesos ?: next.suggestedFare())
        }
    }

    override fun chooseStop(stop: Stop) {
        pendingQueue = null
        mutableState.update {
            it.copy(stop = stop, sendState = clearFailure(it.sendState))
        }
    }

    override fun chooseArrival(value: LiveValue) {
        pendingQueue = null
        mutableState.update {
            it.copy(arrivalValue = value, sendState = clearFailure(it.sendState))
        }
    }

    override fun chooseOccupancy(value: LiveValue) {
        pendingQueue = null
        mutableState.update {
            it.copy(occupancyValue = value, sendState = clearFailure(it.sendState))
        }
    }

    override fun chooseFareOrigin(stop: Stop) {
        pendingQueue = null
        mutableState.update { current ->
            val next = current.copy(fareOrigin = stop, sendState = clearFailure(current.sendState))
            next.copy(farePesos = next.suggestedFare() ?: next.farePesos)
        }
    }

    override fun chooseFareDestination(stop: Stop) {
        pendingQueue = null
        mutableState.update { current ->
            val next = current.copy(
                fareDestination = stop,
                sendState = clearFailure(current.sendState)
            )
            next.copy(farePesos = next.suggestedFare() ?: next.farePesos)
        }
    }

    override fun chooseFareClass(fareClass: FareClass) {
        pendingQueue = null
        mutableState.update { current ->
            val next = current.copy(
                fareClass = fareClass,
                sendState = clearFailure(current.sendState)
            )
            next.copy(farePesos = next.suggestedFare() ?: next.farePesos)
        }
    }

    override fun chooseFarePesos(pesos: Int) {
        pendingQueue = null
        mutableState.update {
            it.copy(
                farePesos = pesos.coerceAtLeast(1),
                sendState = clearFailure(it.sendState)
            )
        }
    }

    override fun adjustFarePesos(delta: Int) {
        pendingQueue = null
        mutableState.update { current ->
            val base = current.farePesos ?: current.farePresets().first()
            current.copy(
                farePesos = (base + delta).coerceAtLeast(1),
                sendState = clearFailure(current.sendState)
            )
        }
    }

    override fun submit(useLocation: Boolean) {
        val current = mutableState.value
        if (current.sendState == SendState.CheckingLocation ||
            current.sendState == SendState.Sending
        ) {
            return
        }
        // Stop-list fallback is never allowed to bypass a TOO_FAR (> 300 m) rejection.
        if (!useLocation &&
            current.sendState is SendState.Failed &&
            current.sendState.problem == ReportProblem.TOO_FAR
        ) {
            return
        }
        if (pendingQueue != null) {
            deliverPendingQueue(useLocation)
            return
        }
        if (!current.canSubmit) return
        viewModelScope.launch {
            val fix = resolveLocation(useLocation) ?: return@launch
            val draft = buildDraft(mutableState.value, fix.location) ?: return@launch
            deliver(draft, queuedAtMillis = nowMillis())
        }
    }

    override fun retryQueued() {
        val waiting = pendingQueue
            ?: (mutableState.value.sendState as? SendState.WaitingForSignal)
            ?: return
        pendingQueue = waiting
        // Business logic: proximity check runs when a queued offline report is sent.
        deliverPendingQueue(useLocation = true)
    }

    override fun resetForAnother() {
        pendingQueue = null
        mutableState.update {
            it.copy(
                arrivalValue = null,
                occupancyValue = null,
                sendState = SendState.Ready
            )
        }
    }

    private fun deliverPendingQueue(useLocation: Boolean) {
        val waiting = pendingQueue ?: return
        val current = mutableState.value
        if (current.sendState == SendState.CheckingLocation ||
            current.sendState == SendState.Sending
        ) {
            return
        }
        val elapsedSeconds = ((nowMillis() - waiting.queuedAtMillis) / 1_000L).coerceAtLeast(0L)
        if (elapsedSeconds > MAX_QUEUE_SECONDS) {
            pendingQueue = null
            mutableState.update { it.copy(sendState = SendState.Discarded) }
            return
        }
        viewModelScope.launch {
            val fix = resolveLocation(useLocation) ?: return@launch
            val latestElapsed = ((nowMillis() - waiting.queuedAtMillis) / 1_000L).coerceAtLeast(0L)
            if (latestElapsed > MAX_QUEUE_SECONDS) {
                pendingQueue = null
                mutableState.update { it.copy(sendState = SendState.Discarded) }
                return@launch
            }
            val retried = waiting.draft.copy(
                location = fix.location,
                queuedSeconds = latestElapsed.toInt()
            )
            deliver(retried, queuedAtMillis = waiting.queuedAtMillis)
        }
    }

    private data class ResolvedLocation(val location: ReportLocation?)

    private suspend fun resolveLocation(useLocation: Boolean): ResolvedLocation? {
        if (!useLocation) return ResolvedLocation(null)
        mutableState.update { it.copy(sendState = SendState.CheckingLocation) }
        return when (val result = location.current()) {
            LocationResult.NoPermission -> {
                mutableState.update {
                    it.copy(sendState = SendState.Failed(ReportProblem.NO_PERMISSION))
                }
                null
            }
            LocationResult.Unavailable -> {
                mutableState.update {
                    it.copy(sendState = SendState.Failed(ReportProblem.LOCATION_INACCURATE))
                }
                null
            }
            is LocationResult.Fix -> {
                if (result.location.accuracyM > MAX_LOCATION_ACCURACY_METERS) {
                    mutableState.update {
                        it.copy(sendState = SendState.Failed(ReportProblem.LOCATION_INACCURATE))
                    }
                    null
                } else {
                    ResolvedLocation(result.location)
                }
            }
        }
    }

    private suspend fun deliver(draft: ReportDraft, queuedAtMillis: Long) {
        mutableState.update { it.copy(sendState = SendState.Sending) }
        try {
            send(draft)
            pendingQueue = null
            mutableState.update {
                it.copy(sendState = SendState.Sent(locationVerified = draft.location != null))
            }
        } catch (e: SessionExpiredException) {
            pendingQueue = null
            mutableState.update {
                it.copy(sendState = SendState.Failed(ReportProblem.SESSION_ENDED))
            }
        } catch (e: ApiException) {
            pendingQueue = null
            mutableState.update { it.copy(sendState = SendState.Failed(problemOf(e.opCode), e.message)) }
        } catch (e: BadReplyException) {
            pendingQueue = null
            mutableState.update { it.copy(sendState = SendState.Failed(ReportProblem.OTHER)) }
        } catch (e: IOException) {
            val elapsed = ((nowMillis() - queuedAtMillis) / 1_000L).coerceAtLeast(0L)
            if (elapsed > MAX_QUEUE_SECONDS) {
                pendingQueue = null
                mutableState.update { it.copy(sendState = SendState.Discarded) }
            } else {
                val waiting = SendState.WaitingForSignal(draft, queuedAtMillis)
                pendingQueue = waiting
                mutableState.update { it.copy(sendState = waiting) }
            }
        }
    }

    private fun buildDraft(state: ReportState, location: ReportLocation?): ReportDraft? {
        val route = state.route ?: return null
        val busType = state.busType ?: return null
        return when (state.type) {
            ReportType.ARRIVAL -> {
                val stop = state.stop ?: return null
                val arrival = state.arrivalValue ?: return null
                ReportDraft(
                    uuid = mintUuid(),
                    type = ReportType.ARRIVAL,
                    routeUuid = route.uuid,
                    busTypeUuid = busType.uuid,
                    stopUuid = stop.uuid,
                    arrivalStatus = arrival,
                    location = location
                )
            }
            ReportType.OCCUPANCY -> {
                val stop = state.stop ?: return null
                val occupancy = state.occupancyValue ?: return null
                ReportDraft(
                    uuid = mintUuid(),
                    type = ReportType.OCCUPANCY,
                    routeUuid = route.uuid,
                    busTypeUuid = busType.uuid,
                    stopUuid = stop.uuid,
                    occupancyLevel = occupancy,
                    location = location
                )
            }
            ReportType.FARE -> {
                val origin = state.fareOrigin ?: return null
                val dest = state.fareDestination ?: return null
                val pesos = state.farePesos ?: return null
                if (trip(origin, dest) !is Trip.Valid) return null
                ReportDraft(
                    uuid = mintUuid(),
                    type = ReportType.FARE,
                    routeUuid = route.uuid,
                    busTypeUuid = busType.uuid,
                    fareOriginStopUuid = origin.uuid,
                    fareDestinationStopUuid = dest.uuid,
                    fareAmount = String.format(Locale.US, "%d.00", pesos),
                    fareClass = state.fareClass,
                    location = location
                )
            }
        }
    }

    private fun ReportState.suggestedFare(): Int? {
        val valid = trip(fareOrigin, fareDestination) as? Trip.Valid ?: return null
        val match = faresFor(fares, valid).find { it.busType == busType?.name }
            ?: faresFor(fares, valid).firstOrNull()
            ?: return null
        val raw = when (fareClass) {
            FareClass.REGULAR -> match.regularAmount
            FareClass.DISCOUNTED -> match.discountedAmount ?: match.regularAmount
        }
        return raw.toDoubleOrNull()?.toInt()
    }

    private fun clearFailure(current: SendState): SendState =
        if (current is SendState.Failed || current is SendState.Discarded) SendState.Ready else current

    private fun problemOf(opCode: String): ReportProblem = when (opCode) {
        "TOO_FAR" -> ReportProblem.TOO_FAR
        "LOCATION_INACCURATE" -> ReportProblem.LOCATION_INACCURATE
        "RATE_LIMITED" -> ReportProblem.RATE_LIMITED
        "DAILY_LIMIT" -> ReportProblem.DAILY_LIMIT
        "REPORT_STALE" -> ReportProblem.REPORT_STALE
        "CONSENT_REQUIRED" -> ReportProblem.CONSENT_REQUIRED
        "CONFLICT" -> ReportProblem.CONFLICT
        "SUSPENDED" -> ReportProblem.SUSPENDED
        "DELETION_PENDING" -> ReportProblem.DELETION_PENDING
        "UNAVAILABLE" -> ReportProblem.UNAVAILABLE
        else -> ReportProblem.OTHER
    }
}
