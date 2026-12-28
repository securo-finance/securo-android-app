package com.usesecuro.core.network

import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLPeerUnverifiedException

/** Why a request never got an HTTP response. Features map this to their own error models. */
enum class NetworkFailure {
    UNKNOWN_HOST,
    UNREACHABLE,
    TIMEOUT,

    /** Android does not trust the server's certificate (unknown CA, self-signed, expired). */
    UNTRUSTED_CERTIFICATE,

    /** The certificate is trusted but issued for another name. */
    HOSTNAME_MISMATCH,

    /**
     * TLS failed for another reason: no common protocol or cipher, or a reverse proxy that
     * rejected (or wanted) a client certificate.
     */
    TLS_HANDSHAKE,

    /** The answer was larger than the app accepts ([ResponseTooLargeException]): not a connection problem. */
    TOO_LARGE,

    /** A proxy in front of the server answered instead of it ([ProxyBlockedException]). */
    PROXY_BLOCKED,
}

fun IOException.toNetworkFailure(): NetworkFailure {
    // OkHttp tries every route (IPv4 and IPv6) and throws the last failure, attaching earlier
    // ones as suppressed. A TLS failure anywhere in there decides the error.
    val chain = failureChain().toList()
    return when {
        chain.any { it is ResponseTooLargeException } -> NetworkFailure.TOO_LARGE
        chain.any { it is ProxyBlockedException } -> NetworkFailure.PROXY_BLOCKED
        this is UnknownHostException -> NetworkFailure.UNKNOWN_HOST
        chain.any { it is SSLPeerUnverifiedException } -> NetworkFailure.HOSTNAME_MISMATCH
        chain.any { it is CertificateException } -> NetworkFailure.UNTRUSTED_CERTIFICATE
        chain.any { it is SSLException } -> NetworkFailure.TLS_HANDSHAKE
        this is SocketTimeoutException -> NetworkFailure.TIMEOUT
        else -> NetworkFailure.UNREACHABLE
    }
}

/** This exception, its suppressed exceptions and their causes, breadth-first. */
private fun Throwable.failureChain(): Sequence<Throwable> = sequence {
    val seen = mutableSetOf<Throwable>()
    val pending = ArrayDeque(listOf(this@failureChain))
    while (pending.isNotEmpty()) {
        val next = pending.removeFirst()
        if (!seen.add(next)) continue
        yield(next)
        pending.addAll(next.suppressed)
        next.cause?.let(pending::add)
    }
}
