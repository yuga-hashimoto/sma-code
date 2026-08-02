package com.yugahashimoto.andcode.runtime.local

import com.yugahashimoto.andcode.agent.HostState
import com.yugahashimoto.andcode.agent.ProcessDiagnostics
import com.yugahashimoto.andcode.agent.RuntimeDiagnostics
import com.yugahashimoto.andcode.agent.RuntimeHealth
import com.yugahashimoto.andcode.agent.RuntimeHost
import com.yugahashimoto.andcode.agent.ToolDiagnostic
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.agent.LegacyRuntimeTargetHostAdapter
import kotlinx.coroutines.flow.StateFlow

/** Narrow adapter around the existing local manager/service/diagnostics owners. */
class AndroidProotRuntimeHost(
    target: RuntimeTarget,
    private val collector: (suspend () -> LocalRuntimeDiagnostics)? = null,
    startAction: (suspend () -> Unit)? = null,
    stopAction: (suspend () -> Unit)? = null,
    restartAction: (suspend () -> Unit)? = null,
) : RuntimeHost {
    private val delegate =
        LegacyRuntimeTargetHostAdapter(
            legacy = target,
            diagnosticsProvider = collector?.let { provider -> { provider().toAgentDiagnostics() } },
            startAction = startAction,
            stopAction = stopAction,
            restartAction = restartAction,
        )

    override val descriptor = delegate.descriptor
    override val capabilities = delegate.capabilities.copy(diagnostics = collector != null)
    override val state: StateFlow<HostState> = delegate.state

    override suspend fun health(): Result<RuntimeHealth> = delegate.health()

    override suspend fun start() = delegate.start()

    override suspend fun stop() = delegate.stop()

    override suspend fun restart() = delegate.restart()

    override suspend fun diagnostics(): Result<RuntimeDiagnostics> = delegate.diagnostics()
}

fun LocalRuntimeDiagnostics.toAgentDiagnostics(): RuntimeDiagnostics =
    RuntimeDiagnostics(
        state = status.toHostState(),
        version = version,
        abi = abi,
        port = port,
        runtimeBytes = runtimeBytes,
        freeBytes = freeBytes,
        process =
            process?.let {
                ProcessDiagnostics(it.pid, it.rssBytes, it.uptimeMillis, it.restartCount, it.lastExitCode, it.lastExitAtMillis)
            },
        tools = tools.map { ToolDiagnostic(it.id, it.label, it.available, it.detail) },
        logTail = logTail,
        collectedAtMillis = collectedAtMillis,
    )

fun LocalRuntimeStatus.toHostState(): HostState =
    when (this) {
        LocalRuntimeStatus.NotInstalled -> HostState.Unavailable("Runtime is not installed")
        is LocalRuntimeStatus.UnsupportedAbi -> HostState.Unavailable("Unsupported ABI: $abi")
        is LocalRuntimeStatus.Installing, is LocalRuntimeStatus.Starting, is LocalRuntimeStatus.Updating -> HostState.Connecting
        is LocalRuntimeStatus.Stopped -> HostState.Disconnected
        is LocalRuntimeStatus.Ready -> HostState.Connected(version)
        is LocalRuntimeStatus.Broken -> HostState.Failed(reason)
    }
