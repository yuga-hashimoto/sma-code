package com.yugahashimoto.andcode.transport

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeStringUtf8
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The transport tracks collector jobs so close() can cancel an in-flight stream; completed
 * jobs must be pruned when the next stream registers, so the tracking list cannot grow
 * without bound across many re-collections.
 */
class TransportStreamJobPruningTest {
    @Test
    fun completedCollectorJobsArePrunedWhenTheNextStreamRegisters() =
        runTest {
            var calls = 0
            val engine =
                MockEngine {
                    val call = calls
                    calls++
                    if (call < 3) {
                        respond(sseBody("data: one\n\n"), HttpStatusCode.OK, SSE_HEADERS)
                    } else {
                        // A body that stays open like a live SSE connection.
                        respond(ByteChannel(autoFlush = true), HttpStatusCode.OK, SSE_HEADERS)
                    }
                }
            val transport =
                KtorOpenCodeTransport(
                    engine,
                    TransportConfig("https://example.test/"),
                    delayMillis = { },
                )

            repeat(3) {
                val collection = launch { runCatching { transport.stream("event").take(1).toList() } }
                collection.join()
            }

            val active = launch { runCatching { transport.stream("event").collect { } } }
            // Registration happens before the connection, so the fourth handler invocation
            // proves the active collection already registered.
            while (calls < 4) {
                yield()
            }
            assertEquals(1, transport.trackedStreamJobCount)

            transport.close()
            active.join()
            assertTrue(active.isCancelled || active.isCompleted)
        }

    private suspend fun io.ktor.client.engine.mock.MockRequestHandleScope.sseBody(body: String): ByteChannel =
        ByteChannel(autoFlush = true).also { it.writeStringUtf8(body) }

    private companion object {
        val SSE_HEADERS = headersOf(HttpHeaders.ContentType, "text/event-stream")
    }
}
