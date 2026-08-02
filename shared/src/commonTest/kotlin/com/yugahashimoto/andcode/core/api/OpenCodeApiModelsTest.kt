package com.yugahashimoto.andcode.core.api

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OpenCodeApiModelsTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `session preserves projectID and parentID serial names`() {
        val session =
            json.decodeFromString<OpenCodeSession>(
                """{"id":"s1","projectID":"p1","parentID":"p2","title":"T","time":{"created":5}}""",
            )
        assertEquals("s1", session.id)
        assertEquals("p1", session.projectId)
        assertEquals("p2", session.parentId)
        assertEquals(5L, session.time.created)
    }

    @Test
    fun `model reference preserves providerID and modelID serial names`() {
        val ref =
            json.decodeFromString<OpenCodeModelReference>(
                """{"providerID":"opencode","modelID":"deepseek-v4"}""",
            )
        assertEquals("opencode", ref.providerId)
        assertEquals("deepseek-v4", ref.modelId)
    }

    @Test
    fun `message text property concatenates only text parts`() {
        val message =
            OpenCodeMessage(
                info = OpenCodeMessageInfo(id = "m1", sessionId = "s1", role = "user"),
                parts =
                    listOf(
                        OpenCodePart(type = "text", text = "Hello "),
                        OpenCodePart(type = "tool", tool = "bash"),
                        OpenCodePart(type = "text", text = "world"),
                    ),
            )
        assertEquals("Hello world", message.text)
    }

    @Test
    fun `session tokens contextUsed sums input and cache read`() {
        val tokens =
            OpenCodeSessionTokens(input = 100, output = 50, cache = OpenCodeCacheTokens(read = 30, write = 10))
        assertEquals(130L, tokens.contextUsed)
    }

    @Test
    fun `file change displayPath falls back to path when file is null`() {
        val change = OpenCodeFileChange(path = "/repo/src/Main.kt")
        assertEquals("/repo/src/Main.kt", change.displayPath)
    }

    @Test
    fun `api exception carries status code and message`() {
        val error = OpenCodeApiException(404, "not found")
        assertEquals(404, error.statusCode)
        assertEquals("not found", error.message)
    }

    @Test
    fun `provider auth when condition evaluates eq and neq`() {
        val whenCond = ProviderAuthWhen(key = "region", op = "eq", value = "us")
        assertEquals(true, whenCond.matches(mapOf("region" to "us")))
        assertEquals(false, whenCond.matches(mapOf("region" to "jp")))
        val neq = ProviderAuthWhen(key = "region", op = "neq", value = "us")
        assertEquals(true, neq.matches(mapOf("region" to "jp")))
        assertEquals(false, neq.matches(mapOf("region" to "us")))
    }

    @Test
    fun `search match preserves line_number and absolute_offset serial names`() {
        val match =
            json.decodeFromString<OpenCodeSearchMatch>(
                """{"path":{"text":"/a.kt"},"lines":{"text":"val x"},"line_number":3,"absolute_offset":42}""",
            )
        assertEquals(3, match.lineNumber)
        assertEquals(42, match.absoluteOffset)
        assertEquals("/a.kt", match.path.text)
    }

    @Test
    fun `part state map round-trips through serialization`() {
        val part =
            OpenCodePart(
                id = "p1",
                sessionId = "s1",
                messageId = "m1",
                type = "tool",
                state = mapOf("status" to kotlinx.serialization.json.JsonPrimitive("running")),
            )
        val encoded = json.encodeToString(OpenCodePart.serializer(), part)
        val decoded = json.decodeFromString(OpenCodePart.serializer(), encoded)
        assertEquals("running", decoded.state?.get("status")?.let { (it as kotlinx.serialization.json.JsonPrimitive).content })
    }

    @Test
    fun `mcp auth start round-trips authorization url and oauth state`() {
        val start = McpAuthStart(authorizationUrl = "https://auth/x", oauthState = "st")
        val encoded = json.encodeToString(McpAuthStart.serializer(), start)
        val decoded = json.decodeFromString(McpAuthStart.serializer(), encoded)
        assertEquals("https://auth/x", decoded.authorizationUrl)
        assertEquals("st", decoded.oauthState)
    }

    @Test
    fun `nullable optional fields decode to their defaults when absent`() {
        val session = json.decodeFromString<OpenCodeSession>("""{"id":"s1"}""")
        assertEquals("", session.title)
        assertNull(session.parentId)
        assertEquals(0L, session.time.created)
    }
}
