package com.yugahashimoto.andcode.agent

data class AgentHealth(
    val healthy: Boolean,
    val version: String,
    val detail: String? = null,
)

sealed interface HostState {
    data object Disconnected : HostState

    data object Connecting : HostState

    data class Connected(val version: String) : HostState

    data class Unavailable(val reason: String) : HostState

    data class Failed(val message: String) : HostState
}

data class RuntimeHealth(
    val health: AgentHealth,
    val state: HostState,
)
