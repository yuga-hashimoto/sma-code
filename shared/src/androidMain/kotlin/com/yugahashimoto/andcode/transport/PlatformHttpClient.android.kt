package com.yugahashimoto.andcode.transport

import com.yugahashimoto.andcode.core.api.SharedOpenCodeApi
import com.yugahashimoto.andcode.core.api.SystemEpochClock
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import okhttp3.CertificatePinner

actual fun platformHttpClient(config: TransportConfig): HttpClient =
    HttpClient(OkHttp) {
        // REST keeps the legacy 15s connect / 120s read / 30s write policy; the SSE request
        // overrides its own request/socket timeouts per request (see KtorOpenCodeTransport).
        install(HttpTimeout) {
            connectTimeoutMillis = config.timeouts.connectMillis
            requestTimeoutMillis = config.timeouts.readMillis
            socketTimeoutMillis = config.timeouts.readMillis
        }
        engine {
            certificatePinFor(config)?.let { (host, pattern) ->
                config { certificatePinner(CertificatePinner.Builder().add(host, pattern).build()) }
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
