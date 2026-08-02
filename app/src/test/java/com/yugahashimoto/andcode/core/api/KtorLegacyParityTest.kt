package com.yugahashimoto.andcode.core.api

import com.yugahashimoto.andcode.data.connection.ConnectionProfile
import com.yugahashimoto.andcode.transport.KtorOpenCodeTransport
import com.yugahashimoto.andcode.transport.TransportConfig
import com.yugahashimoto.andcode.transport.TransportError
import com.yugahashimoto.andcode.transport.AuthMaterial
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Plan item 7: the same first-slice cases run through legacy MockWebServer and Ktor MockEngine.
 * Requests (path/query/body/auth) and responses (decoded models, parsed events, error status)
 * must be equivalent for the migrated slice before the flag may default to Ktor.
 */
class KtorLegacyParityTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun healthParity() =
        runBlocking {
            val body = """{"healthy":true,"version":"1.17.20"}"""
            server.enqueue(MockResponse().setBody(body))
            val legacy = legacyClient(password = "pw")
            val ktor = ktorClient(password = "pw") { body }

            val legacyHealth = legacy.health()
            val ktorHealth = ktor.health()

            assertEquals(legacyHealth, ktorHealth)
            val legacyRequest = server.takeRequest()
            assertEquals("/global/health", legacyRequest.path)
            assertEquals(Credentials.basic("opencode", "pw"), legacyRequest.getHeader("Authorization"))
        }

    @Test
    fun sessionsParityWithDirectoryQuery() =
        runBlocking {
            val body = """[{"id":"s1","title":"Existing","directory":"/repo","time":{"created":1,"updated":2}}]"""
            server.enqueue(MockResponse().setBody(body))
            val legacy = legacyClient()
            val ktor = ktorClient { body }

            val legacySessions = legacy.sessions("/repo with space")
            val ktorSessions = ktor.sessions("/repo with space")

            assertEquals(legacySessions, ktorSessions)
            assertEquals("/session?directory=%2Frepo%20with%20space", server.takeRequest().path)
        }

    @Test
    fun sessionLookupParity() =
        runBlocking {
            val body = """{"id":"s1","title":"Existing","directory":"/repo","time":{"created":1,"updated":2}}"""
            server.enqueue(MockResponse().setBody(body))
            val legacy = legacyClient()
            val ktor = ktorClient { body }

            assertEquals(legacy.session("s1"), ktor.session("s1"))
            assertEquals("/session/s1", server.takeRequest().path)
        }

    @Test
    fun createSessionParitySendsTitleOnlyWhenNonblank() =
        runBlocking {
            val body = """{"id":"s2","title":"New","directory":"/repo","time":{"created":3,"updated":3}}"""
            server.enqueue(MockResponse().setBody(body))
            server.enqueue(MockResponse().setBody(body))
            val legacy = legacyClient()
            val ktorRequests = mutableListOf<Pair<String, String>>()
            val ktor = ktorClient(onRequest = { path, requestBody -> ktorRequests += path to requestBody }) { body }

            assertEquals(legacy.createSession("New", "/repo"), ktor.createSession("New", "/repo"))
            assertEquals(legacy.createSession("   ", null), ktor.createSession("   ", null))

            val first = server.takeRequest()
            assertEquals("/session?directory=%2Frepo", first.path)
            assertEquals("""{"title":"New"}""", first.body.readUtf8())
            val second = server.takeRequest()
            assertEquals("/session", second.path)
            assertEquals("{}", second.body.readUtf8())
            // The Ktor adapter must have sent the same paths and bodies.
            assertEquals(listOf("/session" to """{"title":"New"}""", "/session" to "{}"), ktorRequests)
        }

    @Test
    fun eventStreamParityParsesTheSameSequence() =
        runBlocking {
            val sse =
                "data: {\"type\":\"server.connected\",\"properties\":{}}\n\n" +
                    "data: {\"type\":\"session.idle\",\"properties\":{\"sessionID\":\"s1\"}}\n\n"
            server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(sse))
            val legacy = legacyClient()
            val ktor = ktorClient { sse }

            val legacyEvents = legacy.events().take(2).toList()
            val ktorEvents = ktor.events().take(2).toList()

            assertEquals(legacyEvents, ktorEvents)
            assertEquals("/global/event", server.takeRequest().path)
        }

    @Test
    fun unauthorizedParityPreservesStatusOnBothSides() =
        runBlocking {
            server.enqueue(MockResponse().setResponseCode(401).setBody("token=super-secret"))
            val legacy = legacyClient()
            val ktor = ktorClient(status = HttpStatusCode.Unauthorized) { "token=super-secret" }

            val legacyError = runCatching { legacy.health() }.exceptionOrNull()
            val ktorError = runCatching { ktor.health() }.exceptionOrNull()

            assertTrue(legacyError is OpenCodeApiException)
            assertTrue(ktorError is TransportError.Unauthorized)
            val legacyApiError = legacyError as OpenCodeApiException
            val ktorTransportError = ktorError as TransportError.Unauthorized
            assertEquals(401, legacyApiError.statusCode)
            assertEquals(401, ktorTransportError.statusCode)
            assertTrue("super-secret" !in legacyApiError.message.orEmpty())
            assertTrue("super-secret" !in ktorTransportError.message.orEmpty())
        }

    private fun legacyClient(password: String? = null): OpenCodeApiClient =
        OpenCodeApiClient(
            ConnectionProfile(
                id = "parity",
                name = "Parity",
                baseUrl = server.url("/").toString(),
                username = "opencode",
                password = password,
                allowInsecureLan = true,
            ),
            OkHttpClient(),
        )

    private fun ktorClient(
        password: String? = null,
        status: HttpStatusCode = HttpStatusCode.OK,
        onRequest: (path: String, body: String) -> Unit = { _, _ -> },
        responder: () -> String,
    ): SharedOpenCodeApi {
        val engine =
            MockEngine { request ->
                val accept = request.headers[HttpHeaders.Accept].orEmpty()
                val streaming = accept.contains("text/event-stream")
                val requestBody = (request.body as? io.ktor.http.content.OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString() ?: ""
                onRequest(request.url.encodedPath, requestBody)
                val contentType = if (streaming) "text/event-stream" else "application/json"
                respond(responder(), status, headersOf(HttpHeaders.ContentType, contentType))
            }
        val config =
            TransportConfig(
                baseUrl = "https://parity.example/",
                auth = password?.let { AuthMaterial.Basic("opencode", it) } ?: AuthMaterial.None,
            )
        return SharedOpenCodeApi(KtorOpenCodeTransport(engine, config))
    }
}
