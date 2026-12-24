package com.usesecuro.core.connectivity

/**
 * Whether Android lets the app reach a server on the local network.
 *
 * From Android 17 an app needs `ACCESS_LOCAL_NETWORK`, a permission asked for at runtime, to
 * connect to an address on the Wi-Fi or Ethernet network it is on. Without it Android drops the
 * connection silently: the app only sees a timeout, and nothing arrives at the server. The internet
 * and mobile data aren't affected, so the same server can work away from home and fail at home.
 */
fun interface LocalNetworkAccess {
    /** `true` when [url]'s server is on the network the device is on now and the permission is missing. */
    suspend fun isBlocked(url: String): Boolean
}
