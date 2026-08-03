package com.yugahashimoto.andcode.transport

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * The plan's fixture files live under `shared/src/commonTest/resources/transport`. Common tests
 * consume the embedded [TransportFixtures] constants (Kotlin/Native cannot read classpath
 * resources), so this JVM-side test pins the files to the constants byte for byte.
 */
class TransportFixtureResourcesTest {
    @Test
    fun everyFixtureResourceExists() {
        TransportFixtures.FIXTURE_NAMES.forEach { name ->
            assertNotNull(
                javaClass.classLoader.getResource("transport/$name"),
                "missing fixture resource transport/$name",
            )
        }
    }

    @Test
    fun fixtureResourcesMatchEmbeddedConstants() {
        embeddedConstants().forEach { (name, expected) ->
            val stream = javaClass.classLoader.getResourceAsStream("transport/$name")
            assertNotNull(stream, "missing fixture resource transport/$name")
            assertEquals(expected, stream.readBytes().decodeToString(), "fixture drift in transport/$name")
        }
        assertEquals(
            TransportFixtures.highVolumeSse(2000),
            javaClass.classLoader.getResourceAsStream("transport/sse-high-volume.sse")!!.readBytes().decodeToString(),
            "fixture drift in transport/sse-high-volume.sse",
        )
    }

    private fun embeddedConstants(): Map<String, String> =
        mapOf(
            "health.json" to TransportFixtures.FIXTURE_HEALTH_JSON,
            "sessions.json" to TransportFixtures.FIXTURE_SESSIONS_JSON,
            "session.json" to TransportFixtures.FIXTURE_SESSION_JSON,
            "sse-permission.sse" to TransportFixtures.FIXTURE_SSE_PERMISSION_SSE,
            "sse-question.sse" to TransportFixtures.FIXTURE_SSE_QUESTION_SSE,
            "sse-tool.sse" to TransportFixtures.FIXTURE_SSE_TOOL_SSE,
            "sse-idle.sse" to TransportFixtures.FIXTURE_SSE_IDLE_SSE,
            "sse-error.sse" to TransportFixtures.FIXTURE_SSE_ERROR_SSE,
            "sse-abort.sse" to TransportFixtures.FIXTURE_SSE_ABORT_SSE,
            "sse-disconnect-first.sse" to TransportFixtures.FIXTURE_SSE_DISCONNECT_FIRST_SSE,
            "error-400.json" to TransportFixtures.FIXTURE_ERROR_400_JSON,
            "error-401.json" to TransportFixtures.FIXTURE_ERROR_401_JSON,
            "error-403.json" to TransportFixtures.FIXTURE_ERROR_403_JSON,
            "error-404.json" to TransportFixtures.FIXTURE_ERROR_404_JSON,
            "error-409.json" to TransportFixtures.FIXTURE_ERROR_409_JSON,
            "error-429.json" to TransportFixtures.FIXTURE_ERROR_429_JSON,
            "error-500.json" to TransportFixtures.FIXTURE_ERROR_500_JSON,
        )
}
