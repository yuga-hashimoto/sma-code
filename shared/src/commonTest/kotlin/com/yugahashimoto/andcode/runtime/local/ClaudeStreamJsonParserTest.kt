package com.yugahashimoto.andcode.runtime.local

import com.yugahashimoto.andcode.core.api.Clock
import com.yugahashimoto.andcode.core.api.IdGenerator
import com.yugahashimoto.andcode.core.api.OpenCodeEvent
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClaudeStreamJsonParserTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val clock =
        object : Clock {
            override fun nowEpochMillis() = 1_700_000_000_000L
        }
    private val ids =
        object : IdGenerator {
            override fun newId() = "generated-id"
        }

    private fun parser() = ClaudeStreamJsonParser("session-1", json, clock, ids)

    // ---- valid line types ----

    @Test
    fun `reads the session id and model and catalogue from the init line`() {
        val parsed =
            parser().parse(
                """{"type":"system","subtype":"init","session_id":"abc","model":"claude-sonnet-5","slash_commands":["/review","/ship"],"skills":["pdf"]}""",
            )
        assertEquals("abc", parsed.claudeSessionId)
        assertEquals("claude-sonnet-5", parsed.resolvedModel)
        assertEquals(listOf("/review", "/ship"), parsed.slashCommands)
        assertEquals(listOf("pdf"), parsed.skills)
    }

    @Test
    fun `turns assistant text into a message part`() {
        val parsed =
            parser().parse(
                """{"type":"assistant","message":{"id":"m1","model":"claude-opus-5","content":[{"type":"text","text":"hi"}]}}""",
            )
        assertEquals("claude-opus-5", parsed.resolvedModel)
        assertEquals(1, parsed.messages.size)
        assertEquals("assistant", parsed.messages[0].info.role)
        assertEquals("hi", parsed.messages[0].parts[0].text)
    }

    @Test
    fun `assistant message info carries the injected clock timestamp`() {
        val parsed =
            parser().parse(
                """{"type":"assistant","message":{"id":"m1","content":[{"type":"text","text":"hi"}]}}""",
            )
        assertEquals(1_700_000_000_000L, parsed.messages[0].info.time.created)
        assertEquals(1_700_000_000_000L, parsed.messages[0].info.time.updated)
    }

    @Test
    fun `reports tool results as assistant activity rather than a user turn`() {
        val parsed =
            parser().parse(
                """{"type":"user","message":{"id":"m2","content":[{"type":"tool_result","tool_use_id":"t1","content":"done"}]}}""",
            )
        assertEquals("assistant", parsed.messages.single().info.role)
        assertEquals("t1", parsed.messages.single().parts.single().callID)
    }

    @Test
    fun `takes the todo list from a TodoWrite call`() {
        val parsed =
            parser().parse(
                """{"type":"assistant","message":{"id":"m3","content":[{"type":"tool_use","id":"t2","name":"TodoWrite","input":{"todos":[{"content":"Write tests","status":"in_progress","priority":"high"},{"content":"Ship","status":"pending"}]}}]}}""",
            )
        val todos = requireNotNull(parsed.todos)
        assertEquals(listOf("Write tests", "Ship"), todos.map { it.content })
        assertEquals(listOf("in_progress", "pending"), todos.map { it.status })
        assertEquals("medium", todos[1].priority)
    }

    @Test
    fun `leaves the todo list untouched for other tools`() {
        val parsed =
            parser().parse(
                """{"type":"assistant","message":{"id":"m4","content":[{"type":"tool_use","id":"t3","name":"Read"}]}}""",
            )
        assertNull(parsed.todos)
    }

    @Test
    fun `streams partial text against the message being written`() {
        val parser = parser()
        parser.parse("""{"type":"assistant","message":{"id":"m5","content":[{"type":"text","text":""}]}}""")
        val parsed = parser.parse("""{"type":"stream_event","event":{"delta":{"type":"text_delta","text":"chunk"}}}""")
        val delta = parsed.events.single() as OpenCodeEvent.MessagePartDelta
        assertEquals("m5", delta.messageId)
        assertEquals("chunk", delta.delta)
        assertEquals("text", delta.field)
    }

    @Test
    fun `finishes the turn on a successful result`() {
        val parsed = parser().parse("""{"type":"result","subtype":"success","session_id":"abc"}""")
        assertTrue(parsed.turnFinished)
        assertNull(parsed.errorMessage)
        assertTrue(parsed.events.single() is OpenCodeEvent.SessionIdle)
    }

    @Test
    fun `successful result carrying response text idles without error`() {
        val parsed =
            parser().parse(
                """{"type":"result","subtype":"success","result":"Done","session_id":"abc"}""",
            )
        assertTrue(parsed.turnFinished)
        assertNull(parsed.errorMessage)
        assertTrue(parsed.events.single() is OpenCodeEvent.SessionIdle)
    }

    @Test
    fun `surfaces a failed result as an error and then idles`() {
        val parsed = parser().parse("""{"type":"result","subtype":"error_during_execution","result":"boom"}""")
        assertEquals("boom", parsed.errorMessage)
        assertTrue(parsed.events.first() is OpenCodeEvent.SessionError)
        assertTrue(parsed.events.last() is OpenCodeEvent.SessionIdle)
    }

    @Test
    fun `tool_use block produces a running tool part with callID equal to partId`() {
        val parsed =
            parser().parse(
                """{"type":"assistant","message":{"id":"m6","content":[{"type":"tool_use","id":"t6","name":"bash","input":{"cmd":"ls"}}]}}""",
            )
        val part = parsed.messages[0].parts[0]
        assertEquals("tool", part.type)
        assertEquals("bash", part.tool)
        assertEquals("t6", part.callID)
        assertEquals("t6", part.id)
    }

    // ---- malformed lines ----

    @Test
    fun `ignores a line that is not JSON`() {
        val parsed = parser().parse("not json at all")
        assertTrue(parsed.events.isEmpty())
        assertTrue(parsed.messages.isEmpty())
    }

    @Test
    fun `ignores a line that is a JSON array rather than an object`() {
        val parsed = parser().parse("""[1,2,3]""")
        assertTrue(parsed.events.isEmpty())
        assertTrue(parsed.messages.isEmpty())
    }

    // ---- partial lines ----

    @Test
    fun `assistant message with no content blocks produces no parts`() {
        val parsed = parser().parse("""{"type":"assistant","message":{"id":"m7","content":[]}}""")
        assertTrue(parsed.messages.isEmpty())
    }

    @Test
    fun `tool_use block with no name defaults to tool`() {
        val parsed =
            parser().parse(
                """{"type":"assistant","message":{"id":"m8","content":[{"type":"tool_use","id":"t8"}]}}""",
            )
        assertEquals("tool", parsed.messages[0].parts[0].tool)
    }

    @Test
    fun `stream_event without a delta produces no events`() {
        val parsed = parser().parse("""{"type":"stream_event","event":{"delta":null}}""")
        assertTrue(parsed.events.isEmpty())
    }

    @Test
    fun `result with unknown subtype remains an error and then idles`() {
        val parsed = parser().parse("""{"type":"result","subtype":"weird","session_id":"abc"}""")
        assertTrue(parsed.turnFinished)
        assertEquals("weird", parsed.errorMessage)
        assertTrue(parsed.events.first() is OpenCodeEvent.SessionError)
        assertTrue(parsed.events.last() is OpenCodeEvent.SessionIdle)
    }

    // ---- unknown line types ----

    @Test
    fun `unknown top-level type produces an empty parsed result`() {
        val parsed = parser().parse("""{"type":"something_else","data":{}}""")
        assertTrue(parsed.events.isEmpty())
        assertTrue(parsed.messages.isEmpty())
        assertNull(parsed.claudeSessionId)
    }
}
