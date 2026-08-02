package com.yugahashimoto.andcode.agent

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface RuntimeHost {
    val descriptor: AgentDescriptor
    val capabilities: AgentCapabilities
    val state: StateFlow<HostState>

    suspend fun health(): Result<RuntimeHealth>

    suspend fun start(): Result<HostState>

    suspend fun stop(): Result<HostState>

    suspend fun restart(): Result<HostState>

    suspend fun diagnostics(): Result<RuntimeDiagnostics>
}

interface AgentDriver {
    val descriptor: AgentDescriptor
    val capabilities: AgentCapabilities

    suspend fun health(): AgentHealth

    suspend fun listSessions(workspaceId: String? = null): List<AgentSession>

    suspend fun getSession(sessionId: String): AgentSession

    suspend fun createSession(request: CreateSessionRequest): AgentSession

    fun events(): Flow<AgentEvent>
}

interface AgentBackend {
    val descriptor: AgentDescriptor
    val capabilities: AgentCapabilities
    val host: RuntimeHost
    val driver: AgentDriver
    val workspaceAccess: WorkspaceAccess

    suspend fun health(): Result<RuntimeHealth>

    suspend fun listSessions(workspaceId: String? = null): List<AgentSession>

    suspend fun getSession(sessionId: String): AgentSession

    suspend fun createSession(request: CreateSessionRequest): AgentSession

    fun events(): Flow<AgentEvent>

    suspend fun listWorkspaces(): List<WorkspaceRef>

    suspend fun diagnostics(): Result<RuntimeDiagnostics>
}

interface WorkspaceAccess {
    suspend fun listWorkspaces(runtimeId: String): List<WorkspaceRef>

    suspend fun resolve(workspace: WorkspaceRef): WorkspaceRef
}
