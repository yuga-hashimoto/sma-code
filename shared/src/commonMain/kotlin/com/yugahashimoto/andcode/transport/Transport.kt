package com.yugahashimoto.andcode.transport

import kotlinx.coroutines.flow.Flow

data class TransportResponse(
    val statusCode: Int,
    val body: String,
    val headers: Map<String, String> = emptyMap(),
)

data class SseEvent(val data: String)

sealed class TransportError(
    message: String,
    val statusCode: Int? = null,
    val operation: String? = null,
    val retryAfterMillis: Long? = null,
) : Exception(message) {
    class BadRequest(operation: String, message: String) : TransportError(message, 400, operation)

    class Unauthorized(operation: String) : TransportError("Request unauthorized", 401, operation)

    class Forbidden(operation: String) : TransportError("Request forbidden", 403, operation)

    class NotFound(operation: String) : TransportError("Resource not found", 404, operation)

    class Conflict(operation: String, message: String) : TransportError(message, 409, operation)

    class RateLimited(operation: String, retryAfterMillis: Long?) : TransportError("Request rate limited", 429, operation, retryAfterMillis)

    class Server(operation: String, statusCode: Int) : TransportError("OpenCode server error", statusCode, operation)

    class Http(operation: String, statusCode: Int) : TransportError("OpenCode HTTP error", statusCode, operation)

    class Parse(operation: String, causeType: String) : TransportError("Malformed response ($causeType)", operation = operation)

    class Timeout(operation: String, val phase: String) : TransportError("Request timed out ($phase)", operation = operation)

    class ConnectionRefused(operation: String) : TransportError("Connection refused", operation = operation)

    class Tls(operation: String) : TransportError("TLS verification failed", operation = operation)

    class EndpointRejected(operation: String) : TransportError("Endpoint is not a valid HTTPS or trusted-LAN HTTP URL", operation = operation)

    class Unknown(operation: String) : TransportError("Transport request failed", operation = operation)
}

data class ConnectionDiagnostics(
    val host: String,
    val port: Int?,
    val scheme: String,
    val engine: String,
    val authScheme: String,
    val apiVersion: String? = null,
    val streamPath: String? = null,
    val streamState: String = "idle",
    val lastErrorCategory: String? = null,
    val lastErrorStatus: Int? = null,
    val reconnectCount: Int = 0,
    val retryAtEpochMillis: Long? = null,
    val lifecycleState: String = "foreground",
)

interface RestTransport {
    suspend fun get(
        path: String,
        query: List<Pair<String, String>> = emptyList(),
    ): TransportResponse

    suspend fun post(
        path: String,
        body: String,
        query: List<Pair<String, String>> = emptyList(),
    ): TransportResponse
}

interface SseTransport {
    fun stream(path: String): Flow<SseEvent>

    val diagnostics: ConnectionDiagnostics
}
