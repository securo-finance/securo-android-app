package com.usesecuro.core.network

import okhttp3.HttpUrl.Companion.toHttpUrl
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.auth.AuthInterceptor
import com.usesecuro.core.network.auth.PinnedWorkspaceCalls
import com.usesecuro.core.network.auth.SessionTokenProvider
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import javax.inject.Inject
import javax.inject.Singleton

/** HTTP clients for the user's server, all sharing one connection pool and [SecuroTls]. */
@Singleton
class SecuroHttpClientFactory @Inject constructor(
    baseClient: OkHttpClient,
    tls: SecuroTls,
    private val json: Json,
    private val sessionTokenProvider: SessionTokenProvider,
) {
    private val tlsClient: OkHttpClient = baseClient.newBuilder()
        .sslSocketFactory(tls.sslSocketFactory, tls.trustManager)
        .apply { tls.hostnameVerifier?.let(::hostnameVerifier) }
        // One banner says the server can't be reached, instead of every screen saying it.
        .addInterceptor(ServerReachabilityDetector())
        // #6: notes whether the server is trusted only through a CA installed on the phone.
        .addNetworkInterceptor(UserCaDetector(tls.trustManager))
        // A hostile server can't run the phone out of memory with a huge response.
        .addNetworkInterceptor(ResponseSizeLimit())
        .build()

    init {
        // Pooled connections keep the client certificate they were opened with.
        tls.addClientCertificateChangeListener { tlsClient.connectionPool.evictAll() }
    }

    /**
     * A client for [config]'s server: it sends the user's custom headers there, and fails with
     * [ProxyBlockedException] when a proxy answers in the server's place.
     *
     * @param authenticated sends the session's bearer token. Leave `false` for the public
     * endpoints used before sign-in, so no token is ever sent to them.
     * @param trial [config] isn't saved, only being checked: a block isn't noted in [ProxyBlock].
     */
    fun okHttpClient(config: ServerConfig, authenticated: Boolean = false, trial: Boolean = false): OkHttpClient {
        val server = config.baseUrl.toHttpUrl()
        return tlsClient.newBuilder()
            .apply { if (authenticated) addInterceptor(AuthInterceptor(sessionTokenProvider, server.host)) }
            // Inside AuthInterceptor, so a proxy's 401 never ends the Securo session.
            .addInterceptor(ProxyBlockDetector(config, server, trial))
            // A network interceptor sees every redirect, so the headers can stay with the server.
            .addNetworkInterceptor(CustomHeadersInterceptor(config.customHeaders, server))
            .build()
    }

    fun retrofit(config: ServerConfig, authenticated: Boolean = false, trial: Boolean = false): Retrofit = Retrofit.Builder()
        .baseUrl(config.baseUrl)
        // Not .client(): requests made while pinned to a workspace must say which one.
        .callFactory(PinnedWorkspaceCalls(okHttpClient(config, authenticated, trial)))
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
}
