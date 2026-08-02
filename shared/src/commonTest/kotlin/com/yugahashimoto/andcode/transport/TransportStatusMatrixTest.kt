package com.yugahashimoto.andcode.transport

import com.yugahashimoto.andcode.core.api.SharedOpenCodeApi
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TransportStatusMatrixTest {
    @Test
    fun twoxxResponsesAreSuccessAndPreserveBodyAndStatus() =
        runTest {
            listOf(200, 201, 202).forEach { status ->
                val engine = MockEngine { respond(TransportFixtures.FIXTURE_HEALTH_JSON, HttpStatusCode.fromValue(status)) }
                val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))

                val response = transport.get("global/health")

                assertEquals(status, response.statusCode)
                assertEquals(TransportFixtures.FIXTURE_HEALTH_JSON, response.body)
            }
        }

    @Test
    fun noContentSuccessReturnsEmptyBodyWithoutError() =
        runTest {
            val engine = MockEngine { respond("", HttpStatusCode.NoContent) }
            val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))

            val response = transport.post("session/abc/abort", "{}")

            assertEquals(204, response.statusCode)
            assertEquals("", response.body)
        }

    @Test
    fun errorStatusesUseStableTypedErrorsAndFixtureBodies() =
        runTest {
            val cases =
                mapOf(
                    400 to TransportFixtures.FIXTURE_ERROR_400_JSON,
                    401 to TransportFixtures.FIXTURE_ERROR_401_JSON,
                    403 to TransportFixtures.FIXTURE_ERROR_403_JSON,
                    404 to TransportFixtures.FIXTURE_ERROR_404_JSON,
                    409 to TransportFixtures.FIXTURE_ERROR_409_JSON,
                    429 to TransportFixtures.FIXTURE_ERROR_429_JSON,
                    500 to TransportFixtures.FIXTURE_ERROR_500_JSON,
                )
            cases.forEach { (status, body) ->
                val engine = MockEngine { respond(body, HttpStatusCode.fromValue(status)) }
                val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))

                val error = runCatching { transport.get("global/health") }.exceptionOrNull()

                val transportError = assertIs<TransportError>(error, "status $status")
                assertEquals(status, transportError.statusCode, "status $status")
            }
        }

    @Test
    fun unmappedClientErrorBecomesTypedHttpError() =
        runTest {
            val engine = MockEngine { respond("teapot", HttpStatusCode.fromValue(418)) }
            val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))

            val error = runCatching { transport.get("global/health") }.exceptionOrNull()

            val http = assertIs<TransportError.Http>(error)
            assertEquals(418, http.statusCode)
        }

    @Test
    fun rateLimitedErrorCarriesRetryAfter() =
        runTest {
            val engine =
                MockEngine {
                    respond(TransportFixtures.FIXTURE_ERROR_429_JSON, HttpStatusCode.TooManyRequests, headersOf("Retry-After", "9"))
                }
            val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))

            val error = runCatching { transport.get("global/health") }.exceptionOrNull()

            val rateLimited = assertIs<TransportError.RateLimited>(error)
            assertEquals(9_000L, rateLimited.retryAfterMillis)
        }

    @Test
    fun unauthorizedFixtureSecretNeverEscapes() =
        runTest {
            val engine = MockEngine { respond(TransportFixtures.FIXTURE_ERROR_401_JSON, HttpStatusCode.Unauthorized) }
            val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))

            val error = runCatching { transport.get("global/health") }.exceptionOrNull()

            assertTrue("fixture-secret-token" !in (error as TransportError).message.orEmpty())
        }

    @Test
    fun malformedJsonFromApiMethodsMapsToParse() =
        runTest {
            val engine = MockEngine { respond("{not json", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json")) }
            val api = SharedOpenCodeApi(KtorOpenCodeTransport(engine, TransportConfig("https://example.test/")))

            assertIs<TransportError.Parse>(runCatching { api.health() }.exceptionOrNull())
            assertIs<TransportError.Parse>(runCatching { api.sessions() }.exceptionOrNull())
        }

    @Test
    fun emptyBodyFromApiMethodsMapsToParseNotDefaultSuccess() =
        runTest {
            val engine = MockEngine { respond("", HttpStatusCode.OK) }
            val api = SharedOpenCodeApi(KtorOpenCodeTransport(engine, TransportConfig("https://example.test/")))

            assertIs<TransportError.Parse>(runCatching { api.session("ses_1") }.exceptionOrNull())
            assertIs<TransportError.Parse>(runCatching { api.createSession("t") }.exceptionOrNull())
        }

    @Test
    fun fixtureSessionsDecodeThroughApi() =
        runTest {
            val engine =
                MockEngine {
                    respond(
                        TransportFixtures.FIXTURE_SESSIONS_JSON,
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            val api = SharedOpenCodeApi(KtorOpenCodeTransport(engine, TransportConfig("https://example.test/")))

            val sessions = api.sessions()

            assertEquals(listOf("ses_1", "ses_2"), sessions.map { it.id })
        }
}
