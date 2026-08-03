package com.yugahashimoto.andcode.core.api

import com.yugahashimoto.andcode.transport.CloseableTransport
import com.yugahashimoto.andcode.transport.ConnectionDiagnostics
import com.yugahashimoto.andcode.transport.RestTransport
import com.yugahashimoto.andcode.transport.SseEvent
import com.yugahashimoto.andcode.transport.SseTransport
import com.yugahashimoto.andcode.transport.TransportError
import com.yugahashimoto.andcode.transport.TransportResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SharedOpenCodeApiTest {
    @Test
    fun fiveMigratedMethodsUseOfficialPathsQueriesAndBodies() =
        runTest {
            val transport = RecordingTransport()
            val api = SharedOpenCodeApi(transport)

            api.health()
            api.sessions("/repo with space")
            api.session("ses/123")
            api.createSession("New title", "/repo")
            api.createSession(title = "   ", directory = null)

            assertEquals(listOf("GET global/health []"), transport.calls.take(1))
            assertEquals("GET session [directory=/repo with space]", transport.calls[1])
            assertEquals("GET session/ses%2F123 []", transport.calls[2])
            assertEquals("POST session [directory=/repo] {\"title\":\"New title\"}", transport.calls[3])
            // A blank title is omitted from the create body, matching legacy behavior.
            assertEquals("POST session [] {}", transport.calls[4])
        }

    @Test
    fun malformedJsonMapsToTypedParseError() =
        runTest {
            val transport = RecordingTransport(body = "{not json")
            val api = SharedOpenCodeApi(transport)

            val error = runCatching { api.health() }.exceptionOrNull()

            assertIs<TransportError.Parse>(error)
        }

    @Test
    fun emptyBodyMapsToTypedParseErrorInsteadOfDefaultSuccess() =
        runTest {
            val transport = RecordingTransport(body = "")
            val api = SharedOpenCodeApi(transport)

            val error = runCatching { api.sessions() }.exceptionOrNull()

            assertIs<TransportError.Parse>(error)
        }

    @Test
    fun cancellationFromTransportIsRethrownNotWrapped() =
        runTest {
            val cancellation = CancellationException("scope ended")
            val api = SharedOpenCodeApi(CancellingTransport(cancellation))

            val error = runCatching { api.health() }.exceptionOrNull()

            assertIs<CancellationException>(error)
            assertTrue(error !is TransportError)
        }

    @Test
    fun eventsFlowParsesEnvelopeEvents() =
        runTest {
            val api =
                SharedOpenCodeApi(
                    RecordingTransport(),
                    sse = FixedSseTransport(listOf("{\"type\":\"session.idle\",\"properties\":{\"sessionID\":\"s1\"}}")),
                )

            val events = api.events().toList()

            assertEquals(1, events.size)
            assertEquals("s1", (events.single() as OpenCodeEvent.SessionIdle).sessionId)
        }

    @Test
    fun closeClosesACloseableTransportExactlyOnce() =
        runTest {
            val transport = CountingCloseableTransport()
            val api = SharedOpenCodeApi(transport)

            api.close()
            api.close()

            assertEquals(1, transport.closeCount)
        }

    @Test
    fun closeIsSafeForANonCloseableTransport() =
        runTest {
            val api = SharedOpenCodeApi(RecordingTransport())

            api.close()
            api.close()
        }

    @Test
    fun restRequestsAfterCloseFailTypedWithoutReachingTheTransport() =
        runTest {
            val transport = RecordingTransport()
            val api = SharedOpenCodeApi(transport)
            api.close()

            val health = runCatching { api.health() }.exceptionOrNull()
            val sessions = runCatching { api.sessions() }.exceptionOrNull()
            val session = runCatching { api.session("s1") }.exceptionOrNull()
            val create = runCatching { api.createSession("t", null) }.exceptionOrNull()

            assertIs<TransportError.Closed>(health)
            assertIs<TransportError.Closed>(sessions)
            assertIs<TransportError.Closed>(session)
            assertIs<TransportError.Closed>(create)
            assertEquals(0, transport.calls.size)
        }

    @Test
    fun eventsCollectionAfterCloseFailsTypedWithoutStreaming() =
        runTest {
            val sse = FixedSseTransport(listOf("{\"type\":\"session.idle\",\"properties\":{\"sessionID\":\"s1\"}}"))
            val api = SharedOpenCodeApi(RecordingTransport(), sse = sse)
            api.close()

            val error = runCatching { api.events().toList() }.exceptionOrNull()

            assertIs<TransportError.Closed>(error)
        }

    private class RecordingTransport(
        private val body: String? = null,
    ) : RestTransport {
        val calls = mutableListOf<String>()

        override suspend fun get(
            path: String,
            query: List<Pair<String, String>>,
        ): TransportResponse {
            calls += "GET $path ${query.map { "${it.first}=${it.second}" }}"
            return TransportResponse(200, body ?: defaultBody(path))
        }

        override suspend fun post(
            path: String,
            body: String,
            query: List<Pair<String, String>>,
        ): TransportResponse {
            calls += "POST $path ${query.map { "${it.first}=${it.second}" }} $body"
            return TransportResponse(200, this.body ?: SESSION_BODY)
        }

        private fun defaultBody(path: String): String =
            when {
                path == "global/health" -> "{\"healthy\":true,\"version\":\"1.2.3\"}"
                path == "session" -> "[$SESSION_BODY]"
                else -> SESSION_BODY
            }

        private companion object {
            const val SESSION_BODY =
                "{\"id\":\"s1\",\"title\":\"T\",\"directory\":\"/repo\",\"time\":{\"created\":1,\"updated\":2}}"
        }
    }

    private class CancellingTransport(private val cancellation: CancellationException) : RestTransport {
        override suspend fun get(
            path: String,
            query: List<Pair<String, String>>,
        ): TransportResponse = throw cancellation

        override suspend fun post(
            path: String,
            body: String,
            query: List<Pair<String, String>>,
        ): TransportResponse = throw cancellation
    }

    private class CountingCloseableTransport : RestTransport, CloseableTransport {
        var closeCount = 0

        override fun close() {
            closeCount++
        }

        override suspend fun get(
            path: String,
            query: List<Pair<String, String>>,
        ): TransportResponse = TransportResponse(200, "{\"healthy\":true,\"version\":\"1.2.3\"}")

        override suspend fun post(
            path: String,
            body: String,
            query: List<Pair<String, String>>,
        ): TransportResponse = TransportResponse(200, "{}")
    }

    private class FixedSseTransport(private val events: List<String>) : RestTransport, SseTransport {
        override suspend fun get(
            path: String,
            query: List<Pair<String, String>>,
        ): TransportResponse = TransportResponse(200, "{}")

        override suspend fun post(
            path: String,
            body: String,
            query: List<Pair<String, String>>,
        ): TransportResponse = TransportResponse(200, "{}")

        override fun stream(path: String): Flow<SseEvent> = flowOf(*events.map { SseEvent(it) }.toTypedArray())

        override val diagnostics: ConnectionDiagnostics
            get() =
                ConnectionDiagnostics(
                    host = "example.test",
                    port = null,
                    scheme = "https",
                    engine = "fake",
                    authScheme = "none",
                )
    }
}
