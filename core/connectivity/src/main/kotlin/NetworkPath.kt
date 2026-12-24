package com.usesecuro.core.connectivity

import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI

/** What decides whether an address is on the local network, read from the device's active network. */
internal class NetworkPath(
    /** Whether the network has a local side, like Wi-Fi and Ethernet; mobile data has none. */
    val hasLocalNetwork: Boolean,
    /** Whether a VPN carries traffic to the address; Android leaves that traffic alone. */
    val goesThroughVpn: (InetAddress) -> Boolean,
    /** Whether the network reaches the address directly, with no router in between. */
    val isDirectlyConnected: (InetAddress) -> Boolean,
) {
    /**
     * Android's own definition of a local address:
     * https://developer.android.com/privacy-and-security/local-network-definition
     */
    fun isLocal(address: InetAddress): Boolean = when {
        !hasLocalNetwork || address.isLoopbackAddress || goesThroughVpn(address) -> false
        address.isLinkLocalAddress || isDirectlyConnected(address) -> true
        else -> address is Inet4Address && (address.isSiteLocalAddress || address.isSharedAddress())
    }
}

/** 100.64.0.0/10, the range providers (and some home networks) share behind one public address. */
private fun Inet4Address.isSharedAddress(): Boolean {
    val (first, second) = address.map { it.toUByte().toInt() }
    return first == SHARED_FIRST_BYTE && second in SHARED_SECOND_BYTES
}

private const val SHARED_FIRST_BYTE = 100
private val SHARED_SECOND_BYTES = 64..127
private const val MDNS_SUFFIX = ".local"

/**
 * Whether [host] is on the local network. A `.local` name is found by asking the local network
 * itself, which also needs the permission, so it isn't looked up.
 */
internal fun NetworkPath.leadsToLocal(host: String, resolve: (String) -> List<InetAddress>): Boolean =
    if (host.removeSuffix(".").endsWith(MDNS_SUFFIX, ignoreCase = true)) hasLocalNetwork else resolve(host).any(::isLocal)

/** [url]'s host, an IPv6 address without its brackets; `null` when it isn't an address. */
internal fun hostOf(url: String): String? =
    runCatching { URI(url).host }.getOrNull()?.removeSurrounding("[", "]")?.ifEmpty { null }
