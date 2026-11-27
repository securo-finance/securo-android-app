package com.usesecuro.core.testing.connectivity

import com.usesecuro.core.connectivity.NetworkMonitor
import com.usesecuro.core.connectivity.NetworkStatus
import com.usesecuro.core.connectivity.NetworkTransport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeNetworkMonitor(initialStatus: NetworkStatus = OnlineWifi) : NetworkMonitor {
    private val statusFlow = MutableStateFlow(initialStatus)

    override val status: Flow<NetworkStatus> = statusFlow

    override val isOnline: Flow<Boolean> = statusFlow.map { it.isOnline }

    fun setStatus(status: NetworkStatus) {
        statusFlow.value = status
    }

    fun setOnline(isOnline: Boolean) {
        statusFlow.value = if (isOnline) OnlineWifi else NetworkStatus.Offline
    }

    companion object {
        val OnlineWifi = NetworkStatus(
            isOnline = true,
            isValidated = true,
            isMetered = false,
            transport = NetworkTransport.WIFI,
        )
    }
}
