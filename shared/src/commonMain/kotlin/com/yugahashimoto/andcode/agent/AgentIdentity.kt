package com.yugahashimoto.andcode.agent

import com.yugahashimoto.andcode.runtime.RuntimeCapabilities

enum class BackendKind { LOCAL, REMOTE }

data class AgentDescriptor(
    val id: String,
    val displayName: String,
    val kind: BackendKind,
    val agentId: String? = null,
)

data class AgentCapabilities(
    val sessions: Boolean = true,
    val events: Boolean = true,
    val workspaces: Boolean = true,
    val diagnostics: Boolean = false,
    val prompt: Boolean = false,
    val permissions: Boolean = false,
    val questions: Boolean = false,
    val providerModelList: Boolean = false,
    val toolEvents: Boolean = false,
    val resume: Boolean = false,
    val forcesQueue: Boolean = false,
)

fun RuntimeCapabilities.toAgentCapabilities(): AgentCapabilities =
    AgentCapabilities(
        permissions = permissions,
        questions = questions,
        providerModelList = providerModelList,
        toolEvents = toolEvents,
        resume = resume,
        forcesQueue = forcesQueue,
    )
