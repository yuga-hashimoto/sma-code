package com.yugahashimoto.andcode.transport

import kotlinx.serialization.Serializable

@Serializable
data class TransportConnection(
    val baseUrl: String,
    val username: String = "opencode",
    val insecureLanAllowed: Boolean = false,
    val pinSha256: String? = null,
)

sealed interface AuthMaterial {
    data object None : AuthMaterial

    data class Basic(val username: String, val password: String) : AuthMaterial

    data class Bearer(val token: String) : AuthMaterial

    data class ApiKey(val value: String, val headerName: String = "X-API-Key") : AuthMaterial
}

data class TimeoutPolicy(
    val connectMillis: Long = 15_000,
    val readMillis: Long = 120_000,
    val writeMillis: Long = 30_000,
)

data class RetryPolicy(
    val initialDelayMillis: Long = 500,
    val maxDelayMillis: Long = 15_000,
    val maxAttempts: Int = Int.MAX_VALUE,
)

data class ApiVersionPolicy(
    val observedVersion: String? = null,
    val minimumCompatibleVersion: String? = null,
)

data class RedactionPolicy(
    val maxErrorSnippetChars: Int = 240,
)

data class TransportConfig(
    val baseUrl: String,
    val auth: AuthMaterial = AuthMaterial.None,
    val pinSha256: String? = null,
    val timeouts: TimeoutPolicy = TimeoutPolicy(),
    val retry: RetryPolicy = RetryPolicy(),
    val apiVersion: ApiVersionPolicy = ApiVersionPolicy(),
    val redaction: RedactionPolicy = RedactionPolicy(),
) {
    init {
        val endpoint = baseUrl.trim()
        require(endpoint.startsWith("https://", ignoreCase = true) || trustedCleartextEndpoint(endpoint)) {
            "Transport endpoints must use HTTPS or an explicitly trusted LAN HTTP host"
        }
    }
}

private fun trustedCleartextEndpoint(url: String): Boolean {
    if (!url.startsWith("http://", ignoreCase = true)) return false
    val host = url.substringAfter("://").substringBefore('/').substringBefore(':').lowercase()
    if (host == "localhost" || host.endsWith(".local")) return true
    val labels = host.split('.')
    if (labels.size != 4 || labels.any { it.isEmpty() || it.toIntOrNull() !in 0..255 }) return false
    val octets = labels.map { it.toInt() }
    return octets[0] == 10 || octets[0] == 127 ||
        (octets[0] == 169 && octets[1] == 254) ||
        (octets[0] == 172 && octets[1] in 16..31) ||
        (octets[0] == 192 && octets[1] == 168) ||
        (octets[0] == 100 && octets[1] in 64..127)
}
