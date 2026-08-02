package com.yugahashimoto.andcode.transport

import com.yugahashimoto.andcode.core.api.OpenCodeEvent
import com.yugahashimoto.andcode.core.api.SharedOpenCodeApi
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Every event fixture runs through the Ktor transport and the shared OpenCode parser. */
class SseEventFixtureTest {
    @Test
    fun permissionFixtureParsesThroughKtorPath() =
        runTest {
            val events = streamFixture(TransportFixtures.FIXTURE_SSE_PERMISSION_SSE)

            val permission = assertIs<OpenCodeEvent.PermissionAsked>(events.single()).request
            assertEquals("perm_1", permission.id)
            assertEquals("ses_1", permission.sessionId)
            assertEquals("bash", permission.permission)
            assertEquals(listOf("rm -rf build"), permission.patterns)
        }

    @Test
    fun questionFixtureCarriesGlobalEnvelopeDirectory() =
        runTest {
            val events = streamFixture(TransportFixtures.FIXTURE_SSE_QUESTION_SSE)

            val question = assertIs<OpenCodeEvent.QuestionAsked>(events.single()).request
            assertEquals("q_1", question.id)
            assertEquals("ses_1", question.sessionId)
            // Only /global/event carries the workspace, and answering needs it.
            assertEquals("/workspace/repo", question.directory)
            val prompt = question.questions.single()
            assertEquals("Pick a target", prompt.question)
            assertEquals(listOf("iOS", "Android"), prompt.options.map { it.label })
        }

    @Test
    fun toolFixtureParsesRunningAndCompletedPartStates() =
        runTest {
            val events = streamFixture(TransportFixtures.FIXTURE_SSE_TOOL_SSE)

            assertEquals(2, events.size)
            val running = assertIs<OpenCodeEvent.MessagePartUpdated>(events[0]).part
            assertEquals("tool", running.type)
            assertEquals("bash", running.tool)
            assertEquals("running", running.state?.getValue("status")?.jsonPrimitive?.content)
            val completed = assertIs<OpenCodeEvent.MessagePartUpdated>(events[1]).part
            assertEquals("completed", completed.state?.getValue("status")?.jsonPrimitive?.content)
        }

    @Test
    fun idleFixtureParses() =
        runTest {
            val events = streamFixture(TransportFixtures.FIXTURE_SSE_IDLE_SSE)
            assertEquals("ses_1", assertIs<OpenCodeEvent.SessionIdle>(events.single()).sessionId)
        }

    @Test
    fun errorFixtureDescribesNamedErrorObject() =
        runTest {
            val events = streamFixture(TransportFixtures.FIXTURE_SSE_ERROR_SSE)

            val error = assertIs<OpenCodeEvent.SessionError>(events.single())
            assertEquals("ses_1", error.sessionId)
            assertEquals("ProviderAuthError: provider key expired", error.message)
        }

    @Test
    fun abortFixtureDeliversFinalUpdateAndIdleWithoutReconnectArtifacts() =
        runTest {
            val events = streamFixture(TransportFixtures.FIXTURE_SSE_ABORT_SSE)

            assertEquals(2, events.size)
            val updated = assertIs<OpenCodeEvent.MessageUpdated>(events[0]).info
            assertEquals("msg_1", updated.id)
            assertEquals("assistant", updated.role)
            assertIs<OpenCodeEvent.SessionIdle>(events[1])
        }

    @Test
    fun unknownEventsArePreservedLosslessly() =
        runTest {
            val raw = "data: {\"type\":\"brand.new.event\",\"properties\":{\"x\":1}}\n\n"
            val events = streamFixture(raw)

            val unknown = assertIs<OpenCodeEvent.Unknown>(events.single())
            assertEquals("brand.new.event", unknown.type)
            assertTrue("brand.new.event" in unknown.rawJson)
        }

    private suspend fun streamFixture(body: String): List<OpenCodeEvent> {
        val engine =
            MockEngine {
                respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/event-stream"))
            }
        val transport =
            KtorOpenCodeTransport(
                engine,
                TransportConfig("https://example.test/", retry = RetryPolicy(maxAttempts = 1)),
                delayMillis = { kotlinx.coroutines.awaitCancellation() },
            )
        return SharedOpenCodeApi(transport).events().take(eventCount(body)).toList()
    }

    private fun eventCount(body: String): Int = "data:".toRegex().findAll(body).count()
}
