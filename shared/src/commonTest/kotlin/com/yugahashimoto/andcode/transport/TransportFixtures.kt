package com.yugahashimoto.andcode.transport

/**
 * Embedded copies of the fixture files under `shared/src/commonTest/resources/transport`.
 * Kotlin/Native test binaries cannot read classpath resources, so common tests use these
 * constants; the Android unit test `TransportFixtureResourcesTest` asserts the resource
 * files stay byte-identical to them.
 */
object TransportFixtures {
    const val FIXTURE_HEALTH_JSON = """{"healthy":true,"version":"1.17.20"}
"""

    const val FIXTURE_SESSIONS_JSON = """[{"id":"ses_1","title":"Migration","directory":"/repo","time":{"created":1751234567,"updated":1751234999}},{"id":"ses_2","title":"Review","directory":"/repo","time":{"created":1751235000,"updated":1751235100}}]
"""

    const val FIXTURE_SESSION_JSON = """{"id":"ses_1","title":"Migration","directory":"/repo","time":{"created":1751234567,"updated":1751234999}}
"""

    const val FIXTURE_SSE_PERMISSION_SSE = """data: {"type":"permission.asked","properties":{"id":"perm_1","sessionID":"ses_1","permission":"bash","patterns":["rm -rf build"],"metadata":{"command":"rm -rf build"}}}

"""

    const val FIXTURE_SSE_QUESTION_SSE = """data: {"directory":"/workspace/repo","payload":{"type":"question.asked","properties":{"id":"q_1","sessionID":"ses_1","questions":[{"question":"Pick a target","header":"Target","options":[{"label":"iOS","description":"Apple platforms"},{"label":"Android"}],"multiple":false,"custom":false}]}}}

"""

    const val FIXTURE_SSE_TOOL_SSE = """data: {"type":"message.part.updated","properties":{"part":{"id":"part_1","sessionID":"ses_1","messageID":"msg_1","type":"tool","tool":"bash","callID":"call_1","state":{"status":"running","title":"ls -la"}}}}

data: {"type":"message.part.updated","properties":{"part":{"id":"part_1","sessionID":"ses_1","messageID":"msg_1","type":"tool","tool":"bash","callID":"call_1","state":{"status":"completed","title":"ls -la","output":"src"}}}}

"""

    const val FIXTURE_SSE_IDLE_SSE = """data: {"type":"session.idle","properties":{"sessionID":"ses_1"}}

"""

    const val FIXTURE_SSE_ERROR_SSE = """data: {"type":"session.error","properties":{"sessionID":"ses_1","error":{"name":"ProviderAuthError","data":{"message":"provider key expired"}}}}

"""

    const val FIXTURE_SSE_ABORT_SSE = """data: {"type":"message.updated","properties":{"info":{"id":"msg_1","sessionID":"ses_1","role":"assistant"}}}

data: {"type":"session.idle","properties":{"sessionID":"ses_1"}}

"""

    const val FIXTURE_SSE_DISCONNECT_FIRST_SSE = """data: {"type":"server.connected","properties":{}}

"""

    const val FIXTURE_ERROR_400_JSON = """{"error":"invalid request","message":"directory is required"}
"""

    const val FIXTURE_ERROR_401_JSON = """{"error":"unauthorized","token":"fixture-secret-token"}
"""

    const val FIXTURE_ERROR_403_JSON = """{"error":"forbidden"}
"""

    const val FIXTURE_ERROR_404_JSON = """{"error":"not found","message":"no such session"}
"""

    const val FIXTURE_ERROR_409_JSON = """{"error":"conflict","message":"session already exists"}
"""

    const val FIXTURE_ERROR_429_JSON = """{"error":"rate limited"}
"""

    const val FIXTURE_ERROR_500_JSON = """{"error":"internal error","message":"boom"}
"""

    /** Deterministic generator matching `sse-high-volume.sse` (2,000 events on disk). */
    fun highVolumeSse(count: Int): String =
        buildString {
            repeat(count) { index ->
                append("data: {\"type\":\"session.idle\",\"properties\":{\"sessionID\":\"evt-")
                append(index)
                append("\"}}\n\n")
            }
        }

    val FIXTURE_NAMES: List<String> =
        listOf(
            "health.json",
            "sessions.json",
            "session.json",
            "sse-permission.sse",
            "sse-question.sse",
            "sse-tool.sse",
            "sse-idle.sse",
            "sse-error.sse",
            "sse-abort.sse",
            "sse-disconnect-first.sse",
            "error-400.json",
            "error-401.json",
            "error-403.json",
            "error-404.json",
            "error-409.json",
            "error-429.json",
            "error-500.json",
            "sse-high-volume.sse",
        )
}
