package com.yugahashimoto.andcode.transport

import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.net.ServerSocket
import java.net.Socket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * Behavioral proof on the real OkHttp engine that REST keeps finite timeouts while the SSE
 * stream has no finite request or socket-idle timeout, matching the legacy client's
 * `readTimeout(0)` event stream. A raw socket plays the server so no response arrives until the
 * test decides.
 */
class OkHttpEngineTimeoutBehaviorTest {
    @Test
    fun restRequestFailsWithTypedTimeoutWhenServerNeverResponds() {
        // The listen backlog completes the TCP handshake, but nothing ever reads or answers,
        // so the request must die on the finite REST request timeout.
        ServerSocket(0).use { server ->
            val transport = platformTransport(config(server.localPort, readMillis = 300))

            val error =
                runCatching {
                    runBlocking { withTimeout(5_000) { transport.get("global/health") } }
                }.exceptionOrNull()

            assertIs<TransportError.Timeout>(error)
        }
    }

    @Test
    fun sseStreamSurvivesIdlePeriodLongerThanRestRequestTimeout() {
        ServerSocket(0).use { server ->
            val serverThread =
                Thread {
                    runCatching {
                        server.accept().use { socket ->
                            drainRequestHeaders(socket)
                            // Idle well beyond the REST request timeout before answering.
                            Thread.sleep(900)
                            socket.getOutputStream().write(SSE_HEADERS.toByteArray())
                            socket.getOutputStream().write("data: survived\n\n".toByteArray())
                            socket.getOutputStream().flush()
                            Thread.sleep(300)
                        }
                    }
                }.apply {
                    isDaemon = true
                    start()
                }

            val transport = platformTransport(config(server.localPort, readMillis = 300))

            val events =
                runBlocking {
                    withTimeout(5_000) { transport.stream("event").take(1).toList() }
                }

            assertEquals(listOf("survived"), events.map { it.data })
            serverThread.join(2_000)
        }
    }

    @Test
    fun sseStreamHasNoSocketIdleTimeoutBetweenEvents() {
        ServerSocket(0).use { server ->
            val serverThread =
                Thread {
                    runCatching {
                        server.accept().use { socket ->
                            drainRequestHeaders(socket)
                            socket.getOutputStream().write(SSE_HEADERS.toByteArray())
                            socket.getOutputStream().write("data: first\n\n".toByteArray())
                            socket.getOutputStream().flush()
                            // Idle between events beyond the REST socket timeout.
                            Thread.sleep(900)
                            socket.getOutputStream().write("data: second\n\n".toByteArray())
                            socket.getOutputStream().flush()
                            Thread.sleep(300)
                        }
                    }
                }.apply {
                    isDaemon = true
                    start()
                }

            val transport = platformTransport(config(server.localPort, readMillis = 300))

            val events =
                runBlocking {
                    withTimeout(5_000) { transport.stream("event").take(2).toList() }
                }

            assertEquals(listOf("first", "second"), events.map { it.data })
            serverThread.join(2_000)
        }
    }

    private fun config(
        port: Int,
        readMillis: Long,
    ) = TransportConfig(
        baseUrl = "http://127.0.0.1:$port/",
        timeouts = TimeoutPolicy(connectMillis = 2_000, readMillis = readMillis, writeMillis = readMillis),
        retry = RetryPolicy(initialDelayMillis = 50, maxDelayMillis = 100, maxAttempts = 2),
    )

    private fun drainRequestHeaders(socket: Socket) {
        val reader = socket.getInputStream().bufferedReader()
        while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
        }
    }

    private companion object {
        const val SSE_HEADERS = "HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nCache-Control: no-cache\r\n\r\n"
    }
}
