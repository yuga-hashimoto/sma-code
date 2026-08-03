package com.yugahashimoto.andcode.core.api

import com.yugahashimoto.andcode.data.connection.ConnectionProfile
import com.yugahashimoto.andcode.transport.AuthMaterial
import com.yugahashimoto.andcode.transport.KtorOpenCodeTransport
import com.yugahashimoto.andcode.transport.TransportConfig
import com.yugahashimoto.andcode.transport.TransportError
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KtorOpenCodeApiClientTest {
    @Test
    fun constructionNeverThrowsEvenForInvalidOrSchemelessEndpoints() {
        listOf(
            profile(baseUrl = "192.168.1.20:4096"),
            profile(baseUrl = "opencode.local:4096"),
            profile(baseUrl = "[fd00::1]:4096"),
            profile(baseUrl = "http://example.com"),
            profile(baseUrl = "ftp://example.com"),
            profile(baseUrl = "not a url at all"),
            profile(baseUrl = "   "),
        ).forEach {
            KtorOpenCodeApiClient.from(it, ::defaultApi)
        }
    }

    @Test
    fun schemelessLanEndpointIsNormalizedBeforeTheRequest() =
        runBlocking {
            val requested = mutableListOf<String>()
            val client =
                KtorOpenCodeApiClient.from(profile(baseUrl = "192.168.1.20:4096")) { config ->
                    api(config, onRequest = { url, _ -> requested += url })
                }

            client.health()

            assertEquals(listOf("http://192.168.1.20:4096/global/health"), requested)
        }

    @Test
    fun rejectedEndpointSurfacesAsTypedFailureOnRequestNotConstruction() =
        runBlocking {
            val client = KtorOpenCodeApiClient.from(profile(baseUrl = "http://example.com"), ::defaultApi)

            val error = runCatching { client.health() }.exceptionOrNull()

            assertTrue("expected EndpointRejected but was $error", error is TransportError.EndpointRejected)
        }

    @Test
    fun blankPasswordSendsNoAuthorizationAndBlankUsernameFallsBackToOpencode() =
        runBlocking {
            val headers = mutableListOf<String?>()
            val noPassword =
                KtorOpenCodeApiClient.from(profile(password = null)) { config ->
                    api(config, onRequest = { _, authorization -> headers += authorization })
                }
            noPassword.health()
            assertNull(headers.single())

            val withPassword =
                KtorOpenCodeApiClient.from(profile(username = "  ", password = "pass")) { config ->
                    api(config, onRequest = { _, authorization -> headers += authorization })
                }
            withPassword.health()
            assertEquals("Basic b3BlbmNvZGU6cGFzcw==", headers[1])
        }

    @Test
    fun pinAndAuthMaterialFlowIntoTransportConfig() {
        var captured: TransportConfig? = null
        KtorOpenCodeApiClient.from(
            profile(baseUrl = "https://opencode.example", password = "pw", pinSha256 = "abc123"),
        ) { config ->
            captured = config
            defaultApi(config)
        }

        assertEquals("abc123", captured!!.pinSha256)
        assertEquals(AuthMaterial.Basic("opencode", "pw"), captured!!.auth)
    }

    @Test
    fun blankPinIsDropped() {
        var captured: TransportConfig? = null
        KtorOpenCodeApiClient.from(profile(baseUrl = "https://opencode.example", pinSha256 = "   ")) { config ->
            captured = config
            defaultApi(config)
        }

        assertNull(captured!!.pinSha256)
    }

    @Test
    fun eventsStreamThroughAdapterParsesEvents() =
        runBlocking {
            val client =
                KtorOpenCodeApiClient.from(profile()) { config ->
                    api(config, sseBody = SSE_IDLE)
                }

            val events = client.events().take(1).toList()

            assertEquals("ses_1", (events.single() as OpenCodeEvent.SessionIdle).sessionId)
        }

    @Test
    fun closeIsIdempotentAndPreventsFurtherRequestsWithTypedError() =
        runBlocking {
            val requests = mutableListOf<String>()
            val client =
                KtorOpenCodeApiClient.from(profile()) { config ->
                    api(config, onRequest = { url, _ -> requests += url })
                }
            client.health()
            assertEquals(1, requests.size)

            client.close()
            client.close()

            val error = runCatching { client.health() }.exceptionOrNull()
            assertTrue("expected Closed but was $error", error is TransportError.Closed)
            assertEquals(1, requests.size)
        }

    @Test
    fun eventsCollectionAfterCloseFailsTyped() =
        runBlocking {
            val client =
                KtorOpenCodeApiClient.from(profile()) { config ->
                    api(config, sseBody = SSE_IDLE)
                }
            client.close()

            val error = runCatching { client.events().take(1).toList() }.exceptionOrNull()

            assertTrue("expected Closed but was $error", error is TransportError.Closed)
        }

    private fun profile(
        baseUrl: String = "https://opencode.example/",
        username: String = "opencode",
        password: String? = "secret",
        pinSha256: String? = null,
    ) = ConnectionProfile(
        id = "test",
        name = "Test",
        baseUrl = baseUrl,
        username = username,
        password = password,
        allowInsecureLan = true,
        pinSha256 = pinSha256,
    )

    private fun defaultApi(config: TransportConfig): SharedOpenCodeApi = api(config)

    private fun api(
        config: TransportConfig,
        onRequest: (url: String, authorization: String?) -> Unit = { _, _ -> },
        sseBody: String? = null,
    ): SharedOpenCodeApi {
        val engine =
            MockEngine { request ->
                onRequest(request.url.toString(), request.headers[HttpHeaders.Authorization])
                if (sseBody != null && request.headers[HttpHeaders.Accept] == "text/event-stream") {
                    respond(sseBody, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/event-stream"))
                } else {
                    respond(
                        """{"healthy":true,"version":"1.2.3"}""",
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            }
        return SharedOpenCodeApi(KtorOpenCodeTransport(engine, config))
    }

    private companion object {
        const val SSE_IDLE = "data: {\"type\":\"session.idle\",\"properties\":{\"sessionID\":\"ses_1\"}}\n\n"
    }
}
