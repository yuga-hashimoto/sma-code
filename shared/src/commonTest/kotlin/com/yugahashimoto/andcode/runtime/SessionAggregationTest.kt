package com.yugahashimoto.andcode.runtime

import com.yugahashimoto.andcode.core.api.OpenCodeSession
import com.yugahashimoto.andcode.core.api.OpenCodeTime
import kotlin.test.Test
import kotlin.test.assertEquals

class SessionAggregationTest {
    @Test
    fun `merges directory scoped sessions by id and newest update first`() {
        val root =
            OpenCodeSession(
                id = "root",
                title = "Root",
                directory = "/root",
                time = OpenCodeTime(created = 10, updated = 15),
            )
        val demoOld =
            OpenCodeSession(
                id = "demo",
                title = "Demo old",
                directory = "/root/demo",
                time = OpenCodeTime(created = 20, updated = 21),
            )
        val demoNew = demoOld.copy(title = "Demo new", time = OpenCodeTime(created = 20, updated = 30))

        val result = mergeSessionLists(listOf(listOf(root, demoOld), listOf(demoNew)))

        assertEquals(listOf("demo", "root"), result.map { it.id })
        assertEquals("Demo new", result.first().title)
    }

    @Test
    fun `empty session lists produce an empty result`() {
        assertEquals(emptyList(), mergeSessionLists(emptyList()))
    }

    @Test
    fun `session with no updated time sorts by created time`() {
        val a = OpenCodeSession(id = "a", time = OpenCodeTime(created = 5))
        val b = OpenCodeSession(id = "b", time = OpenCodeTime(created = 10))
        val result = mergeSessionLists(listOf(listOf(a, b)))
        assertEquals(listOf("b", "a"), result.map { it.id })
    }

    @Test
    fun `later list entry wins on equal timestamps`() {
        val first = OpenCodeSession(id = "x", title = "First", time = OpenCodeTime(created = 1, updated = 5))
        val second = OpenCodeSession(id = "x", title = "Second", time = OpenCodeTime(created = 1, updated = 5))

        val result = mergeSessionLists(listOf(listOf(first), listOf(second)))

        assertEquals("Second", result.single().title)
    }
}
