package com.usesecuro.core.network.di

import android.annotation.SuppressLint
import android.util.Log
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.security.clientcert.ClientCertificateManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.security.cert.X509Certificate
import javax.inject.Singleton
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.X509TrustManager

/**
 * DEBUG BUILDS ONLY: server certificates and hostnames are not verified, so local and self-signed
 * test servers work without installing a CA.
 *
 * This file lives in `src/debug`, so release builds do not contain it at all; they get
 * `src/release/.../TlsModule.kt` with full verification. Never move it to `src/main`.
 */
@Module
@InstallIn(SingletonComponent::class)
internal object TlsModule {
    @Provides
    @Singleton
    fun providesSecuroTls(clientCertificates: ClientCertificateManager): SecuroTls {
        Log.w("SecuroTls", "Debug build: TLS certificate verification is disabled")
        return SecuroTls(
            keyManager = clientCertificates.keyManager,
            trustManager = TrustAllCertificates,
            clientCertificates = clientCertificates,
            hostnameVerifier = AcceptAllHostnames,
        )
    }
}

@SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
private object TrustAllCertificates : X509TrustManager {
    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

@SuppressLint("BadHostnameVerifier")
private val AcceptAllHostnames = HostnameVerifier { _, _ -> true }
