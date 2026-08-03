package com.yugahashimoto.andcode.transport

import io.ktor.client.network.sockets.ConnectTimeoutException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import javax.net.ssl.SSLException

internal actual fun classifyPlatformError(
    error: Throwable,
    operation: String,
): TransportError? =
    when (error) {
        // Ktor's connect timeout subclasses java.net.ConnectException, so it must be matched
        // before the refused-connection branch.
        is ConnectTimeoutException -> TransportError.Timeout(operation, "connect")
        is SSLException -> TransportError.Tls(operation)
        is CertificateException -> TransportError.Tls(operation)
        is SocketTimeoutException -> TransportError.Timeout(operation, "socket")
        is UnknownHostException -> TransportError.ConnectionRefused(operation)
        is NoRouteToHostException -> TransportError.ConnectionRefused(operation)
        is ConnectException -> TransportError.ConnectionRefused(operation)
        is SocketException -> TransportError.Network(operation)
        else -> null
    }
