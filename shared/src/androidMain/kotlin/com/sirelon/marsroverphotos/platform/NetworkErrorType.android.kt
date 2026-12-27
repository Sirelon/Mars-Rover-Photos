package com.sirelon.marsroverphotos.platform

import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import javax.net.ssl.SSLException

internal actual fun Throwable.platformNetworkErrorType(): String? = when (this) {
    is UnknownHostException -> ERROR_DNS
    is SSLException, is CertificateException -> ERROR_TLS
    is SocketTimeoutException -> ERROR_TIMEOUT
    is SocketException -> ERROR_CONNECTION
    else -> null
}
