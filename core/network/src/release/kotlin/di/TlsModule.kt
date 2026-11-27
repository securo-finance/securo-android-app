package com.usesecuro.core.network.di

import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.security.clientcert.ClientCertificateManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Release: full platform certificate and hostname verification (spec section 8, NETWORK-1). */
@Module
@InstallIn(SingletonComponent::class)
internal object TlsModule {
    @Provides
    @Singleton
    fun providesSecuroTls(clientCertificates: ClientCertificateManager): SecuroTls = SecuroTls(
        keyManager = clientCertificates.keyManager,
        trustManager = SecuroTls.platformTrustManager(),
        clientCertificates = clientCertificates,
    )
}
