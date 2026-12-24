package com.usesecuro.core.network

import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.model.ServerConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject

/** Finds out whether a proxy that blocked the server lets the app through again. */
class ProxyProbe @Inject constructor(
    private val clientFactory: SecuroHttpClientFactory,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    /**
     * Whether Securo itself answers at [config]. Asks without the session, so the check can't end
     * it: Securo's "not signed in" (401, in JSON) is the expected answer. The path is an ordinary
     * one, since proxies are often set to let health checks through.
     */
    suspend fun reachesSecuro(config: ServerConfig): Boolean = runInterruptible(ioDispatcher) {
        val server = config.baseUrl.toHttpUrl()
        val request = Request.Builder().url(server.newBuilder().addPathSegments("api/users/me").build()).build()
        try {
            clientFactory.okHttpClient(config, trial = true).newCall(request).execute().use { response ->
                (response.isSuccessful || response.code == HttpStatus.UNAUTHORIZED) &&
                    response.body.contentType()?.subtype == "json" &&
                    response.request.url.hasSameOriginAs(server)
            }
        } catch (_: IOException) {
            false
        }
    }
}
