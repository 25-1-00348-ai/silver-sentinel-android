package com.dasaka.sentri

import com.dasaka.sentri.data.AccountRepository
import com.dasaka.sentri.data.ApiAccountRepository
import com.dasaka.sentri.data.DemoAccountRepository
import com.dasaka.sentri.data.DemoTransitRepository
import com.dasaka.sentri.data.ResponseKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
    fun theDemoHasReportsToAnswer() = runBlocking {
        val answerable = DemoTransitRepository().live("demo-ob")
            .filter { it.reportUuid != null && !it.stale }

        assertEquals(2, answerable.size)
    }
}
