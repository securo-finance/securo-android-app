package com.usesecuro.core.connectivity

import kotlinx.coroutines.flow.Flow

/** Reports the device's internet connectivity to the whole app (spec section 4). */
interface NetworkMonitor {
    /** `true` when a network with internet capability is connected. */
    val isOnline: Flow<Boolean>

    /** Detailed state of the default network. */
    val status: Flow<NetworkStatus>
}

data class NetworkStatus(
    /** A network with `NET_CAPABILITY_INTERNET` is connected. */
    val isOnline: Boolean,
    /** Android confirmed that the network actually reaches the internet (`NET_CAPABILITY_VALIDATED`). */
    val isValidated: Boolean,
    /** Traffic may cost the user money; sync can defer large pulls. */
    val isMetered: Boolean,
    val transport: NetworkTransport,
) {
    companion object {
        val Offline = NetworkStatus(
            isOnline = false,
            isValidated = false,
            isMetered = false,
            transport = NetworkTransport.NONE,
        )
    }
}

enum class NetworkTransport {
    NONE,
    WIFI,
    CELLULAR,
    ETHERNET,
    VPN,
    OTHER,
}
