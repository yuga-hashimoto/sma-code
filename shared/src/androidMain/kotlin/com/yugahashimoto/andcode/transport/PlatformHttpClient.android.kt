package com.yugahashimoto.andcode.transport

import com.yugahashimoto.andcode.core.api.SharedOpenCodeApi
import com.yugahashimoto.andcode.core.api.SystemEpochClock
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import okhttp3.CertificatePinner
import java.util.concurrent.TimeUnit

actual fun platformHttpClient(config: TransportConfig): HttpClient =
    HttpClient(OkHttp) {
        // REST keeps the exact legacy OkHttp policy: 15s connect, 120s read, 30s write and no
        // overall call timeout. Read/write live on the engine builder because Ktor maps a plugin
        // socketTimeoutMillis to BOTH OkHttp timeouts, and a plugin requestTimeoutMillis would add
        // an overall cap the legacy client never had. The SSE request still overrides its own
        // request/socket timeouts to infinite per request (see KtorOpenCodeTransport), which the
        // engine applies as readTimeout(0)/writeTimeout(0) on that request's client.
        install(HttpTimeout) {
            connectTimeoutMillis = config.timeouts.connectMillis
        }
        engine {
            config {
                readTimeout(config.timeouts.readMillis, TimeUnit.MILLISECONDS)
                writeTimeout(config.timeouts.writeMillis, TimeUnit.MILLISECONDS)
                certificatePinFor(config)?.let { (host, pattern) ->
                    certificatePinner(CertificatePinner.Builder().add(host, pattern).build())
                }
            }
        }
    }

/**
 * The optional SHA-256 pin, matching legacy: HTTPS only, host taken from the normalized
 * endpoint. Null when pinning must not be installed (cleartext, missing/blank pin, no host).
 */
internal fun certificatePinFor(config: TransportConfig): Pair<String, String>? {
    val pin = config.pinSha256?.takeIf { it.isNotBlank() } ?: return null
    if (!config.baseUrl.startsWith("https://", ignoreCase = true)) return null
    val host = pinHost(config) ?: return null
    return host to "sha256/$pin"
}

private fun pinHost(config: TransportConfig): String? {
    val endpoint = config.normalizedEndpoint.getOrNull() ?: return null
    val hostPort = endpoint.substringAfter("://").substringBefore('/')
    val host =
        if (hostPort.startsWith("[")) {
            hostPort.takeIf { ']' in it }?.substring(1, hostPort.indexOf(']'))
        } else {
            hostPort.substringBefore(':')
        }
    return host?.takeIf { it.isNotBlank() }
}

actual fun platformTransport(config: TransportConfig): KtorOpenCodeTransport {
    val client = platformHttpClient(config)
    return KtorOpenCodeTransport(client.engine, config, client, clock = SystemEpochClock)
}

actual fun platformSharedOpenCodeApi(config: TransportConfig): SharedOpenCodeApi = SharedOpenCodeApi(platformTransport(config))
