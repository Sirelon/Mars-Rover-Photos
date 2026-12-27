package com.sirelon.marsroverphotos.platform

import io.ktor.client.engine.darwin.DarwinHttpRequestException
import platform.Foundation.NSURLErrorCannotFindHost
import platform.Foundation.NSURLErrorClientCertificateRequired
import platform.Foundation.NSURLErrorDNSLookupFailed
import platform.Foundation.NSURLErrorDataNotAllowed
import platform.Foundation.NSURLErrorInternationalRoamingOff
import platform.Foundation.NSURLErrorNotConnectedToInternet
import platform.Foundation.NSURLErrorSecureConnectionFailed
import platform.Foundation.NSURLErrorTimedOut

internal actual fun Throwable.platformNetworkErrorType(): String? {
    val code = (this as? DarwinHttpRequestException)?.origin?.code ?: return null
    return when (code) {
        NSURLErrorNotConnectedToInternet,
        NSURLErrorDataNotAllowed,
        NSURLErrorInternationalRoamingOff -> ERROR_OFFLINE
        NSURLErrorCannotFindHost, NSURLErrorDNSLookupFailed -> ERROR_DNS
        // The TLS and certificate errors are one block of codes, -1206 to -1200.
        in NSURLErrorClientCertificateRequired..NSURLErrorSecureConnectionFailed -> ERROR_TLS
        NSURLErrorTimedOut -> ERROR_TIMEOUT
        else -> ERROR_CONNECTION
    }
}
