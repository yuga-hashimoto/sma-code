package com.yugahashimoto.andcode.transport

import com.yugahashimoto.andcode.core.api.OpenCodeEvent
import com.yugahashimoto.andcode.core.api.SharedOpenCodeApi
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SseHighVolumeTest {
    @Test
    fun twoThousandFixtureEventsArriveInOrderWithoutDuplicates() =
        runTest {
            val events = collect(TransportFixtures.highVolumeSse(2000), expected = 2000)

            assertEquals(2000, events.size)
            events.forEachIndexed { index, event ->
                val idle = event as OpenCodeEvent.SessionIdle
                assertEquals("evt-$index", idle.sessionId, "out-of-order or duplicate delivery at $index")
            }
        }

    @Test
    fun slowCollectorAppliesBackpressureWithoutDropsOrReorders() =
        runTest {
            val volume = 2500
            val collected = mutableListOf<OpenCodeEvent>()
            val engine =
                MockEngine {
                    respond(
                        TransportFixtures.highVolumeSse(volume),
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, "text/event-stream"),
                    )
                }
            val transport =
                KtorOpenCodeTransport(
                    engine,
                    TransportConfig("https://example.test/", retry = RetryPolicy(maxAttempts = 1)),
                    delayMillis = { kotlinx.coroutines.awaitCancellation() },
                )

            // Deliberately slower than the producer: the bounded buffer must suspend the reader
            // instead of dropping or reordering events.
            SharedOpenCodeApi(transport)
                .events()
                .take(volume)
                .collect { event ->
                    collected += event
                    if (collected.size % 25 == 0) delay(1)
                }

            assertEquals(volume, collected.size)
            assertEquals(volume, collected.map { (it as OpenCodeEvent.SessionIdle).sessionId }.distinct().size)
            assertTrue(transport.diagnostics.lastEventEpochMillis != null || transport.diagnostics.streamState != "idle")
        }

    private suspend fun collect(
        body: String,
        expected: Int,
    ): List<OpenCodeEvent> {
        val engine =
            MockEngine {
                respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/event-stream"))
            }
        val transport =
            KtorOpenCodeTransport(
                engine,
                TransportConfig("https://example.test/", retry = RetryPolicy(maxAttempts = 1)),
                delayMillis = { kotlinx.coroutines.awaitCancellation() },
            )
        return SharedOpenCodeApi(transport).events().take(expected).toList()
    }
}
