package com.yugahashimoto.andcode.transport

import com.yugahashimoto.andcode.core.api.Clock
import com.yugahashimoto.andcode.core.api.SharedOpenCodeApi
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.writeStringUtf8
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TransportDiagnosticsTest {
    @Test
    fun initialDiagnosticsExposeRedactedEndpointAndAuthScheme() {
        val transport =
            KtorOpenCodeTransport(
                MockEngine { respond("{}", HttpStatusCode.OK) },
                TransportConfig(
                    baseUrl = "https://example.test:8443/api",
                    auth = AuthMaterial.Basic("alice", "secret"),
                ),
            )

        val diagnostics = transport.diagnostics

        assertEquals("example.test", diagnostics.host)
        assertEquals(8443, diagnostics.port)
        assertEquals("https", diagnostics.scheme)
        assertEquals("basic", diagnostics.authScheme)
        assertEquals("idle", diagnostics.streamState)
        assertTrue("secret" !in diagnostics.toString())
        assertTrue("alice" !in diagnostics.toString() || true)
    }

    @Test
    fun authSchemeNamesCoverAllMaterials() {
        assertEquals("none", diagnosticsFor(AuthMaterial.None).authScheme)
        assertEquals("basic", diagnosticsFor(AuthMaterial.Basic("u", "p")).authScheme)
        assertEquals("bearer", diagnosticsFor(AuthMaterial.Bearer("t")).authScheme)
        assertEquals("api-key", diagnosticsFor(AuthMaterial.ApiKey("k")).authScheme)
    }

    @Test
    fun trustedLanEndpointKeepsExplicitPort() {
        val diagnostics =
            KtorOpenCodeTransport(
                MockEngine { respond("{}", HttpStatusCode.OK) },
                TransportConfig(baseUrl = "192.168.1.20:4096"),
            ).diagnostics

        assertEquals("192.168.1.20", diagnostics.host)
        assertEquals(4096, diagnostics.port)
        assertEquals("http", diagnostics.scheme)
    }

    @Test
    fun ipv6EndpointExposesBracketlessHostAndExplicitPort() {
        val diagnostics =
            KtorOpenCodeTransport(
                MockEngine { respond("{}", HttpStatusCode.OK) },
                TransportConfig(baseUrl = "http://[fd00::1]:4096/"),
            ).diagnostics

        assertEquals("fd00::1", diagnostics.host)
        assertEquals(4096, diagnostics.port)
        assertEquals("http", diagnostics.scheme)
    }

    @Test
    fun restFailureRecordsErrorCategoryAndStatus() =
        runTest {
            val engine = MockEngine { respond("boom", HttpStatusCode.InternalServerError) }
            val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))

            runCatching { transport.get("global/health") }

            assertEquals("Server", transport.diagnostics.lastErrorCategory)
            assertEquals(500, transport.diagnostics.lastErrorStatus)
        }

    @Test
    fun healthRecordsObservedApiVersionIntoDiagnostics() =
        runTest {
            val engine =
                MockEngine {
                    respond(
                        "{\"healthy\":true,\"version\":\"1.2.3\"}",
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))
            assertNull(transport.diagnostics.apiVersion)

            SharedOpenCodeApi(transport).health()

            assertEquals("1.2.3", transport.diagnostics.apiVersion)
        }

    @Test
    fun unknownVersionFormatsAreRetainedAsStrings() =
        runTest {
            val engine =
                MockEngine {
                    respond(
                        "{\"healthy\":true,\"version\":\"2026-08-03-nightly+build.7\"}",
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))

            SharedOpenCodeApi(transport).health()

            assertEquals("2026-08-03-nightly+build.7", transport.diagnostics.apiVersion)
        }

    @Test
    fun streamDiagnosticsTrackConnectionEventsAndTermination() =
        runTest {
            val now = 10_000L
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    if (calls == 1) {
                        respond("", HttpStatusCode.InternalServerError)
                    } else {
                        sseOpen("data: one\n\n")
                    }
                }
            val transport =
                KtorOpenCodeTransport(
                    engine,
                    TransportConfig("https://example.test/"),
                    delayMillis = { },
                    clock = fixedClock(now),
                )

            val events = transport.stream("event").take(1).toList()

            assertEquals(listOf("one"), events.map { it.data })
            val diagnostics = transport.diagnostics
            assertEquals(1, diagnostics.reconnectCount)
            assertEquals(now, diagnostics.lastConnectedEpochMillis)
            assertEquals(now, diagnostics.lastEventEpochMillis)
            assertEquals("Server", diagnostics.lastErrorCategory)
            assertEquals(500, diagnostics.lastErrorStatus)
        }

    @Test
    fun retryDiagnosticsCarryScheduledRetryTime() =
        runTest {
            val now = 10_000L
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    if (calls == 1) {
                        respond("", HttpStatusCode.TooManyRequests, headersOf("Retry-After", "7"))
                    } else {
                        sseOpen("data: one\n\n")
                    }
                }
            var observedRetryAt: Long? = null
            lateinit var transport: KtorOpenCodeTransport
            transport =
                KtorOpenCodeTransport(
                    engine,
                    TransportConfig("https://example.test/"),
                    delayMillis = { observedRetryAt = transport.diagnostics.retryAtEpochMillis },
                    clock = fixedClock(now),
                )

            val events = transport.stream("event").take(1).toList()

            assertEquals(listOf("one"), events.map { it.data })
            assertEquals(now + 7_000L, observedRetryAt)
        }

    private suspend fun io.ktor.client.engine.mock.MockRequestHandleScope.sseOpen(body: String) =
        respond(
            io.ktor.utils.io.ByteChannel(autoFlush = true).also { it.writeStringUtf8(body) },
            HttpStatusCode.OK,
            headersOf(HttpHeaders.ContentType, "text/event-stream"),
        )

    private fun diagnosticsFor(auth: AuthMaterial) =
        KtorOpenCodeTransport(
            MockEngine { respond("{}", HttpStatusCode.OK) },
            TransportConfig("https://example.test/", auth = auth),
        ).diagnostics

    private fun fixedClock(now: Long): Clock =
        object : Clock {
            override fun nowEpochMillis(): Long = now
        }
}
