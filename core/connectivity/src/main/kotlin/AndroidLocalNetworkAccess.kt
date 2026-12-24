package com.usesecuro.core.connectivity

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketException
import java.net.UnknownHostException
import javax.inject.Inject

/** [LocalNetworkAccess] from the active network's routes and the server's resolved addresses. */
internal class AndroidLocalNetworkAccess @Inject constructor(
    @ApplicationContext private val context: Context,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) : LocalNetworkAccess {

    override suspend fun isBlocked(url: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN) return false
        val permission = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK)
        if (permission == PackageManager.PERMISSION_GRANTED) return false
        return withContext(ioDispatcher) {
            val path = activePath()
            val host = hostOf(url)
            path != null && host != null && path.leadsToLocal(host, ::resolve)
        }
    }

    private fun activePath(): NetworkPath? {
        val connectivityManager = context.getSystemService<ConnectivityManager>() ?: return null
        val network = connectivityManager.activeNetwork ?: return null
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return null
        val link = connectivityManager.getLinkProperties(network) ?: return null
        val isVpn = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        return NetworkPath(
            hasLocalNetwork = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                link.canBroadcast(),
            goesThroughVpn = { address -> isVpn && link.routes.any { it.matches(address) } },
            isDirectlyConnected = { address -> !isVpn && link.connectsDirectlyTo(address) },
        )
    }

    /**
     * Android goes by the interface, not by the kind of network: one that can broadcast has a local
     * side, even when the network calls itself mobile data (as the emulator's does).
     */
    private fun LinkProperties.canBroadcast(): Boolean = try {
        interfaceName?.let(NetworkInterface::getByName)?.interfaceAddresses.orEmpty().any { it.broadcast != null }
    } catch (_: SocketException) {
        false
    }

    private fun LinkProperties.connectsDirectlyTo(address: InetAddress): Boolean =
        routes.any { !it.hasGateway() && !it.isDefaultRoute && it.matches(address) }

    /** An unknown host isn't blocked: connecting to it says so on its own. */
    private fun resolve(host: String): List<InetAddress> = try {
        InetAddress.getAllByName(host).toList()
    } catch (_: UnknownHostException) {
        emptyList()
    }
}
