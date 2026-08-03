package com.yugahashimoto.andcode.transport

import io.ktor.client.engine.mock.MockEngine
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import kotlin.test.Test
import kotlin.test.assertIs

/** Android (JVM) platform exception adapters feeding the shared normalizer. */
class PlatformErrorClassificationTest {
    @Test
    fun sslFailuresClassifyAsTls() {
        assertRestError<TransportError.Tls>(SSLException("certificate chain rejected"))
        assertRestError<TransportError.Tls>(SSLHandshakeException("handshake aborted"))
        assertRestError<TransportError.Tls>(CertificateException("untrusted root"))
    }

    @Test
    fun socketTimeoutClassifiesAsTimeout() {
        val error = assertRestError<TransportError.Timeout>(SocketTimeoutException("read timed out"))
        kotlin.test.assertEquals("socket", error.phase)
    }

    @Test
    fun ktorConnectTimeoutClassifiesAsTimeoutNotRefused() {
        // ConnectTimeoutException subclasses java.net.ConnectException; the timeout classification
        // must win over the refused-connection heuristic.
        val error =
            assertRestError<TransportError.Timeout>(
                io.ktor.client.network.sockets.ConnectTimeoutException("connect timed out"),
            )
        kotlin.test.assertEquals("connect", error.phase)
    }

    @Test
    fun refusedAndUnreachableClassifyAsConnectionRefused() {
        assertRestError<TransportError.ConnectionRefused>(ConnectException("Connection refused"))
        assertRestError<TransportError.ConnectionRefused>(UnknownHostException("opencode.local"))
        assertRestError<TransportError.ConnectionRefused>(NoRouteToHostException("no route"))
    }

    @Test
    fun genericSocketFailureClassifiesAsNetwork() {
        val error = assertRestError<TransportError.Network>(SocketException("Connection reset"))
        kotlin.test.assertTrue(error.retryableForSse)
    }

    @Test
    fun wrappedPlatformCauseIsFoundByTraversal() {
        assertRestError<TransportError.Tls>(
            java.io.IOException("engine failure", SSLException("pin mismatch")),
        )
    }

    private inline fun <reified T : TransportError> assertRestError(thrown: Throwable): T =
        kotlinx.coroutines.runBlocking {
            val engine = MockEngine { throw thrown }
            val transport = KtorOpenCodeTransport(engine, TransportConfig("https://example.test/"))
            val error = runCatching { transport.get("global/health") }.exceptionOrNull()
            assertIs<T>(error)
        }
}
