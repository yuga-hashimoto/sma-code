package com.yugahashimoto.andcode.agent

import com.yugahashimoto.andcode.core.api.OpenCodeHealth
import com.yugahashimoto.andcode.core.api.OpenCodeSession

data class AgentSession(
    val id: String,
    val workspaceId: String?,
    val title: String,
    val parentId: String? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long? = null,
)

data class CreateSessionRequest(
    val title: String? = null,
    val workspaceId: String? = null,
)

fun OpenCodeHealth.toAgentHealth(): AgentHealth = AgentHealth(healthy, version)

fun OpenCodeSession.toAgentSession(): AgentSession =
    AgentSession(
        id = id,
        workspaceId = directory,
        title = title,
        parentId = parentId,
        createdAtMillis = time.created,
        updatedAtMillis = time.updated,
    )
