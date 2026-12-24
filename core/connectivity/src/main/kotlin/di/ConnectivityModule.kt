package com.usesecuro.core.connectivity.di

import com.usesecuro.core.connectivity.AndroidLocalNetworkAccess
import com.usesecuro.core.connectivity.ConnectivityManagerNetworkMonitor
import com.usesecuro.core.connectivity.LocalNetworkAccess
import com.usesecuro.core.connectivity.NetworkMonitor
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface ConnectivityModule {
    @Binds
    fun bindsNetworkMonitor(networkMonitor: ConnectivityManagerNetworkMonitor): NetworkMonitor

    @Binds
    fun bindsLocalNetworkAccess(localNetworkAccess: AndroidLocalNetworkAccess): LocalNetworkAccess
}
