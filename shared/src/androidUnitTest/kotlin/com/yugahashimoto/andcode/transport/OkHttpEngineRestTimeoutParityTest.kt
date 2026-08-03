package com.yugahashimoto.andcode.transport

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.net.ServerSocket
import java.net.Socket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Behavioral proof on the real OkHttp engine that REST restores the exact legacy policy —
 * 15s connect, 120s read, 30s write, and no overall call timeout — while the SSE stream keeps
 * its per-request infinite timeouts (covered by [OkHttpEngineTimeoutBehaviorTest]). A raw socket
 * plays the server so each timeout dimension can be provoked in isolation.
 */
class OkHttpEngineRestTimeoutParityTest {
    @Test
    fun restReadTimeoutFiresWhenServerReadsTheRequestButNeverAnswers() {
        ServerSocket(0).use { server ->
            val serverThread =
                Thread {
                    runCatching {
                        server.accept().use { socket ->
                            drainRequestHeaders(socket)
                            Thread.sleep(5_000)
                        }
                    }
                }.apply {
                    isDaemon = true
                    start()
                }

            val transport =
                platformTransport(
                    config(server.localPort, readMillis = 300, writeMillis = 300),
                )

            val started = System.nanoTime()
            val error =
                runCatching {
                    runBlocking { withTimeout(5_000) { transport.get("global/health") } }
                }.exceptionOrNull()
            val elapsedMillis = (System.nanoTime() - started) / 1_000_000

            assertIs<TransportError.Timeout>(error)
            assertTrue(elapsedMillis >= 250, "read timeout fired too early: ${elapsedMillis}ms")
            assertTrue(elapsedMillis < 2_500, "read timeout fired too late: ${elapsedMillis}ms")
            serverThread.join(2_000)
        }
    }

    @Test
    fun restWriteTimeoutIsIndependentFromReadTimeout() {
        // The server accepts the connection but never reads, so the socket window closes and the
        // streaming request body blocks in write. With write=300ms and read=5000ms the failure
        // must come from the write timeout alone.
        //
        // Determinism across platforms: a body that merely exceeds this machine's default buffers
        // is not enough — Linux autotunes the TCP window, so a 2 MiB body fit the buffers on the
        // Ubuntu CI and the call starved until the outer coroutine timeout instead. Two guards fix
        // this: the accepted socket pins a small receive buffer (an explicit SO_RCVBUF disables
        // Linux receive-side autotuning), and the body is far larger than any sender-side buffer
        // the client can autotune (Linux tcp_wmem max defaults to 4 MiB). MockWebServer's
        // DO_NOT_READ_REQUEST_BODY policy stalls the body too but cannot constrain its accepted
        // socket buffers, so it leaves the same autotune hole; a raw socket can.
        ServerSocket(0).use { server ->
            val serverThread =
                Thread {
                    runCatching {
                        server.accept().use { socket ->
                            socket.receiveBufferSize = 8 * 1024
                            Thread.sleep(5_000)
                        }
                    }
                }.apply {
                    isDaemon = true
                    start()
                }

            val transport =
                platformTransport(
                    config(server.localPort, readMillis = 5_000, writeMillis = 300),
                )
            val body = "x".repeat(16 * 1024 * 1024)

            val started = System.nanoTime()
            val error =
                runCatching {
                    runBlocking { withTimeout(4_000) { transport.post("session", body) } }
                }.exceptionOrNull()
            val elapsedMillis = (System.nanoTime() - started) / 1_000_000

            assertIs<TransportError.Timeout>(error)
            assertTrue(elapsedMillis >= 250, "write timeout fired too early: ${elapsedMillis}ms")
            assertTrue(elapsedMillis < 2_500, "write timeout must fire long before the 5s read timeout: ${elapsedMillis}ms")
            serverThread.join(2_000)
        }
    }

    @Test
    fun restHasNoOverallRequestTimeoutWhileDataKeepsFlowing() {
        // Legacy OkHttp sets no callTimeout: a response that trickles in within the read timeout
        // must complete even when its total duration exceeds the read timeout value.
        ServerSocket(0).use { server ->
            val serverThread =
                Thread {
                    runCatching {
                        server.accept().use { socket ->
                            drainRequestHeaders(socket)
                            val out = socket.getOutputStream()
                            out.write(SLOW_HEADERS.toByteArray())
                            out.flush()
                            repeat(7) {
                                out.write("aaaa".toByteArray())
                                out.flush()
                                Thread.sleep(150)
                            }
                            out.write("done".toByteArray())
                            out.flush()
                            Thread.sleep(300)
                        }
                    }
                }.apply {
                    isDaemon = true
                    start()
                }

            val transport =
                platformTransport(
                    config(server.localPort, readMillis = 400, writeMillis = 400),
                )

            val response =
                runBlocking {
                    withTimeout(5_000) { transport.get("global/health") }
                }

            assertEquals(200, response.statusCode)
            assertEquals("aaaa".repeat(7) + "done", response.body)
            serverThread.join(2_000)
        }
    }

    private fun config(
        port: Int,
        readMillis: Long,
        writeMillis: Long,
    ) = TransportConfig(
        baseUrl = "http://127.0.0.1:$port/",
        timeouts = TimeoutPolicy(connectMillis = 2_000, readMillis = readMillis, writeMillis = writeMillis),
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
        const val SLOW_HEADERS = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: 32\r\n\r\n"
    }
}
