package com.sirelon.marsroverphotos.platform

/**
 * Names the network failure behind an exception that only one platform can recognise, as an
 * analytics value: [ERROR_OFFLINE], [ERROR_DNS], [ERROR_TLS], [ERROR_TIMEOUT] or
 * [ERROR_CONNECTION]. Null when this throwable is none of them; its cause is not looked at.
 *
 * Analytics must not send the exception's class name instead: R8 renames Ktor's and Coil's classes
 * in the release build, so it arrives as `p41`.
 */
internal expect fun Throwable.platformNetworkErrorType(): String?

internal const val ERROR_OFFLINE = "offline"
internal const val ERROR_DNS = "dns"
internal const val ERROR_TLS = "tls"
internal const val ERROR_TIMEOUT = "timeout"
internal const val ERROR_CONNECTION = "connection"
