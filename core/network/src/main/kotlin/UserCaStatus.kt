package com.usesecuro.core.network

import android.net.http.X509TrustManagerExtensions
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Whether the server's certificate is trusted only through a certificate authority someone
 * installed on this phone (Settings › Encryption & credentials). The app trusts those on purpose
 * (self-hosted servers, like Immich), but whoever can install one can also read the traffic, so
 * Preferences says so.
 */
object UserCaStatus {
    private val _serverUsesUserCa = MutableStateFlow(false)
    val serverUsesUserCa: StateFlow<Boolean> = _serverUsesUserCa.asStateFlow()

    internal fun report(usesUserCa: Boolean) {
        _serverUsesUserCa.value = usesUserCa
    }
}

/**
 * Looks at each new connection's certificate chain (it never changes the request). Only the
 * platform trust manager can say where a root came from; with any other (debug builds) it does
 * nothing.
 */
internal class UserCaDetector(trustManager: X509TrustManager) : Interceptor {
    private val extensions: X509TrustManagerExtensions? = try {
        X509TrustManagerExtensions(trustManager)
    } catch (_: RuntimeException) {
        // Not the platform trust manager (debug builds), or no Android framework (JVM tests).
        null
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val tools = extensions ?: return response
        val peers = chain.connection()?.handshake()?.peerCertificates?.filterIsInstance<X509Certificate>().orEmpty()
        if (peers.isNotEmpty()) {
            try {
                val trusted = tools.checkServerTrusted(peers.toTypedArray(), AUTH_TYPE, chain.request().url.host)
                trusted.lastOrNull()?.let { root -> UserCaStatus.report(tools.isUserAddedCertificate(root)) }
            } catch (_: CertificateException) {
                // The handshake already decided; this is only a hint for Preferences.
            } catch (_: RuntimeException) {
                // Never let the hint break a request.
            }
        }
        return response
    }

    private companion object {
        /** Any value works for the chain lookup; the handshake already checked the key exchange. */
        const val AUTH_TYPE = "GENERIC"
    }
}
