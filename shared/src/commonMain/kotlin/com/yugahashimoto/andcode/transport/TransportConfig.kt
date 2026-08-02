package com.yugahashimoto.andcode.transport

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
    val maxAttempts: Int = 10,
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
    /**
     * The endpoint normalized with the legacy [TransportUrl] semantics, resolved lazily.
     * Constructing a config must never throw; an endpoint the rules reject surfaces as a typed
     * [TransportError.EndpointRejected] request failure instead of an exception escaping into a
     * UI callback.
     */
    val normalizedEndpoint: Result<String> by lazy { TransportUrl.normalize(baseUrl) }
}
