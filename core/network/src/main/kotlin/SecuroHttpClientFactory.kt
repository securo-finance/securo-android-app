package com.usesecuro.core.network

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.auth.AuthInterceptor
import com.usesecuro.core.network.auth.PinnedWorkspaceCalls
import com.usesecuro.core.network.auth.SessionTokenProvider
import kotlinx.serialization.json.Json
import okhttp3.Dispatcher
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

    /**
     * The authenticated calls' own queue. While the session is expired they hold their places in it,
     * waiting for the renewal (see [AuthInterceptor]), and OkHttp runs only a few calls per server:
     * sharing it with the sign-in calls would leave the renewal queued behind the calls it unblocks.
     */
    private val authenticatedDispatcher = Dispatcher()

    init {
        // Pooled connections keep the client certificate they were opened with.
        tls.addClientCertificateChangeListener { tlsClient.connectionPool.evictAll() }
    }

    /**
     * @param authenticated sends the session's bearer token. Leave `false` for the public
     * endpoints used before sign-in, so no token is ever sent to them.
     */
    fun okHttpClient(authenticated: Boolean = false, serverHost: String? = null): OkHttpClient =
        if (authenticated) {
            tlsClient.newBuilder()
                .dispatcher(authenticatedDispatcher)
                .addInterceptor(AuthInterceptor(sessionTokenProvider, serverHost))
                .build()
        } else {
            tlsClient
        }

    fun retrofit(config: ServerConfig, authenticated: Boolean = false): Retrofit = retrofit(config.baseUrl, authenticated)

    fun retrofit(baseUrl: String, authenticated: Boolean = false): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        // Not .client(): requests made while pinned to a workspace must say which one.
        .callFactory(PinnedWorkspaceCalls(okHttpClient(authenticated, baseUrl.toHttpUrlOrNull()?.host)))
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
}
