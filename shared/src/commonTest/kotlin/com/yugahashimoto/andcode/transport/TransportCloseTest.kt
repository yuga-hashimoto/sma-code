package com.yugahashimoto.andcode.transport

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeStringUtf8
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.concurrent.Volatile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Close ownership of the Ktor transport: close is idempotent, closes the owned engine, rejects
 * new REST and stream requests with a typed error instead of touching the network, never
 * reconnects, and cancels an in-flight event collection.
 */
class TransportCloseTest {
    @Test
    fun restRequestAfterCloseFailsTypedWithoutSendingARequest() =
        runTest {
            val requests = mutableListOf<String>()
            val engine =
                MockEngine { request ->
                    requests += request.url.encodedPath
                    respond(HEALTH_JSON, HttpStatusCode.OK, JSON_HEADERS)
                }
            val transport = transport(engine)
            transport.get("global/health")
            assertEquals(1, requests.size)

            transport.close()
            val error = runCatching { transport.get("global/health") }.exceptionOrNull()

            assertIs<TransportError.Closed>(error)
            assertEquals(1, requests.size)
            assertTrue(transport.isClosed)
        }

    @Test
    fun postRequestAfterCloseFailsTypedWithoutSendingARequest() =
        runTest {
            val requests = mutableListOf<String>()
            val engine =
                MockEngine { request ->
                    requests += request.url.encodedPath
                    respond(SESSION_JSON, HttpStatusCode.OK, JSON_HEADERS)
                }
            val transport = transport(engine)

            transport.close()
            val error = runCatching { transport.post("session", "{}") }.exceptionOrNull()

            assertIs<TransportError.Closed>(error)
            assertEquals(0, requests.size)
        }

    @Test
    fun closeIsIdempotent() =
        runTest {
            val transport = transport(MockEngine { respond(HEALTH_JSON, HttpStatusCode.OK, JSON_HEADERS) })

            transport.close()
            transport.close()

            assertTrue(transport.isClosed)
        }

    @Test
    fun sequentialCloseAddsNoReleaseWorkAfterTheFirstClose() =
        runTest {
            val engine = CloseCountingEngine(MockEngine { respond(HEALTH_JSON, HttpStatusCode.OK, JSON_HEADERS) })
            val transport = ownedTransport(engine)

            transport.close()
            val releasedByOneClose = engine.closeCount
            assertTrue(releasedByOneClose >= 1)
            transport.close()

            assertEquals(releasedByOneClose, engine.closeCount)
            assertTrue(transport.isClosed)
        }

    @Test
    fun concurrentCloseReleasesNoMoreThanASingleSequentialClose() =
        runTest {
            val referenceEngine = CloseCountingEngine(MockEngine { respond(HEALTH_JSON, HttpStatusCode.OK, JSON_HEADERS) })
            ownedTransport(referenceEngine).close()
            val releasedByOneClose = referenceEngine.closeCount

            val engine = CloseCountingEngine(MockEngine { respond(HEALTH_JSON, HttpStatusCode.OK, JSON_HEADERS) })
            val transport = ownedTransport(engine)
            val gate = CompletableDeferred<Unit>()
            val closers =
                (1..16).map {
                    launch(Dispatchers.Default) {
                        gate.await()
                        transport.close()
                    }
                }

            gate.complete(Unit)
            closers.forEach { it.join() }

            // Sixteen racing closers must release the engine no more than one close would.
            assertEquals(releasedByOneClose, engine.closeCount)
            assertTrue(transport.isClosed)
        }

    @Test
    fun rejectedEndpointStillWinsOverClosedState() =
        runTest {
            val transport =
                KtorOpenCodeTransport(
                    MockEngine { respond(HEALTH_JSON, HttpStatusCode.OK, JSON_HEADERS) },
                    TransportConfig("http://rejected.example/"),
                )
            transport.close()

            val error = runCatching { transport.get("global/health") }.exceptionOrNull()

            assertIs<TransportError.EndpointRejected>(error)
        }

    @Test
    fun streamStartedAfterCloseFailsTypedWithoutConnectingOrReconnecting() =
        runTest {
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    sseOpen("data: one\n\n")
                }
            val transport = transport(engine, delayMillis = { })

            transport.close()
            val error = runCatching { transport.stream("event").take(1).toList() }.exceptionOrNull()

            assertIs<TransportError.Closed>(error)
            assertEquals(0, calls)
            assertEquals("Closed", transport.diagnostics.lastErrorCategory)
        }

    @Test
    fun closingTransportCancelsTheActiveEventCollection() =
        runTest {
            val engine =
                MockEngine {
                    // One delivered event, then the body stays open like a live SSE connection.
                    sseOpen("data: one\n\n")
                }
            val transport = transport(engine, delayMillis = { })
            val delivered = Channel<String>(Channel.UNLIMITED)
            val collector =
                launch {
                    runCatching { transport.stream("event").collect { delivered.send(it.data) } }
                }

            assertEquals("one", delivered.receive())
            transport.close()
            collector.join()

            assertTrue(collector.isCancelled || collector.isCompleted)
            // Exactly one connection was made; close prevented any reconnect.
            assertEquals(1, engine.requestHistory.size)
        }

    @Test
    fun closedErrorIsNeverRetryableForSse() {
        assertFalse(TransportError.Closed("event").retryableForSse)
    }

    @Test
    fun closedErrorCarriesACategoryButNoStatus() {
        val error = TransportError.Closed("global/event")

        assertEquals("Closed", error.category)
        assertEquals(null, error.statusCode)
    }

    private fun transport(
        engine: MockEngine,
        delayMillis: suspend (Long) -> Unit = { },
    ) = KtorOpenCodeTransport(
        engine,
        TransportConfig("https://example.test/"),
        delayMillis = delayMillis,
    )

    // The client owns the engine (factory-created), so transport close must reach engine.close().
    private fun ownedTransport(engine: HttpClientEngine) =
        KtorOpenCodeTransport(
            engine,
            TransportConfig("https://example.test/"),
            client = HttpClient(OwningEngineFactory(engine)),
        )

    private class CloseCountingEngine(
        private val delegate: HttpClientEngine,
    ) : HttpClientEngine by delegate {
        // Incremented exactly once: HttpClient.close() is CAS-guarded and releases the
        // factory-created engine from a single winner.
        @Volatile
        private var closes = 0
        val closeCount: Int
            get() = closes

        override fun close() {
            closes++
            delegate.close()
        }
    }

    private class OwningEngineFactory(
        private val engine: HttpClientEngine,
    ) : HttpClientEngineFactory<HttpClientEngineConfig> {
        override fun create(block: HttpClientEngineConfig.() -> Unit): HttpClientEngine = engine
    }

    private suspend fun io.ktor.client.engine.mock.MockRequestHandleScope.sseOpen(body: String) =
        respond(ByteChannel(autoFlush = true).also { it.writeStringUtf8(body) }, HttpStatusCode.OK, SSE_HEADERS)

    private companion object {
        const val HEALTH_JSON = """{"healthy":true,"version":"1.2.3"}"""
        const val SESSION_JSON = """{"id":"s1","title":"T","time":{"created":1,"updated":1}}"""
        val JSON_HEADERS = headersOf(HttpHeaders.ContentType, "application/json")
        val SSE_HEADERS = headersOf(HttpHeaders.ContentType, "text/event-stream")
    }
}
