package com.yugahashimoto.andcode.transport

import com.yugahashimoto.andcode.core.api.Clock
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.timeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield
import kotlinx.io.IOException
import kotlin.concurrent.Volatile

class KtorOpenCodeTransport(
    engine: HttpClientEngine,
    private val config: TransportConfig,
    private val client: HttpClient = HttpClient(engine),
    private val delayMillis: suspend (Long) -> Unit = { delay(it) },
    private val clock: Clock = ZeroEpochClock,
) : RestTransport, SseTransport, ApiVersionSink, CloseableTransport {
    private val endpoint: String? = config.normalizedEndpoint.getOrNull()?.let { it.trimEnd('/') + "/" }
    private val diagnosticsBase: String = endpoint ?: config.baseUrl

    @Volatile private var closed = false

    @Volatile private var streamJobs: List<Job> = emptyList()
    private val streamJobsMutex = Mutex()

    // compareAndSet-style guard: exactly one close() winner releases the client, and a
    // concurrent loser returns without duplicating the release work.
    private val closeGuard = Mutex()

    /** True once [close] has released the owned client; new requests fail typed. */
    val isClosed: Boolean
        get() = closed

    /** Test-only view of how many collector jobs are currently tracked. */
    internal val trackedStreamJobCount: Int
        get() = streamJobs.size

    @Volatile private var currentDiagnostics =
        ConnectionDiagnostics(
            host = hostOf(diagnosticsBase),
            port = portOf(diagnosticsBase),
            scheme = diagnosticsBase.substringBefore("://"),
            engine = client.engine::class.simpleName ?: "ktor",
            authScheme = authSchemeName(config.auth),
        )
    override val diagnostics: ConnectionDiagnostics get() = currentDiagnostics

    override fun recordObservedApiVersion(version: String) {
        currentDiagnostics = currentDiagnostics.copy(apiVersion = version)
    }

    /**
     * Idempotently releases the owned [HttpClient] (and, when the client created it, the engine).
     * New REST and stream requests fail with [TransportError.Closed] instead of touching the
     * network, and any in-flight event collection is cancelled. The transport is unusable after
     * close; create a new one to reconnect.
     */
    override fun close() {
        // Atomic idempotency: a single tryLock winner performs the release, so concurrent
        // double-close neither re-enters the release path nor depends on the client's own
        // idempotency. A loser returns immediately; the winner completes the same close the
        // caller asked for, and `closed` is visible to every later request.
        if (closed) return
        if (!closeGuard.tryLock()) return
        try {
            if (closed) return
            closed = true
            client.close()
            // Cancel active collectors: an open SSE body would otherwise keep the collector
            // suspended on a read that no reconnect may ever resume.
            streamJobs.forEach { it.cancel() }
        } finally {
            closeGuard.unlock()
        }
    }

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
        val base = endpoint ?: throw recordError(TransportError.EndpointRejected(path))
        if (closed) throw recordError(TransportError.Closed(path))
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
            if (!response.status.isSuccess()) {
                throw recordError(mapStatus(response.status.value, path, response.headers[HttpHeaders.RetryAfter], text))
            }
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
            throw recordError(normalize(path, error))
        }
    }

    override fun stream(path: String): Flow<SseEvent> =
        flow {
            val base = endpoint ?: throw recordError(TransportError.EndpointRejected(path))
            if (closed) throw recordError(TransportError.Closed(path))
            // Register the collector so close() can cancel an in-flight stream; completed jobs
            // are pruned on registration so the list cannot grow unbounded across many
            // re-collections.
            currentCoroutineContext()[Job]?.let { job ->
                streamJobsMutex.withLock { streamJobs = streamJobs.filter { it.isActive } + job }
            }
            var selectedPath = path
            var attempt = 0
            var reconnects = 0
            var fellBack = false
            var lastConnected: Long? = null

            fun publish(
                state: String,
                status: Int? = null,
                retryAt: Long? = null,
                lastEvent: Long? = null,
                termination: String? = null,
            ) {
                currentDiagnostics =
                    currentDiagnostics.copy(
                        streamState = state,
                        streamPath = selectedPath,
                        lastErrorStatus = status ?: currentDiagnostics.lastErrorStatus,
                        reconnectCount = reconnects,
                        retryAtEpochMillis = retryAt,
                        lastConnectedEpochMillis = lastConnected,
                        lastEventEpochMillis = lastEvent ?: currentDiagnostics.lastEventEpochMillis,
                        terminationReason = termination,
                    )
            }

            suspend fun deliver(data: String) {
                emit(SseEvent(data))
                // The attempt budget resets only once an event actually reached the collector; a
                // server that opens and immediately closes must not reconnect forever on
                // backoff(0).
                attempt = 0
                publish("open", lastEvent = clock.nowEpochMillis())
            }

            while (true) {
                // A closed transport never connects again, not even once more.
                if (closed) {
                    publish("closed", termination = "closed")
                    throw recordError(TransportError.Closed(selectedPath))
                }
                // Observe collector cancellation between reconnect attempts without racing the
                // buffer-decoupled downstream.
                yield()
                publish("connecting")
                var pendingFallback: String? = null
                try {
                    // prepareGet/execute scopes the response: the call and body are released on
                    // every path — fallback, non-2xx, EOF, error and cancellation — so no pooled
                    // connection leaks between reconnects.
                    client
                        .prepareGet(url(base, selectedPath)) {
                            header(HttpHeaders.Accept, "text/event-stream")
                            header(HttpHeaders.CacheControl, "no-cache")
                            // The event stream must never be killed by the finite REST timeouts:
                            // legacy uses readTimeout(0) for SSE. Disable both the overall request
                            // timeout and the socket idle timeout for this request only.
                            timeout {
                                requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                                socketTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                            }
                            authHeaders()
                        }.execute { response ->
                            if (!response.status.isSuccess()) {
                                if (!fellBack && selectedPath == GLOBAL_EVENT_PATH &&
                                    response.status.value in GLOBAL_EVENT_UNSUPPORTED_CODES
                                ) {
                                    fellBack = true
                                    pendingFallback = INSTANCE_EVENT_PATH
                                    publish("fallback", response.status.value)
                                    return@execute
                                }
                                throw mapStatus(response.status.value, selectedPath, response.headers[HttpHeaders.RetryAfter], "")
                            }
                            lastConnected = clock.nowEpochMillis()
                            publish("open")
                            val channel = response.bodyAsChannel()
                            val data = StringBuilder()
                            while (true) {
                                val line = channel.readUTF8Line() ?: break
                                when {
                                    line.isEmpty() ->
                                        if (data.isNotEmpty()) {
                                            deliver(data.toString())
                                            data.clear()
                                        }
                                    line.startsWith("data:") -> {
                                        if (data.isNotEmpty()) data.append('\n')
                                        data.append(line.removePrefix("data:").removePrefix(" "))
                                    }
                                }
                            }
                            if (data.isNotEmpty()) deliver(data.toString())
                        }
                    if (pendingFallback != null) {
                        selectedPath = pendingFallback
                        continue
                    }
                    // Clean EOF on a healthy stream: reconnect, but categorize it distinctly from
                    // a refused connection.
                    throw TransportError.StreamClosed(selectedPath)
                } catch (cancellation: CancellationException) {
                    // Distinguish an intentional lifecycle cancellation from close() tearing down
                    // an in-flight collection; both stop the stream without reconnecting.
                    if (closed) {
                        publish("closed", termination = "closed")
                    } else {
                        publish("cancelled", termination = "cancelled")
                    }
                    throw cancellation
                } catch (error: Throwable) {
                    val transportError = (error as? TransportError ?: normalize(selectedPath, error)).also(::recordError)
                    if (!transportError.retryableForSse) {
                        publish("failed", termination = "error:${transportError.category}")
                        throw transportError
                    }
                    if (attempt >= config.retry.maxAttempts) {
                        publish("failed", termination = "retry-exhausted")
                        throw transportError
                    }
                    val wait = transportError.retryAfterMillis?.takeIf { it >= 0 } ?: backoff(attempt)
                    attempt++
                    reconnects++
                    publish("retrying", retryAt = clock.nowEpochMillis() + wait)
                    delayMillis(wait)
                }
            }
        }.buffer(EVENT_BUFFER_CAPACITY)

    private fun recordError(error: TransportError): TransportError {
        currentDiagnostics =
            currentDiagnostics.copy(
                lastErrorCategory = error.category,
                lastErrorStatus = error.statusCode,
            )
        return error
    }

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

    /**
     * The literal auth materials of this transport, so an error body that echoes them back is
     * scrubbed before entering any message, log or diagnostic.
     */
    private fun ownSecrets(): List<String> =
        when (val auth = config.auth) {
            AuthMaterial.None -> emptyList()
            is AuthMaterial.Basic -> {
                val username = auth.username.ifBlank { "opencode" }
                listOf("$username:${auth.password}", encodeBasic(username, auth.password), auth.password)
            }
            is AuthMaterial.Bearer -> listOf(auth.token)
            is AuthMaterial.ApiKey -> listOf(auth.value)
        }

    private fun mapStatus(
        status: Int,
        operation: String,
        retryAfter: String?,
        body: String,
    ): TransportError {
        // Legacy parity: 401/403 and the auth/provider-auth/OAuth routes never carry a body
        // snippet; every other error keeps the first three non-blank lines, redacted and bounded.
        val safe =
            if (status == 401 || status == 403 || TransportRedactor.isSensitivePath(operation)) {
                ""
            } else {
                TransportRedactor.errorSnippet(body, config.redaction.maxErrorSnippetChars, ownSecrets())
            }
        val suffix = if (safe.isBlank()) "" else ": $safe"
        return when (status) {
            400 -> TransportError.BadRequest(operation, "Bad request$suffix")
            401 -> TransportError.Unauthorized(operation)
            403 -> TransportError.Forbidden(operation)
            404 -> TransportError.NotFound(operation)
            409 -> TransportError.Conflict(operation, "Conflict$suffix")
            429 -> TransportError.RateLimited(operation, RetryAfter.parseMillis(retryAfter, clock.nowEpochMillis()))
            in 500..599 -> TransportError.Server(operation, status, "OpenCode server error$suffix")
            else -> TransportError.Http(operation, status, "OpenCode HTTP error$suffix")
        }
    }

    private fun normalize(
        operation: String,
        error: Throwable,
    ): TransportError {
        // Walk the full cause chain: engines wrap the real failure (IOException around an
        // SSLException, DarwinHttpRequestException around an NSError, ...). Classify the most
        // specific cause instead of only the outermost class name.
        var current: Throwable? = error
        val seen = mutableSetOf<Throwable>()
        var sawIo = false
        while (current != null && seen.add(current)) {
            when (current) {
                is TransportError -> return current
                is HttpRequestTimeoutException -> return TransportError.Timeout(operation, "request")
                is ConnectTimeoutException -> return TransportError.Timeout(operation, "connect")
                is SocketTimeoutException -> return TransportError.Timeout(operation, "socket")
            }
            if (current is IOException) sawIo = true
            classifyPlatformError(current, operation)?.let { return it }
            classifyByName(current, operation)?.let { return it }
            current = current.cause
        }
        // Legacy retries every non-HTTP cause for SSE; keep generic I/O failures retryable and
        // bounded instead of surfacing them as the non-retryable Unknown.
        return if (sawIo) TransportError.Network(operation) else TransportError.Unknown(operation)
    }

    private fun classifyByName(
        error: Throwable,
        operation: String,
    ): TransportError? {
        val name = error::class.simpleName ?: return null
        return when {
            name.contains("SSL", true) ||
                name.contains("TLS", true) ||
                name.contains("Certificate", true) -> TransportError.Tls(operation)
            name.contains("Timeout", true) ||
                name.contains("TimedOut", true) -> TransportError.Timeout(operation, "unknown")
            name.contains("Connect", true) ||
                name.contains("Refused", true) ||
                name.contains("UnresolvedAddress", true) ||
                name.contains("UnknownHost", true) ||
                name.contains("NoRouteToHost", true) -> TransportError.ConnectionRefused(operation)
            else -> null
        }
    }

    private fun backoff(attempt: Int): Long =
        (config.retry.initialDelayMillis * (1L shl attempt.coerceAtMost(5))).coerceAtMost(config.retry.maxDelayMillis)

    private companion object {
        const val GLOBAL_EVENT_PATH = "global/event"
        const val INSTANCE_EVENT_PATH = "event"
        const val EVENT_BUFFER_CAPACITY = 512
        val GLOBAL_EVENT_UNSUPPORTED_CODES = setOf(400, 404, 405, 501)

        fun hostOf(base: String): String {
            val authority = base.substringAfter("://").substringBefore('/')
            return if (authority.startsWith("[")) {
                // A bracketed IPv6 host keeps its colons; cut at the closing bracket instead of
                // the first colon, like portOf.
                authority.takeIf { ']' in it }?.substring(1, authority.indexOf(']')) ?: authority
            } else {
                authority.substringBefore(':')
            }
        }

        fun portOf(base: String): Int? {
            val authority = base.substringAfter("://").substringBefore('/')
            val explicit =
                if (authority.startsWith("[")) {
                    authority.substringAfter("]:", "")
                } else {
                    authority.substringAfter(':', "")
                }
            return explicit.toIntOrNull()
        }

        fun authSchemeName(auth: AuthMaterial): String =
            when (auth) {
                AuthMaterial.None -> "none"
                is AuthMaterial.Basic -> "basic"
                is AuthMaterial.Bearer -> "bearer"
                is AuthMaterial.ApiKey -> "api-key"
            }
    }
}

internal object ZeroEpochClock : Clock {
    override fun nowEpochMillis(): Long = 0
}
