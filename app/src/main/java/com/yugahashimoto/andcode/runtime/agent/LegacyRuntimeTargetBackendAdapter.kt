package com.yugahashimoto.andcode.runtime.agent

import com.yugahashimoto.andcode.agent.AgentBackend
import com.yugahashimoto.andcode.agent.AgentDriver
import com.yugahashimoto.andcode.agent.RuntimeHost
import com.yugahashimoto.andcode.agent.WorkspaceAccess
import com.yugahashimoto.andcode.runtime.RuntimeTarget

class LegacyRuntimeTargetBackendAdapter(
    private val target: RuntimeTarget,
    override val host: RuntimeHost = LegacyRuntimeTargetHostAdapter(target),
    override val workspaceAccess: WorkspaceAccess = LegacyWorkspaceAccessAdapter(target),
) : AgentBackend {
    override val driver: AgentDriver = OpenCodeAgentDriver(target)
    override val descriptor = driver.descriptor
    override val capabilities = host.capabilities

    override suspend fun health() = host.health()

    override suspend fun listSessions(workspaceId: String?) = driver.listSessions(workspaceId)

    override suspend fun getSession(sessionId: String) = driver.getSession(sessionId)

    override suspend fun createSession(request: com.yugahashimoto.andcode.agent.CreateSessionRequest) = driver.createSession(request)

    override fun events() = driver.events()

    override suspend fun listWorkspaces() = workspaceAccess.listWorkspaces(target.id)

    override suspend fun diagnostics() = host.diagnostics()
}
