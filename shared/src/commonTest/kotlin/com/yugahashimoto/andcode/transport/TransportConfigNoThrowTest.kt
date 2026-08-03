package com.yugahashimoto.andcode.transport

import kotlin.test.Test
import kotlin.test.assertEquals

class TransportConfigNoThrowTest {
    @Test
    fun constructingConfigWithMissingSchemeDoesNotThrow() {
        val config = TransportConfig(baseUrl = "192.168.1.20:4096")
        assertEquals("192.168.1.20:4096", config.baseUrl)
    }

    @Test
    fun constructingConfigWithIpv6UlaHttpDoesNotThrow() {
        TransportConfig(baseUrl = "http://[fd00::1]:4096")
        TransportConfig(baseUrl = "http://[::1]:4096")
    }

    @Test
    fun constructingConfigWithRejectedEndpointDoesNotThrow() {
        TransportConfig(baseUrl = "http://example.com")
        TransportConfig(baseUrl = "ftp://example.com")
        TransportConfig(baseUrl = "   ")
    }
}
