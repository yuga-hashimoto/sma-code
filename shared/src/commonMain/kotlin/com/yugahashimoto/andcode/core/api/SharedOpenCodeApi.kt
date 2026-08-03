package com.yugahashimoto.andcode.core.api

import com.yugahashimoto.andcode.transport.ApiVersionSink
import com.yugahashimoto.andcode.transport.CloseableTransport
import com.yugahashimoto.andcode.transport.RestTransport
import com.yugahashimoto.andcode.transport.SseTransport
import com.yugahashimoto.andcode.transport.TransportError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.concurrent.Volatile

class SharedOpenCodeApi(
    private val transport: RestTransport,
    private val sse: SseTransport? = transport as? SseTransport,
    private val json: Json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
        },
    private val eventParser: OpenCodeEventParser = OpenCodeEventParser(json),
    private val versionSink: ApiVersionSink? = transport as? ApiVersionSink,
) {
    @Volatile private var closed = false

    suspend fun health(): OpenCodeHealth {
        ensureOpen()
        val health = decode<OpenCodeHealth>(transport.get("global/health"))
        // The server version is the API/version signal; retain it (as a string, whatever its
        // format) in transport diagnostics instead of discarding it.
        health.version.takeIf { it.isNotBlank() }?.let { versionSink?.recordObservedApiVersion(it) }
        return health
    }

    suspend fun sessions(directory: String? = null): List<OpenCodeSession> {
        ensureOpen()
        return decode(transport.get("session", query(directory)))
    }

    suspend fun session(id: String): OpenCodeSession {
        ensureOpen()
        return decode(transport.get("session/${encode(id)}"))
    }

    suspend fun createSession(
        title: String? = null,
        directory: String? = null,
    ): OpenCodeSession {
        ensureOpen()
        return decode(
            transport.post(
                "session",
                buildJsonObject { title?.takeIf(String::isNotBlank)?.let { put("title", it) } }.toString(),
                query(directory),
            ),
        )
    }

    fun events(): Flow<OpenCodeEvent> =
        requireNotNull(sse)
            .stream("global/event")
            .map { eventParser.parse(it.data) }
            .onStart { if (closed) throw TransportError.Closed("events") }

    /**
     * Idempotently closes the owned transport when it is closeable. New requests afterwards fail
     * with [TransportError.Closed] instead of reaching the transport.
     */
    fun close() {
        if (closed) return
        closed = true
        (transport as? CloseableTransport)?.close()
    }

    private fun ensureOpen() {
        if (closed) throw TransportError.Closed("request")
    }

    private inline fun <reified T> decode(response: com.yugahashimoto.andcode.transport.TransportResponse): T {
        if (response.body.isBlank()) throw TransportError.Parse("response", "empty body")
        return try {
            json.decodeFromString<T>(response.body)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (
            error: Throwable,
        ) {
            throw TransportError.Parse("response", error::class.simpleName ?: "unknown")
        }
    }

    private fun query(directory: String?): List<Pair<String, String>> =
        directory?.takeIf(String::isNotBlank)?.let {
            listOf("directory" to it)
        }.orEmpty()

    private fun encode(value: String): String = value.replace("/", "%2F").replace("?", "%3F").replace("#", "%23")
}
