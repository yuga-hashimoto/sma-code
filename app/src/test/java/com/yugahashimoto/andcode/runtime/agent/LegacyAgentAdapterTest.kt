package com.yugahashimoto.andcode.runtime.agent

import com.yugahashimoto.andcode.agent.AgentCapabilities
import com.yugahashimoto.andcode.agent.AgentDescriptor
import com.yugahashimoto.andcode.agent.AgentEvent
import com.yugahashimoto.andcode.agent.AgentHealth
import com.yugahashimoto.andcode.agent.CreateSessionRequest
import com.yugahashimoto.andcode.agent.HostState
import com.yugahashimoto.andcode.agent.RuntimeDiagnostics
import com.yugahashimoto.andcode.agent.RuntimeHealth
import com.yugahashimoto.andcode.agent.RuntimeHost
import com.yugahashimoto.andcode.agent.WorkspaceLocation
import com.yugahashimoto.andcode.core.api.OpenCodeAgent
import com.yugahashimoto.andcode.core.api.OpenCodeEvent
import com.yugahashimoto.andcode.core.api.OpenCodeHealth
import com.yugahashimoto.andcode.core.api.OpenCodeMessage
import com.yugahashimoto.andcode.core.api.OpenCodeSession
import com.yugahashimoto.andcode.core.api.OpenCodeTime
import com.yugahashimoto.andcode.core.api.PromptRequest
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import com.yugahashimoto.andcode.runtime.BackendKind
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.PermissionResponse
import com.yugahashimoto.andcode.runtime.RuntimeCapabilities
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.RuntimeType
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.yugahashimoto.andcode.agent.BackendKind as AgentBackendKind

class LegacyAgentAdapterTest {
    @Test
    fun `backend maps health sessions create events in order and diagnostics`() =
        runTest {
            val legacy = FakeBackend(flowOf(OpenCodeEvent.ServerConnected, OpenCodeEvent.Unknown("future", "{}")))
            val diagnostics = RuntimeDiagnostics(HostState.Connected("1"), "1", null, null, null, null, null, emptyList(), "", 1)
            val host = FakeHost(diagnostics = diagnostics)
            val backend = LegacyOpenCodeBackendAdapter(legacy, host, FakeWorkspaceAccess())

            assertEquals(RuntimeHealth(AgentHealth(true, "1"), HostState.Connected("1")), backend.health().getOrThrow())
            assertEquals("s1", backend.getSession("s1").id)
            assertEquals("New", backend.createSession(CreateSessionRequest("New", "/workspace")).title)
            val collected = mutableListOf<AgentEvent>()
            backend.events().toList(collected)
            assertEquals(
                listOf(OpenCodeEvent.ServerConnected, OpenCodeEvent.Unknown("future", "{}")),
                collected.map { (it as AgentEvent.Protocol).event },
            )
            assertEquals(diagnostics, backend.diagnostics().getOrThrow())
        }

    @Test
    fun `backend exposes host capabilities instead of driver defaults`() =
        runTest {
            val capabilities = AgentCapabilities(permissions = true, forcesQueue = true)
            val backend = LegacyOpenCodeBackendAdapter(FakeBackend(), FakeHost(capabilities = capabilities), FakeWorkspaceAccess())
            assertEquals(capabilities, backend.capabilities)
        }

    @Test
    fun `host maps every runtime state and preserves connect failures`() =
        runTest {
            val target = FakeTarget()
            val host = LegacyRuntimeTargetHostAdapter(target)
            val cases =
                listOf(
                    RuntimeState.Disconnected to HostState.Disconnected,
                    RuntimeState.Connecting to HostState.Connecting,
                    RuntimeState.Connected("v") to HostState.Connected("v"),
                    RuntimeState.Unavailable("missing") to HostState.Unavailable("missing"),
                    RuntimeState.Failed("broken") to HostState.Failed("broken"),
                )
            cases.forEach { (legacy, expected) ->
                assertEquals(expected, mapRuntimeState(legacy))
            }
            target.connectError = IllegalStateException("offline")
            assertEquals("offline", host.health().exceptionOrNull()?.message)
            target.connectError = null
            target.state.value = RuntimeState.Connected("stable")
            assertEquals(HostState.Connected("stable"), host.health().getOrThrow().state)
            assertEquals(HostState.Connected("stable"), mapRuntimeState(target.state.value))
            assertTrue(host.capabilities.forcesQueue)
        }

    @Test
    fun `host lifecycle delegates injected actions and restart is stop then start`() =
        runTest {
            val calls = mutableListOf<String>()
            val target = FakeTarget()
            val host =
                LegacyRuntimeTargetHostAdapter(
                    target,
                    startAction = { calls += "start" },
                    stopAction = { calls += "stop" },
                    restartAction = { calls += "restart" },
                )
            host.start()
            host.stop()
            host.restart()
            assertEquals(listOf("start", "stop", "restart"), calls)
        }

