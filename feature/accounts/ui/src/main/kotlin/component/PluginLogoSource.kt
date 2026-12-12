package com.usesecuro.feature.accounts.ui.component

import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.ui.account.PluginLogoSource
import okhttp3.OkHttpClient

fun pluginLogoSource(context: Context, server: ServerConfig, publicServerClient: OkHttpClient): PluginLogoSource {
    // Keep the image request and any TLS client certificate on the configured server.
    val client = publicServerClient.newBuilder().followRedirects(false).build()
    val defaultLoader = SingletonImageLoader.get(context)
    // Sign-out clears the shared image caches.
    val loader = ImageLoader.Builder(context)
        .memoryCache { defaultLoader.memoryCache }
        .diskCache { defaultLoader.diskCache }
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
        .build()
    return PluginLogoSource(server, loader)
}
