package com.yugahashimoto.andcode.transport

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * Regression guard for the redaction convention the legacy Android `ConnectionProfile`
 * established: the string form of transport configuration must never carry raw credentials or
 * pins, so a stray `Log.d(config)` cannot leak them.
 */
class TransportConfigRedactionTest {
    @Test
    fun basicAuthToStringRedactsThePassword() {
        assertEquals(
            "Basic(username=alice, password=<redacted>)",
            AuthMaterial.Basic("alice", "hunter2").toString(),
        )
    }

    @Test
    fun bearerAuthToStringRedactsTheToken() {
        assertEquals("Bearer(token=<redacted>)", AuthMaterial.Bearer("tok-123").toString())
    }

    @Test
    fun apiKeyAuthToStringRedactsTheValueButKeepsTheHeaderName() {
        assertEquals(
            "ApiKey(value=<redacted>, headerName=X-API-Key)",
            AuthMaterial.ApiKey("ak-999").toString(),
        )
    }

    @Test
    fun transportConfigToStringRedactsAuthAndPin() {
        val config =
            TransportConfig(
                baseUrl = "http://192.168.1.20:4096/",
                auth = AuthMaterial.Basic("alice", "hunter2"),
                pinSha256 = "sha-pin-value",
            )

        assertEquals(
            "TransportConfig(" +
                "baseUrl=http://192.168.1.20:4096/, " +
                "auth=Basic(username=alice, password=<redacted>), " +
                "pinSha256=<redacted>, " +
                "timeouts=TimeoutPolicy(connectMillis=15000, readMillis=120000, writeMillis=30000), " +
                "retry=RetryPolicy(initialDelayMillis=500, maxDelayMillis=15000, maxAttempts=10), " +
                "apiVersion=ApiVersionPolicy(observedVersion=null, minimumCompatibleVersion=null), " +
                "redaction=RedactionPolicy(maxErrorSnippetChars=240))",
            config.toString(),
        )
        assertFalse("hunter2" in config.toString())
        assertFalse("sha-pin-value" in config.toString())
    }

    @Test
    fun transportConfigToStringRedactsEveryAuthVariantAndNullPin() {
        listOf(
            TransportConfig("https://example.test/", auth = AuthMaterial.Bearer("tok-123")),
            TransportConfig("https://example.test/", auth = AuthMaterial.ApiKey("ak-999")),
            TransportConfig("https://example.test/", auth = AuthMaterial.None, pinSha256 = null),
        ).forEach { config ->
            val text = config.toString()
            assertFalse("tok-123" in text)
            assertFalse("ak-999" in text)
            assertFalse("pinSha256=null" in text, "pin must stay redacted even when absent: $text")
        }
    }
}
