package com.usesecuro.core.security.biometric

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.crypto.Cipher
import javax.inject.Inject
import kotlin.coroutines.resume

/**
 * Authenticators allowed for vault keys (AUTH-2): strong biometrics, or the device PIN, pattern or
 * password. Android only allows the device credential with a `CryptoObject` from API 30.
 */
private val CryptoAuthenticators: Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) BIOMETRIC_STRONG or DEVICE_CREDENTIAL else BIOMETRIC_STRONG

enum class BiometricAvailability {
    AVAILABLE,

    /** Supported, but the user has not set up a fingerprint, face or screen lock yet. */
    NOT_ENROLLED,
    UNAVAILABLE,
}

class BiometricAvailabilityChecker @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun availability(): BiometricAvailability =
        when (BiometricManager.from(context).canAuthenticate(CryptoAuthenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability.NOT_ENROLLED
            else -> BiometricAvailability.UNAVAILABLE
        }

    /**
     * The phone has a PIN, pattern or password. Without one, [confirmIdentity] returns
     * [IdentityCheckResult.Unavailable] and every step-up check passes silently (spec AUTH-3).
     */
    fun isDeviceSecure(): Boolean =
        ContextCompat.getSystemService(context, KeyguardManager::class.java)?.isDeviceSecure == true
}

data class BiometricPromptText(
    val title: String,
    val subtitle: String? = null,
    /** Shown only when the device credential is not an option (API 29). */
    val negativeButton: String,
)

sealed interface BiometricResult {
    /** The cipher is now authorized for one operation. */
    data class Success(val cipher: Cipher) : BiometricResult

    data object Canceled : BiometricResult

    data class Error(val message: String) : BiometricResult
}

/** Shows BiometricPrompt bound to [cipher] and suspends until the user finishes. */
suspend fun FragmentActivity.authenticate(
    cipher: Cipher,
    text: BiometricPromptText
): BiometricResult =
    suspendCancellableCoroutine { continuation ->
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val authenticated = result.cryptoObject?.cipher
                continuation.resume(
                    if (authenticated != null) {
                        BiometricResult.Success(authenticated)
                    } else {
                        BiometricResult.Error("Authentication returned no cipher")
                    },
                )
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                val canceled = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_CANCELED
                continuation.resume(
                    if (canceled) BiometricResult.Canceled else BiometricResult.Error(
                        errString.toString()
                    )
                )
            }

            // onAuthenticationFailed (a wrong finger) is not final: the prompt stays open.
        }

        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), callback)
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(text.title)
            .setSubtitle(text.subtitle)
            .setAllowedAuthenticators(CryptoAuthenticators)
            .setConfirmationRequired(false)
            .apply { if (CryptoAuthenticators and DEVICE_CREDENTIAL == 0) setNegativeButtonText(text.negativeButton) }
            .build()

        prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
        continuation.invokeOnCancellation { prompt.cancelAuthentication() }
    }

sealed interface IdentityCheckResult {
    data object Confirmed : IdentityCheckResult

    data object Canceled : IdentityCheckResult

    data class Error(val message: String) : IdentityCheckResult

    /** No fingerprint, face or screen lock is set up, so there is nothing to check against. */
    data object Unavailable : IdentityCheckResult
}

/**
 * Step-up authentication before sensitive actions (spec section 8, AUTH-3: export, changing the
 * server, turning app lock off, changing the password). Not bound to a key: it only confirms
 * that the person holding the phone can unlock it.
 */
suspend fun FragmentActivity.confirmIdentity(text: BiometricPromptText): IdentityCheckResult {
    val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        BIOMETRIC_STRONG or DEVICE_CREDENTIAL
    } else {
        // API 29 cannot combine strong biometrics with the device credential.
        BiometricManager.Authenticators.BIOMETRIC_WEAK or DEVICE_CREDENTIAL
    }
    if (BiometricManager.from(this)
            .canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS
    ) {
        return IdentityCheckResult.Unavailable
    }
    return suspendCancellableCoroutine { continuation ->
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                continuation.resume(IdentityCheckResult.Confirmed)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                val canceled = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_CANCELED
                continuation.resume(
                    if (canceled) IdentityCheckResult.Canceled else IdentityCheckResult.Error(
                        errString.toString()
                    )
                )
            }
        }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), callback)
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(text.title)
            .setSubtitle(text.subtitle)
            .setAllowedAuthenticators(authenticators)
            .build()
        // A step-up check that unlocks no key (confirmIdentity); key-bound prompts pass a CryptoObject.
        prompt.authenticate(info) // NOSONAR
        continuation.invokeOnCancellation { prompt.cancelAuthentication() }
    }
}
