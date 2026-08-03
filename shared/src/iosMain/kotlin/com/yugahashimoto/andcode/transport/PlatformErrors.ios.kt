package com.yugahashimoto.andcode.transport

import io.ktor.client.engine.darwin.DarwinHttpRequestException
import platform.Foundation.NSURLErrorCannotConnectToHost
import platform.Foundation.NSURLErrorCannotFindHost
import platform.Foundation.NSURLErrorClientCertificateRejected
import platform.Foundation.NSURLErrorClientCertificateRequired
import platform.Foundation.NSURLErrorDNSLookupFailed
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.NSURLErrorNetworkConnectionLost
import platform.Foundation.NSURLErrorNotConnectedToInternet
import platform.Foundation.NSURLErrorSecureConnectionFailed
import platform.Foundation.NSURLErrorServerCertificateHasBadDate
import platform.Foundation.NSURLErrorServerCertificateHasUnknownRoot
import platform.Foundation.NSURLErrorServerCertificateNotYetValid
import platform.Foundation.NSURLErrorServerCertificateUntrusted
import platform.Foundation.NSURLErrorTimedOut

internal actual fun classifyPlatformError(
    error: Throwable,
    operation: String,
): TransportError? {
    // The Darwin engine wraps NSURLSession failures as DarwinHttpRequestException(NSError);
    // NSURLErrorTimedOut already arrives as a Ktor SocketTimeoutException handled in common.
    val nsError = (error as? DarwinHttpRequestException)?.origin ?: return null
    if (nsError.domain != NSURLErrorDomain) return null
    val code = nsError.code
    return when {
        code == NSURLErrorTimedOut -> TransportError.Timeout(operation, "network")
        code == NSURLErrorSecureConnectionFailed ||
            code == NSURLErrorServerCertificateHasBadDate ||
            code == NSURLErrorServerCertificateUntrusted ||
            code == NSURLErrorServerCertificateHasUnknownRoot ||
            code == NSURLErrorServerCertificateNotYetValid ||
            code == NSURLErrorClientCertificateRejected ||
            code == NSURLErrorClientCertificateRequired ||
            code in TLS_HANDSHAKE_ERROR_RANGE -> TransportError.Tls(operation)
        code == NSURLErrorCannotConnectToHost ||
            code == NSURLErrorCannotFindHost ||
            code == NSURLErrorDNSLookupFailed -> TransportError.ConnectionRefused(operation)
        code == NSURLErrorNetworkConnectionLost ||
            code == NSURLErrorNotConnectedToInternet -> TransportError.Network(operation)
        else -> null
    }
}

/**
 * Apple SecureTransport errSSL codes surface verbatim in NSURLErrorDomain when a TLS handshake
 * fails below the NSURLError layer. The authoritative span (Security/SecBase.h) is
 * errSSLEarlyDataRejected = -9890 through errSSLProtocol = -9800; every one of them is a TLS
 * failure and must never retry.
 */
private val TLS_HANDSHAKE_ERROR_RANGE: ClosedRange<Long> = -9890L..-9800L
