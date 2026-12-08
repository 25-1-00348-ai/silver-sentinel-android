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

/** The server answered with an operation code other than OK. [message] is meant for people. */
class ApiException(val opCode: String, message: String) : IOException(message)

interface TransitRepository {
    /** Every route, or the routes matching [query] when it is not empty. */
    suspend fun routes(query: String = ""): List<Route>
    suspend fun stops(routeUuid: String): List<Stop>
    suspend fun departures(routeUuid: String, dayType: DayType): List<Departure>
    suspend fun fares(routeUuid: String): List<Fare>
}

/** Guest browsing over the Dasaka API. See silver-sentinel-specs/Design/api/README.md. */
class ApiTransitRepository(
    private val baseUrl: String,
    private val fetch: (String) -> String = ::httpGet,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : TransitRepository {

    override suspend fun routes(query: String): List<Route> {
        val search = if (query.isEmpty()) emptyMap() else mapOf("q" to query)
        return allPages("/api/routes", search) {
            Route(
                uuid = it.getString("uuid"),
                code = it.getString("code"),
                name = it.getString("name"),
                originName = it.getString("origin_name"),
                destinationName = it.getString("destination_name")
            )
        }
    }

    override suspend fun stops(routeUuid: String): List<Stop> =
        allPages("/api/routes/${encode(routeUuid)}/stops") {
            Stop(it.getString("uuid"), it.getString("name"), it.getInt("rank"))
        }

    override suspend fun departures(routeUuid: String, dayType: DayType): List<Departure> {
        val busTypes = busTypes()
        return allPages(
            "/api/routes/${encode(routeUuid)}/schedules",
            mapOf("day_type" to dayType.apiValue)
        ) {
            Departure(
                uuid = it.getString("uuid"),
                stopUuid = it.optionalString("stop_uuid"),
                busType = it.optionalString("bus_type_uuid")?.let(busTypes::get),
                time = time(it.getString("departure_time"))
            )
        }
    }

    override suspend fun fares(routeUuid: String): List<Fare> {
        val busTypes = busTypes()
        val order = busTypes.values.toList()
        return allPages("/api/routes/${encode(routeUuid)}/fares") {
            Fare(
                uuid = it.getString("uuid"),
                originStopUuid = it.getString("origin_stop_uuid"),
                destinationStopUuid = it.getString("destination_stop_uuid"),
                busType = busTypes[it.getString("bus_type_uuid")],
                regularAmount = it.getString("regular_amount"),
                discountedAmount = it.optionalString("discounted_amount")
            )
        }.sortedBy { order.indexOf(it.busType) }
    }

    /** Bus type names by uuid, in the order the API lists them. */
    private suspend fun busTypes(): Map<String, String> =
        allPages("/api/bus-types") { it.getString("uuid") to it.getString("name") }.toMap()

    /** Follows next_cursor until the list is complete. */
    private suspend fun <T> allPages(
        path: String,
        query: Map<String, String> = emptyMap(),
        parse: (JSONObject) -> T
    ): List<T> = withContext(dispatcher) {
        val filters = query.entries.joinToString("") { "&${it.key}=${encode(it.value)}" }
        val result = mutableListOf<T>()
        var cursor: String? = null
        do {
            val next = cursor?.let { "&cursor=${encode(it)}" } ?: ""
            val body = fetch("$baseUrl$path?limit=100$filters$next")
            try {
                val data = data(body)
                val items = data.getJSONArray("items")
                for (i in 0 until items.length()) {
                    result += parse(items.getJSONObject(i))
                }
                cursor = data.optionalString("next_cursor")
            } catch (e: JSONException) {
                throw IOException("Unexpected response from the server", e)
            }
        } while (cursor != null)
        result
    }

    private fun data(body: String): JSONObject {
        val envelope = JSONObject(body)
        val feedback = envelope.getJSONObject("feedback")
        val opCode = feedback.getString("opCode")
        if (opCode != "OK") throw ApiException(opCode, feedback.getString("message"))
        return envelope.getJSONObject("data")
    }

    private fun JSONObject.optionalString(name: String): String? =
        if (isNull(name)) null else getString(name)

    private fun time(value: String): LocalTime = try {
        LocalTime.parse(value)
    } catch (e: DateTimeParseException) {
        throw IOException("Unexpected response from the server", e)
    }

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
}

/** Returns the body for error statuses too, because it carries the opCode and message. */
private fun httpGet(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("Accept", "application/json")
        val stream = if (connection.responseCode < 400) {
            connection.inputStream
        } else {
            connection.errorStream ?: throw IOException("HTTP ${connection.responseCode}")
        }
        return stream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}
