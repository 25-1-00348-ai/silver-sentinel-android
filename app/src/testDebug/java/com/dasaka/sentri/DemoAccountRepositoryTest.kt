package com.dasaka.sentri

import com.dasaka.sentri.data.AccountRepository
import com.dasaka.sentri.data.ApiAccountRepository
import com.dasaka.sentri.data.DemoAccountRepository
import com.dasaka.sentri.data.DemoIdTokenSource
import com.dasaka.sentri.data.DemoTransitRepository
import com.dasaka.sentri.data.FavoriteTarget
import com.dasaka.sentri.data.LiveValue
import com.dasaka.sentri.data.ReportDraft
import com.dasaka.sentri.data.ReportType
import com.dasaka.sentri.data.ResponseKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DemoAccountRepositoryTest {
    private val sent = mutableListOf<String>()

    private val repository: AccountRepository = DemoAccountRepository(
        ApiAccountRepository(
            "https://example.test",
            { sent += it.url; """{"data":null,"feedback":{"opCode":"SAVED","message":"m"}}""" },
            Dispatchers.Unconfined
        )
    )

    @Test
    fun answersToDemoReportsNeverLeaveTheApp() = runBlocking {
        DemoTransitRepository().live("demo-ob").mapNotNull { it.reportUuid }.forEach {
            repository.respond("tok", it, ResponseKind.CONFIRM)
        }

        assertEquals(emptyList<String>(), sent)
    }

    @Test
    fun answersToRealReportsAreStillSent() = runBlocking {
        repository.respond("tok", "real-report", ResponseKind.DISPUTE)

        assertEquals(listOf("https://example.test/api/reports/real-report/responses"), sent)
    }

    @Test
    fun demoReportsAndDemoFavoritesStayLocal() = runBlocking {
        repository.submitReport(
            "tok",
            ReportDraft("r1", ReportType.ARRIVAL, "demo-ob", "demo-bus-ordinary", "ormoc", LiveValue.ARRIVED_NOW)
        )
        repository.addFavorite("tok", "fav-1", FavoriteTarget.ROUTE, "demo-ob")
        assertEquals(1, repository.favorites("tok").size)
        repository.removeFavorite("tok", "fav-1")
        assertEquals(0, repository.favorites("tok").size)
        assertEquals(emptyList<String>(), sent)
    }

    @Test
    fun localDemoSignInHandlesConsentAndLocaleWithoutCallingTheServer() = runBlocking {
        val session = repository.signIn(DemoIdTokenSource.DEMO_ID_TOKEN)
        assertEquals("Demo Rider", session.profile.displayName)
        assertNull(session.profile.privacyNoticeVersion)

        repository.accept(session.token, "2026-11-30")
        repository.updateLocale(session.token, "ceb")
        val updated = repository.profile(session.token)
        assertEquals("2026-11-30", updated.privacyNoticeVersion)
        assertEquals("ceb", updated.locale)
        assertEquals(emptyList<String>(), sent)
    }

    @Test
    fun theDemoHasReportsToAnswer() = runBlocking {
        val answerable = DemoTransitRepository().live("demo-ob")
            .filter { it.reportUuid != null && !it.stale }

        assertEquals(2, answerable.size)
    }

    @Test
    fun submittedDemoReportsAppearInLiveFeedAndStayLocal() = runBlocking {
        val transit = DemoTransitRepository(nowMillis = { 100_000L })
        val accounts = DemoAccountRepository(
            ApiAccountRepository(
                "https://example.test",
                { sent += it.url; """{"data":null,"feedback":{"opCode":"SAVED","message":"m"}}""" },
                Dispatchers.Unconfined
            ),
            transit
        )

        accounts.submitReport(
            "real-session-token",
            ReportDraft(
                uuid = "u1",
                type = ReportType.ARRIVAL,
                routeUuid = "demo-bo",
                busTypeUuid = "demo-bus-ordinary",
                stopUuid = "baybay",
                arrivalStatus = LiveValue.ARRIVED_NOW
            )
        )

        val live = transit.live("demo-bo")
        assertEquals(1, live.size)
        assertEquals(LiveValue.ARRIVED_NOW, live.first().value)
        assertEquals("Ordinary", live.first().busType)
        assertEquals("baybay", live.first().stopUuid)
        assertEquals(false, live.first().verified)

        accounts.respond("real-session-token", live.first().reportUuid!!, ResponseKind.CONFIRM)
        assertEquals(emptyList<String>(), sent)
    }
}
