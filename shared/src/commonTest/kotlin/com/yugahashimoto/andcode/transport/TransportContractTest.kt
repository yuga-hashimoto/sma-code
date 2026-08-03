package com.yugahashimoto.andcode.transport

import com.yugahashimoto.andcode.core.api.SharedOpenCodeApi
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TransportContractTest {
    @Test
    fun healthRequestCarriesBasicAuthAndJsonHeaders() =
        runTest {
            var requestPath = ""
            var authorization = ""
            val engine =
                MockEngine(
                    MockEngineConfig().apply {
                        addHandler { request ->
                            requestPath = request.url.toString()
                            authorization = request.headers[HttpHeaders.Authorization].orEmpty()
                            respond(
                                content = "{\"healthy\":true,\"version\":\"1.2.3\"}",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, "application/json"),
                            )
                        }
                    },
                )
            val api =
                SharedOpenCodeApi(
                    KtorOpenCodeTransport(
                        engine = engine,
                        config =
                            TransportConfig(
                                baseUrl = "https://example.test/api/",
                                auth = AuthMaterial.Basic("alice", "secret"),
                            ),
                    ),
                )

            assertEquals("1.2.3", api.health().version)
            assertEquals("https://example.test/api/global/health", requestPath)
            assertTrue(authorization.startsWith("Basic "))
            assertTrue(authorization.contains("YWxpY2U6c2VjcmV0"))
        }

    @Test
    fun statusMatrixUsesStableTypedErrors() =
        runTest {
            val statuses = listOf(400, 401, 403, 404, 409, 429, 500)
            statuses.forEach { status ->
                val engine = MockEngine { respond("password=supersecret token=private", HttpStatusCode.fromValue(status)) }
                val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))
                val error = kotlin.runCatching { transport.get("global/health") }.exceptionOrNull()
                assertIs<TransportError>(error)
                assertEquals(status, error.statusCode)
                assertTrue("supersecret" !in error.message.orEmpty())
                assertTrue("private" !in error.message.orEmpty())
            }
        }

    @Test
    fun sseConcatenatesDataLinesAndFlushesAtEof() =
        runTest {
            val engine =
                MockEngine { request ->
                    assertEquals("text/event-stream", request.headers[HttpHeaders.Accept])
                    respond(
                        "data: first\ndata: line\n\n data ignored\ndata: final",
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, "text/event-stream"),
                    )
                }
            val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))
            val events = transport.stream("event").take(2).toList()
            assertEquals(listOf("first\nline", "final"), events.map { it.data })
        }

    @Test
    fun unsupportedGlobalEventFallsBackToInstanceEvent() =
        runTest {
            val paths = mutableListOf<String>()
            val engine =
                MockEngine { request ->
                    paths += request.url.encodedPath
                    if (paths.size == 1) {
                        respond("", HttpStatusCode.NotFound)
                    } else {
                        respond("data: recovered\n\n", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/event-stream"))
                    }
                }
            val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))
            val event = transport.stream("global/event").take(1).toList().single()
            assertEquals("recovered", event.data)
            assertEquals(listOf("/global/event", "/event"), paths)
        }
}
