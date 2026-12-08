package com.dasaka.sentri.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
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

/** The server answered with an operation code other than OK. [message] is meant for people. */
class ApiException(val opCode: String, message: String) : IOException(message)

interface TransitRepository {
    suspend fun routes(): List<Route>
    suspend fun stops(routeUuid: String): List<Stop>
}

/** Guest browsing over the Dasaka API. See silver-sentinel-specs/Design/api/README.md. */
class ApiTransitRepository(
    private val baseUrl: String,
    private val fetch: (String) -> String = ::httpGet,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : TransitRepository {

    override suspend fun routes(): List<Route> = allPages("/api/routes") {
        Route(
            uuid = it.getString("uuid"),
            code = it.getString("code"),
            name = it.getString("name"),
            originName = it.getString("origin_name"),
            destinationName = it.getString("destination_name")
        )
    }

    override suspend fun stops(routeUuid: String): List<Stop> =
        allPages("/api/routes/${encode(routeUuid)}/stops") {
            Stop(it.getString("uuid"), it.getString("name"), it.getInt("rank"))
        }

    /** Follows next_cursor until the list is complete. */
    private suspend fun <T> allPages(path: String, parse: (JSONObject) -> T): List<T> =
        withContext(dispatcher) {
            val result = mutableListOf<T>()
            var cursor: String? = null
            do {
                val query = cursor?.let { "&cursor=${encode(it)}" } ?: ""
                val body = fetch("$baseUrl$path?limit=100$query")
                try {
                    val data = data(body)
                    val items = data.getJSONArray("items")
                    for (i in 0 until items.length()) {
                        result += parse(items.getJSONObject(i))
                    }
                    cursor = if (data.isNull("next_cursor")) null else data.getString("next_cursor")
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
