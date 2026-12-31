package com.usesecuro.feature.onboarding.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalNetworkConnectTest {

    private val android17 = LOCAL_NETWORK_PERMISSION_API
    private val beforeAndroid17 = LOCAL_NETWORK_PERMISSION_API - 1

    @Test
    fun localAddressOnAndroid17AsksUntilGrantedOrDeclined() {
        assertEquals(
            LocalNetworkConnectDecision.ASK,
            localNetworkConnectDecision("192.168.1.10", android17, permissionGranted = false, alreadyDeclined = false),
        )
        assertEquals(
            LocalNetworkConnectDecision.PROCEED,
            localNetworkConnectDecision("192.168.1.10", android17, permissionGranted = true, alreadyDeclined = false),
        )
        assertEquals(
            LocalNetworkConnectDecision.BLOCKED,
            localNetworkConnectDecision("server.local", android17, permissionGranted = false, alreadyDeclined = true),
        )
    }

    @Test
    fun publicAddressesAndOlderAndroidProceed() {
        assertEquals(
            LocalNetworkConnectDecision.PROCEED,
            localNetworkConnectDecision("securo.example.com", android17, permissionGranted = false, alreadyDeclined = false),
        )
        assertEquals(
            LocalNetworkConnectDecision.PROCEED,
            localNetworkConnectDecision("192.168.1.10", beforeAndroid17, permissionGranted = false, alreadyDeclined = false),
        )
    }

    @Test
    fun invalidLocalAddressStillReachesTheFormError() {
        assertEquals(
            LocalNetworkConnectDecision.PROCEED,
            localNetworkConnectDecision("http://192.168.1.10", android17, permissionGranted = false, alreadyDeclined = false),
        )
    }
}
