package com.yugahashimoto.andcode.transport

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.client.engine.mock.respond
import io.ktor.utils.io.writeStringUtf8
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TransportFailureMappingTest {
    @Test
    fun requestTimeoutMapsToTypedTimeout() =
        assertMapped(
            thrown = HttpRequestTimeoutException("https://example.test/global/health", 120_000),
        ) { error ->
            val timeout = assertIs<TransportError.Timeout>(error)
            assertEquals("request", timeout.phase)
        }

    @Test
    fun connectTimeoutMapsToTypedTimeout() =
        assertMapped(thrown = ConnectTimeoutException("connect timed out")) { error ->
            val timeout = assertIs<TransportError.Timeout>(error)
            assertEquals("connect", timeout.phase)
        }

    @Test
    fun socketTimeoutMapsToTypedTimeout() =
        assertMapped(thrown = SocketTimeoutException("socket timed out")) { error ->
            val timeout = assertIs<TransportError.Timeout>(error)
            assertEquals("socket", timeout.phase)
        }

    @Test
    fun sslFailureMapsToTlsThroughNameHeuristic() =
        assertMapped(thrown = FakeSslException("handshake failed")) { error ->
            assertIs<TransportError.Tls>(error)
        }

    @Test
    fun tlsClassificationSurvivesWrapperCauses() =
        assertMapped(
            thrown = IOException("I/O failure", IOException("engine failure", FakeSslException("bad certificate"))),
        ) { error ->
            assertIs<TransportError.Tls>(error)
        }

    @Test
    fun connectFailureMapsToRefusedThroughNameHeuristic() =
        assertMapped(thrown = FakeConnectException("connection refused")) { error ->
            assertIs<TransportError.ConnectionRefused>(error)
        }

    @Test
    fun unresolvedHostMapsToRefusedThroughCauseTraversal() =
        assertMapped(thrown = IOException("request failed", FakeUnknownHostException("no address"))) { error ->
            assertIs<TransportError.ConnectionRefused>(error)
        }

    @Test
    fun plainIoFailureMapsToRetryableNetworkError() =
        assertMapped(thrown = IOException("connection reset")) { error ->
            val network = assertIs<TransportError.Network>(error)
            assertTrue(network.retryableForSse)
        }

    @Test
    fun unknownFailureStaysTypedUnknown() =
        assertMapped(thrown = IllegalStateException("odd engine state")) { error ->
            assertIs<TransportError.Unknown>(error)
        }

    @Test
    fun cancellationPropagatesUnchangedWithoutTypedError() =
        runTest {
            val cancellation = CancellationException("collector went away")
            val engine = MockEngine { throw cancellation }
            val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))

            val error = runCatching { transport.get("global/health") }.exceptionOrNull()

            // Coroutine machinery may copy CancellationException while propagating it; the
            // contract is that it stays a CancellationException and is never converted.
            assertIs<CancellationException>(error)
            assertEquals("collector went away", error.message)
        }

    @Test
    fun streamCancellationPropagatesUnchanged() =
        runTest {
            val cancellation = CancellationException("collector went away")
            val engine = MockEngine { throw cancellation }
            val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))

            val error =
                runCatching {
                    transport.stream("global/event").collect { }
                }.exceptionOrNull()

            assertIs<CancellationException>(error)
            assertEquals("collector went away", error.message)
            assertEquals("cancelled", transport.diagnostics.terminationReason)
        }

    @Test
    fun restFailuresAreTypedAndNeverRetried() =
        runTest {
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    throw FakeConnectException("connection refused")
                }
            val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))

            val error = runCatching { transport.get("global/health") }.exceptionOrNull()

            assertIs<TransportError.ConnectionRefused>(error)
            assertEquals(1, calls)
        }

    @Test
    fun sseReconnectsOnNetworkFailureAndStopsOnTls() =
        runTest {
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    if (calls == 1) {
                        throw IOException("connection reset")
                    } else {
                        val channel = io.ktor.utils.io.ByteChannel(autoFlush = true)
                        channel.writeStringUtf8("data: ok\n\n")
                        respond(channel, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/event-stream"))
                    }
                }
            val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"), delayMillis = { })

            val event = transport.stream("event").first()
            assertEquals("ok", event.data)
            assertEquals(2, calls)

            var tlsCalls = 0
            val tlsEngine =
                MockEngine {
                    tlsCalls++
                    throw FakeSslException("certificate unknown")
                }
            val tlsTransport = KtorOpenCodeTransport(tlsEngine, TransportConfig("https://example.test/"), delayMillis = { })
            val error =
                runCatching {
                    tlsTransport.stream("event").collect { }
                }.exceptionOrNull()
            assertIs<TransportError.Tls>(error)
            assertEquals(1, tlsCalls)
        }

    private fun assertMapped(
        thrown: Throwable,
        verify: (TransportError) -> Unit,
    ) = runTest {
        val engine = MockEngine { throw thrown }
        val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))

        val error = runCatching { transport.get("global/health") }.exceptionOrNull()

        val transportError = assertIs<TransportError>(error)
        assertEquals("global/health", transportError.operation)
        verify(transportError)
    }
}

private class FakeSslException(message: String) : Exception(message)

private class FakeConnectException(message: String) : Exception(message)

private class FakeUnknownHostException(message: String) : Exception(message)
