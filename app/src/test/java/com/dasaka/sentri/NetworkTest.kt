package com.dasaka.sentri

import com.dasaka.sentri.data.ApiException
import com.dasaka.sentri.data.ApiTransitRepository
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Real HTTP against a server on this computer, so nothing reaches the live API. */
class NetworkTest {
    private val server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
    private val open = mutableListOf<Socket>()
    private val baseUrl = "http://127.0.0.1:${server.localPort}"

    @After
    fun stop() {
        open.forEach { it.close() }
        server.close()
    }

    /** Answers one request with [status] and [body], or never answers when [status] is null. */
    private fun answer(status: String?, body: String = "") {
        thread(isDaemon = true) {
            val socket = server.accept()
            open += socket
            val request = socket.getInputStream().bufferedReader()
            while (!request.readLine().isNullOrEmpty()) Unit
            if (status == null) return@thread
            val bytes = body.toByteArray()
            socket.getOutputStream().apply {
                write(
                    ("HTTP/1.1 $status\r\nContent-Length: ${bytes.size}\r\n" +
                        "Connection: close\r\n\r\n").toByteArray()
                )
                write(bytes)
                flush()
            }
            socket.close()
        }
    }

    private fun routes(url: String = baseUrl) =
        runBlocking { ApiTransitRepository(url, timeoutMillis = 500).routes() }

    @Test
    fun anUnauthorizedStatusKeepsTheServerCode() {
        answer(
            "401 Unauthorized",
            """{"data":null,"feedback":{"opCode":"UNAUTHORIZED","message":"Please sign in."}}"""
        )

        val error = assertThrows(ApiException::class.java) { routes() }

        assertEquals("UNAUTHORIZED", error.opCode)
    }

    @Test
    fun aSlowServerTimesOut() {
        answer(null)

        assertThrows(IOException::class.java) { routes() }
    }

    @Test
    fun anUnreachableServerFails() {
        server.close()

        assertThrows(IOException::class.java) { routes() }
    }
}
