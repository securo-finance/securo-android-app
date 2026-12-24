package com.usesecuro.securoapp

import app.cash.turbine.test
import com.usesecuro.core.connectivity.LocalNetworkAccess
import com.usesecuro.core.connectivity.NetworkTransport
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.security.vault.TokenVault
import com.usesecuro.core.session.SessionDataOwner
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.core.testing.connectivity.FakeNetworkMonitor
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.core.testing.security.InMemoryVaultKeyProvider
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.securoapp.ui.LocalNetworkViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Base64

class LocalNetworkViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val session by lazy {
        SessionManager(
            vault = TokenVault(InMemoryVaultKeyProvider(), folder.newFile(), Dispatchers.Unconfined),
            clock = { 0 },
            appScope = TestScope(),
            dataCleaners = emptySet(),
            dataOwner = object : SessionDataOwner {
                override var userId: String? = null
            },
        )
    }
    private val mobileData = FakeNetworkMonitor.OnlineWifi.copy(transport = NetworkTransport.CELLULAR)
    private val network = FakeNetworkMonitor(mobileData)
    private val sync = CountingSyncRequester()
    private var blocked = false
    private val access = LocalNetworkAccess { blocked }

    @Test
    fun `arriving home shows the notice, allowing it hides it and syncs`() = runTest {
        session.signIn(token())
        val viewModel = viewModel(ServerConfig(baseUrl = "https://securo.home.example/"))

        viewModel.isBlocked.test {
            assertFalse(awaitItem())

            blocked = true
            network.setStatus(FakeNetworkMonitor.OnlineWifi)
            assertTrue(awaitItem())
            assertEquals(0, sync.requests)

            blocked = false
            viewModel.onAllowed()
            assertFalse(awaitItem())
            assertEquals(1, sync.requests)
        }
    }

    @Test
    fun `signed out, allowing it has nothing to sync`() = runTest {
        viewModel(ServerConfig(baseUrl = "https://securo.home.example/")).onAllowed()

        assertEquals(0, sync.requests)
    }

    @Test
    fun `without a server there is nothing to allow`() = runTest {
        blocked = true

        viewModel(server = null).isBlocked.test {
            assertFalse(awaitItem())
            expectNoEvents()
        }
    }

    private fun viewModel(server: ServerConfig?) =
        LocalNetworkViewModel(FakeServerConfigDataSource(server), network, access, sync, session)

    private fun token(): String {
        val payload = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"sub":"u1","exp":3600}""".toByteArray())
        return "e30.$payload.signature"
    }

    private class CountingSyncRequester : SyncRequester {
        var requests = 0
            private set

        override fun requestSync() {
            requests++
        }

        override fun schedulePeriodicSync() = Unit
    }
}
