package com.usesecuro.feature.settings.ui.twofactor

import kotlinx.coroutines.test.runTest
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.settings.repositoryapi.SettingsError
import com.usesecuro.feature.settings.repositoryapi.SettingsResult
import com.usesecuro.feature.settings.repositoryapi.SignedInUser
import com.usesecuro.feature.settings.testing.FakeSettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TwoFactorViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val settings = FakeSettingsRepository()
    private val auth = FakeAuthRepository()

    @Test
    fun settingUpShowsTheSecretAndACodeTurnsItOn() = runTest {
        val viewModel = TwoFactorViewModel(settings, auth)
        viewModel.startSetup()
        assertEquals("JBSWY3DPEHPK3PXP", viewModel.uiState.value.setup?.secret)

        viewModel.enable("123456")

        assertEquals(listOf("123456"), settings.twoFactorCodes)
        assertTrue(viewModel.uiState.value.enabled)
        assertNull(viewModel.uiState.value.setup)
    }

    @Test
    fun turningItOnTurnsFingerprintOff() = runTest {
        auth.fingerprintEnabledFlow.value = true
        val viewModel = TwoFactorViewModel(settings, auth)
        viewModel.startSetup()

        viewModel.enable("123456")

        assertFalse(auth.fingerprintEnabledFlow.value)
        assertEquals(TwoFactorMessage.TurnedOn(fingerprintTurnedOff = true), viewModel.uiState.value.message)
    }

    @Test
    fun aWrongCodeKeepsTheSetupOpen() = runTest {
        val viewModel = TwoFactorViewModel(settings, auth)
        viewModel.startSetup()
        settings.nextTwoFactorResult = SettingsResult.Failure(SettingsError.INVALID_CODE)

        viewModel.enable("000000")

        assertFalse(viewModel.uiState.value.enabled)
        assertEquals("JBSWY3DPEHPK3PXP", viewModel.uiState.value.setup?.secret)
        assertEquals(TwoFactorMessage.Failed(SettingsError.INVALID_CODE, null), viewModel.uiState.value.message)
    }

    @Test
    fun neverAsksForANewSecretWhileItIsOn() = runTest {
        settings.nextUserResult = SettingsResult.Success(SignedInUser("alex@example.com", isTwoFactorEnabled = true))
        settings.nextTwoFactorSetup = SettingsResult.Failure(SettingsError.SERVER_ERROR)
        val viewModel = TwoFactorViewModel(settings, auth)

        viewModel.startSetup()

        assertNull(viewModel.uiState.value.message)
        assertNull(viewModel.uiState.value.setup)
    }

    @Test
    fun turningItOffSendsPasswordAndCode() = runTest {
        settings.nextUserResult = SettingsResult.Success(SignedInUser("alex@example.com", isTwoFactorEnabled = true))
        val viewModel = TwoFactorViewModel(settings, auth)

        viewModel.disable("secret".toCharArray(), "654321")

        assertEquals(listOf("secret"), settings.twoFactorPasswords)
        assertFalse(viewModel.uiState.value.enabled)
    }
}
