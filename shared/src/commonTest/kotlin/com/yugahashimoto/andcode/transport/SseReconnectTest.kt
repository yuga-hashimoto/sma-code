package com.yugahashimoto.andcode.transport

import com.yugahashimoto.andcode.core.api.Clock
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeStringUtf8
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class SseReconnectTest {
    @Test
    fun cleanEofIsDistinctFromRefusedAndReconnects() =
        runTest {
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    if (calls == 1) {
                        sseResponse("data: one\n\n")
                    } else {
                        sseOpen("data: two\n\n")
                    }
                }
            val transport = transport(engine)

            val events = transport.stream("event").take(2).toList()

            assertEquals(listOf("one", "two"), events.map { it.data })
            assertEquals(2, calls)
            assertEquals(1, transport.diagnostics.reconnectCount)
            assertEquals("StreamClosed", transport.diagnostics.lastErrorCategory)
        }

    @Test
    fun rateLimitedReconnectHonorsRetryAfterSeconds() =
        runTest {
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    if (calls == 1) {
                        respond(
                            "",
                            HttpStatusCode.TooManyRequests,
                            headersOf("Retry-After", "3"),
                        )
                    } else {
                        sseOpen("data: ok\n\n")
                    }
                }
            val delays = mutableListOf<Long>()
            val transport = transport(engine, delayMillis = { delays += it })

            val events = transport.stream("event").take(1).toList()

            assertEquals(listOf("ok"), events.map { it.data })
            assertEquals(listOf(3_000L), delays)
        }

    @Test
    fun rateLimitedReconnectHonorsRetryAfterHttpDate() =
        runTest {
            val now = 1_000_000L
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    if (calls == 1) {
                        respond(
                            "",
                            HttpStatusCode.TooManyRequests,
                            // now + 7s expressed as an RFC 1123 date.
                            headersOf("Retry-After", "Thu, 01 Jan 1970 00:16:47 GMT"),
                        )
                    } else {
                        sseOpen("data: ok\n\n")
                    }
                }
            val delays = mutableListOf<Long>()
            val transport =
                transport(engine, delayMillis = { delays += it }, clock = fixedClock(now))

            transport.stream("event").take(1).toList()

            assertEquals(listOf(7_000L), delays)
        }

    @Test
    fun invalidRetryAfterFallsBackToExponentialBackoff() =
        runTest {
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    if (calls == 1) {
                        respond("", HttpStatusCode.TooManyRequests, headersOf("Retry-After", "not-a-date"))
                    } else {
                        sseOpen("data: ok\n\n")
                    }
                }
            val delays = mutableListOf<Long>()
            val transport = transport(engine, delayMillis = { delays += it })

            transport.stream("event").take(1).toList()

            assertEquals(listOf(500L), delays)
        }

    @Test
    fun serverErrorReconnectsWithExponentialBackoff() =
        runTest {
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    if (calls <= 3) {
                        respond("", HttpStatusCode.InternalServerError)
                    } else {
                        sseOpen("data: ok\n\n")
                    }
                }
            val delays = mutableListOf<Long>()
            val transport = transport(engine, delayMillis = { delays += it })

            val events = transport.stream("event").take(1).toList()

            assertEquals(listOf("ok"), events.map { it.data })
            assertEquals(listOf(500L, 1_000L, 2_000L), delays)
        }

    @Test
    fun nonRetryableUnauthorizedStopsWithoutReconnect() =
        runTest {
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    respond("", HttpStatusCode.Unauthorized)
                }
            val transport = transport(engine)

            val error = runCatching { transport.stream("event").take(1).toList() }.exceptionOrNull()

            assertIs<TransportError.Unauthorized>(error)
            assertEquals(1, calls)
        }

    @Test
    fun reconnectStopsAtMaxAttemptsWithoutDeliveredEvents() =
        runTest {
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    sseResponse("")
                }
            val delays = mutableListOf<Long>()
            val transport =
                transport(
                    engine,
                    delayMillis = { delays += it },
                    retry = RetryPolicy(initialDelayMillis = 500, maxDelayMillis = 15_000, maxAttempts = 3),
                )

            val error = runCatching { transport.stream("event").take(1).toList() }.exceptionOrNull()

            assertIs<TransportError.StreamClosed>(error)
            assertEquals(4, calls)
            assertEquals(listOf(500L, 1_000L, 2_000L), delays)
            assertEquals("retry-exhausted", transport.diagnostics.terminationReason)
        }

    @Test
    fun emptyEofLoopIsBoundedInsteadOfReconnectingForever() =
        runTest {
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    sseResponse("")
                }
            val transport =
                transport(
                    engine,
                    delayMillis = { },
                    retry = RetryPolicy(initialDelayMillis = 500, maxDelayMillis = 15_000, maxAttempts = 2),
                )

            val error = runCatching { transport.stream("event").take(1).toList() }.exceptionOrNull()

            assertIs<TransportError.StreamClosed>(error)
            assertEquals(3, calls)
        }

    @Test
    fun deliveredEventResetsAttemptBudgetButOpenAloneDoesNot() =
        runTest {
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    when (calls) {
                        2 -> sseResponse("data: alive\n\n")
                        else -> sseResponse("")
                    }
                }
            val collected = mutableListOf<String>()
            val transport =
                transport(
                    engine,
                    delayMillis = { },
                    retry = RetryPolicy(initialDelayMillis = 500, maxDelayMillis = 15_000, maxAttempts = 1),
                )

            val error =
                runCatching {
                    transport.stream("event").collect { collected += it.data }
                }.exceptionOrNull()

            // The delivered event resets the budget once; the following empty opens consume it
            // again and stop the stream instead of looping forever on backoff(0).
            assertEquals(listOf("alive"), collected)
            assertIs<TransportError.StreamClosed>(error)
            assertEquals(3, calls)
        }

    @Test
    fun serverRetryHintsStillConsumeAttempts() =
        runTest {
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    respond("", HttpStatusCode.TooManyRequests, headersOf("Retry-After", "0"))
                }
            val transport =
                transport(
                    engine,
                    delayMillis = { },
                    retry = RetryPolicy(initialDelayMillis = 500, maxDelayMillis = 15_000, maxAttempts = 2),
                )

            val error = runCatching { transport.stream("event").take(1).toList() }.exceptionOrNull()

            assertIs<TransportError.RateLimited>(error)
            assertEquals(3, calls)
        }

    @Test
    fun cancellationPropagatesWithoutSyntheticErrorOrReconnect() =
        runTest {
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    val channel = ByteChannel(autoFlush = true)
                    channel.writeStringUtf8("data: one\n\n")
                    respond(channel, HttpStatusCode.OK, SSE_HEADERS)
                }
            val transport = transport(engine, delayMillis = { kotlinx.coroutines.awaitCancellation() })
            val collected = mutableListOf<String>()
            val firstEvent = kotlinx.coroutines.CompletableDeferred<Unit>()

            val job: Job =
                launch {
                    transport.stream("event").collect {
                        collected += it.data
                        firstEvent.complete(Unit)
                    }
                }
            firstEvent.await()
            job.cancel()
            job.join()

            assertEquals(listOf("one"), collected)
            assertEquals(1, calls)
            assertEquals("cancelled", transport.diagnostics.terminationReason)
        }

    @Test
    fun reconnectsDeliverEventsExactlyOnceInOrder() =
        runTest {
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    if (calls == 1) {
                        sseResponse("data: 1\n\ndata: 2\n\ndata: 3\n\n")
                    } else {
                        sseResponse("data: 4\n\ndata: 5\n\ndata: 6\n\n")
                    }
                }
            val transport = transport(engine, delayMillis = { })

            val events = transport.stream("event").take(6).toList()

            assertEquals((1..6).map { it.toString() }, events.map { it.data })
        }

    @Test
    fun globalFallbackHappensOnceAndStopsOnRepeatedUnsupported() =
        runTest {
            val paths = mutableListOf<String>()
            val engine =
                MockEngine { request ->
                    paths += request.url.encodedPath
                    respond("", HttpStatusCode.NotFound)
                }
            val transport = transport(engine, delayMillis = { })

            val error = runCatching { transport.stream("global/event").take(1).toList() }.exceptionOrNull()

            assertIs<TransportError.NotFound>(error)
            assertEquals(listOf("/global/event", "/event"), paths)
        }

    @Test
    fun authFailureNeverFallsBackToInstanceEvent() =
        runTest {
            val paths = mutableListOf<String>()
            val engine =
                MockEngine { request ->
                    paths += request.url.encodedPath
                    respond("", HttpStatusCode.Unauthorized)
                }
            val transport = transport(engine, delayMillis = { })

            val error = runCatching { transport.stream("global/event").take(1).toList() }.exceptionOrNull()

            assertIs<TransportError.Unauthorized>(error)
            assertEquals(listOf("/global/event"), paths)
        }

    @Test
    fun backoffIsCappedAtMaxDelay() =
        runTest {
            var calls = 0
            val engine =
                MockEngine {
                    calls++
                    respond("", HttpStatusCode.InternalServerError)
                }
            val delays = mutableListOf<Long>()
            val transport =
                transport(
                    engine,
                    delayMillis = { delays += it },
                    retry = RetryPolicy(initialDelayMillis = 500, maxDelayMillis = 15_000, maxAttempts = 7),
                )

            runCatching { transport.stream("event").take(1).toList() }

            assertEquals(listOf(500L, 1_000L, 2_000L, 4_000L, 8_000L, 15_000L, 15_000L), delays)
            assertEquals("failed", transport.diagnostics.streamState)
            assertEquals("retry-exhausted", transport.diagnostics.terminationReason)
            assertEquals(7, transport.diagnostics.reconnectCount)
        }

    private fun transport(
        engine: MockEngine,
        delayMillis: suspend (Long) -> Unit = { },
        retry: RetryPolicy = RetryPolicy(),
        clock: Clock = fixedClock(0),
    ) = KtorOpenCodeTransport(
        engine,
        TransportConfig("https://example.test/", retry = retry),
        delayMillis = delayMillis,
        clock = clock,
    )

    private fun fixedClock(now: Long): Clock =
        object : Clock {
            override fun nowEpochMillis(): Long = now
        }

    private fun io.ktor.client.engine.mock.MockRequestHandleScope.sseResponse(body: String) = respond(body, HttpStatusCode.OK, SSE_HEADERS)

    /** A success response whose body stays open after [body], like a live SSE connection. */
    private suspend fun io.ktor.client.engine.mock.MockRequestHandleScope.sseOpen(body: String) =
        respond(ByteChannel(autoFlush = true).also { it.writeStringUtf8(body) }, HttpStatusCode.OK, SSE_HEADERS)

    private companion object {
        val SSE_HEADERS = headersOf(HttpHeaders.ContentType, "text/event-stream")
    }
}
