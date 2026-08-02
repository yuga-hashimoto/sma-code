package com.yugahashimoto.andcode.transport

import io.ktor.client.engine.darwin.DarwinHttpRequestException
import platform.Foundation.NSError
import platform.Foundation.NSURLErrorCannotConnectToHost
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.NSURLErrorNetworkConnectionLost
import platform.Foundation.NSURLErrorSecureConnectionFailed
import platform.Foundation.NSURLErrorServerCertificateHasUnknownRoot
import platform.Foundation.NSURLErrorServerCertificateUntrusted
import platform.Foundation.NSURLErrorTimedOut
import kotlin.test.Test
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
}
