package com.usesecuro.feature.onboarding.ui

import app.cash.turbine.test
import com.usesecuro.core.model.ClientCertificate
import com.usesecuro.core.model.CustomHeader
import com.usesecuro.core.model.CustomHeaderError
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.onboarding.repositoryapi.ClientCertificateResult
import com.usesecuro.feature.onboarding.repositoryapi.ConnectionError
import com.usesecuro.feature.onboarding.repositoryapi.ServerCheckResult
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrlError
import com.usesecuro.feature.onboarding.testing.FakeOnboardingRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.testing.files.FakeDocumentFiles
import org.junit.Test
import java.util.Locale

class OnboardingViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeOnboardingRepository()
    private val files = FakeDocumentFiles().apply {
        put("content://alex.p12", "alex.p12", byteArrayOf(1, 2, 3))
        put("content://huge.p12", "huge.p12", ByteArray(256 * 1024 + 1))
    }
    private lateinit var viewModel: OnboardingViewModel

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
        viewModel = OnboardingViewModel(repository, files)
    }

    private val state get() = viewModel.uiState.value

    private fun connectTo(input: String) {
        viewModel.onAction(OnboardingAction.ServerInputChanged(input))
        viewModel.onAction(OnboardingAction.Connect)
    }

    @Test
    fun insecureUrlShowsErrorAndStaysOnServerStep() {
        connectTo("http://securo.lan")

        assertEquals(OnboardingUiState.EnterServer("http://securo.lan", ServerUrlError.INSECURE_SCHEME), state)
    }

    @Test
    fun serverStepStaysUpAndLockedWhileConnecting() = runTest {
        val gate = CompletableDeferred<Unit>()
        repository.serverCheckGate = gate
        connectTo("securo.lan")

        assertEquals(OnboardingUiState.EnterServer("securo.lan", isConnecting = true), state)
        // Typing and a second Connect are ignored until the check ends.
        viewModel.onAction(OnboardingAction.ServerInputChanged("other.lan"))
        viewModel.onAction(OnboardingAction.Connect)
        assertEquals(OnboardingUiState.EnterServer("securo.lan", isConnecting = true), state)

        gate.complete(Unit)
        assertEquals(OnboardingUiState.Completed, state)
    }

    @Test
    fun existingServerIsSavedAndCompletes() = runTest {
        connectTo("securo.lan")

        assertEquals(OnboardingUiState.Completed, state)
        assertEquals("https://securo.lan/", repository.serverConfig.first()!!.baseUrl)
    }

    private fun addHeader(name: String, value: String) {
        viewModel.onAction(OnboardingAction.HeaderAdded)
        val added = (state as OnboardingUiState.EnterServer).headers.last()
        viewModel.onAction(OnboardingAction.HeaderChanged(added.copy(name = name, value = value)))
    }

    @Test
    fun headersAreCheckedWithTheServerAndSavedTrimmed() = runTest {
        addHeader(" X-Key ", "s3cret\n")
        viewModel.onAction(OnboardingAction.HeaderAdded) // Left empty: ignored.
        connectTo("securo.lan")

        val sent = listOf(CustomHeader("X-Key", "s3cret"))
        assertEquals(OnboardingUiState.Completed, state)
        assertEquals(listOf(sent), repository.checkedHeaders)
        assertEquals(sent, repository.serverConfig.first()!!.customHeaders)
    }

    @Test
    fun aHeaderTheAppSetsStopsTheConnectionUntilItChanges() {
        addHeader("X-Key", "a")
        addHeader("Authorization", "b")
        connectTo("securo.lan")

        val step = state as OnboardingUiState.EnterServer
        val refused = step.headers.last()
        assertEquals(mapOf(refused.id to CustomHeaderError.RESERVED_NAME), step.headerErrors)
        assertTrue(repository.checkedHeaders.isEmpty())

        viewModel.onAction(OnboardingAction.HeaderRemoved(refused.id))
        assertEquals(listOf("X-Key"), (state as OnboardingUiState.EnterServer).headers.map { it.name })
        assertTrue((state as OnboardingUiState.EnterServer).headerErrors.isEmpty())
    }

    @Test
    fun aBlockingProxyKeepsTheHeadersForEditing() {
        repository.nextServerCheckResult = ServerCheckResult.Failure(ConnectionError.PROXY_BLOCKED)
        addHeader("X-Key", "old")
        connectTo("securo.lan")

        val step = state as OnboardingUiState.EnterServer
        assertEquals(OnboardingFailure.Connection(ConnectionError.PROXY_BLOCKED), step.failure)
        assertEquals("old", step.headers.single().value)
        assertFalse("old" in step.toString())
    }

    private val savedServer = ServerConfig(
        "https://securo.lan/",
        listOf(CustomHeader("X-Id", "app"), CustomHeader("X-Key", "old-secret")),
    )

    /** Setup opened over the app because a proxy blocks the saved server. */
    private fun openWithSavedServer(server: ServerConfig = savedServer): OnboardingUiState.EnterServer {
        repository.serverConfigFlow.value = server
        viewModel = OnboardingViewModel(repository, files)
        return state as OnboardingUiState.EnterServer
    }

    @Test
    fun aSavedServerOpensFilledInWithoutItsSecrets() {
        val step = openWithSavedServer()

        assertTrue(step.fixing)
        assertEquals("https://securo.lan/", step.input)
        assertEquals(listOf("X-Id", "X-Key"), step.headers.map { it.name })
        assertTrue(step.headers.all { it.hasSavedValue && it.value.isEmpty() })
        viewModel.onAction(OnboardingAction.ServerInputChanged("other.lan"))
        assertEquals(step, state)
    }

    @Test
    fun aValueLeftEmptyKeepsTheSavedOne() = runTest {
        val step = openWithSavedServer()
        viewModel.onAction(OnboardingAction.HeaderChanged(step.headers.last().copy(value = "new-secret")))
        viewModel.onAction(OnboardingAction.Connect)

        assertEquals(OnboardingUiState.Completed, state)
        val expected = listOf(CustomHeader("X-Id", "app"), CustomHeader("X-Key", "new-secret"))
        assertEquals(savedServer.copy(customHeaders = expected), repository.serverConfig.first())
    }

    @Test
    fun aSavedHeaderCanBeRemovedAndANewOneGetsNoSavedValue() = runTest {
        val step = openWithSavedServer()
        viewModel.onAction(OnboardingAction.HeaderRemoved(step.headers.last().id))
        // Takes the removed header's id: its saved value must not come along.
        addHeader("X-New", "")
        viewModel.onAction(OnboardingAction.Connect)

        val added = (state as OnboardingUiState.EnterServer).headers.last()
        assertEquals(mapOf(added.id to CustomHeaderError.INVALID_VALUE), (state as OnboardingUiState.EnterServer).headerErrors)
        assertTrue(repository.checkedHeaders.isEmpty())
    }

    @Test
    fun headersThatStillDontWorkLeaveTheSavedServerAlone() = runTest {
        // A login page at the saved address itself: the proxy's, not another website.
        repository.nextServerCheckResult = ServerCheckResult.NotSecuro
        openWithSavedServer()
        viewModel.onAction(OnboardingAction.Connect)

        val step = state as OnboardingUiState.EnterServer
        assertEquals(OnboardingFailure.Connection(ConnectionError.PROXY_BLOCKED), step.failure)
        assertTrue(step.fixing)
        assertEquals(savedServer, repository.serverConfig.first())
    }

    @Test
    fun aNewProxyStartsWithAnEmptyHeaderAndCanWait() {
        val step = openWithSavedServer(ServerConfig("https://securo.lan/"))
        assertEquals(listOf(HeaderField(1)), step.headers)

        viewModel.onAction(OnboardingAction.ContinueOffline)

        assertEquals(1, repository.continuedOffline)
    }

    @Test
    fun creatingTheFirstAccountKeepsTheHeaders() = runTest {
        repository.nextServerCheckResult = ServerCheckResult.Compatible(FakeOnboardingRepository.FreshServer)
        addHeader("X-Key", "s3cret")
        connectTo("securo.lan")
        val form = AdminForm("Alex", "alex@example.com", "correct horse", "correct horse", "USD")
        viewModel.onAction(OnboardingAction.AdminFormChanged(form))
        viewModel.onAction(OnboardingAction.CreateAdmin)

        assertEquals(OnboardingUiState.Completed, state)
        assertEquals(listOf(CustomHeader("X-Key", "s3cret")), repository.serverConfig.first()!!.customHeaders)
    }

    @Test
    fun untrustedServerFailsAndCanBeRetriedWithSameInput() {
        repository.nextServerCheckResult = ServerCheckResult.Failure(ConnectionError.UNTRUSTED_CERTIFICATE)
        connectTo("securo.lan")

        assertEquals(
            OnboardingUiState.EnterServer(
                "securo.lan",
                failure = OnboardingFailure.Connection(ConnectionError.UNTRUSTED_CERTIFICATE),
            ),
            state,
        )

        viewModel.onAction(OnboardingAction.Retry)
        assertEquals(OnboardingUiState.EnterServer("securo.lan"), state)
    }

    @Test
    fun freshServerAsksForFirstAccountWithLocaleCurrency() {
        repository.nextServerCheckResult = ServerCheckResult.Compatible(FakeOnboardingRepository.FreshServer)
        connectTo("securo.lan")

        assertEquals("USD", (state as OnboardingUiState.FirstRunSetup).form.currency)
    }

    @Test
    fun invalidAdminFormIsNotSent() {
        repository.nextServerCheckResult = ServerCheckResult.Compatible(FakeOnboardingRepository.FreshServer)
        connectTo("securo.lan")
        viewModel.onAction(
            OnboardingAction.AdminFormChanged(
                AdminForm(email = "not-an-email", password = "short", confirmPassword = "other", currency = "XYZ"),
            ),
        )
        viewModel.onAction(OnboardingAction.CreateAdmin)

        assertEquals(AdminFormError.entries.toSet(), (state as OnboardingUiState.FirstRunSetup).errors)
        assertTrue(repository.createdAdmins.isEmpty())
    }

    @Test
    fun validAdminFormCreatesAccountAndCompletes() {
        repository.nextServerCheckResult = ServerCheckResult.Compatible(FakeOnboardingRepository.FreshServer)
        connectTo("securo.lan")
        viewModel.onAction(
            OnboardingAction.AdminFormChanged(
                AdminForm(
                    name = " Alex ",
                    email = "alex@example.com",
                    password = "correct horse",
                    confirmPassword = "correct horse",
                    currency = "eur",
                ),
            ),
        )
        viewModel.onAction(OnboardingAction.CreateAdmin)

        assertEquals(OnboardingUiState.Completed, state)
        val request = repository.createdAdmins.single()
        assertEquals("Alex", request.name)
        assertEquals("EUR", request.currency)
        assertEquals("en", request.language)
    }

    @Test
    fun pickedCertificateFileAsksForPasswordThenImports() = runTest {
        viewModel.clientCertificate.test {
            viewModel.onAction(OnboardingAction.CertificateFilePicked("content://alex.p12"))
            assertTrue(expectMostRecentItem().awaitingPassword)

            viewModel.onAction(OnboardingAction.CertificatePasswordEntered("s3cret".toCharArray()))

            val imported = expectMostRecentItem()
            assertEquals(FakeOnboardingRepository.ImportedCertificate, imported.current)
            assertEquals(ClientCertificateMessage.IMPORTED, imported.message)
            assertEquals(listOf("s3cret"), repository.importPasswords)
        }
    }

    @Test
    fun wrongPasswordIsReported() = runTest {
        repository.nextImportResult = ClientCertificateResult.Invalid
        viewModel.clientCertificate.test {
            viewModel.onAction(OnboardingAction.CertificateFilePicked("content://alex.p12"))
            viewModel.onAction(OnboardingAction.CertificatePasswordEntered("wrong".toCharArray()))

            val state = expectMostRecentItem()
            assertEquals(ClientCertificateMessage.INVALID_FILE_OR_PASSWORD, state.message)
            assertEquals(null, state.current)
        }
    }

    @Test
    fun aFileTooLargeOrUnreadableIsRefusedWithoutAskingForAPassword() = runTest {
        files.problems["content://gone.p12"] = FileProblem.UNREADABLE
        viewModel.clientCertificate.test {
            viewModel.onAction(OnboardingAction.CertificateFilePicked("content://huge.p12"))
            val tooLarge = expectMostRecentItem()
            assertEquals(ClientCertificateMessage.INVALID_FILE_OR_PASSWORD, tooLarge.message)
            assertFalse(tooLarge.awaitingPassword)

            viewModel.onAction(OnboardingAction.ClientCertificateMessageShown)
            viewModel.onAction(OnboardingAction.CertificateFilePicked("content://gone.p12"))
            assertEquals(ClientCertificateMessage.INVALID_FILE_OR_PASSWORD, expectMostRecentItem().message)
            assertTrue(repository.importPasswords.isEmpty())
        }
    }

    @Test
    fun systemCertificateCanBeChosenAndRemoved() = runTest {
        viewModel.clientCertificate.test {
            viewModel.onAction(OnboardingAction.SystemCertificateChosen("alex-phone"))
            assertEquals(ClientCertificate.Source.SYSTEM, expectMostRecentItem().current?.source)

            viewModel.onAction(OnboardingAction.RemoveClientCertificate)
            val removed = expectMostRecentItem()
            assertEquals(null, removed.current)
            assertEquals(ClientCertificateMessage.REMOVED, removed.message)
        }
    }
}
