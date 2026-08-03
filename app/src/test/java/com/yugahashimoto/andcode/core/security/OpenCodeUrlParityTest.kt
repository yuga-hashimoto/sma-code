package com.yugahashimoto.andcode.core.security

import com.yugahashimoto.andcode.transport.TransportUrl
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * The shared Ktor transport must normalize endpoints with exactly the legacy [OpenCodeUrl]
 * semantics: same accept/reject decision and same normalized URL for every realistic profile
 * input, including missing schemes, trusted IPv4/IPv6 LAN classes and public cleartext.
 */
@RunWith(Parameterized::class)
class OpenCodeUrlParityTest(
    private val input: String,
) {
    @Test
    fun sharedNormalizerMatchesLegacyOpenCodeUrl() {
        val legacy = OpenCodeUrl.normalize(input)
        val shared = TransportUrl.normalize(input)

        assertEquals("accept/reject mismatch for <$input>", legacy.isSuccess, shared.isSuccess)
        if (legacy.isSuccess) {
            assertEquals("normalized mismatch for <$input>", legacy.getOrThrow().toString(), shared.getOrThrow())
        }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun corpus(): List<Array<String>> =
            listOf(
                "192.168.1.20:4096",
                "10.0.0.5",
                "opencode.local:4096",
                "[fd00::1]:4096",
                "example.com",
                "https://example.com/opencode",
                "https://example.com/opencode/",
                "https://example.com",
                "HTTPS://EXAMPLE.COM/Path",
                "https://example.com:443/x",
                "https://example.com:8443/api",
                "http://example.com",
                "http://127.0.0.1:4096",
                "http://127.0.0.1:80",
                "http://localhost:4096",
                "http://opencode.local:4096",
                "http://[fd00::1]:4096",
                "http://[::1]:4096",
                "http://100.64.0.10:4096",
                "http://100.127.0.1:4096",
                "http://100.128.0.1:4096",
                "http://172.16.0.1:4096",
                "http://172.31.255.255",
                "http://172.15.0.1",
                "http://172.32.0.1",
                "http://169.254.1.1",
                "http://192.168.0.1",
                "http://192.168.1.10.attacker.example:4096",
                "http://10.0.0.1.example.com",
                "http://fcbarcelona.com:4096",
                "http://fdupdates.example.com:4096",
                "http://user@192.168.1.20:4096",
                "http://192.168.1.20:99999",
                "http://192.168.1.20:abc",
                "ftp://example.com",
                "http://",
                "http:///path",
                "",
                "   ",
            ).map { arrayOf(it) }
    }
}
