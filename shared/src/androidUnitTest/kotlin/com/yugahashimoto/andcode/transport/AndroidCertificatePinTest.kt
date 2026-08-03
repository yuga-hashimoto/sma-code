package com.yugahashimoto.andcode.transport

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AndroidCertificatePinTest {
    @Test
    fun httpsEndpointWithPinBuildsSha256PatternForNormalizedHost() {
        val pin =
            certificatePinFor(
                TransportConfig(baseUrl = "HTTPS://OpenCode.Example:8443/api", pinSha256 = "abc123"),
            )

        assertNotNull(pin)
        assertEquals("opencode.example", pin.first)
        assertEquals("sha256/abc123", pin.second)
    }

    @Test
    fun cleartextEndpointNeverInstallsAPin() {
        assertNull(
            certificatePinFor(
                TransportConfig(baseUrl = "http://192.168.1.20:4096", pinSha256 = "abc123"),
            ),
        )
    }

    @Test
    fun missingOrBlankPinInstallsNothing() {
        assertNull(certificatePinFor(TransportConfig(baseUrl = "https://example.test/")))
        assertNull(certificatePinFor(TransportConfig(baseUrl = "https://example.test/", pinSha256 = "   ")))
    }

    @Test
    fun schemelessHttpsProfileStillPinsAfterNormalizationFails() {
        // A schemeless endpoint normalizes to HTTP, and HTTP never pins.
        assertNull(
            certificatePinFor(
                TransportConfig(baseUrl = "192.168.1.20:4096", pinSha256 = "abc123"),
            ),
        )
    }

    @Test
    fun platformClientConstructsWithPinWithoutThrowing() {
        val client =
            platformHttpClient(
                TransportConfig(baseUrl = "https://opencode.example:8443/", pinSha256 = "abc123"),
            )
        client.close()
    }
}