    @Test
    fun `workspace adapter maps local and remote PRoot locations and rejects other runtimes`() =
        runTest {
            val openCode = LegacyWorkspaceAccessAdapter(FakeTarget(type = RuntimeType.LOCAL, agent = LocalAgent.OPEN_CODE))
            val local = LegacyWorkspaceAccessAdapter(FakeTarget(type = RuntimeType.LOCAL, agent = LocalAgent.CLAUDE_CODE))
            val antigravity = LegacyWorkspaceAccessAdapter(FakeTarget(type = RuntimeType.LOCAL, agent = LocalAgent.ANTIGRAVITY))
            val remote = LegacyWorkspaceAccessAdapter(FakeTarget(id = "remote", type = RuntimeType.REMOTE, agent = null))
            assertTrue(openCode.listWorkspaces("local").single().location is WorkspaceLocation.AndroidProot)
            assertTrue(local.listWorkspaces("local").single().location is WorkspaceLocation.AndroidProot)
            assertTrue(antigravity.listWorkspaces("local").single().location is WorkspaceLocation.AndroidProot)
            assertTrue(remote.listWorkspaces("remote").single().location is WorkspaceLocation.Remote)
            val workspace = local.listWorkspaces("local").single()
            assertEquals(workspace, local.resolve(workspace))
            try {
                local.resolve(workspace.copy(runtimeId = "remote"))
                assertTrue("cross-runtime resolve should fail", false)
            } catch (error: IllegalArgumentException) {
                assertTrue(error.message!!.contains("another runtime"))
            }
        }

    private class FakeHost(
        override val capabilities: AgentCapabilities = AgentCapabilities(),
        private val diagnostics: RuntimeDiagnostics? = null,
    ) : RuntimeHost {
        override val descriptor = AgentDescriptor("runtime", "Runtime", AgentBackendKind.LOCAL)
        override val state = MutableStateFlow<HostState>(HostState.Connected("1"))

        override suspend fun health() = Result.success(RuntimeHealth(AgentHealth(true, "1"), state.value))

        override suspend fun start() = Result.success(state.value)

        override suspend fun stop() = Result.success(state.value)

        override suspend fun restart() = Result.success(state.value)

        override suspend fun diagnostics() = diagnostics?.let(Result.Companion::success) ?: Result.failure(UnsupportedOperationException())
    }

    private class FakeWorkspaceAccess : com.yugahashimoto.andcode.agent.WorkspaceAccess {
        override suspend fun listWorkspaces(runtimeId: String) = emptyList<com.yugahashimoto.andcode.agent.WorkspaceRef>()

        override suspend fun resolve(workspace: com.yugahashimoto.andcode.agent.WorkspaceRef) = workspace
    }

    private open class FakeBackend(
        private val eventFlow: Flow<OpenCodeEvent> = emptyFlow(),
    ) : com.yugahashimoto.andcode.runtime.OpenCodeBackend {
        override val id = "backend"
        override val displayName = "Backend"
        override val kind = BackendKind.REMOTE

        override suspend fun health() = OpenCodeHealth(true, "1")

        override suspend fun listSessions(directory: String?) = listOf(OpenCodeSession("s1", directory, "Session", time = OpenCodeTime(1)))

        override suspend fun createSession(
            title: String?,
            directory: String?,
        ) = OpenCodeSession(id = "new", directory = directory, title = title ?: "", time = OpenCodeTime(2))

        override suspend fun listMessages(sessionId: String) = emptyList<OpenCodeMessage>()

        override suspend fun listProviders() = ProviderCatalog()

        override suspend fun listAgents() = emptyList<OpenCodeAgent>()

        override suspend fun sendMessage(
            sessionId: String,
            request: PromptRequest,
        ) = Unit

        override suspend fun abortSession(sessionId: String) = true

        override suspend fun respondToPermission(
            sessionId: String,
            permissionId: String,
            response: PermissionResponse,
            remember: Boolean,
        ) = true

        override fun events() = eventFlow
    }

    private class FakeTarget(
        override val id: String = "local",
        override val type: RuntimeType = RuntimeType.LOCAL,
        override val agent: LocalAgent? = LocalAgent.OPEN_CODE,
    ) : RuntimeTarget {
        override val displayName = id
        override val kind = if (type == RuntimeType.LOCAL) BackendKind.LOCAL else BackendKind.REMOTE
        override val capabilities = RuntimeCapabilities(forcesQueue = true)
        override val state = MutableStateFlow<RuntimeState>(RuntimeState.Disconnected)
        var connectError: Throwable? = null

        override suspend fun connect() = connectError?.let(Result.Companion::failure) ?: Result.success(OpenCodeHealth(true, "1"))

        override fun disconnect() = Unit

        override suspend fun listWorkspaces() = listOf(WorkspaceRef("w", "Workspace", "/workspace"))

        override suspend fun health() = OpenCodeHealth(true, "1")

        override suspend fun listSessions(directory: String?) = emptyList<OpenCodeSession>()

        override suspend fun createSession(
            title: String?,
            directory: String?,
        ) = error("unused")

        override suspend fun listMessages(sessionId: String) = emptyList<OpenCodeMessage>()

        override suspend fun listProviders() = ProviderCatalog()

        override suspend fun listAgents() = emptyList<OpenCodeAgent>()

        override suspend fun sendMessage(
            sessionId: String,
            request: PromptRequest,
        ) = Unit

        override suspend fun abortSession(sessionId: String) = true

        override suspend fun respondToPermission(
            sessionId: String,
            permissionId: String,
            response: PermissionResponse,
            remember: Boolean,
        ) = true

        override fun events() = emptyFlow<OpenCodeEvent>()
    }
}
