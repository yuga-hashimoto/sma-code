package com.yugahashimoto.andcode.runtime.agent

import com.yugahashimoto.andcode.agent.WorkspaceAccess
import com.yugahashimoto.andcode.agent.WorkspaceLocation
import com.yugahashimoto.andcode.agent.WorkspaceRef
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.RuntimeType

class LegacyWorkspaceAccessAdapter(
    private val target: RuntimeTarget,
) : WorkspaceAccess {
    override suspend fun listWorkspaces(runtimeId: String): List<WorkspaceRef> {
        require(runtimeId == target.id) { "Workspace belongs to another runtime: $runtimeId" }
        return target.listWorkspaces().map(::mapWorkspace)
    }

    override suspend fun resolve(workspace: WorkspaceRef): WorkspaceRef {
        require(workspace.runtimeId == target.id) { "Workspace belongs to another runtime: ${workspace.runtimeId}" }
        return workspace
    }

    private fun mapWorkspace(workspace: com.yugahashimoto.andcode.runtime.WorkspaceRef): WorkspaceRef =
        WorkspaceRef(workspace.id, target.id, workspace.name, location(workspace.path))

    private fun location(path: String): WorkspaceLocation =
        if (target.type == RuntimeType.REMOTE) WorkspaceLocation.Remote(path) else WorkspaceLocation.AndroidProot(path)
}
