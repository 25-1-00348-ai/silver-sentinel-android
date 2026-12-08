package com.dasaka.sentri

import com.dasaka.sentri.data.ApiException
import com.dasaka.sentri.data.ApiTransitRepository
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ApiTransitRepositoryTest {
    private fun repository(fetch: (String) -> String) =
        ApiTransitRepository("https://example.test", fetch, Dispatchers.Unconfined)

    private fun page(items: String, next: String) =
        """{"data":{"items":[$items],"next_cursor":$next},"feedback":{"opCode":"OK","message":"Done."}}"""

    private fun stop(rank: Int) = """{"uuid":"s$rank","name":"Stop $rank","rank":$rank}"""

    @Test
    fun followsEveryPage() = runBlocking {
        val urls = mutableListOf<String>()
        val stops = repository { url ->
            urls += url
            if ("cursor" in url) page(stop(2), "null") else page(stop(1), "\"abc=\"")
        }.stops("r1")

        assertEquals(listOf("Stop 1", "Stop 2"), stops.map { it.name })
        assertEquals("https://example.test/api/routes/r1/stops?limit=100&cursor=abc%3D", urls[1])
    }

    @Test
    fun readsRouteFields() = runBlocking {
        val route = """{"uuid":"r1","code":"C","name":"N","origin_name":"A","destination_name":"B"}"""
        val result = repository { page(route, "null") }.routes().single()

        assertEquals("A" to "B", result.originName to result.destinationName)
    }

    @Test
    fun reportsTheServerCodeAndMessage() {
        val body = """{"data":null,"feedback":{"opCode":"NOT_FOUND","message":"We could not find that."}}"""
        val error = assertThrows(ApiException::class.java) {
            runBlocking { repository { body }.routes() }
        }

        assertEquals("NOT_FOUND", error.opCode)
        assertEquals("We could not find that.", error.message)
    }

    @Test
    fun treatsAMalformedBodyAsAFailedRequest() {
        assertThrows(IOException::class.java) {
            runBlocking { repository { "<html>" }.routes() }
        }
    }
}
