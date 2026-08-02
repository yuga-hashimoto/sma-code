package com.yugahashimoto.andcode.agent

import com.yugahashimoto.andcode.core.api.OpenCodeEvent

sealed interface AgentEvent {
    data class Protocol(val event: OpenCodeEvent) : AgentEvent
}
