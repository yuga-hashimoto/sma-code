package com.yugahashimoto.andcode.runtime.local

import com.yugahashimoto.andcode.agent.HostState
import com.yugahashimoto.andcode.core.api.OpenCodeAgent
import com.yugahashimoto.andcode.core.api.OpenCodeEvent
import com.yugahashimoto.andcode.core.api.OpenCodeHealth
import com.yugahashimoto.andcode.core.api.OpenCodeMessage
import com.yugahashimoto.andcode.core.api.OpenCodeSession
import com.yugahashimoto.andcode.core.api.OpenCodeTime
import com.yugahashimoto.andcode.core.api.PromptRequest
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import com.yugahashimoto.andcode.runtime.BackendKind
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.PermissionResponse
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.RuntimeType
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidProotRuntimeHostTest {
    @Test
    fun `lifecycle uses injected functions without starting services`() =
        runTest {
            val calls = mutableListOf<String>()
            val host =
                AndroidProotRuntimeHost(
                    target = FakeTarget(),
                    startAction = { calls += "start" },
                    stopAction = { calls += "stop" },
                    restartAction = { calls += "restart" },
                )

            host.start()
            host.stop()
            host.restart()

            assertEquals(listOf("start", "stop", "restart"), calls)
            assertTrue(host.capabilities.sessions)
            assertTrue(host.capabilities.events)
        }

    @Test
    fun `diagnostics maps every field and local status state`() =
        runTest {
            val diagnostics =
                LocalRuntimeDiagnostics(
                    status = LocalRuntimeStatus.Ready("1.2.3", 4097),
                    version = "1.2.3",
                    abi = "arm64-v8a",
                    port = 4097,
                    runtimeBytes = 12,
                    freeBytes = 34,
                    process = LocalRuntimeProcessMetrics(42, 43, 44, 2, 1, 45),
                    tools = listOf(LocalRuntimeToolCheck("git", "Git", true, "ok")),
                    logTail = "tail",
                    collectedAtMillis = 46,
                )
            val host = AndroidProotRuntimeHost(FakeTarget(), collector = { diagnostics })

            val mapped = host.diagnostics().getOrThrow()
            assertEquals(HostState.Connected("1.2.3"), mapped.state)
            assertEquals("1.2.3", mapped.version)
            assertEquals("arm64-v8a", mapped.abi)
            assertEquals(4097, mapped.port)
            assertEquals(12L, mapped.runtimeBytes)
            assertEquals(34L, mapped.freeBytes)
            assertEquals(42L, mapped.process?.pid)
            assertEquals(2, mapped.process?.restartCount)
            assertEquals(1, mapped.process?.lastExitCode)
            assertEquals(45L, mapped.process?.lastExitAtMillis)
            assertEquals("git", mapped.tools.single().id)
            assertEquals("tail", mapped.logTail)
            assertEquals(46, mapped.collectedAtMillis)
        }

    @Test
    fun `status mapping covers unavailable connecting disconnected connected and failed`() {
        assertEquals(HostState.Unavailable("Runtime is not installed"), LocalRuntimeStatus.NotInstalled.toHostState())
        assertEquals(HostState.Unavailable("Unsupported ABI: x86"), LocalRuntimeStatus.UnsupportedAbi("x86").toHostState())
        assertEquals(HostState.Connecting, LocalRuntimeStatus.Installing(null, "download").toHostState())
        assertEquals(HostState.Connecting, LocalRuntimeStatus.Updating("1", "2", null, "update").toHostState())
        assertEquals(HostState.Disconnected, LocalRuntimeStatus.Stopped("1", 4097).toHostState())
        assertEquals(HostState.Connected("1"), LocalRuntimeStatus.Ready("1", 4097).toHostState())
        assertEquals(HostState.Failed("crashed"), LocalRuntimeStatus.Broken("crashed").toHostState())
    }

    private class FakeTarget : RuntimeTarget {
        override val id = "local"
        override val displayName = "Local"
        override val kind = BackendKind.LOCAL
        override val type = RuntimeType.LOCAL
        override val state = MutableStateFlow<RuntimeState>(RuntimeState.Disconnected)

        override suspend fun connect() = Result.success(OpenCodeHealth(true, "1"))

        override fun disconnect() = Unit

        override suspend fun listWorkspaces() = emptyList<WorkspaceRef>()

        override suspend fun health() = OpenCodeHealth(true, "1")

        override suspend fun listSessions(directory: String?) = emptyList<OpenCodeSession>()

        override suspend fun createSession(
            title: String?,
            directory: String?,
        ) = OpenCodeSession("s", directory, title ?: "", time = OpenCodeTime(1))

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
