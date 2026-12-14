package com.dasaka.sentri.data

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** What the API says about the signed-in rider. Never holds the Google id or the email. */
data class Profile(
    val displayName: String?,
    val role: String,
    val status: String,
    val suspensionReason: String?,
    val appealEmail: String?,
    val privacyNoticeVersion: String?,
    val deletionRequested: Boolean,
    val locale: String = "en"
) {
    val suspended: Boolean get() = status == "suspended"
}

/** [token] is the API's session token. Keep it in memory only. */
data class Session(val token: String, val newAccount: Boolean, val profile: Profile)

/** What a rider says about someone else's report. */
enum class ResponseKind(val apiValue: String) {
    CONFIRM("confirm"),
    DISPUTE("dispute"),
    FLAG("flag")
}

enum class FavoriteTarget(val apiValue: String) { ROUTE("route"), STOP("stop") }

/** A saved route or stop from `/api/me/favorites`. */
data class Favorite(
    val uuid: String,
    val targetType: FavoriteTarget,
    val routeUuid: String?,
    val stopUuid: String?
)

/** Single-shot GPS reading checked once by the API and never stored on the device or server. */
data class ReportLocation(val latitude: Double, val longitude: Double, val accuracyM: Double)

enum class ReportType(val apiValue: String) {
    ARRIVAL("arrival"),
    OCCUPANCY("occupancy"),
    FARE("fare")
}

enum class FareClass(val apiValue: String) {
    REGULAR("regular"),
    DISCOUNTED("discounted")
}

/**
 * One rider report to send to `POST /api/reports`. [uuid] is minted once on the device so
 * retries are idempotent. Omit [location] when the rider picks the stop manually.
 */
data class ReportDraft(
    val uuid: String,
    val type: ReportType,
    val routeUuid: String,
    val busTypeUuid: String,
    val stopUuid: String? = null,
    val arrivalStatus: LiveValue? = null,
    val occupancyLevel: LiveValue? = null,
    val fareOriginStopUuid: String? = null,
    val fareDestinationStopUuid: String? = null,
    val fareAmount: String? = null,
    val fareClass: FareClass? = null,
    val location: ReportLocation? = null,
    val queuedSeconds: Int = 0
)

interface AccountRepository {
    /** Trades a Google ID token for a session. Creates the account on a first sign-in. */
    suspend fun signIn(idToken: String): Session
    suspend fun profile(token: String): Profile
    suspend fun accept(token: String, noticeVersion: String)
    suspend fun requestDeletion(token: String)

    /** "Still true" is [ResponseKind.CONFIRM], "Wrong" is [ResponseKind.DISPUTE], "Flag" is [ResponseKind.FLAG]. */
    suspend fun respond(token: String, reportUuid: String, kind: ResponseKind)

    /** Saves the rider's UI language (`en`, `fil`, or `ceb`). */
    suspend fun updateLocale(token: String, locale: String) {}

    /** Saved routes and stops for the signed-in rider. */
    suspend fun favorites(token: String): List<Favorite> = emptyList()

    /** Saves a route or stop as a favorite. */
    suspend fun addFavorite(
        token: String,
        uuid: String,
        targetType: FavoriteTarget,
        targetUuid: String
    ) {}

    /** Removes a saved favorite by its uuid. */
    suspend fun removeFavorite(token: String, favoriteUuid: String) {}

    /** Submits a new arrival, occupancy or fare report. */
    suspend fun submitReport(token: String, report: ReportDraft) {}
}

/** One HTTP call. [token] is sent as a bearer token when it is not null. */
data class Call(val method: String, val url: String, val token: String?, val body: String?)

