package com.yugahashimoto.andcode.runtime

import com.yugahashimoto.andcode.core.api.OpenCodeProject
import com.yugahashimoto.andcode.core.api.OpenCodeSession
import com.yugahashimoto.andcode.core.api.OpenCodeTime
import kotlin.test.Test
import kotlin.test.assertEquals

class WorkspaceDiscoveryTest {
    @Test
    fun `merges current sessions and project worktrees without global root or duplicates`() {
        val result =
            mergeWorkspaceRefs(
                currentDirectory = "/root",
                sessions =
                    listOf(
                        OpenCodeSession(id = "s1", title = "Root", directory = "/root", time = OpenCodeTime(created = 1)),
                        OpenCodeSession(id = "s2", title = "App", directory = "/workspace/app", time = OpenCodeTime(created = 2)),
                    ),
                projects =
                    listOf(
                        OpenCodeProject(id = "global", worktree = "/"),
                        OpenCodeProject(id = "demo", worktree = "/root/demo", name = "Demo project"),
                        OpenCodeProject(id = "duplicate", worktree = "/workspace/app"),
                    ),
            )

        assertEquals(
            listOf(
                WorkspaceRef("/root", "root", "/root"),
                WorkspaceRef("/workspace/app", "app", "/workspace/app"),
                WorkspaceRef("/root/demo", "Demo project", "/root/demo"),
            ),
            result,
        )
    }

    @Test
    fun `null current directory and empty inputs produce an empty list`() {
        assertEquals(emptyList(), mergeWorkspaceRefs(null, emptyList(), emptyList()))
    }

    @Test
    fun `global project with slash worktree is ignored`() {
        val result =
            mergeWorkspaceRefs(
                currentDirectory = null,
                sessions = emptyList(),
                projects = listOf(OpenCodeProject(id = "global", worktree = "/", name = "Global")),
            )

        assertEquals(emptyList(), result)
    }

    @Test
    fun `session directory name is preferred over session title for workspace name`() {
        val result =
            mergeWorkspaceRefs(
                currentDirectory = null,
                sessions =
                    listOf(
                        OpenCodeSession(
                            id = "s1",
                            title = "Custom Title",
                            directory = "/proj/src",
                            time = OpenCodeTime(created = 1),
                        ),
                    ),
                projects = emptyList(),
            )

        assertEquals(listOf(WorkspaceRef("/proj/src", "src", "/proj/src")), result)
    }
}
