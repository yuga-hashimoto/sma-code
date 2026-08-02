package com.yugahashimoto.andcode.transport

import com.yugahashimoto.andcode.core.api.SharedOpenCodeApi
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import okhttp3.CertificatePinner

actual fun platformHttpClient(config: TransportConfig): HttpClient =
    HttpClient(OkHttp) {
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                    isLenient = true
                    encodeDefaults = true
                },
            )
        }
        install(HttpTimeout) {
            connectTimeoutMillis = config.timeouts.connectMillis
            requestTimeoutMillis = config.timeouts.readMillis
            socketTimeoutMillis = config.timeouts.readMillis
        }
        engine {
            config.pinSha256?.takeIf { config.baseUrl.startsWith("https://", true) }?.let { pin ->
                val host = config.baseUrl.substringAfter("://").substringBefore('/').substringBefore(':')
                config { certificatePinner(CertificatePinner.Builder().add(host, "sha256/$pin").build()) }
            }
        }
    }

actual fun platformTransport(config: TransportConfig): KtorOpenCodeTransport {
    val client = platformHttpClient(config)
    return KtorOpenCodeTransport(client.engine, config, client)
}

actual fun platformSharedOpenCodeApi(config: TransportConfig): SharedOpenCodeApi = SharedOpenCodeApi(platformTransport(config))
