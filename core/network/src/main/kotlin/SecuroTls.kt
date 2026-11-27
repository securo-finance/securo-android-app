package com.usesecuro.core.network

import com.usesecuro.core.security.clientcert.ClientCertificateManager
import java.security.KeyStore
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509KeyManager
import javax.net.ssl.X509TrustManager

/**
 * The app's single TLS configuration, as in the Immich app's `HttpClientManager`. Provided per
 * build type by `di/TlsModule` (see `src/release` and `src/debug`):
 * - trust: in release, the platform `TrustManagerFactory` with its default key store, which on
 *   Android follows the Network Security Config (system and user-installed CAs, spec section 8,
 *   NETWORK-1). Debug builds skip certificate verification;
 * - client identity: [keyManager], which supplies the user's client certificate when a reverse
 *   proxy asks for one (mutual TLS).
 *
 * @param hostnameVerifier `null` keeps OkHttp's default verifier.
 */
class SecuroTls(
    keyManager: X509KeyManager?,
    val trustManager: X509TrustManager,
    private val clientCertificates: ClientCertificateManager? = null,
    val hostnameVerifier: HostnameVerifier? = null,
) {
    /** Called when the user adds, replaces or removes their client certificate. */
    fun addClientCertificateChangeListener(listener: () -> Unit) {
        clientCertificates?.addChangeListener(listener)
    }

    // Asks for TLS 1.3; the platform still offers 1.2, and OkHttp's connection spec decides.
    val sslSocketFactory: SSLSocketFactory = SSLContext.getInstance("TLSv1.3")
        .apply { init(keyManager?.let { arrayOf(it) }, arrayOf(trustManager), null) }
        .socketFactory

    companion object {
        fun platformTrustManager(): X509TrustManager =
            TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
                .apply { init(null as KeyStore?) }
                .trustManagers
                .filterIsInstance<X509TrustManager>()
                .first()
    }
}
