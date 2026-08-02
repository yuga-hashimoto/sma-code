package com.yugahashimoto.andcode.runtime.agent

import com.yugahashimoto.andcode.agent.AgentCapabilities
import com.yugahashimoto.andcode.agent.AgentDescriptor
import com.yugahashimoto.andcode.agent.AgentHealth
import com.yugahashimoto.andcode.agent.BackendKind
import com.yugahashimoto.andcode.agent.HostState
import com.yugahashimoto.andcode.agent.RuntimeDiagnostics
import com.yugahashimoto.andcode.agent.RuntimeHealth
import com.yugahashimoto.andcode.agent.RuntimeHost
import com.yugahashimoto.andcode.agent.toAgentCapabilities
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import com.yugahashimoto.andcode.runtime.BackendKind as LegacyBackendKind

class LegacyRuntimeTargetHostAdapter(
    private val legacy: RuntimeTarget,
    private val diagnosticsProvider: (suspend () -> RuntimeDiagnostics)? = null,
    private val startAction: (suspend () -> Unit)? = null,
    private val stopAction: (suspend () -> Unit)? = null,
    private val restartAction: (suspend () -> Unit)? = null,
) : RuntimeHost {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    override val descriptor =
        AgentDescriptor(
            legacy.id,
            legacy.displayName,
            if (legacy.kind == LegacyBackendKind.LOCAL) BackendKind.LOCAL else BackendKind.REMOTE,
            legacy.agent?.name,
        )
    override val capabilities: AgentCapabilities = legacy.capabilities.toAgentCapabilities()
    override val state: StateFlow<HostState> =
        legacy.state.map(
            ::mapRuntimeState,
        ).stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, mapRuntimeState(legacy.state.value))

    override suspend fun health(): Result<RuntimeHealth> =
        legacy.connect().map { health ->
            RuntimeHealth(AgentHealth(health.healthy, health.version), mapRuntimeState(legacy.state.value))
        }

    override suspend fun start(): Result<HostState> = command(startAction) { legacy.connect().getOrThrow() }

    override suspend fun stop(): Result<HostState> =
        command(stopAction) {
            legacy.disconnect()
            Unit
        }

    override suspend fun restart(): Result<HostState> =
        command(restartAction) {
            if (restartAction == null) {
                legacy.disconnect()
                legacy.connect().getOrThrow()
            } else {
                Unit
            }
        }

    override suspend fun diagnostics(): Result<RuntimeDiagnostics> =
        diagnosticsProvider?.let { runCatching { it() } }
            ?: Result.failure(UnsupportedOperationException("Runtime diagnostics are unavailable"))

    private suspend fun command(
        action: (suspend () -> Unit)?,
        fallback: suspend () -> Unit,
    ): Result<HostState> =
        runCatching {
            if (action != null) action() else fallback()
            mapRuntimeState(legacy.state.value)
        }
}

internal fun mapRuntimeState(state: RuntimeState): HostState =
    when (state) {
        RuntimeState.Disconnected -> HostState.Disconnected
        RuntimeState.Connecting -> HostState.Connecting
        is RuntimeState.Connected -> HostState.Connected(state.version)
        is RuntimeState.Unavailable -> HostState.Unavailable(state.reason)
        is RuntimeState.Failed -> HostState.Failed(state.message)
    }
