package com.usesecuro.feature.onboarding.ui

import com.usesecuro.core.model.ClientCertificate
import com.usesecuro.feature.onboarding.repositoryapi.ConnectionError
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrl
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrlError

/** Onboarding steps, in order. Each step carries everything its screen shows. */
internal sealed interface OnboardingUiState {

    /**
     * @property isConnecting the server is being checked; the form stays on screen, disabled,
     * under the loading dialog.
     * @property failure why the server can't be used, shown as a dialog over the form.
     */
    data class EnterServer(
        val input: String = "",
        val error: ServerUrlError? = null,
        val isConnecting: Boolean = false,
        val failure: OnboardingFailure? = null,
    ) : OnboardingUiState

    /** The server has no accounts yet: create the first (admin) one. */
    data class FirstRunSetup(
        val url: ServerUrl,
        val form: AdminForm,
        val errors: Set<AdminFormError> = emptySet(),
        val isSubmitting: Boolean = false,
        /** Message returned by the server when it rejected the form. */
        val serverMessage: String? = null,
    ) : OnboardingUiState

    data object Completed : OnboardingUiState
}

/** The optional client certificate, shown on the server step as in the Immich app. */
internal data class ClientCertificateUiState(
    val current: ClientCertificate? = null,
    val isWorking: Boolean = false,
    /** A PKCS#12 file was picked; its password is being asked for. */
    val awaitingPassword: Boolean = false,
    val message: ClientCertificateMessage? = null,
)

internal enum class ClientCertificateMessage {
    IMPORTED,
    REMOVED,
    INVALID_FILE_OR_PASSWORD,
    UNAVAILABLE,
}

internal data class AdminForm(
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val currency: String = "",
) {
    /** Never print passwords, even in logs of UI state. */
    override fun toString(): String = "AdminForm(name=$name, email=$email, currency=$currency)"
}

internal enum class AdminFormError {
    INVALID_EMAIL,
    PASSWORD_TOO_SHORT,
    PASSWORDS_DIFFER,
    INVALID_CURRENCY,
}

internal sealed interface OnboardingFailure {
    data class Connection(val error: ConnectionError) : OnboardingFailure
    data object NotSecuro : OnboardingFailure
    data object LocalAuthDisabled : OnboardingFailure
}

internal sealed interface OnboardingAction {
    data class ServerInputChanged(val input: String) : OnboardingAction
    data object Connect : OnboardingAction

    /** Android 17 refused local-network access for the address the user is connecting to. */
    data object LocalNetworkPermissionDenied : OnboardingAction
    data class AdminFormChanged(val form: AdminForm) : OnboardingAction
    data object CreateAdmin : OnboardingAction
    data object Retry : OnboardingAction

    // Client certificate
    data class SystemCertificateChosen(val alias: String) : OnboardingAction
    /** [uri]: the PKCS#12 file the system picker gave. */
    data class CertificateFilePicked(val uri: String) : OnboardingAction
    class CertificatePasswordEntered(val password: CharArray) : OnboardingAction
    data object CertificatePasswordCanceled : OnboardingAction
    data object RemoveClientCertificate : OnboardingAction
    data object ClientCertificateMessageShown : OnboardingAction
}
