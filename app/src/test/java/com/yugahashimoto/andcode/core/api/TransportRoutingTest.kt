package com.yugahashimoto.andcode.core.api

import com.yugahashimoto.andcode.data.connection.ConnectionProfile
import com.yugahashimoto.andcode.runtime.remote.RemoteOpenCodeBackend
import com.yugahashimoto.andcode.transport.KtorOpenCodeTransport
import com.yugahashimoto.andcode.transport.TransportConfig
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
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
 * The feature flag routes exactly the five first-slice operations through Ktor; everything else
 * stays on legacy OkHttp, and rollback is a configuration flip that leaves persisted data alone.
 */
class TransportRoutingTest {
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
    fun firstSliceRoutesExactlyFiveOperations() {
        assertEquals(
            setOf("health", "sessions", "session", "createSession", "events"),
            OpenCodeTransportFeature.firstSliceOperations,
        )
    }

    @Test
    fun defaultFlagKeepsEverythingOnLegacyOkhttp() =
        runBlocking {
            server.enqueue(MockResponse().setBody("""{"healthy":true,"version":"1.17.20"}"""))
            val backend = backend(ktorClient = null)

            backend.health()

            assertEquals("/global/health", server.takeRequest().path)
        }

    @Test
    fun ktorModeRoutesTheFiveSliceOperationsAndNothingElse() =
        runBlocking {
            val ktorRequests = mutableListOf<String>()
            val ktor = ktorClient(ktorRequests)
            // Legacy endpoints that must NOT move in slice one.
            server.enqueue(MockResponse().setBody("[]"))
            server.enqueue(MockResponse().setBody("""{"healthy":true,"version":"legacy"}"""))

            val backend = backend(ktorClient = ktor)

            backend.health()
            backend.listSessions("/repo")
            backend.session("s1")
            backend.createSession("t", "/repo")
            backend.listMessages("s1")
            backend.listProviders()

            assertEquals(
                listOf("/global/health", "/session", "/session/s1", "/session"),
                ktorRequests,
            )
            // Only the unmigrated operations reached the legacy client.
            assertEquals("/session/s1/message", server.takeRequest().path)
            assertEquals("/provider", server.takeRequest().path)
        }

    @Test
    fun eventsFlowComesFromKtorWhenEnabled() =
        runBlocking {
            val ktor = ktorClient(mutableListOf(), sseBody = "data: {\"type\":\"session.idle\",\"properties\":{\"sessionID\":\"s1\"}}\n\n")
            val backend = backend(ktorClient = ktor)

            val events = backend.events().take(1).toList()

            assertEquals("s1", (events.single() as OpenCodeEvent.SessionIdle).sessionId)
            assertEquals(0, server.requestCount)
        }

    @Test
    fun rollbackToLegacyLeavesKtorIdle() =
        runBlocking {
            OpenCodeTransportFeature.mode = OpenCodeTransportFeature.Mode.KTOR
            OpenCodeTransportFeature.mode = OpenCodeTransportFeature.Mode.LEGACY_OKHTTP
            server.enqueue(MockResponse().setBody("""{"healthy":true,"version":"legacy"}"""))

            val backend = backend(ktorClient = null)
            val health = backend.health()

            assertEquals("legacy", health.version)
            assertEquals("/global/health", server.takeRequest().path)
        }

    @Test
    fun perProfileDebugOverrideIsIgnoredOutsideDebugBuilds() {
        OpenCodeTransportFeature.setDebugOverride("p1", OpenCodeTransportFeature.Mode.KTOR)

        assertEquals(OpenCodeTransportFeature.Mode.KTOR, OpenCodeTransportFeature.resolveMode("p1", debugBuild = true))
        assertEquals(OpenCodeTransportFeature.Mode.LEGACY_OKHTTP, OpenCodeTransportFeature.resolveMode("p1", debugBuild = false))
        assertEquals(OpenCodeTransportFeature.Mode.LEGACY_OKHTTP, OpenCodeTransportFeature.resolveMode("other", debugBuild = true))

        OpenCodeTransportFeature.setDebugOverride("p1", null)
        assertEquals(OpenCodeTransportFeature.Mode.LEGACY_OKHTTP, OpenCodeTransportFeature.resolveMode("p1", debugBuild = true))
    }

    @Test
    fun globalKtorModeBuildsFirstSliceClientFromProfile() =
        runBlocking {
            OpenCodeTransportFeature.mode = OpenCodeTransportFeature.Mode.KTOR
            val profile =
                ConnectionProfile(
                    id = "schemeless",
                    name = "Schemeless",
                    baseUrl = "127.0.0.1:${server.port}",
                    username = "opencode",
                    password = "pw",
                    allowInsecureLan = true,
                )
            val backend = RemoteOpenCodeBackend(profile, OpenCodeApiClient(profile, OkHttpClient()))
            server.enqueue(MockResponse().setBody("""{"healthy":true,"version":"1.2.3"}"""))

            val health = backend.health()

            assertEquals("1.2.3", health.version)
            val request = server.takeRequest()
            assertEquals("/global/health", request.path)
            assertTrue(request.getHeader("Authorization").orEmpty().startsWith("Basic "))
        }

    private fun backend(ktorClient: KtorOpenCodeApiClient?): RemoteOpenCodeBackend {
        val profile =
            ConnectionProfile(
                id = "routing",
                name = "Routing",
                baseUrl = server.url("/").toString(),
                username = "opencode",
                password = "pw",
                allowInsecureLan = true,
            )
        return RemoteOpenCodeBackend(profile, OpenCodeApiClient(profile, OkHttpClient()), ktorClient)
    }

    private fun ktorClient(
        requests: MutableList<String>,
        sseBody: String? = null,
    ): KtorOpenCodeApiClient {
        val engine =
            MockEngine { request ->
                requests += request.url.encodedPath
                val streaming = request.headers[HttpHeaders.Accept].orEmpty().contains("text/event-stream")
                if (streaming && sseBody != null) {
                    respond(sseBody, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/event-stream"))
                } else if (streaming) {
                    respond("", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/event-stream"))
                } else {
                    val json = jsonFor(request.url.encodedPath, request.method.value)
                    respond(json, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            }
        val api = SharedOpenCodeApi(KtorOpenCodeTransport(engine, TransportConfig("https://routing.example/")))
        return KtorOpenCodeApiClient.from(
            ConnectionProfile(id = "routing", name = "Routing", baseUrl = "https://routing.example/"),
        ) { api }
    }

    private fun jsonFor(
        path: String,
        method: String,
    ): String =
        when {
            path == "/global/health" -> """{"healthy":true,"version":"ktor"}"""
            path == "/session" && method == "GET" -> """[{"id":"s1","title":"T","time":{"created":1,"updated":1}}]"""
            else -> """{"id":"s1","title":"T","time":{"created":1,"updated":1}}"""
        }
}
