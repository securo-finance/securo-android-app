package com.usesecuro.feature.accounts.ui

import app.cash.turbine.test
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.testing.connectivity.FakeNetworkMonitor
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.repositoryapi.AccountsError
import com.usesecuro.feature.accounts.repositoryapi.AccountsResult
import com.usesecuro.feature.accounts.repositoryapi.CreditCardDetails
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository.Companion.account
import com.usesecuro.feature.accounts.ui.detail.AccountDetailAction
import com.usesecuro.feature.accounts.ui.detail.AccountDetailViewModel
import com.usesecuro.feature.accounts.ui.editor.AccountEditorViewModel
import com.usesecuro.feature.accounts.ui.editor.AccountForm
import com.usesecuro.feature.accounts.ui.editor.AccountFormError
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.feature.accounts.ui.list.AccountSection
import com.usesecuro.feature.accounts.ui.list.ConnectionHealth
import com.usesecuro.feature.accounts.ui.list.AccountsViewModel
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.connections.repositoryapi.BankProvider
import com.usesecuro.feature.connections.repositoryapi.ConnectionStatus
import com.usesecuro.feature.connections.repositoryapi.ConnectFlow
import com.usesecuro.feature.connections.repositoryapi.ConnectionsError
import com.usesecuro.feature.connections.repositoryapi.ConnectionsResult
import com.usesecuro.feature.connections.testing.FakeConnectionsRepository
import com.usesecuro.feature.dashboard.testing.FakeDashboardRepository
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

class AccountsUiTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val connections = FakeConnectionsRepository()
    private val repository = FakeAccountsRepository()

    // --- List ---

    @Test
    fun listGroupsManualThenInstitutionsAndSeparatesClosed() = runTest {
        repository.accounts.value = listOf(
            account(id = "1", name = "Wallet"),
            account(id = "2", name = "Conta", isBankConnected = true, institutionName = "Nubank"),
            account(id = "3", name = "Old", isClosed = true),
        )
        val viewModel = AccountsViewModel(
            repository,
            FakeNetworkMonitor(),
            FakeDashboardRepository(),
            connections,
        ) { LocalDate(2026, 9, 1) }

        viewModel.uiState.test {
            val state = expectMostRecentItem()
            assertEquals(
                listOf("1"),
                (state.sections[0] as AccountSection.Manual).rows.map { it.account.id })
            assertEquals("Nubank", (state.sections[1] as AccountSection.Institution).name)
            assertEquals(listOf("3"), state.closed.map { it.account.id })
        }
    }

    @Test
    fun bankSectionsShowTheirConnectionsHealth() = runTest {
        repository.accounts.value = listOf(
            account(id = "1", name = "Conta", isBankConnected = true, institutionName = "Inter", connectionId = "c1"),
            account(id = "2", name = "Card", isBankConnected = true, institutionName = "Nubank", connectionId = "c2"),
            account(id = "3", name = "Savings", isBankConnected = true, institutionName = "Nubank", connectionId = "c3"),
        )
        connections.connectionsResult = ConnectionsResult.Success(
            listOf(
                FakeConnectionsRepository.connection("c1", status = ConnectionStatus.EXPIRED),
                FakeConnectionsRepository.connection("c2").copy(lastSyncAt = 2_000L),
                FakeConnectionsRepository.connection("c3").copy(lastSyncAt = 1_000L),
            ),
        )
        val viewModel = AccountsViewModel(repository, FakeNetworkMonitor(), FakeDashboardRepository(), connections) { LocalDate(2026, 9, 1) }

        viewModel.uiState.test {
            val sections = expectMostRecentItem().sections.filterIsInstance<AccountSection.Institution>().associateBy { it.name }
            // A broken connection asks to reconnect; healthy ones show the oldest sync, the section's freshness.
            assertEquals(ConnectionHealth.NeedsReconnect, sections.getValue("Inter").health)
            assertEquals(ConnectionHealth.Synced(1_000L), sections.getValue("Nubank").health)
        }
    }

    @Test
    fun aFailedConnectionsReadShowsNoHealth() = runTest {
        repository.accounts.value = listOf(account(id = "1", isBankConnected = true, institutionName = "Inter", connectionId = "c1"))
        connections.connectionsResult = ConnectionsResult.Failure(ConnectionsError.OFFLINE)
        val viewModel = AccountsViewModel(repository, FakeNetworkMonitor(), FakeDashboardRepository(), connections) { LocalDate(2026, 9, 1) }

        viewModel.uiState.test {
            assertNull((expectMostRecentItem().sections.single() as AccountSection.Institution).health)
        }
    }

    @Test
    fun pullToRefreshRereadsTheConnections() = runTest {
        repository.accounts.value = listOf(account(id = "1", isBankConnected = true, institutionName = "Inter", connectionId = "c1"))
        connections.connectionsResult = ConnectionsResult.Success(listOf(FakeConnectionsRepository.connection("c1")))
        val viewModel = AccountsViewModel(repository, FakeNetworkMonitor(), FakeDashboardRepository(), connections) { LocalDate(2026, 9, 1) }

        viewModel.uiState.test {
            expectMostRecentItem()
            connections.connectionsResult = ConnectionsResult.Success(
                listOf(FakeConnectionsRepository.connection("c1", status = ConnectionStatus.ERROR)),
            )
            viewModel.refresh(showProgress = true)
            assertEquals(
                ConnectionHealth.NeedsReconnect,
                (expectMostRecentItem().sections.single() as AccountSection.Institution).health,
            )
        }
    }

    @Test
    fun creditCardDueDateBecomesDaysLeft() = runTest {
        repository.accounts.value = listOf(
            account(type = AccountType.CREDIT_CARD).copy(
                creditCard = CreditCardDetails(
                    null,
                    null,
                    5,
                    12,
                    null,
                    LocalDate(2026, 10, 1),
                    null,
                    null
                ),
            ),
        )
        val viewModel = AccountsViewModel(
            repository,
            FakeNetworkMonitor(),
            FakeDashboardRepository(),
            connections,
        ) { LocalDate(2026, 9, 1) }.apply {
            today = { java.time.LocalDate.of(2026, 9, 26) }
        }

        viewModel.uiState.test {
            assertEquals(
                5,
                (expectMostRecentItem().sections.single() as AccountSection.Manual).rows.single().dueInDays
            )
        }
    }

    @Test
    fun failedRefreshKeepsCachedListAndReportsError() = runTest {
        repository.accounts.value = listOf(account())
        repository.nextRefreshResult = AccountsResult.Failure(AccountsError.OFFLINE)
        val viewModel = AccountsViewModel(
            repository,
            FakeNetworkMonitor(),
            FakeDashboardRepository(),
            connections,
        ) { LocalDate(2026, 9, 1) }

        viewModel.uiState.test {
            val state = expectMostRecentItem()
            assertEquals(AccountsError.OFFLINE, state.refreshError)
            assertEquals(1, state.sections.single().rows.size)
        }
    }

    @Test
    fun connectABankIsOfferedOnlyWhenTheServerHasAProviderReady() = runTest {
        val unconfigured = BankProvider("pluggy", "Pluggy", ConnectFlow.WIDGET, configured = false, supportsAssetSync = false)
        // The fake's default providers are set up; then none is, then the server can't be reached.
        listOf(
            null to true,
            ConnectionsResult.Success(listOf(unconfigured)) to false,
            ConnectionsResult.Failure(ConnectionsError.OFFLINE) to false,
        ).forEach { (providers, expected) ->
            providers?.let { connections.providersResult = it }
            val viewModel = AccountsViewModel(
                repository,
                FakeNetworkMonitor(),
                FakeDashboardRepository(),
                connections,
            ) { LocalDate(2026, 9, 1) }
            viewModel.uiState.test {
                assertEquals(expected, expectMostRecentItem().canConnectBank)
            }
        }
    }

    // --- Detail ---

    @Test
    fun closeFailureIsShownAndAccountStaysOpen() = runTest {
        repository.accounts.value = listOf(account())
        repository.nextServerActionResult = AccountsResult.Failure(AccountsError.OFFLINE)
        val viewModel = AccountDetailViewModel("acc-1", repository)

        viewModel.uiState.test {
            viewModel.onAction(AccountDetailAction.Close)
            val state = expectMostRecentItem()
            assertEquals(AccountsError.OFFLINE, state.message)
            assertEquals(false, state.account!!.isClosed)
        }
    }

    @Test
    fun deleteLeavesTheScreen() = runTest {
        repository.accounts.value = listOf(account())
        val viewModel = AccountDetailViewModel("acc-1", repository)

        viewModel.uiState.test {
            viewModel.onAction(AccountDetailAction.Delete)
            assertTrue(expectMostRecentItem().isDeleted)
            assertEquals(listOf("acc-1"), repository.deleted)
        }
    }

    // --- Editor ---

    private fun editor(id: String? = null) =
        AccountEditorViewModel(id, repository, FakeAuthRepository())

    @Test
    fun newAccountDefaultsToPrimaryCurrency() = runTest {
        repository.primaryCurrency.value = CurrencyCode("BRL")
        val viewModel = editor()

        viewModel.uiState.test {
            assertEquals("BRL", expectMostRecentItem().form.currency)
        }
    }

    @Test
    fun invalidFormIsNotSaved() = runTest {
        val viewModel = editor()
        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.onFormChange(
                AccountForm(
                    name = " ",
                    type = AccountType.CREDIT_CARD,
                    currency = "XYZ",
                    openingBalance = "abc",
                    statementCloseDay = "40",
                ),
            )
            viewModel.save()

            assertEquals(
                setOf(
                    AccountFormError.NAME_REQUIRED,
                    AccountFormError.INVALID_BALANCE,
                    AccountFormError.INVALID_CURRENCY,
                    AccountFormError.INVALID_CLOSE_DAY,
                ),
                expectMostRecentItem().errors,
            )
            assertTrue(repository.created.isEmpty())
        }
    }

    @Test
    fun validFormCreatesAccountWithParsedAmounts() = runTest {
        val viewModel = editor()
        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.onFormChange(
                AccountForm(
                    name = "Visa",
                    type = AccountType.CREDIT_CARD,
                    currency = "USD",
                    openingBalance = "1.234,56",
                    creditLimit = "5000",
                    paymentDueDay = "10",
                ),
            )
            viewModel.save()

            assertTrue(expectMostRecentItem().isSaved)
            val draft = repository.created.single()
            assertEquals(BigDecimal("1234.56"), draft.openingBalance)
            assertEquals(BigDecimal("5000.00"), draft.creditLimit)
            assertEquals(10, draft.paymentDueDay)
            assertEquals("local-1", viewModel.savedAccountId)
        }
    }

    @Test
    fun cardFieldsAreDroppedForOtherTypes() = runTest {
        val viewModel = editor()
        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.onFormChange(
                AccountForm(
                    name = "Savings",
                    type = AccountType.SAVINGS,
                    currency = "USD",
                    creditLimit = "5000"
                )
            )
            viewModel.save()
            expectMostRecentItem()
        }
        assertNull(repository.created.single().creditLimit)
    }

    @Test
    fun editingLoadsExistingValues() = runTest {
        repository.accounts.value = listOf(account(name = "Conta", isBankConnected = true))
        val viewModel = editor("acc-1")

        viewModel.uiState.test {
            val state = expectMostRecentItem()
            assertEquals("Conta", state.form.name)
            assertTrue(state.isBankConnected)
            assertTrue(!state.isNew)
        }
    }

    @Test
    fun parsesAmountsInCommonFormats() {
        assertEquals(BigDecimal("1234.56"), parseAmount("1,234.56"))
        assertEquals(BigDecimal("1234.56"), parseAmount("1.234,56"))
        assertEquals(BigDecimal("-50.00"), parseAmount("-50"))
        // A single separator is always the decimal point: three decimals are refused, never
        // read as a thousand.
        assertEquals(null, parseAmount("1.234"))
        assertEquals(BigDecimal("12.50"), parseAmount("12,5"))
        assertEquals(null, parseAmount("99999999999999"))
        assertEquals(BigDecimal("9999999999999.99"), parseAmount("9999999999999.99"))
        assertNull(parseAmount("12.345.678,999"))
        assertNull(parseAmount(""))
    }

}
