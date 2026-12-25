package com.usesecuro.feature.accounts.ui.component

import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.SecuroHttpClientFactory
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Loads the logos Securo plugins ship for their accounts (a bank or broker sync such as Kraken or
 * Wise). Securo keeps them itself and names each one by a path on the server,
 * `/api/plugins/logos/<sha256>`, instead of a full address.
 *
 * Why a loader of its own: the logo comes from the user's own server, which only the app's TLS
 * setup can reach (certificates installed on the phone, the optional client certificate, the
 * debug build's local server). Coil's shared loader has none of that, and must not: it also loads
 * other hosts' images, such as ticker logos, which mustn't get the client certificate.
 *
 * Why here: only the Accounts screens draw account logos, so the loader lives with them, made once
 * by Hilt, instead of being built in `MainActivity` and handed to every screen of the app.
 */
@Singleton
class PluginLogos @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClientFactory: SecuroHttpClientFactory,
    serverConfigDataSource: ServerConfigDataSource,
) {
    /** The configured server, which plugin logos are relative to. */
    val server: Flow<ServerConfig?> = serverConfigDataSource.serverConfig

    /**
     * Made on first use. The TLS client never changes (a new client certificate only drops its
     * pooled connections), so one loader serves every server and certificate.
     */
    val imageLoader: ImageLoader by lazy {
        // No session token: Securo serves these logos without sign-in (they're the web's <img>
        // sources), so the token has no reason to go along. No redirects: the request must stay
        // on the user's server, and with it any client certificate.
        val client = httpClientFactory.okHttpClient(authenticated = false).newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        // The shared caches, so signing out clears these logos with the rest (AssetsImageCacheModule).
        val shared = SingletonImageLoader.get(context)
        ImageLoader.Builder(context)
            .memoryCache { shared.memoryCache }
            .diskCache { shared.diskCache }
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
            .build()
    }
}

/** How a composable reaches the [PluginLogos] singleton (composables can't be injected). */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface PluginLogosEntryPoint {
    fun pluginLogos(): PluginLogos
}

private const val PLUGIN_LOGO_PATH = "/api/plugins/logos/"
private val pluginLogoPath = Regex("${Regex.escape(PLUGIN_LOGO_PATH)}[0-9a-f]{64}")

/** A logo Securo serves for a plugin: exactly its path, nothing more (no host, query or extra segment). */
internal fun isPluginLogo(logoUrl: String): Boolean = pluginLogoPath.matches(logoUrl)

/**
 * The full address of a plugin's logo on the server at [baseUrl], or `null` if it isn't a plugin
 * logo or the server isn't plain HTTPS.
 *
 * Why relative to the whole base address: a server can live under a path (`https://example.com/finance/`).
 * The app's other requests keep that path (they're relative, like `api/accounts`), so the logo
 * keeps it too; resolving the server's leading `/` would drop it and ask the wrong address.
 */
internal fun resolvePluginLogo(logoUrl: String, baseUrl: String): String? {
    if (!isPluginLogo(logoUrl)) return null
    val base = runCatching { URI(baseUrl) }.getOrNull() ?: return null
    if (!base.scheme.equals("https", ignoreCase = true) || base.host == null || base.rawUserInfo != null) return null
    val root = if (base.rawPath.orEmpty().endsWith("/")) base else URI("$baseUrl/")
    return root.resolve(logoUrl.removePrefix("/")).toASCIIString()
}
