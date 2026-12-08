package com.dasaka.sentri

import com.dasaka.sentri.data.ApiException
import com.dasaka.sentri.data.ApiTransitRepository
import com.dasaka.sentri.data.BadReplyException
import com.dasaka.sentri.data.DayType
import com.dasaka.sentri.data.Departure
import java.time.LocalTime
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
    fun sendsTheSearchAsTheQParameter() = runBlocking {
        val urls = mutableListOf<String>()
        repository { urls += it; page("", "null") }.routes("a b&c")

        assertEquals("https://example.test/api/routes?limit=100&q=a+b%26c", urls.single())
    }

    private val busTypes = page(
        """{"uuid":"b1","name":"Ordinary"},{"uuid":"b2","name":"Air-conditioned"}""",
        "null"
    )

    @Test
    fun readsDeparturesForOneDay() = runBlocking {
        val urls = mutableListOf<String>()
        val departure = """{"uuid":"d1","stop_uuid":null,"bus_type_uuid":"b2",
            "day_type":"saturday","departure_time":"06:30:00"}"""
        val result = repository { url ->
            urls += url
            if ("bus-types" in url) busTypes else page(departure, "null")
        }.departures("r1", DayType.SATURDAY).single()

        assertEquals(
            "https://example.test/api/routes/r1/schedules?limit=100&day_type=saturday",
            urls.last()
        )
        assertEquals(Departure("d1", null, "Air-conditioned", LocalTime.of(6, 30)), result)
    }

    @Test
    fun namesAndOrdersFaresByBusType() = runBlocking {
        fun fare(id: String, bus: String, discounted: String) =
            """{"uuid":"$id","bus_type_uuid":"$bus","origin_stop_uuid":"s1",
                "destination_stop_uuid":"s2","regular_amount":"25.00",
                "discounted_amount":$discounted}"""
        val fares = fare("f2", "b2", "null") + "," + fare("f1", "b1", "\"20.00\"")
        val result = repository { url ->
            if ("bus-types" in url) busTypes else page(fares, "null")
        }.fares("r1")

        assertEquals(listOf("Ordinary", "Air-conditioned"), result.map { it.busType })
        assertEquals(listOf("20.00", null), result.map { it.discountedAmount })
    }

    @Test
    fun keepsARecordThatAppearsOnTwoPagesOnce() = runBlocking {
        val stops = repository { url ->
            if ("cursor" in url) page(stop(1) + "," + stop(2), "null") else page(stop(1), "\"a\"")
        }.stops("r1")

        assertEquals(listOf("s1", "s2"), stops.map { it.uuid })
    }

    @Test(timeout = 5_000)
    fun stopsWhenTheServerRepeatsACursor() {
        assertThrows(BadReplyException::class.java) {
            runBlocking { repository { page(stop(1), "\"same\"") }.stops("r1") }
        }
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
        assertThrows(BadReplyException::class.java) {
            runBlocking { repository { "<html>" }.routes() }
        }
    }
}
