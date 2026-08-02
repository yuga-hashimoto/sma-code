package com.yugahashimoto.andcode.transport

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.timeout
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.URLBuilder
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlin.concurrent.Volatile

class KtorOpenCodeTransport(
    engine: HttpClientEngine,
    private val config: TransportConfig,
    private val client: HttpClient = HttpClient(engine),
    private val delayMillis: suspend (Long) -> Unit = { delay(it) },
) : RestTransport, SseTransport {
    private val endpoint: String? = config.normalizedEndpoint.getOrNull()?.let { it.trimEnd('/') + "/" }

    @Volatile private var currentDiagnostics = diagnostics("idle", null, null)
    override val diagnostics: ConnectionDiagnostics get() = currentDiagnostics

    override suspend fun get(
        path: String,
        query: List<Pair<String, String>>,
    ): TransportResponse = execute(HttpMethod.Get, path, null, query)

    override suspend fun post(
        path: String,
        body: String,
        query: List<Pair<String, String>>,
    ): TransportResponse = execute(HttpMethod.Post, path, body, query)

    private suspend fun execute(
        method: HttpMethod,
        path: String,
        body: String?,
        query: List<Pair<String, String>>,
    ): TransportResponse {
        val base = endpoint ?: throw TransportError.EndpointRejected(path)
        val operation = path.substringBefore('/')
        try {
            val response =
                client.request(url(base, path, query)) {
                    this.method = method
                    header(HttpHeaders.Accept, ContentType.Application.Json.toString())
                    authHeaders()
                    if (body != null) {
                        contentType(ContentType.Application.Json)
                        setBody(body)
                    }
                }
            val text = response.bodyAsText()
            if (!response.status.isSuccess()) throw mapStatus(response.status.value, operation, response.headers["Retry-After"], text)
            return TransportResponse(
                response.status.value,
                text,
                response.headers.entries().associate { it.key to it.value.joinToString(",") },
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: TransportError) {
            throw error
        } catch (error: Throwable) {
            throw normalize(operation, error)
        }
    }

    override fun stream(path: String): Flow<SseEvent> =
        channelFlow {
            val base = endpoint ?: throw TransportError.EndpointRejected(path)
            var selectedPath = path
            var attempt = 0
            var reconnects = 0
            while (isActive) {
                currentDiagnostics = diagnostics("connecting", selectedPath, null, reconnects)
                try {
                    val response =
                        client.request(url(base, selectedPath)) {
                            method = HttpMethod.Get
                            header(HttpHeaders.Accept, "text/event-stream")
                            header(HttpHeaders.CacheControl, "no-cache")
                            // The event stream must never be killed by the finite REST timeouts:
                            // legacy uses readTimeout(0) for SSE. Disable both the overall request
                            // timeout and the socket idle timeout for this request only, leaving the
                            // REST request/socket timeouts on the shared client untouched.
                            timeout {
                                requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                                socketTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                            }
                            authHeaders()
                        }
                    if (!response.status.isSuccess()) {
                        if (selectedPath == "global/event" && response.status.value in setOf(400, 404, 405, 501)) {
                            selectedPath = "event"
                            currentDiagnostics = diagnostics("fallback", selectedPath, response.status.value, reconnects)
                            continue
                        }
                        throw mapStatus(response.status.value, selectedPath, response.headers["Retry-After"], "")
                    }
                    attempt = 0
                    currentDiagnostics = diagnostics("open", selectedPath, null, reconnects)
                    val channel = response.bodyAsChannel()
                    val data = StringBuilder()
                    while (isActive && !channel.isClosedForRead) {
                        val line = channel.readUTF8Line() ?: break
                        when {
                            line.isEmpty() ->
                                if (data.isNotEmpty()) {
                                    send(SseEvent(data.toString()))
                                    data.clear()
                                }
                            line.startsWith("data:") -> {
                                if (data.isNotEmpty()) data.append('\n')
                                data.append(line.removePrefix("data:").removePrefix(" "))
                            }
                        }
                    }
                    if (data.isNotEmpty()) send(SseEvent(data.toString()))
                    if (!isActive) break
                    throw TransportError.ConnectionRefused(selectedPath)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Throwable) {
                    val transportError = if (error is TransportError) error else normalize(selectedPath, error)
                    val retryable =
                        transportError is TransportError.ConnectionRefused ||
                            transportError is TransportError.Timeout ||
                            transportError is TransportError.Server ||
                            transportError is TransportError.RateLimited
                    if (!retryable) throw transportError
                    val serverDelay = transportError.retryAfterMillis ?: backoff(attempt++)
                    reconnects++
                    currentDiagnostics = diagnostics("retrying", selectedPath, transportError.statusCode, reconnects)
                    delayMillis(serverDelay)
                }
            }
        }.buffer(512)

    private fun url(
        base: String,
        path: String,
        query: List<Pair<String, String>> = emptyList(),
    ): String =
        URLBuilder(base + path.trimStart('/')).apply {
            query.forEach { parameters.append(it.first, it.second) }
        }.buildString()

    private fun io.ktor.client.request.HttpRequestBuilder.authHeaders() {
        when (val auth = config.auth) {
            AuthMaterial.None -> Unit
            is AuthMaterial.Basic ->
                header(
                    HttpHeaders.Authorization,
                    "Basic " + encodeBasic(auth.username.ifBlank { "opencode" }, auth.password),
                )
            is AuthMaterial.Bearer -> header(HttpHeaders.Authorization, "Bearer ${auth.token}")
            is AuthMaterial.ApiKey -> header(auth.headerName, auth.value)
        }
    }

    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    private fun encodeBasic(
        username: String,
        password: String,
    ): String = kotlin.io.encoding.Base64.encode("$username:$password".encodeToByteArray())

    private fun mapStatus(
        status: Int,
        operation: String,
        retryAfter: String?,
        body: String,
    ): TransportError {
        val safe =
            if (status == 401 || status == 403 ||
                operation.contains(
                    "auth",
                )
            ) {
                ""
            } else {
                body.take(config.redaction.maxErrorSnippetChars)
            }
        val suffix =
            if (safe.isBlank()) {
                ""
            } else {
                ": ${safe.replace(
                    Regex("(?i)(password|token|api[- ]?key|authorization)\\s*[:=]\\s*[^\\s,;]+"),
                    "[REDACTED]",
                )}"
            }
        return when (status) {
            400 -> TransportError.BadRequest(operation, "Bad request$suffix")
            401 -> TransportError.Unauthorized(operation)
            403 -> TransportError.Forbidden(operation)
            404 -> TransportError.NotFound(operation)
            409 -> TransportError.Conflict(operation, "Conflict$suffix")
            429 -> TransportError.RateLimited(operation, retryAfter?.toLongOrNull()?.times(1000))
            in 500..599 -> TransportError.Server(operation, status)
            else -> TransportError.Http(operation, status)
        }
    }

    private fun normalize(
        operation: String,
        error: Throwable,
    ): TransportError =
        when {
            error is TransportError -> error
            error::class.simpleName?.contains("SSL", true) == true -> TransportError.Tls(operation)
            error::class.simpleName?.contains("Timeout", true) == true -> TransportError.Timeout(operation, "unknown")
            error::class.simpleName?.contains(
                "Connect",
                true,
            ) == true || error::class.simpleName?.contains("Address", true) == true -> TransportError.ConnectionRefused(operation)
            else -> TransportError.Unknown(operation)
        }

    private fun backoff(attempt: Int): Long =
        (config.retry.initialDelayMillis * (1L shl attempt.coerceAtMost(5))).coerceAtMost(config.retry.maxDelayMillis)

    private fun diagnostics(
        state: String,
        path: String?,
        status: Int?,
        reconnects: Int = 0,
    ): ConnectionDiagnostics {
        val base = endpoint ?: config.baseUrl
        return ConnectionDiagnostics(
            host = base.substringAfter("://").substringBefore('/').substringBefore(':'),
            port = null,
            scheme = base.substringBefore("://"),
            engine = client.engine::class.simpleName ?: "ktor",
            authScheme =
                when (config.auth) {
                    AuthMaterial.None -> "none"
                    is AuthMaterial.Basic -> "basic"
                    is AuthMaterial.Bearer -> "bearer"
                    is AuthMaterial.ApiKey -> "api-key"
                },
            apiVersion = config.apiVersion.observedVersion,
            streamPath = path,
            streamState = state,
            lastErrorStatus = status,
            reconnectCount = reconnects,
        )
    }
}
