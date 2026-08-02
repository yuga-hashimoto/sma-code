package com.yugahashimoto.andcode.core.api

import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpenCodeEventParserTest {
    private val parser = OpenCodeEventParser()

    // ---- valid payloads ----

    @Test
    fun `parses server connected event`() {
        val event = parser.parse("""{"type":"server.connected","properties":{}}""")
        assertIs<OpenCodeEvent.ServerConnected>(event)
    }

    @Test
    fun `parses streamed text part update`() {
        val event =
            parser.parse(
                """{"type":"message.part.updated","properties":{"part":{"id":"p1","sessionID":"s1","messageID":"m1","type":"text","text":"Hello"}}}""",
            ) as OpenCodeEvent.MessagePartUpdated
        assertEquals("s1", event.part.sessionId)
        assertEquals("Hello", event.part.text)
    }

    @Test
    fun `parses tool part update preserving state map`() {
        val event =
            parser.parse(
                """{"type":"message.part.updated","properties":{"part":{"id":"p1","sessionID":"s1","messageID":"m1","type":"tool","tool":"bash","callID":"call-1","state":{"status":"running","input":{"command":"ls -la"}}}}}""",
            ) as OpenCodeEvent.MessagePartUpdated
        assertEquals("tool", event.part.type)
        assertEquals("bash", event.part.tool)
        assertEquals("call-1", event.part.callID)
        assertEquals(JsonPrimitive("running"), event.part.state?.get("status"))
        val input = event.part.state?.get("input")
        assertEquals(JsonPrimitive("ls -la"), (input as? kotlinx.serialization.json.JsonObject)?.get("command"))
    }

    @Test
    fun `parses streamed text delta`() {
        val event =
            parser.parse(
                """{"type":"message.part.delta","properties":{"sessionID":"s1","messageID":"m1","partID":"p1","field":"text","delta":"Hello"}}""",
            ) as OpenCodeEvent.MessagePartDelta
        assertEquals("s1", event.sessionId)
        assertEquals("m1", event.messageId)
        assertEquals("p1", event.partId)
        assertEquals("text", event.field)
        assertEquals("Hello", event.delta)
    }

    @Test
    fun `parses permission request`() {
        val event =
            parser.parse(
                """{"type":"permission.asked","properties":{"id":"perm1","sessionID":"s1","permission":"bash","patterns":["git status"]}}""",
            ) as OpenCodeEvent.PermissionAsked
        assertEquals("perm1", event.request.id)
        assertEquals("bash", event.request.permission)
        assertEquals(listOf("git status"), event.request.patterns)
    }

    @Test
    fun `parses session idle event`() {
        val event = parser.parse("""{"type":"session.idle","properties":{"sessionID":"s1"}}""") as OpenCodeEvent.SessionIdle
        assertEquals("s1", event.sessionId)
    }

    @Test
    fun `parses message updated event`() {
        val event =
            parser.parse(
                """{"type":"message.updated","properties":{"sessionID":"s1","info":{"id":"m1","sessionID":"s1","role":"user","time":{"created":1}}}}""",
            ) as OpenCodeEvent.MessageUpdated
        assertEquals("m1", event.info.id)
        assertEquals("user", event.info.role)
    }

    @Test
    fun `parses permission replied event`() {
        val event =
            parser.parse(
                """{"type":"permission.replied","properties":{"sessionID":"s1","requestID":"perm1","reply":"once"}}""",
            ) as OpenCodeEvent.PermissionReplied
        assertEquals("s1", event.sessionId)
        assertEquals("perm1", event.requestId)
    }

    @Test
    fun `parses session status event`() {
        val event =
            parser.parse(
                """{"type":"session.status","properties":{"sessionID":"s1","status":{"type":"busy"}}}""",
            ) as OpenCodeEvent.SessionStatusChanged
        assertEquals("s1", event.sessionId)
        assertEquals("busy", event.status)
    }

    @Test
    fun `parses question asked with options carrying directory envelope`() {
        val event =
            parser.parse(
                """{"directory":"/workspace/repo","project":"global","payload":{"type":"question.asked","properties":{"id":"q-1","sessionID":"s1","questions":[{"question":"Pick a folder","header":"Folder","options":[{"label":"src","description":"Source code"},{"label":"docs"}],"placeholder":"Type a path","multiple":true}]}}}""",
            ) as OpenCodeEvent.QuestionAsked
        assertEquals("q-1", event.request.id)
        assertEquals("s1", event.request.sessionId)
        assertEquals("/workspace/repo", event.request.directory)
        val prompt = event.request.questions.single()
        assertEquals("Pick a folder", prompt.question)
        assertEquals("Folder", prompt.header)
        assertEquals("Type a path", prompt.placeholder)
        assertTrue(prompt.multiple)
        assertEquals(listOf("src", "docs"), prompt.options.map { it.label })
        assertEquals("Source code", prompt.options.first().description)
    }

    @Test
    fun `question prompts default to single choice and a typed answer`() {
        val event =
            parser.parse(
                """{"type":"question.asked","properties":{"id":"q-4","sessionID":"s1","questions":[{"question":"Run it?","options":[{"label":"Yes"}]},{"question":"Which one?","options":[{"label":"A"}],"custom":false}]}}""",
            ) as OpenCodeEvent.QuestionAsked
        val prompts = event.request.questions
        assertTrue(!prompts.first().multiple)
        assertTrue(prompts.first().custom)
        assertTrue(!prompts.last().custom)
        assertNull(event.request.directory)
    }

    @Test
    fun `parses question asked with primitive string prompts`() {
        val event =
            parser.parse(
                """{"type":"question.asked","properties":{"id":"q-2","sessionID":"s1","questions":["Continue?"]}}""",
            ) as OpenCodeEvent.QuestionAsked
        assertEquals("Continue?", event.request.questions.single().question)
        assertTrue(event.request.questions.single().options.isEmpty())
        assertTrue(!event.request.questions.single().multiple)
    }

    @Test
    fun `unwraps the global event stream envelope`() {
        val event =
            parser.parse(
                """{"directory":"/workspace/project","project":"prj","payload":{"id":"evt_1","type":"message.part.delta","properties":{"sessionID":"s1","messageID":"m1","partID":"p1","field":"text","delta":"Hi"}}}""",
            ) as OpenCodeEvent.MessagePartDelta
        assertEquals("s1", event.sessionId)
        assertEquals("Hi", event.delta)
    }

    @Test
    fun `unwraps a permission request from the global event stream`() {
        val event =
            parser.parse(
                """{"directory":"/workspace/project","payload":{"id":"evt_2","type":"permission.asked","properties":{"id":"perm1","sessionID":"s1","permission":"bash","patterns":["git status"],"metadata":{}}}}""",
            ) as OpenCodeEvent.PermissionAsked
        assertEquals("perm1", event.request.id)
        assertEquals("s1", event.request.sessionId)
    }

    @Test
    fun `session error reports the readable message instead of raw json`() {
        val event =
            parser.parse(
                """{"type":"session.error","properties":{"sessionID":"s1","error":{"name":"ProviderAuthError","data":{"message":"missing api key"}}}}""",
            ) as OpenCodeEvent.SessionError
        assertEquals("s1", event.sessionId)
        assertEquals("ProviderAuthError: missing api key", event.message)
    }

    // ---- malformed payloads ----

    @Test
    fun `not-json input becomes unknown with type invalid`() {
        val event = parser.parse("not json at all")
        assertIs<OpenCodeEvent.Unknown>(event)
        assertEquals("invalid", event.type)
    }

    @Test
    fun `missing type field becomes unknown with type missing-type`() {
        val event = parser.parse("""{"properties":{"value":1}}""")
        assertIs<OpenCodeEvent.Unknown>(event)
        assertEquals("missing-type", event.type)
    }

    // ---- partial payloads ----

    @Test
    fun `malformed question event becomes unknown instead of throwing`() {
        val event = parser.parse("""{"type":"question.asked","properties":{}}""")
        assertIs<OpenCodeEvent.Unknown>(event)
        assertEquals("question.asked", event.type)
    }

    @Test
    fun `question event with no valid nested prompts becomes unknown`() {
        val event =
            parser.parse(
                """{"type":"question.asked","properties":{"id":"q-3","sessionID":"s1","questions":[{},{"options":[{"description":"Missing label"}]},42]}}""",
            )
        assertIs<OpenCodeEvent.Unknown>(event)
        assertEquals("question.asked", event.type)
    }

    @Test
    fun `session error with null sessionID does not crash`() {
        val event = parser.parse("""{"type":"session.error","properties":{}}""") as OpenCodeEvent.SessionError
        assertNull(event.sessionId)
        assertNull(event.message)
    }

    // ---- unknown payloads ----

    @Test
    fun `keeps unknown event without crashing`() {
        val event = parser.parse("""{"type":"future.event","properties":{"value":1}}""")
        assertIs<OpenCodeEvent.Unknown>(event)
        assertEquals("future.event", event.type)
    }

    @Test
    fun `unknown event preserves the raw json`() {
        val raw = """{"type":"unknown.event","properties":{"x":1}}"""
        val event = parser.parse(raw) as OpenCodeEvent.Unknown
        assertEquals("unknown.event", event.type)
        assertEquals(raw, event.rawJson)
    }
}
