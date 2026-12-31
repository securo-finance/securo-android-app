package com.usesecuro.feature.onboarding.repositoryapi

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkHostTest {

    @Test
    fun localAddressesNeedPermission() {
        listOf(
            "192.168.1.10",
            "10.1.2.3",
            "172.16.0.1",
            "172.31.255.255",
            "169.254.12.4",
            "100.64.0.1",
            "100.127.255.254",
            "server.local",
            "https://192.168.1.10:8443/securo",
        ).forEach { address ->
            assertTrue(address, requiresLocalNetworkPermission(address))
        }
    }

    @Test
    fun otherAddressesDoNot() {
        listOf(
            "8.8.8.8",
            "172.15.5.5",
            "172.32.0.1",
            "100.63.255.255",
            "100.128.0.1",
            "127.0.0.1",
            "localhost",
            "securo.example.com",
            "http://192.168.1.10",
        ).forEach { address ->
            assertFalse(address, requiresLocalNetworkPermission(address))
        }
    }
}
