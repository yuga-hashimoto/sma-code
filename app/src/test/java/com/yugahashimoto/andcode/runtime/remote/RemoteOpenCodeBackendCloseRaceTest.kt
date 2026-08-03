package com.yugahashimoto.andcode.runtime.remote

import com.yugahashimoto.andcode.core.api.KtorOpenCodeApiClient
import com.yugahashimoto.andcode.core.api.OpenCodeApiClient
import com.yugahashimoto.andcode.core.api.OpenCodeTransportFeature
import com.yugahashimoto.andcode.data.connection.ConnectionProfile
import com.yugahashimoto.andcode.transport.TransportError
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * Close racing the first lazy slice realization: close must never miss a concurrent
 * realization, so a self-created client is either released exactly once or never created at
 * all. After close returns, no new slice request may be served by Ktor, whether the racing
 * realization is forced mid-flight or started under a barrier.
 */
class RemoteOpenCodeBackendCloseRaceTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        OpenCodeTransportFeature.mode = OpenCodeTransportFeature.Mode.KTOR
        OpenCodeTransportFeature.clearDebugOverrides()
    }

    @After
    fun tearDown() {
        OpenCodeTransportFeature.mode = OpenCodeTransportFeature.Mode.LEGACY_OKHTTP
        OpenCodeTransportFeature.clearDebugOverrides()
        server.shutdown()
    }

    @Test
    fun closeRacingARealizationHeldMidFlightNeverLeavesTheCreatedClientOpen() {
        val realizing = CountDownLatch(1)
        val realizeGate = CountDownLatch(1)
        val legacyHits = AtomicInteger(0)
        val backend =
            backend(legacyHits) { profile ->
                realizing.countDown()
                realizeGate.await()
                KtorOpenCodeApiClient.from(profile)
            }
        repeat(2) { server.enqueue(health("ktor")) }

        val requester =
            thread(name = "slice-request") {
                runCatching { runBlocking { backend.health() } }
            }
        // The requester is now past the closed check and held inside realization.
        assertTrue("realization did not start", realizing.await(10, TimeUnit.SECONDS))

        val closer =
            thread(name = "backend-close") {
                backend.close()
            }
        // Give close() every chance to complete before the realization is released.
        Thread.sleep(200)
        realizeGate.countDown()
        requester.join(30_000)
        closer.join(30_000)

        // The racing request realized the client, so after close it must be closed: a new
        // slice request fails typed instead of being served by a leaked Ktor client.
        val totalBefore = server.requestCount
        val legacyBefore = legacyHits.get()
        server.enqueue(health("probe"))
        val probe = runCatching { runBlocking { backend.health() } }
        val ktorServedAfterClose = (server.requestCount - totalBefore) - (legacyHits.get() - legacyBefore)

        assertEquals("a leaked Ktor client served a request after close", 0, ktorServedAfterClose)
        val probeError = probe.exceptionOrNull()
        assertTrue("probe must fail typed after close but was $probeError", probeError is TransportError.Closed)
    }

    @Test
    fun closeRacingFirstRealizationUnderABarrierNeverServesKtorAfterClose() {
        val rounds = 32
        repeat(rounds) { round ->
            val legacyHits = AtomicInteger(0)
            val backend = backend(legacyHits)
            repeat(3) { server.enqueue(health("ktor")) }
            val barrier = CyclicBarrier(2)
            val requester =
                thread(name = "race-request-$round") {
                    barrier.await()
                    runCatching { runBlocking { backend.health() } }
                }
            val closer =
                thread(name = "race-close-$round") {
                    barrier.await()
                    backend.close()
                }
            requester.join(30_000)
            closer.join(30_000)

            val totalBefore = server.requestCount
            val legacyBefore = legacyHits.get()
            repeat(2) { server.enqueue(health("probe")) }
            val probe = runCatching { runBlocking { backend.health() } }
            val ktorServedAfterClose = (server.requestCount - totalBefore) - (legacyHits.get() - legacyBefore)

            assertEquals("round $round served Ktor after close", 0, ktorServedAfterClose)
            val servedByLegacy = legacyHits.get() > legacyBefore
            val failedTyped = probe.exceptionOrNull() is TransportError.Closed
            assertTrue(
                "round $round: probe must be legacy-served or typed-closed but was ${probe.exceptionOrNull()}",
                servedByLegacy || failedTyped,
            )
        }
    }

    private fun backend(
        legacyHits: AtomicInteger,
        sliceClientFactory: ((ConnectionProfile) -> KtorOpenCodeApiClient?)? = null,
    ): RemoteOpenCodeBackend {
        val profile =
            ConnectionProfile(
                id = "close-race",
                name = "Race",
                baseUrl = server.url("/").toString(),
                username = "opencode",
                password = "pw",
                allowInsecureLan = true,
            )
        val legacy =
            OkHttpClient
                .Builder()
                .addInterceptor { chain ->
                    legacyHits.incrementAndGet()
                    chain.proceed(chain.request())
                }.build()
        val legacyClient = OpenCodeApiClient(profile, legacy)
        return if (sliceClientFactory == null) {
            RemoteOpenCodeBackend(profile, legacyClient)
        } else {
            RemoteOpenCodeBackend(profile, legacyClient, null, sliceClientFactory)
        }
    }

    private fun health(version: String): MockResponse = MockResponse().setBody("""{"healthy":true,"version":"$version"}""")
}
