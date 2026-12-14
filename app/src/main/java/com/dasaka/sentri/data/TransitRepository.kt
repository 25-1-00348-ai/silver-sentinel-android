package com.dasaka.sentri.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalTime
import java.time.format.DateTimeParseException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

data class Route(
    val uuid: String,
    val code: String,
    val name: String,
    val originName: String,
    val destinationName: String
)

data class Stop(val uuid: String, val name: String, val rank: Int)

data class BusType(val uuid: String, val name: String)

/** The values the API accepts for `day_type`. */
enum class DayType(val apiValue: String) {
    WEEKDAY("weekday"),
    SATURDAY("saturday"),
    SUNDAY_HOLIDAY("sunday_holiday")
}

/** [stopUuid] is null for the route's origin. [busType] is null for every bus type. */
data class Departure(val uuid: String, val stopUuid: String?, val busType: String?, val time: LocalTime)

/** Amounts are the API's two-decimal strings. [busType] is null if its name is not listed. */
data class Fare(
    val uuid: String,
    val originStopUuid: String,
    val destinationStopUuid: String,
    val busType: String?,
    val regularAmount: String,
    val discountedAmount: String?
)

/** What a rider reported. Each value belongs to one kind of report. */
enum class LiveValue(val apiValue: String, val type: String) {
    ARRIVED_NOW("arrived_now", "arrival"),
    DELAYED("delayed", "arrival"),
    NOT_COMING("not_coming", "arrival"),
    SEATS_AVAILABLE("seats_available", "occupancy"),
    STANDING_ROOM_ONLY("standing_room_only", "occupancy"),
    FULL("full", "occupancy")
}

/**
 * One current arrival or occupancy entry. [verified] is false for "Unconfirmed". A [stale] entry
 * is past its freshness window and should not be trusted. [ageSeconds] is the age when fetched.
 */
data class LiveEntry(
    val uuid: String,
    val value: LiveValue,
    val stopUuid: String?,
    val busType: String?,
    val verified: Boolean,
    val stale: Boolean,
    val ageSeconds: Long,
    /** The report this entry came from, for responding. Null for entries nobody can respond to. */
    val reportUuid: String? = null
)

/** Fresh entries first, then the newest. */
fun List<LiveEntry>.freshestFirst(): List<LiveEntry> =
    sortedWith(compareBy({ it.stale }, { it.ageSeconds }))

/** The server answered with an operation code other than OK. [message] is meant for people. */
class ApiException(val opCode: String, message: String) : IOException(message)

/** The server was reached, but its reply could not be understood. */
class BadReplyException(cause: Throwable? = null) :
    IOException("Unexpected response from the server", cause)

interface TransitRepository {
    /** Every route, or the routes matching [query] when it is not empty. */
    suspend fun routes(query: String = ""): List<Route>
    suspend fun stops(routeUuid: String): List<Stop>
    suspend fun departures(routeUuid: String, dayType: DayType): List<Departure>
    suspend fun fares(routeUuid: String): List<Fare>

    /** Arrival and occupancy entries for the route, as riders reported them. */
    suspend fun live(routeUuid: String): List<LiveEntry>

    /** Bus types in the order the API lists them. Default empty for older fakes. */
    suspend fun busTypes(): List<BusType> = emptyList()
}

