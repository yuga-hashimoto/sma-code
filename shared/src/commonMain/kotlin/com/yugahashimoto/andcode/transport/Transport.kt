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

    class Server(operation: String, statusCode: Int, message: String = "OpenCode server error") : TransportError(
        message,
        statusCode,
        operation,
    )

    class Http(operation: String, statusCode: Int, message: String = "OpenCode HTTP error") : TransportError(message, statusCode, operation)

    class Parse(operation: String, causeType: String) : TransportError("Malformed response ($causeType)", operation = operation)

    class Timeout(operation: String, val phase: String) : TransportError("Request timed out ($phase)", operation = operation)

    class ConnectionRefused(operation: String) : TransportError("Connection refused", operation = operation)

    /** The server closed a previously healthy event stream; retryable and distinct from a refused connection. */
    class StreamClosed(operation: String) : TransportError("Event stream closed", operation = operation)

    /** Generic network I/O failure (reset, dropped connection); retryable like legacy for SSE. */
    class Network(operation: String) : TransportError("Network failure", operation = operation)

    class Tls(operation: String) : TransportError("TLS verification failed", operation = operation)

    class EndpointRejected(operation: String) : TransportError(
        "Endpoint is not a valid HTTPS or trusted-LAN HTTP URL",
        operation = operation,
    )

    class Unknown(operation: String) : TransportError("Transport request failed", operation = operation)

    /** The transport was closed explicitly; never retried and never presented as a network fault. */
    class Closed(operation: String) : TransportError("Transport is closed", operation = operation)

    /** Stable diagnostics category, never including credentials or raw bodies. */
    val category: String
        get() = this::class.simpleName.orEmpty()

    /**
     * Whether an SSE stream may reconnect after this error. Matching legacy, every non-HTTP
     * network cause is retryable (bounded by [RetryPolicy.maxAttempts]); auth, TLS, parse and
     * endpoint failures stop the stream, and 4xx errors stop it except the global-event fallback
     * codes handled by the stream itself.
     */
    val retryableForSse: Boolean
        get() =
            when (this) {
                is StreamClosed, is ConnectionRefused, is Timeout, is Network, is Server, is RateLimited, is Unknown -> true
                is BadRequest, is Unauthorized, is Forbidden, is NotFound, is Conflict, is Http, is Parse, is Tls, is EndpointRejected,
                is Closed,
                -> false
            }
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
    val lastConnectedEpochMillis: Long? = null,
    val lastEventEpochMillis: Long? = null,
    val terminationReason: String? = null,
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

/**
 * A transport that owns closeable connection resources. [close] must be idempotent, release the
 * owned engine/client, cancel in-flight event collection, and make subsequent requests fail with
 * a typed [TransportError.Closed] instead of touching the network.
 */
interface CloseableTransport {
    fun close()
}

/**
 * Receives the server API/version signal observed by health checks. Recording is informational:
 * unknown version formats are retained as strings and newer servers are never rejected by
 * default; a later slice may gate known-incompatible endpoint behavior with an explicit
 * diagnostic.
 */
fun interface ApiVersionSink {
    fun recordObservedApiVersion(version: String)
}
