package com.yugahashimoto.andcode.core.api

import com.yugahashimoto.andcode.transport.RestTransport
import com.yugahashimoto.andcode.transport.SseTransport
import com.yugahashimoto.andcode.transport.TransportError
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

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
) {
    suspend fun health(): OpenCodeHealth = decode(transport.get("global/health"))

    suspend fun sessions(directory: String? = null): List<OpenCodeSession> = decode(transport.get("session", query(directory)))

    suspend fun session(id: String): OpenCodeSession = decode(transport.get("session/${encode(id)}"))

    suspend fun createSession(
        title: String? = null,
        directory: String? = null,
    ): OpenCodeSession =
        decode(
            transport.post(
                "session",
                buildJsonObject { title?.takeIf(String::isNotBlank)?.let { put("title", it) } }.toString(),
                query(directory),
            ),
        )

    fun events(): Flow<OpenCodeEvent> = requireNotNull(sse).stream("global/event").map { eventParser.parse(it.data) }

    private inline fun <reified T> decode(response: com.yugahashimoto.andcode.transport.TransportResponse): T {
        if (response.body.isBlank()) throw TransportError.Parse("response", "empty body")
        return try {
            json.decodeFromString<T>(response.body)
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
