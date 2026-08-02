package com.yugahashimoto.andcode.agent

import com.yugahashimoto.andcode.core.api.OpenCodeEvent
import com.yugahashimoto.andcode.core.api.OpenCodeHealth
import com.yugahashimoto.andcode.core.api.OpenCodeSession
import com.yugahashimoto.andcode.core.api.OpenCodeTime
import com.yugahashimoto.andcode.runtime.RuntimeCapabilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AgentContractMappingTest {
    @Test
    fun `health and session mappings preserve every vertical slice field`() {
        assertEquals(AgentHealth(true, "1.2.3"), OpenCodeHealth(true, "1.2.3").toAgentHealth())
        val session =
            OpenCodeSession(
                id = "s1",
                directory = "/workspace/project",
                title = "Build",
                parentId = "parent",
                time = OpenCodeTime(created = 10, updated = 20),
            ).toAgentSession()
        assertEquals(AgentSession("s1", "/workspace/project", "Build", "parent", 10, 20), session)
    }

    @Test
    fun `capability mapping preserves legacy flags and keeps prompt unavailable`() {
        val capabilities =
            RuntimeCapabilities(
                permissions = true,
                questions = true,
                toolEvents = true,
                providerModelList = true,
                resume = true,
                forcesQueue = true,
            ).toAgentCapabilities()
        assertTrue(capabilities.permissions)
        assertTrue(capabilities.questions)
        assertTrue(capabilities.toolEvents)
        assertTrue(capabilities.providerModelList)
        assertTrue(capabilities.resume)
        assertTrue(capabilities.forcesQueue)
        assertFalse(capabilities.prompt)
    }

    @Test
    fun `protocol event is lossless and ordered by collection`() {
        val events =
            listOf(
                AgentEvent.Protocol(OpenCodeEvent.ServerConnected),
                AgentEvent.Protocol(OpenCodeEvent.Unknown("future", "{}")),
            )
        assertEquals(OpenCodeEvent.ServerConnected, (events[0] as AgentEvent.Protocol).event)
        assertEquals(OpenCodeEvent.Unknown("future", "{}"), (events[1] as AgentEvent.Protocol).event)
    }

    @Test
    fun `workspace locations remain typed and opaque`() {
        val locations: List<WorkspaceLocation> =
            listOf(
                WorkspaceLocation.Remote("r"),
                WorkspaceLocation.AndroidAppStorage("app"),
                WorkspaceLocation.AndroidSafDocument("doc"),
                WorkspaceLocation.AndroidProot("/workspace"),
                WorkspaceLocation.IosApplicationSupport("ios"),
                WorkspaceLocation.IosSecurityScopedBookmark("bookmark"),
                WorkspaceLocation.VmGuest("vm", "/guest"),
            )
        assertEquals(7, locations.size)
        assertEquals(
            WorkspaceRef("w", "r1", "Workspace", WorkspaceLocation.Remote("r")),
            WorkspaceRef("w", "r1", "Workspace", locations[0]),
        )
    }
}
