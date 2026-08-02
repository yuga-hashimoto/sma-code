package com.yugahashimoto.andcode.runtime.agent

import com.yugahashimoto.andcode.agent.AgentBackend
import com.yugahashimoto.andcode.agent.AgentDescriptor
import com.yugahashimoto.andcode.agent.AgentDriver
import com.yugahashimoto.andcode.agent.AgentEvent
import com.yugahashimoto.andcode.agent.AgentSession
import com.yugahashimoto.andcode.agent.CreateSessionRequest
import com.yugahashimoto.andcode.agent.RuntimeDiagnostics
import com.yugahashimoto.andcode.agent.RuntimeHealth
import com.yugahashimoto.andcode.agent.RuntimeHost
import com.yugahashimoto.andcode.agent.WorkspaceAccess
import com.yugahashimoto.andcode.agent.WorkspaceRef
import com.yugahashimoto.andcode.runtime.OpenCodeBackend
import kotlinx.coroutines.flow.Flow

class LegacyOpenCodeBackendAdapter(
    val legacyBackend: OpenCodeBackend,
    override val host: RuntimeHost,
    override val workspaceAccess: WorkspaceAccess,
    override val driver: AgentDriver = OpenCodeAgentDriver(legacyBackend),
) : AgentBackend {
    override val descriptor: AgentDescriptor = driver.descriptor
    override val capabilities = driver.capabilities

    override suspend fun health(): Result<RuntimeHealth> = host.health()

    override suspend fun listSessions(workspaceId: String?): List<AgentSession> = driver.listSessions(workspaceId)

    override suspend fun getSession(sessionId: String): AgentSession = driver.getSession(sessionId)

    override suspend fun createSession(request: CreateSessionRequest): AgentSession = driver.createSession(request)

    override fun events(): Flow<AgentEvent> = driver.events()

    override suspend fun listWorkspaces(): List<WorkspaceRef> = workspaceAccess.listWorkspaces(descriptor.id)

    override suspend fun diagnostics(): Result<RuntimeDiagnostics> = host.diagnostics()
}
