package com.yugahashimoto.andcode.transport

import com.yugahashimoto.andcode.core.api.SharedOpenCodeApi
import com.yugahashimoto.andcode.core.api.SystemEpochClock
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.HttpTimeout

actual fun platformHttpClient(config: TransportConfig): HttpClient =
    HttpClient(Darwin) {
        // REST keeps the legacy timeout policy; the SSE request overrides its own request/socket
        // timeouts per request (see KtorOpenCodeTransport). Darwin retains ATS and Apple's normal
        // certificate/hostname evaluation: no trust-all handler and no custom certificate pinning
        // on iOS (Android carries the optional per-profile SHA-256 pin).
        install(HttpTimeout) {
            connectTimeoutMillis = config.timeouts.connectMillis
            requestTimeoutMillis = config.timeouts.readMillis
            socketTimeoutMillis = config.timeouts.readMillis
        }
    }

actual fun platformTransport(config: TransportConfig): KtorOpenCodeTransport {
    val client = platformHttpClient(config)
    return KtorOpenCodeTransport(client.engine, config, client, clock = SystemEpochClock)
}

actual fun platformSharedOpenCodeApi(config: TransportConfig): SharedOpenCodeApi = SharedOpenCodeApi(platformTransport(config))
