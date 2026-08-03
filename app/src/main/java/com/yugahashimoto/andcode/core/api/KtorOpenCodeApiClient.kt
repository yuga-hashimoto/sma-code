package com.yugahashimoto.andcode.core.api

import com.yugahashimoto.andcode.data.connection.ConnectionProfile
import com.yugahashimoto.andcode.transport.AuthMaterial
import com.yugahashimoto.andcode.transport.TransportConfig
import com.yugahashimoto.andcode.transport.platformSharedOpenCodeApi
import kotlinx.coroutines.flow.Flow

class KtorOpenCodeApiClient private constructor(private val api: SharedOpenCodeApi) {
    suspend fun health() = api.health()

    suspend fun sessions(directory: String? = null) = api.sessions(directory)

    suspend fun session(id: String) = api.session(id)

    suspend fun createSession(
        title: String? = null,
        directory: String? = null,
    ) = api.createSession(title, directory)

    fun events(): Flow<OpenCodeEvent> = api.events()

    /**
     * Idempotently closes the owned [SharedOpenCodeApi] and, through it, the transport's engine.
     * Requests after close fail with [com.yugahashimoto.andcode.transport.TransportError.Closed].
     */
    fun close() = api.close()

    companion object {
        /**
         * Constructing a client must never throw, matching the legacy [OpenCodeApiClient]
         * contract: the endpoint is normalized with the shared [com.yugahashimoto.andcode.transport.TransportUrl]
         * rules inside the transport, and an endpoint those rules reject surfaces as a typed
         * failed request rather than an exception escaping into a UI callback.
         */
        fun from(
            profile: ConnectionProfile,
            apiFactory: (TransportConfig) -> SharedOpenCodeApi = ::platformSharedOpenCodeApi,
        ): KtorOpenCodeApiClient {
            val config =
                TransportConfig(
                    baseUrl = profile.baseUrl,
                    pinSha256 = profile.pinSha256?.takeIf { it.isNotBlank() },
                    auth =
                        profile.password?.takeIf {
                            it.isNotBlank()
                        }?.let { AuthMaterial.Basic(profile.username.ifBlank { "opencode" }, it) } ?: AuthMaterial.None,
                )
            return KtorOpenCodeApiClient(apiFactory(config))
        }
    }
}