/** Guest browsing over the Dasaka API. See silver-sentinel-specs/Design/api/README.md. */
class ApiTransitRepository(
    private val baseUrl: String,
    fetch: ((String) -> String)? = null,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    timeoutMillis: Int = 15_000
) : TransitRepository {
    private val request: (String) -> String = fetch ?: { httpGet(it, timeoutMillis) }

    // Bus types are static catalog data; keep in memory so 45 s live polls do not re-fetch them.
    @Volatile
    private var cachedBusTypes: List<BusType>? = null

    override suspend fun routes(query: String): List<Route> {
        val search = if (query.isEmpty()) emptyMap() else mapOf("q" to query)
        return allPages("/api/routes", search) {
            Route(
                uuid = it.text("uuid"),
                code = it.text("code"),
                name = it.text("name"),
                originName = it.text("origin_name"),
                destinationName = it.text("destination_name")
            )
        }
    }

    override suspend fun stops(routeUuid: String): List<Stop> =
        allPages("/api/routes/${encode(routeUuid)}/stops") {
            Stop(it.text("uuid"), it.text("name"), it.getInt("rank"))
        }

    override suspend fun departures(routeUuid: String, dayType: DayType): List<Departure> {
        val busTypes = busTypeNames()
        return allPages(
            "/api/routes/${encode(routeUuid)}/schedules",
            mapOf("day_type" to dayType.apiValue)
        ) {
            Departure(
                uuid = it.text("uuid"),
                stopUuid = it.optionalString("stop_uuid"),
                busType = it.optionalString("bus_type_uuid")?.let(busTypes::get),
                time = time(it.text("departure_time"))
            )
        }
    }

    override suspend fun fares(routeUuid: String): List<Fare> {
        val busTypes = busTypeNames()
        val order = busTypes.values.toList()
        return allPages("/api/routes/${encode(routeUuid)}/fares") {
            Fare(
                uuid = it.text("uuid"),
                originStopUuid = it.text("origin_stop_uuid"),
                destinationStopUuid = it.text("destination_stop_uuid"),
                busType = busTypes[it.text("bus_type_uuid")],
                regularAmount = it.text("regular_amount"),
                discountedAmount = it.optionalString("discounted_amount")
            )
        }.sortedBy { order.indexOf(it.busType) }
    }

    override suspend fun live(routeUuid: String): List<LiveEntry> {
        val busTypes = busTypeNames()
        return allPages("/api/routes/${encode(routeUuid)}/live") { liveEntry(it, busTypes) }
            .filterNotNull()
            .freshestFirst()
    }

    override suspend fun busTypes(): List<BusType> {
        cachedBusTypes?.let { return it }
        return allPages("/api/bus-types") { BusType(it.text("uuid"), it.text("name")) }.also {
            if (it.isNotEmpty()) cachedBusTypes = it
        }
    }

    /** Fare entries are not shown on the live page, so they give null. */
    private fun liveEntry(item: JSONObject, busTypes: Map<String, String>): LiveEntry? {
        val type = item.text("type")
        val field = when (type) {
            "arrival" -> "arrival_status"
            "occupancy" -> "occupancy_level"
            else -> return null
        }
        val reported = item.text(field)
        val value = LiveValue.entries.find { it.apiValue == reported && it.type == type }
            ?: throw BadReplyException()
        return LiveEntry(
            uuid = item.text("uuid"),
            value = value,
            stopUuid = item.optionalString("stop_uuid"),
            busType = item.optionalString("bus_type_uuid")?.let(busTypes::get),
            verified = item.text("status") == "Verified",
            stale = item.getBoolean("stale"),
            ageSeconds = item.getLong("age_seconds"),
            reportUuid = item.optionalString("report_uuid")
        )
    }

    /** Bus type names by uuid, in the order the API lists them. */
    private suspend fun busTypeNames(): Map<String, String> =
        busTypes().associate { it.uuid to it.name }

    /**
     * Follows next_cursor until the list is complete. A record that appears twice is kept once,
     * because pages can overlap when the data changes between requests.
     */
    private suspend fun <T> allPages(
        path: String,
        query: Map<String, String> = emptyMap(),
        parse: (JSONObject) -> T
    ): List<T> = withContext(dispatcher) {
        val filters = query.entries.joinToString("") { "&${it.key}=${encode(it.value)}" }
        val result = mutableListOf<T>()
        val seenItems = mutableSetOf<String>()
        val seenCursors = mutableSetOf<String>()
        var cursor: String? = null
        do {
            val next = cursor?.let { "&cursor=${encode(it)}" } ?: ""
            val body = request("$baseUrl$path?limit=100$filters$next")
            try {
                val data = data(body)
                val items = data.getJSONArray("items")
                for (i in 0 until items.length()) {
                    val item = items.getJSONObject(i)
                    if (seenItems.add(item.text("uuid"))) result += parse(item)
                }
                cursor = data.optionalString("next_cursor")
            } catch (e: JSONException) {
                throw BadReplyException(e)
            }
            // A cursor seen before would loop forever.
            cursor?.let { if (!seenCursors.add(it)) throw BadReplyException() }
        } while (cursor != null)
        result
    }

    private fun data(body: String): JSONObject {
        val envelope = JSONObject(body)
        val feedback = envelope.getJSONObject("feedback")
        val opCode = feedback.text("opCode")
        if (opCode != "OK") throw ApiException(opCode, feedback.text("message"))
        return envelope.getJSONObject("data")
    }

    /** Android's getString turns a JSON null into the word "null", so reject it here. */
    private fun JSONObject.text(name: String): String =
        if (isNull(name)) throw JSONException("Missing $name") else getString(name)

    private fun JSONObject.optionalString(name: String): String? =
        if (isNull(name)) null else getString(name)

    private fun time(value: String): LocalTime = try {
        LocalTime.parse(value)
    } catch (e: DateTimeParseException) {
        throw BadReplyException(e)
    }

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
}

/** Returns the body for error statuses too, because it carries the opCode and message. */
private fun httpGet(url: String, timeoutMillis: Int): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = timeoutMillis
        connection.readTimeout = timeoutMillis
        connection.setRequestProperty("Accept", "application/json")
        val stream = if (connection.responseCode < 400) {
            connection.inputStream
        } else {
            connection.errorStream ?: throw BadReplyException()
        }
        return stream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}
