package com.dasaka.sentri.data

import java.net.HttpURLConnection
import java.net.URL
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
    val deletionRequested: Boolean
) {
    val suspended: Boolean get() = status == "suspended"
}

/** [token] is the API's session token. Keep it in memory only. */
data class Session(val token: String, val newAccount: Boolean, val profile: Profile)

/** What a rider says about someone else's report. */
enum class ResponseKind(val apiValue: String) { CONFIRM("confirm"), DISPUTE("dispute") }

interface AccountRepository {
    /** Trades a Google ID token for a session. Creates the account on a first sign-in. */
    suspend fun signIn(idToken: String): Session
    suspend fun profile(token: String): Profile
    suspend fun accept(token: String, noticeVersion: String)
    suspend fun requestDeletion(token: String)

    /** "Still true" is [ResponseKind.CONFIRM]; "Wrong" is [ResponseKind.DISPUTE]. */
    suspend fun respond(token: String, reportUuid: String, kind: ResponseKind)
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
        send(Call("POST", "$baseUrl/api/reports/$reportUuid/responses", token, body))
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
        deletionRequested = json.optionalString("deletion_requested_at") != null
    )

    /** Android's getString turns a JSON null into the word "null", so reject it here. */
    private fun JSONObject.text(name: String): String =
        if (isNull(name)) throw JSONException("Missing $name") else getString(name)

    private fun JSONObject.optionalString(name: String): String? =
        if (isNull(name)) null else getString(name)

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
