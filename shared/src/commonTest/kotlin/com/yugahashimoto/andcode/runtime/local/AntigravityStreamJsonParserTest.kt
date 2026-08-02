package com.yugahashimoto.andcode.runtime.local

import com.yugahashimoto.andcode.core.api.Clock
import com.yugahashimoto.andcode.core.api.IdGenerator
import com.yugahashimoto.andcode.core.api.OpenCodeEvent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AntigravityStreamJsonParserTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val clock =
        object : Clock {
            override fun nowEpochMillis() = 1_700_000_000_000L
        }
    private val ids =
        object : IdGenerator {
            override fun newId() = "generated-id"
        }

    private fun parser() = AntigravityStreamJsonParser("session-1", json, clock, ids)

    @Test
    fun `reads the conversation id from init and a model only when one was requested`() {
        val parsed =
            parser().parse(
                """{"event":"init","conversation_id":"68c58873-b6c1-4191-be74-2f31f198a604","init":{"cwd":"/tmp/agy-lab","tools":["list_dir"],"permission_mode":"request-review"}}""",
            )
        assertEquals("68c58873-b6c1-4191-be74-2f31f198a604", parsed.conversationId)
        assertNull(parsed.resolvedModel)

        val withModel =
            parser().parse(
                """{"event":"init","conversation_id":"c1","init":{"cwd":"/w","tools":[],"permission_mode":"always-proceed","model":"gemini-3.6-flash-low"}}""",
            )
        assertEquals("gemini-3.6-flash-low", withModel.resolvedModel)
    }

    @Test
    fun `streams an agent_response delta as a text part delta`() {
        val parser = parser()
        parser.parse("""{"event":"init","conversation_id":"c1","init":{"cwd":"/w","tools":[],"permission_mode":"always-proceed"}}""")
        val parsed =
            parser.parse(
                """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":2,"state":"ACTIVE","step_type":"agent_response","text_delta":"4"}}""",
            )
        val delta = parsed.events.single() as OpenCodeEvent.MessagePartDelta
        assertEquals("4", delta.delta)
        assertEquals("text", delta.field)
        assertTrue(delta.partId.endsWith("-text"))
    }

    @Test
    fun `accumulates the DONE delta so the final text equals the result response`() {
        val parser = parser()
        parser.parse(
            """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":2,"state":"ACTIVE","step_type":"agent_response","text_delta":"4"}}""",
        )
        parser.parse(
            """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":2,"state":"DONE","step_type":"agent_response","text_delta":"\n","duration_seconds":3.3,"usage":{"thinking_tokens":296}}}""",
        )
        val parsed =
            parser.parse(
                """{"event":"result","result":{"conversation_id":"c1","status":"SUCCESS","response":"4\n","duration_seconds":5.5,"num_turns":1,"usage":{}}}""",
            )
        assertTrue(parsed.turnFinished)
        assertEquals("4\n", parsed.finalText)
        assertEquals("4\n", parsed.messages.single().parts.single { it.type == "text" }.text)
        assertTrue(parsed.messages.single().parts.none { it.type == "reasoning" })
    }

    @Test
    fun `turns a tool step into a running then completed tool part with a stable id`() {
        val parser = parser()
        val active =
            parser.parse(
                """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":3,"state":"ACTIVE","step_type":"tool","tool_name":"list_dir","tool_info":{"name":"list_dir","parameters":{"DirectoryPath":"/root"}}}}""",
            )
        val running = active.events.single() as OpenCodeEvent.MessagePartUpdated
        assertEquals("tool", running.part.type)
        assertEquals("list_dir", running.part.tool)
        assertEquals(JsonPrimitive("running"), running.part.state?.get("status"))
        assertEquals(
            JsonPrimitive("/root"),
            (running.part.state?.get("input") as? kotlinx.serialization.json.JsonObject)?.get("DirectoryPath"),
        )
        val done =
            parser.parse(
                """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":3,"state":"DONE","step_type":"tool","tool_name":"list_dir","duration_seconds":0.05,"tool_info":{"name":"list_dir","parameters":{"DirectoryPath":"/root"},"output":"a\nb"}}}""",
            )
        val completed = done.events.single() as OpenCodeEvent.MessagePartUpdated
        assertEquals(running.part.id, completed.part.id)
        assertEquals(JsonPrimitive("completed"), completed.part.state?.get("status"))
        assertEquals(JsonPrimitive("a\nb"), completed.part.state?.get("output"))
    }

    @Test
    fun `marks a failed tool step as an error part`() {
        val parsed =
            parser().parse(
                """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":3,"state":"DONE","step_type":"tool","tool_name":"run_command","tool_info":{"name":"run_command","parameters":{},"error":{"type":"command_failed","message":"exit 1"}}}}""",
            )
        val part = (parsed.events.single() as OpenCodeEvent.MessagePartUpdated).part
        assertEquals(JsonPrimitive("error"), part.state?.get("status"))
        assertEquals(JsonPrimitive("exit 1"), part.state?.get("error"))
    }

    @Test
    fun `builds one assistant message whose parts share the streamed message id`() {
        val parser = parser()
        parser.parse("""{"event":"init","conversation_id":"c1","init":{"cwd":"/w","tools":[],"permission_mode":"always-proceed"}}""")
        val delta =
            parser.parse(
                """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":2,"state":"ACTIVE","step_type":"agent_response","text_delta":"hello"}}""",
            )
        parser.parse(
            """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":3,"state":"DONE","step_type":"tool","tool_name":"list_dir","tool_info":{"name":"list_dir","parameters":{},"output":"x"}}}""",
        )
        val result =
            parser.parse(
                """{"event":"result","result":{"conversation_id":"c1","status":"SUCCESS","response":"hello","duration_seconds":1,"num_turns":1,"usage":{}}}""",
            )
        val message = result.messages.single()
        assertEquals((delta.events.single() as OpenCodeEvent.MessagePartDelta).messageId, message.info.id)
        assertEquals(listOf("text", "tool"), message.parts.map { it.type })
        assertEquals("hello", message.text)
        assertTrue(result.events.last() is OpenCodeEvent.SessionIdle)
    }

    @Test
    fun `prefers the clean result response over the garbled accumulated deltas`() {
        val parser = parser()
        parser.parse(
            """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":2,"state":"ACTIVE","step_type":"agent_response","text_delta":"新規サービスの創"}}""",
        )
        parser.parse(
            """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":2,"state":"ACTIVE","step_type":"agent_response","text_delta":"が進む"}}""",
        )
        val parsed =
            parser.parse(
                """{"event":"result","result":{"conversation_id":"c1","status":"SUCCESS","response":"新規サービスの創出が進む","duration_seconds":1,"num_turns":1,"usage":{}}}""",
            )
        assertEquals("新規サービスの創出が進む", parsed.finalText)
        assertEquals("新規サービスの創出が進む", parsed.messages.single().text)
        assertTrue(parsed.messages.single().text.none { it == '\uFFFD' })
    }

    @Test
    fun `surfaces a failed result as an error and then idles without a message`() {
        val parsed =
            parser().parse(
                """{"event":"result","result":{"conversation_id":"","status":"ERROR","response":"","error":"Error: empty prompt. Usage: agy --print \"your prompt here\"","duration_seconds":0,"num_turns":0,"usage":{}}}""",
            )
        assertEquals("Error: empty prompt. Usage: agy --print \"your prompt here\"", parsed.errorMessage)
        assertTrue(parsed.turnFinished)
        assertTrue(parsed.events.first() is OpenCodeEvent.SessionError)
        assertTrue(parsed.events.last() is OpenCodeEvent.SessionIdle)
        assertTrue(parsed.messages.isEmpty())
    }

    @Test
    fun `assistant message on success carries the injected clock timestamp`() {
        val parsed =
            parser().parse(
                """{"event":"result","result":{"conversation_id":"c1","status":"SUCCESS","response":"hi","duration_seconds":1,"num_turns":1,"usage":{}}}""",
            )
        assertEquals(1_700_000_000_000L, parsed.messages.single().info.time.created)
    }

    @Test
    fun `ignores a line that is not JSON`() {
        val parsed = parser().parse("not json at all")
        assertTrue(parsed.events.isEmpty())
        assertTrue(parsed.messages.isEmpty())
    }

    @Test
    fun `ignores checkpoint and unknown and user_input steps`() {
        val parser = parser()
        assertTrue(
            parser.parse(
                """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":0,"state":"DONE","step_type":"user_input"}}""",
            ).events.isEmpty(),
        )
        assertTrue(
            parser.parse(
                """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":1,"state":"DONE","step_type":"unknown","duration_seconds":0.0003}}""",
            ).events.isEmpty(),
        )
        assertTrue(
            parser.parse(
                """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":4,"state":"DONE","step_type":"checkpoint","duration_seconds":2.1,"usage":{}}}""",
            ).events.isEmpty(),
        )
    }

    @Test
    fun `unknown top-level event produces an empty parsed result carrying the conversation id`() {
        val parser = parser()
        parser.parse("""{"event":"init","conversation_id":"c9","init":{"cwd":"/w","tools":[],"permission_mode":"always-proceed"}}""")
        val parsed = parser.parse("""{"event":"something_else","data":{}}""")
        assertEquals("c9", parsed.conversationId)
        assertTrue(parsed.events.isEmpty())
    }

    @Test
    fun `step_update with missing step_update object produces no events`() {
        assertTrue(parser().parse("""{"event":"step_update"}""").events.isEmpty())
    }

    @Test
    fun `result with missing result object finishes without a message`() {
        val parsed = parser().parse("""{"event":"result"}""")
        assertTrue(parsed.turnFinished)
        assertTrue(parsed.messages.isEmpty())
    }

    @Test
    fun `agent_response step with empty text_delta produces no events`() {
        val parser = parser()
        parser.parse("""{"event":"init","conversation_id":"c1","init":{"cwd":"/w","tools":[],"permission_mode":"always-proceed"}}""")
        assertTrue(
            parser.parse(
                """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":2,"state":"ACTIVE","step_type":"agent_response"}}""",
            ).events.isEmpty(),
        )
    }
}
