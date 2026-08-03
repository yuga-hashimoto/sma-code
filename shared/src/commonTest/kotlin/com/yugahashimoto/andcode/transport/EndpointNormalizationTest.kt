package com.yugahashimoto.andcode.transport

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class EndpointNormalizationTest {
    @Test
    fun addsHttpSchemeAndTrailingSlashForPrivateLanHost() {
        assertNormalized("192.168.1.20:4096", "http://192.168.1.20:4096/")
    }

    @Test
    fun keepsHttpsPathAndAppendsTrailingSlash() {
        assertNormalized("https://example.com/opencode", "https://example.com/opencode/")
        assertNormalized("https://example.com/opencode/", "https://example.com/opencode/")
        assertNormalized("https://example.com", "https://example.com/")
    }

    @Test
    fun lowercasesSchemeAndHostButPreservesPathCase() {
        assertNormalized("HTTPS://EXAMPLE.com/Path", "https://example.com/Path/")
    }

    @Test
    fun dropsDefaultPorts() {
        assertNormalized("https://example.com:443/x", "https://example.com/x/")
        assertNormalized("http://127.0.0.1:80", "http://127.0.0.1/")
    }

    @Test
    fun rejectsUnsupportedScheme() {
        assertRejected("ftp://example.com")
    }

    @Test
    fun rejectsPublicCleartextEndpoint() {
        assertRejected("http://example.com")
        assertRejected("example.com")
    }

    @Test
    fun allowsTailscaleCgnatEndpoint() {
        assertNormalized("http://100.64.0.10:4096", "http://100.64.0.10:4096/")
        assertNormalized("http://100.127.0.1:4096", "http://100.127.0.1:4096/")
        assertRejected("http://100.128.0.1:4096")
    }

    @Test
    fun allowsLocalhostLocalDomainsAndIpv6LoopbackAndUlaLiterals() {
        assertNormalized("http://127.0.0.1:4096", "http://127.0.0.1:4096/")
        assertNormalized("http://opencode.local:4096", "http://opencode.local:4096/")
        assertNormalized("http://localhost:4096", "http://localhost:4096/")
        assertNormalized("http://[fd00::1]:4096", "http://[fd00::1]:4096/")
        assertNormalized("http://[::1]:4096", "http://[::1]:4096/")
        assertNormalized("[fd00::1]:4096", "http://[fd00::1]:4096/")
    }

    @Test
    fun allowsRfc1918AndLinkLocalIpv4Ranges() {
        assertNormalized("http://10.0.0.5", "http://10.0.0.5/")
        assertNormalized("http://172.16.0.1:4096", "http://172.16.0.1:4096/")
        assertNormalized("http://172.31.255.255", "http://172.31.255.255/")
        assertNormalized("http://192.168.0.1", "http://192.168.0.1/")
        assertNormalized("http://169.254.1.1", "http://169.254.1.1/")
        assertRejected("http://172.15.0.1")
        assertRejected("http://172.32.0.1")
        assertRejected("http://169.255.1.1")
    }

    @Test
    fun doesNotMistakeHostnamesThatMerelyEmbedPrivateAddresses() {
        assertRejected("http://192.168.1.10.attacker.example:4096")
        assertRejected("http://10.0.0.1.example.com")
    }

    @Test
    fun doesNotMistakePublicHostnamesBeginningWithFcOrFdForIpv6Ula() {
        assertRejected("http://fcbarcelona.com:4096")
        assertRejected("http://fdupdates.example.com:4096")
    }

    @Test
    fun rejectsBlankAndHostlessEndpoints() {
        assertRejected("")
        assertRejected("   ")
        assertRejected("http://")
        assertRejected("http:///path")
    }

    @Test
    fun rejectsInvalidPorts() {
        assertRejected("http://192.168.1.20:99999")
        assertRejected("http://192.168.1.20:abc")
    }

    @Test
    fun missingSchemeNormalizesToTrustedHttpBeforeRequesting() =
        runTest {
            val requested = mutableListOf<String>()
            val engine =
                MockEngine { request ->
                    requested += request.url.toString()
                    respond("{}", HttpStatusCode.OK)
                }
            val transport = KtorOpenCodeTransport(engine, TransportConfig(baseUrl = "192.168.1.20:4096"))

            transport.get("global/health")

            assertEquals(listOf("http://192.168.1.20:4096/global/health"), requested)
        }

    @Test
    fun rejectedEndpointSurfacesAsTypedRequestFailure() =
        runTest {
            val engine = MockEngine { respond("{}", HttpStatusCode.OK) }
            val transport = KtorOpenCodeTransport(engine, TransportConfig(baseUrl = "http://example.com"))

            val error = runCatching { transport.get("global/health") }.exceptionOrNull()

            assertIs<TransportError.EndpointRejected>(error)
            assertEquals(0, engine.requestHistory.size)
        }

    @Test
    fun rejectedEndpointFailsTheStreamWithoutConnecting() =
        runTest {
            val engine = MockEngine { respond("{}", HttpStatusCode.OK) }
            val transport = KtorOpenCodeTransport(engine, TransportConfig(baseUrl = "ftp://example.com"))

            val error = runCatching { transport.stream("global/event").toList() }.exceptionOrNull()

            assertIs<TransportError.EndpointRejected>(error)
            assertEquals(0, engine.requestHistory.size)
        }

    @Test
    fun alreadyNormalizedEndpointIsUnchanged() {
        val once = TransportUrl.normalize("192.168.1.20:4096").getOrThrow()
        assertEquals(once, TransportUrl.normalize(once).getOrThrow())
    }

    private fun assertNormalized(
        input: String,
        expected: String,
    ) {
        val result = TransportUrl.normalize(input)
        assertTrue(result.isSuccess, "expected success for <$input> but was <$result>")
        assertEquals(expected, result.getOrThrow(), "input <$input>")
    }

    private fun assertRejected(input: String) {
        assertTrue(TransportUrl.normalize(input).isFailure, "expected rejection for <$input>")
    }
}
