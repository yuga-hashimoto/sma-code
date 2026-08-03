package com.yugahashimoto.andcode.transport

import io.ktor.client.engine.darwin.DarwinHttpRequestException
import platform.Foundation.NSError
import platform.Foundation.NSURLErrorBadURL
import platform.Foundation.NSURLErrorCannotConnectToHost
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.NSURLErrorNetworkConnectionLost
import platform.Foundation.NSURLErrorSecureConnectionFailed
import platform.Foundation.NSURLErrorServerCertificateHasUnknownRoot
import platform.Foundation.NSURLErrorServerCertificateUntrusted
import platform.Foundation.NSURLErrorTimedOut
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull

/** Runs on the Kotlin/Native simulator in CI; the Darwin engine wraps failures as NSError. */
class DarwinErrorClassificationTest {
    @Test
    fun tlsFailureCodesClassifyAsTls() {
        listOf(NSURLErrorSecureConnectionFailed, NSURLErrorServerCertificateUntrusted, NSURLErrorServerCertificateHasUnknownRoot).forEach {
                code ->
            val classified = classifyPlatformError(darwinError(code), "global/event")
            assertIs<TransportError.Tls>(classified, "code $code")
        }
    }

    @Test
    fun secureTransportTlsHandshakeCodesClassifyAsNonRetryableTls() {
        // Raw SecureTransport errSSL codes (Security/SecBase.h) surface verbatim in
        // NSURLErrorDomain when a TLS handshake fails below the NSURLError layer.
        listOf(
            ERR_SSL_PROTOCOL to -9800L,
            ERR_SSL_FATAL_ALERT to -9802L,
            ERR_SSL_X_CERT_CHAIN_INVALID to -9807L,
            ERR_SSL_PEER_HANDSHAKE_FAIL to -9824L,
        ).forEach { (name, code) ->
            val classified = classifyPlatformError(darwinError(code), "global/event")
            val tls = assertIs<TransportError.Tls>(classified, "$name ($code)")
            assertFalse(tls.retryableForSse, "$name ($code) must never reconnect SSE")
        }
    }

    @Test
    fun secureTransportRangeBoundariesClassifyAsTls() {
        // The authoritative errSSL span is errSSLEarlyDataRejected..errSSLProtocol.
        assertIs<TransportError.Tls>(classifyPlatformError(darwinError(-9800L), "global/event"))
        assertIs<TransportError.Tls>(classifyPlatformError(darwinError(-9890L), "global/event"))
    }

    @Test
    fun codesOutsideTheSecureTransportRangeAreLeftToCommonNormalization() {
        assertNull(classifyPlatformError(darwinError(-9799L), "global/event"))
        assertNull(classifyPlatformError(darwinError(-9891L), "global/event"))
        assertNull(classifyPlatformError(darwinError(NSURLErrorBadURL), "global/event"))
    }

    @Test
    fun refusedAndUnreachableHostsClassifyAsRefused() {
        val classified = classifyPlatformError(darwinError(NSURLErrorCannotConnectToHost), "global/event")
        assertIs<TransportError.ConnectionRefused>(classified)
    }

    @Test
    fun droppedConnectionClassifiesAsRetryableNetwork() {
        val classified = classifyPlatformError(darwinError(NSURLErrorNetworkConnectionLost), "global/event")
        val network = assertIs<TransportError.Network>(classified)
        kotlin.test.assertTrue(network.retryableForSse)
    }

    @Test
    fun timeoutCodeClassifiesAsTimeout() {
        val classified = classifyPlatformError(darwinError(NSURLErrorTimedOut), "global/event")
        assertIs<TransportError.Timeout>(classified)
    }

    @Test
    fun nonUrlSessionErrorsAreLeftToCommonNormalization() {
        assertNull(classifyPlatformError(IllegalStateException("not a network error"), "global/event"))
        assertNull(classifyPlatformError(DarwinHttpRequestException(NSError.errorWithDomain("custom.domain", 1, null)), "global/event"))
    }

    private fun darwinError(code: Long): DarwinHttpRequestException =
        DarwinHttpRequestException(NSError.errorWithDomain(NSURLErrorDomain, code, null))

    private companion object {
        // Security/SecBase.h SecureTransport error names for the codes under test.
        const val ERR_SSL_PROTOCOL = "errSSLProtocol"
        const val ERR_SSL_FATAL_ALERT = "errSSLFatalAlert"
        const val ERR_SSL_X_CERT_CHAIN_INVALID = "errSSLXCertChainInvalid"
        const val ERR_SSL_PEER_HANDSHAKE_FAIL = "errSSLPeerHandshakeFail"
    }
}
