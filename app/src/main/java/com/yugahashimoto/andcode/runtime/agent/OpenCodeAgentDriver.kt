package com.yugahashimoto.andcode.runtime.agent

import com.yugahashimoto.andcode.agent.AgentDescriptor
import com.yugahashimoto.andcode.agent.AgentDriver
import com.yugahashimoto.andcode.agent.AgentEvent
import com.yugahashimoto.andcode.agent.AgentHealth
import com.yugahashimoto.andcode.agent.AgentSession
import com.yugahashimoto.andcode.agent.BackendKind
import com.yugahashimoto.andcode.agent.CreateSessionRequest
import com.yugahashimoto.andcode.agent.toAgentHealth
import com.yugahashimoto.andcode.agent.toAgentSession
import com.yugahashimoto.andcode.runtime.OpenCodeBackend
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class OpenCodeAgentDriver(
    private val legacy: OpenCodeBackend,
) : AgentDriver {
    override val descriptor =
        AgentDescriptor(
            legacy.id,
            legacy.displayName,
            if (legacy.kind == com.yugahashimoto.andcode.runtime.BackendKind.LOCAL) BackendKind.LOCAL else BackendKind.REMOTE,
            (legacy as? com.yugahashimoto.andcode.runtime.RuntimeTarget)?.agent?.name,
        )
    override val capabilities = com.yugahashimoto.andcode.agent.AgentCapabilities()

    override suspend fun health(): AgentHealth = legacy.health().toAgentHealth()

    override suspend fun listSessions(workspaceId: String?): List<AgentSession> =
        legacy.listSessions(workspaceId).map { it.toAgentSession() }

    override suspend fun getSession(sessionId: String): AgentSession = legacy.session(sessionId).toAgentSession()

    override suspend fun createSession(request: CreateSessionRequest): AgentSession =
        legacy.createSession(request.title, request.workspaceId).toAgentSession()

    override fun events(): Flow<AgentEvent> = legacy.events().map(AgentEvent::Protocol)
}
