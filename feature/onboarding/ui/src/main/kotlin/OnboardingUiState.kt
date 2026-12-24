package com.usesecuro.feature.onboarding.ui

import com.usesecuro.core.model.ClientCertificate
import com.usesecuro.core.model.CustomHeaderError
import com.usesecuro.feature.onboarding.repositoryapi.ConnectionError
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrl
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrlError

/** Onboarding steps, in order. Each step carries everything its screen shows. */
internal sealed interface OnboardingUiState {

    /** Finding out whether a server is already saved. */
    data object Starting : OnboardingUiState

    /**
     * @property fixing the saved server is blocked by a proxy: only its headers can change, and the
     * user can continue offline instead.
     * @property isConnecting the server is being checked; the form stays on screen, disabled,
     * under the loading dialog.
     * @property failure why the server can't be used, shown as a dialog over the form.
     * @property headers the optional custom headers being typed; none hides their section.
     * @property headerErrors what is wrong with each header, by its [HeaderField.id].
     */
    data class EnterServer(
        val input: String = "",
        val error: ServerUrlError? = null,
        val isConnecting: Boolean = false,
        val failure: OnboardingFailure? = null,
        val headers: List<HeaderField> = emptyList(),
        val headerErrors: Map<Int, CustomHeaderError> = emptyMap(),
        val fixing: Boolean = false,
    ) : OnboardingUiState

    /** The server has no accounts yet: create the first (admin) one. */
    data class FirstRunSetup(
        val url: ServerUrl,
        val form: AdminForm,
        val headers: List<HeaderField> = emptyList(),
        val errors: Set<AdminFormError> = emptySet(),
        val isSubmitting: Boolean = false,
        /** Message returned by the server when it rejected the form. */
        val serverMessage: String? = null,
    ) : OnboardingUiState

    data object Completed : OnboardingUiState
}

/**
 * One custom header as typed. The value is a secret: [toString] never prints it.
 *
 * @property hasSavedValue a value is saved for it, used while [value] is empty. It isn't in here, so
 * the screen can't show it.
 */
internal data class HeaderField(
    val id: Int,
    val name: String = "",
    val value: String = "",
    val hasSavedValue: Boolean = false,
) {
    val isBlank: Boolean get() = name.isBlank() && value.isBlank() && !hasSavedValue

    /** Without the spaces a paste brings along. */
    fun trimmed(): HeaderField = copy(name = name.trim(), value = value.trim())

    override fun toString(): String = "HeaderField(id=$id, name=$name, value=██, hasSavedValue=$hasSavedValue)"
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
    data class AdminFormChanged(val form: AdminForm) : OnboardingAction
    data object CreateAdmin : OnboardingAction
    data object Retry : OnboardingAction
    data object ContinueOffline : OnboardingAction

    data object HeaderAdded : OnboardingAction
    data class HeaderChanged(val header: HeaderField) : OnboardingAction
    data class HeaderRemoved(val id: Int) : OnboardingAction

    // Client certificate
    data class SystemCertificateChosen(val alias: String) : OnboardingAction
    /** [uri]: the PKCS#12 file the system picker gave. */
    data class CertificateFilePicked(val uri: String) : OnboardingAction
    class CertificatePasswordEntered(val password: CharArray) : OnboardingAction
    data object CertificatePasswordCanceled : OnboardingAction
    data object RemoveClientCertificate : OnboardingAction
    data object ClientCertificateMessageShown : OnboardingAction
}
