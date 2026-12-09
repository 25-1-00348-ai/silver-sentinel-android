package com.dasaka.sentri

import com.dasaka.sentri.data.AccountRepository
import com.dasaka.sentri.data.ApiAccountRepository
import com.dasaka.sentri.data.ApiException
import com.dasaka.sentri.data.BadReplyException
import com.dasaka.sentri.data.Call
import com.dasaka.sentri.data.ResponseKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiAccountRepositoryTest {
    private val calls = mutableListOf<Call>()

    private fun repository(reply: String): AccountRepository =
        ApiAccountRepository("https://example.test", { calls += it; reply }, Dispatchers.Unconfined)

    private fun ok(data: String, op: String = "OK") =
        """{"data":$data,"feedback":{"opCode":"$op","message":"m"}}"""

    private fun profile(
        status: String = "active",
        name: String = "\"Rider One\"",
        reason: String = "null",
        appeal: String? = null,
        version: String = "null",
        deletion: String = "null"
    ) = """{"uuid":"u1","display_name":$name,"role":"contributor","status":"$status",
        "suspension_reason":$reason,"locale":"en","consented_at":null,
        "privacy_notice_version":$version,"deletion_requested_at":$deletion
        ${appeal?.let { ""","appeal_email":"$it"""" } ?: ""}}"""

    private fun session(profile: String = profile(), new: Boolean = true) =
        ok("""{"token":"tok","expires_at":"2026-12-10T00:00:00+00:00","new_account":$new,
            "profile":$profile}""")

    @Test
    fun signingInSendsTheGoogleTokenOnceAndReadsTheSession() = runBlocking {
        val result = repository(session()).signIn("google-token")

        val call = calls.single()
        assertEquals("POST", call.method)
        assertEquals("https://example.test/api/auth/google", call.url)
        assertNull(call.token)
        assertEquals("google-token", JSONObject(call.body!!).getString("id_token"))
        assertEquals("tok", result.token)
        assertTrue(result.newAccount)
        assertEquals("Rider One", result.profile.displayName)
        assertEquals("contributor", result.profile.role)
        assertEquals(false, result.profile.suspended)
    }

    @Test
    fun aSuspendedProfileCarriesItsReasonAndAppealEmail() = runBlocking {
        val suspended = profile("suspended", reason = "\"Spam\"", appeal = "appeal@example.org")

        val result = repository(session(suspended)).signIn("t").profile

        assertTrue(result.suspended)
        assertEquals("Spam", result.suspensionReason)
        assertEquals("appeal@example.org", result.appealEmail)
    }

    @Test
    fun aNullNameStaysNullAndADeletionRequestIsSeen() = runBlocking {
        val deleting = profile(name = "null", deletion = "\"2026-12-01T00:00:00+00:00\"")

        val result = repository(session(deleting)).signIn("t").profile

        assertNull(result.displayName)
        assertTrue(result.deletionRequested)
    }

    @Test
    fun laterCallsSendTheBearerToken() = runBlocking {
        repository(ok(profile(version = "\"2026-11-30\""))).profile("tok")

        assertEquals("GET", calls.single().method)
        assertEquals("https://example.test/api/me", calls.single().url)
        assertEquals("tok", calls.single().token)
    }

    @Test
    fun acceptingTheNoticeSendsItsVersionAndSavedCountsAsSuccess() = runBlocking {
        repository(ok("""{"privacy_notice_version":"2026-11-30"}""", "SAVED"))
            .accept("tok", "2026-11-30")
        repository(ok("null", "ALREADY_DONE")).accept("tok", "2026-11-30")

        assertEquals("https://example.test/api/me/consent", calls[0].url)
        assertEquals("2026-11-30", JSONObject(calls[0].body!!).getString("privacy_notice_version"))
    }

    @Test
    fun askingForDeletionAcceptsAReplyWithNoData() = runBlocking {
        repository(ok("null", "SAVED")).requestDeletion("tok")

        assertEquals("https://example.test/api/me/deletion", calls.single().url)
        assertEquals("POST", calls.single().method)
    }

    @Test
    fun respondingSendsTheKindToTheReportAndSavedCountsAsSuccess() = runBlocking {
        val repository = repository(ok("null", "SAVED"))

        repository.respond("tok", "report-1", ResponseKind.CONFIRM)
        repository.respond("tok", "report-1", ResponseKind.DISPUTE)

        assertEquals("https://example.test/api/reports/report-1/responses", calls[0].url)
        assertEquals("POST", calls[0].method)
        assertEquals("tok", calls[0].token)
        assertEquals("confirm", JSONObject(calls[0].body!!).getString("kind"))
        assertEquals("dispute", JSONObject(calls[1].body!!).getString("kind"))
    }

    @Test
    fun respondingToYourOwnReportKeepsTheServersCode() {
        val reply = """{"data":null,"feedback":{"opCode":"OWN_REPORT","message":"Own."}}"""

        val error = assertThrows(ApiException::class.java) {
            runBlocking { repository(reply).respond("tok", "r", ResponseKind.CONFIRM) }
        }

        assertEquals("OWN_REPORT", error.opCode)
    }

    @Test
    fun aRefusalShowsTheServersMessageAndKeepsItsCode() {
        val reply = """{"data":null,"feedback":{"opCode":"UNAUTHENTICATED","message":"Please sign in."}}"""

        val error = assertThrows(ApiException::class.java) {
            runBlocking { repository(reply).signIn("t") }
        }

        assertEquals("UNAUTHENTICATED", error.opCode)
        assertEquals("Please sign in.", error.message)
    }

    @Test
    fun anUnreadableReplyIsABadReply() {
        listOf(
            "<html>Internal Server Error</html>",
            ok("""{"token":"t"}"""),                       // missing fields
            session().replace("\"role\":\"contributor\"", "\"role\":null")
        ).forEach { reply ->
            assertThrows(BadReplyException::class.java) {
                runBlocking { repository(reply).signIn("t") }
            }
        }
    }
}
