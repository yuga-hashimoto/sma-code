package com.yugahashimoto.andcode.transport

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SseTimeoutPolicyTest {
    @Test
    fun sseRequestDisablesFiniteRequestAndSocketTimeouts() =
        runTest {
            var capability: HttpTimeoutConfig? = null
            val engine =
                MockEngine { request ->
                    capability = request.getCapabilityOrNull(HttpTimeoutCapability)
                    respond("data: ok\n\n", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/event-stream"))
                }
            val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))

            transport.stream("global/event").take(1).toList()

            val timeouts = assertNotNull(capability, "SSE request must carry an explicit timeout policy")
            assertEquals(HttpTimeoutConfig.INFINITE_TIMEOUT_MS, timeouts.requestTimeoutMillis)
            assertEquals(HttpTimeoutConfig.INFINITE_TIMEOUT_MS, timeouts.socketTimeoutMillis)
        }

    @Test
    fun restRequestKeepsClientLevelTimeoutPolicy() =
        runTest {
            var capability: HttpTimeoutConfig? = HttpTimeoutConfig()
            val engine =
                MockEngine { request ->
                    capability = request.getCapabilityOrNull(HttpTimeoutCapability)
                    respond("{}", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))

            transport.get("global/health")

            assertNull(capability, "REST requests must inherit the client timeout policy, not a per-request override")
        }
}
