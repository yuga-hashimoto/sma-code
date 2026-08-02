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

    companion object {
        fun from(profile: ConnectionProfile): KtorOpenCodeApiClient {
            val config =
                TransportConfig(
                    baseUrl = profile.baseUrl.trimEnd('/') + "/",
                    pinSha256 = profile.pinSha256?.takeIf { it.isNotBlank() },
                    auth =
                        profile.password?.takeIf {
                            it.isNotBlank()
                        }?.let { AuthMaterial.Basic(profile.username.ifBlank { "opencode" }, it) } ?: AuthMaterial.None,
                )
            return KtorOpenCodeApiClient(platformSharedOpenCodeApi(config))
        }
    }
}