/** Sign-in and account over the Dasaka API. See silver-sentinel-specs/Design/auth/. */
class ApiAccountRepository(
    private val baseUrl: String,
    fetch: ((Call) -> String)? = null,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    timeoutMillis: Int = 15_000
) : AccountRepository {
    private val request: (Call) -> String = fetch ?: { httpCall(it, timeoutMillis) }

    override suspend fun signIn(idToken: String): Session {
        val body = JSONObject().put("id_token", idToken).toString()
        val data = send(Call("POST", "$baseUrl/api/auth/google", null, body))
        return read {
            Session(
                token = data.text("token"),
                newAccount = data.getBoolean("new_account"),
                profile = profile(data.getJSONObject("profile"))
            )
        }
    }

    override suspend fun profile(token: String): Profile {
        val data = send(Call("GET", "$baseUrl/api/me", token, null))
        return read { profile(data) }
    }

    override suspend fun accept(token: String, noticeVersion: String) {
        val body = JSONObject().put("privacy_notice_version", noticeVersion).toString()
        send(Call("POST", "$baseUrl/api/me/consent", token, body))
    }

    override suspend fun requestDeletion(token: String) {
        send(Call("POST", "$baseUrl/api/me/deletion", token, "{}"))
    }

    override suspend fun respond(token: String, reportUuid: String, kind: ResponseKind) {
        val body = JSONObject().put("kind", kind.apiValue).toString()
        send(Call("POST", "$baseUrl/api/reports/${encode(reportUuid)}/responses", token, body))
    }

    override suspend fun updateLocale(token: String, locale: String) {
        val body = JSONObject().put("locale", locale).toString()
        send(Call("PATCH", "$baseUrl/api/me", token, body))
    }

    override suspend fun favorites(token: String): List<Favorite> {
        val result = mutableListOf<Favorite>()
        val seenItems = mutableSetOf<String>()
        val seenCursors = mutableSetOf<String>()
        var cursor: String? = null
        do {
            val next = cursor?.let { "&cursor=${encode(it)}" } ?: ""
            val data = send(Call("GET", "$baseUrl/api/me/favorites?limit=100$next", token, null))
            cursor = read {
                val items = data.getJSONArray("items")
                for (i in 0 until items.length()) {
                    val item = items.getJSONObject(i)
                    val uuid = item.text("uuid")
                    if (seenItems.add(uuid)) result += favorite(item)
                }
                data.optionalString("next_cursor")
            }
            cursor?.let { if (!seenCursors.add(it)) throw BadReplyException() }
        } while (cursor != null)
        return result
    }

    override suspend fun addFavorite(
        token: String,
        uuid: String,
        targetType: FavoriteTarget,
        targetUuid: String
    ) {
        val body = JSONObject()
            .put("uuid", uuid)
            .put("target_type", targetType.apiValue)
            .put("target_uuid", targetUuid)
            .toString()
        send(Call("POST", "$baseUrl/api/me/favorites", token, body))
    }

    override suspend fun removeFavorite(token: String, favoriteUuid: String) {
        send(Call("DELETE", "$baseUrl/api/me/favorites/${encode(favoriteUuid)}", token, null))
    }

    override suspend fun submitReport(token: String, report: ReportDraft) {
        val json = JSONObject()
            .put("uuid", report.uuid)
            .put("type", report.type.apiValue)
            .put("route_uuid", report.routeUuid)
            .put("bus_type_uuid", report.busTypeUuid)
            .put("queued_seconds", report.queuedSeconds)
        report.stopUuid?.let { json.put("stop_uuid", it) }
        when (report.type) {
            ReportType.ARRIVAL ->
                report.arrivalStatus?.let { json.put("arrival_status", it.apiValue) }
            ReportType.OCCUPANCY ->
                report.occupancyLevel?.let { json.put("occupancy_level", it.apiValue) }
            ReportType.FARE -> {
                report.fareOriginStopUuid?.let { json.put("fare_origin_stop_uuid", it) }
                report.fareDestinationStopUuid?.let { json.put("fare_destination_stop_uuid", it) }
                report.fareAmount?.let { json.put("fare_amount", it) }
                report.fareClass?.let { json.put("fare_class", it.apiValue) }
            }
        }
        report.location?.let { loc ->
            json.put(
                "location",
                JSONObject()
                    .put("latitude", loc.latitude)
                    .put("longitude", loc.longitude)
                    .put("accuracy_m", loc.accuracyM)
            )
        }
        send(Call("POST", "$baseUrl/api/reports", token, json.toString()))
    }

    /** SAVED and ALREADY_DONE are successes too. Returns the data object, or empty for null. */
    private suspend fun send(call: Call): JSONObject = withContext(dispatcher) {
        val body = request(call)
        try {
            val envelope = JSONObject(body)
            val feedback = envelope.getJSONObject("feedback")
            val opCode = feedback.text("opCode")
            if (opCode !in SUCCESS) throw ApiException(opCode, feedback.text("message"))
            envelope.optJSONObject("data") ?: JSONObject()
        } catch (e: JSONException) {
            throw BadReplyException(e)
        }
    }

    private fun <T> read(block: () -> T): T = try {
        block()
    } catch (e: JSONException) {
        throw BadReplyException(e)
    }

    private fun profile(json: JSONObject) = Profile(
        displayName = json.optionalString("display_name"),
        role = json.text("role"),
        status = json.text("status"),
        suspensionReason = json.optionalString("suspension_reason"),
        appealEmail = json.optionalString("appeal_email"),
        privacyNoticeVersion = json.optionalString("privacy_notice_version"),
        deletionRequested = json.optionalString("deletion_requested_at") != null,
        locale = json.optionalString("locale") ?: "en"
    )

    private fun favorite(json: JSONObject): Favorite {
        val rawType = json.text("target_type")
        val targetType = FavoriteTarget.entries.find { it.apiValue == rawType }
            ?: throw BadReplyException()
        return Favorite(
            uuid = json.text("uuid"),
            targetType = targetType,
            routeUuid = json.optionalString("route_uuid"),
            stopUuid = json.optionalString("stop_uuid")
        )
    }

    /** Android's getString turns a JSON null into the word "null", so reject it here. */
    private fun JSONObject.text(name: String): String =
        if (isNull(name)) throw JSONException("Missing $name") else getString(name)

    private fun JSONObject.optionalString(name: String): String? =
        if (isNull(name)) null else getString(name)

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")

    private companion object {
        val SUCCESS = setOf("OK", "SAVED", "ALREADY_DONE")
    }
}

/** Returns the body for error statuses too, because it carries the opCode and message. */
private fun httpCall(call: Call, timeoutMillis: Int): String {
    val connection = URL(call.url).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = call.method
        connection.connectTimeout = timeoutMillis
        connection.readTimeout = timeoutMillis
        connection.setRequestProperty("Accept", "application/json")
        call.token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
        call.body?.let {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { out -> out.write(it.toByteArray()) }
        }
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
