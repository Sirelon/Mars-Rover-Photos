package com.sirelon.marsroverphotos.presentation.ui

import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import javax.net.ssl.SSLHandshakeException
import kotlin.test.Test
import kotlin.test.assertEquals

class PhotoErrorTypeJvmTest {
    @Test
    fun jvmNetworkErrorsAreNamed() {
        val untrusted = SSLHandshakeException("Trust anchor for certification path not found.")
            .apply { initCause(CertificateException(CertPathValidatorException())) }

        assertEquals("tls", untrusted.photoErrorType())
        assertEquals("dns", UnknownHostException("mars.nasa.gov").photoErrorType())
        assertEquals("timeout", SocketTimeoutException().photoErrorType())
        assertEquals("connection", ConnectException("refused").photoErrorType())
    }
}
