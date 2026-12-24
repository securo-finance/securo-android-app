package com.usesecuro.core.connectivity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class NetworkPathTest {

    private val wifi = path()

    @Test
    fun `private addresses are local on Wi-Fi`() {
        listOf(
            "10.0.0.5",
            "172.16.0.1",
            "172.31.255.254",
            "192.168.1.10",
            "169.254.3.4",
            "100.64.0.1",
            "100.127.255.254",
            "fe80::1",
        ).forEach { assertTrue(it, wifi.isLocal(ip(it))) }
    }

    @Test
    fun `internet addresses and the ones next to the private ranges are not`() {
        listOf(
            "1.1.1.1",
            "11.0.0.1",
            "172.15.0.1",
            "172.32.0.1",
            "192.169.0.1",
            "100.63.255.255",
            "100.128.0.1",
            "2606:4700:4700::1111",
            "127.0.0.1",
        ).forEach { assertFalse(it, wifi.isLocal(ip(it))) }
    }

    @Test
    fun `a public address on the network's own link is local`() {
        val home = path(direct = setOf("2001:db8::10"))

        assertTrue(home.isLocal(ip("2001:db8::10")))
        assertFalse(home.isLocal(ip("2001:db8::11")))
    }

    @Test
    fun `mobile data has no local network`() {
        val mobile = path(local = false)

        assertFalse(mobile.isLocal(ip("192.168.1.10")))
        assertFalse(mobile.leadsToLocal("securo.local") { emptyList() })
    }

    @Test
    fun `an address a VPN carries is not local, the others still are`() {
        val vpn = path(vpn = setOf("192.168.1.10"))

        assertFalse(vpn.isLocal(ip("192.168.1.10")))
        assertTrue(vpn.isLocal(ip("192.168.1.11")))
    }

    @Test
    fun `a name is local when one of its addresses is`() {
        assertTrue(wifi.leadsToLocal("securo.example.com") { listOf(ip("1.1.1.1"), ip("192.168.1.10")) })
        assertFalse(wifi.leadsToLocal("securo.example.com") { listOf(ip("1.1.1.1")) })
        assertFalse(wifi.leadsToLocal("unknown.example.com") { emptyList() })
    }

    @Test
    fun `a dot local name is local without looking it up`() {
        listOf("securo.local", "Securo.LOCAL", "securo.local.").forEach { host ->
            assertTrue(host, wifi.leadsToLocal(host) { error("looked up") })
        }
    }

    @Test
    fun `the host comes from the address`() {
        assertEquals("securo.example.com", hostOf("https://securo.example.com:8443/securo/"))
        assertEquals("192.168.1.10", hostOf("https://192.168.1.10/"))
        assertEquals("fe80::1", hostOf("https://[fe80::1]/"))
        assertNull(hostOf("not an address"))
    }

    private fun ip(address: String): InetAddress = InetAddress.getByName(address)

    private fun path(local: Boolean = true, vpn: Set<String> = emptySet(), direct: Set<String> = emptySet()) =
        NetworkPath(
            hasLocalNetwork = local,
            goesThroughVpn = { it in vpn.map(::ip) },
            isDirectlyConnected = { it in direct.map(::ip) },
        )
}
