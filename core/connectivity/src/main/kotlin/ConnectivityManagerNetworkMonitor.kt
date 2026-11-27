package com.usesecuro.core.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.ConnectivityManager.NetworkCallback
import android.net.Network
import android.net.NetworkCapabilities
import androidx.core.content.getSystemService
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.common.network.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [NetworkMonitor] backed by [ConnectivityManager]. Tracks the default network, so the reported
 * state is the one the app's traffic actually uses. Needs only `ACCESS_NETWORK_STATE`.
 */
@Singleton
internal class ConnectivityManagerNetworkMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    @Dispatcher(IO) ioDispatcher: CoroutineDispatcher,
    @ApplicationScope appScope: CoroutineScope,
) : NetworkMonitor {

    override val status: Flow<NetworkStatus> = callbackFlow {
        val connectivityManager = context.getSystemService<ConnectivityManager>()
        if (connectivityManager == null) {
            trySend(NetworkStatus.Offline)
            close()
        } else {
            val callback = object : NetworkCallback() {
                override fun onCapabilitiesChanged(
                    network: Network,
                    capabilities: NetworkCapabilities
                ) {
                    trySend(capabilities.toNetworkStatus())
                }

                override fun onLost(network: Network) {
                    trySend(NetworkStatus.Offline)
                }

                override fun onUnavailable() {
                    trySend(NetworkStatus.Offline)
                }
            }

            // Emit the current state first; the callback only reports changes.
            trySend(connectivityManager.currentStatus())
            connectivityManager.registerDefaultNetworkCallback(callback)

            awaitClose { connectivityManager.unregisterNetworkCallback(callback) }
        }
    }
        .flowOn(ioDispatcher)
        .conflate()
        .distinctUntilChanged()
        .shareIn(appScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), replay = 1)

    override val isOnline: Flow<Boolean> = status
        .map { it.isOnline }
        .distinctUntilChanged()

    private fun ConnectivityManager.currentStatus(): NetworkStatus =
        activeNetwork
            ?.let(::getNetworkCapabilities)
            ?.toNetworkStatus()
            ?: NetworkStatus.Offline

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

internal fun NetworkCapabilities.toNetworkStatus(): NetworkStatus {
    val hasInternet = hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    return NetworkStatus(
        isOnline = hasInternet,
        isValidated = hasInternet && hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
        isMetered = !hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
        transport = when {
            hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> NetworkTransport.VPN
            hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
            else -> NetworkTransport.OTHER
        },
    )
}
