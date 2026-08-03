package com.yugahashimoto.andcode.runtime.remote

import com.yugahashimoto.andcode.core.api.KtorOpenCodeApiClient
import com.yugahashimoto.andcode.core.api.OpenCodeApiClient
import com.yugahashimoto.andcode.core.api.OpenCodeTransportFeature
import com.yugahashimoto.andcode.core.api.SharedOpenCodeApi
import com.yugahashimoto.andcode.data.connection.ConnectionProfile
import com.yugahashimoto.andcode.transport.KtorOpenCodeTransport
import com.yugahashimoto.andcode.transport.TransportConfig
import com.yugahashimoto.andcode.transport.TransportError
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Close ownership of the backend: the backend closes exactly the Ktor slice client it created
 * itself, never the injected one and never the legacy OkHttp client, and close is idempotent.
 */
class RemoteOpenCodeBackendCloseTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        OpenCodeTransportFeature.mode = OpenCodeTransportFeature.Mode.LEGACY_OKHTTP
        OpenCodeTransportFeature.clearDebugOverrides()
    }

    @After
    fun tearDown() {
        OpenCodeTransportFeature.mode = OpenCodeTransportFeature.Mode.LEGACY_OKHTTP
        OpenCodeTransportFeature.clearDebugOverrides()
        server.shutdown()
    }

    @Test
    fun closeClosesTheSelfCreatedKtorClientSoSliceRequestsFailTyped() =
        runBlocking {
            OpenCodeTransportFeature.mode = OpenCodeTransportFeature.Mode.KTOR
            val backend = backend(ktorClient = null)
            server.enqueue(MockResponse().setBody("""{"healthy":true,"version":"ktor"}"""))
            backend.health()
            assertEquals(1, server.requestCount)

            backend.close()

            val error = runCatching { backend.health() }.exceptionOrNull()
            assertTrue("expected Closed but was $error", error is TransportError.Closed)
            // No further request reached either server; the closed client rejects typed.
            assertEquals(1, server.requestCount)
        }

    @Test
    fun closeBeforeAnySliceUseNeverCreatesAKtorClientAndKeepsLegacyWorking() =
        runBlocking {
            OpenCodeTransportFeature.mode = OpenCodeTransportFeature.Mode.KTOR
            val backend = backend(ktorClient = null)

            backend.close()

            // The unrealized slice falls back to legacy instead of creating a client that would
            // leak; legacy behavior is unchanged by close.
            server.enqueue(MockResponse().setBody("""{"healthy":true,"version":"legacy"}"""))
            val health = backend.health()
            assertEquals("legacy", health.version)
            assertEquals("/global/health", server.takeRequest().path)
        }

    @Test
    fun closeNeverClosesAnInjectedKtorClient() =
        runBlocking {
            val ktor = ktorClient()
            val backend = backend(ktorClient = ktor)
            backend.health()

            backend.close()

            // Ownership stays with the injector: the client still serves requests.
            val health = backend.health()
            assertEquals("ktor", health.version)
        }

    @Test
    fun closeNeverAffectsTheLegacyClient() =
        runBlocking {
            val backend = backend(ktorClient = null)
            backend.close()

            server.enqueue(MockResponse().setBody("""{"healthy":true,"version":"legacy"}"""))
            val health = backend.health()

            assertEquals("legacy", health.version)
            assertEquals("/global/health", server.takeRequest().path)
        }

    @Test
    fun legacyOnlyOperationsKeepWorkingAfterClose() =
        runBlocking {
            val ktor = ktorClient()
            val backend = backend(ktorClient = ktor)
            backend.close()

            server.enqueue(MockResponse().setBody("[]"))
            val messages = backend.listMessages("s1")

            assertEquals(0, messages.size)
            assertEquals("/session/s1/message", server.takeRequest().path)
        }

    @Test
    fun closeIsIdempotent() =
        runBlocking {
            OpenCodeTransportFeature.mode = OpenCodeTransportFeature.Mode.KTOR
            val backend = backend(ktorClient = null)
            server.enqueue(MockResponse().setBody("""{"healthy":true,"version":"ktor"}"""))
            backend.health()

            backend.close()
            backend.close()
        }

    private fun backend(ktorClient: KtorOpenCodeApiClient?): RemoteOpenCodeBackend {
        val profile =
            ConnectionProfile(
                id = "close-ownership",
                name = "Close",
                baseUrl = server.url("/").toString(),
                username = "opencode",
                password = "pw",
                allowInsecureLan = true,
            )
        return RemoteOpenCodeBackend(profile, OpenCodeApiClient(profile, OkHttpClient()), ktorClient)
    }

    private fun ktorClient(): KtorOpenCodeApiClient {
        val engine =
            MockEngine { request ->
                val streaming = request.headers[HttpHeaders.Accept].orEmpty().contains("text/event-stream")
                if (streaming) {
                    respond("", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/event-stream"))
                } else {
                    respond(
                        """{"healthy":true,"version":"ktor"}""",
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            }
        val api = SharedOpenCodeApi(KtorOpenCodeTransport(engine, TransportConfig(server.url("/").toString())))
        return KtorOpenCodeApiClient.from(
            ConnectionProfile(id = "close-ownership", name = "Close", baseUrl = server.url("/").toString()),
        ) { api }
    }
}
