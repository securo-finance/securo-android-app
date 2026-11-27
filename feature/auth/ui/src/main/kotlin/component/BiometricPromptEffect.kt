package com.usesecuro.feature.auth.ui.component

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.fragment.app.FragmentActivity
import com.usesecuro.core.security.biometric.BiometricPromptText
import com.usesecuro.core.security.biometric.BiometricResult
import com.usesecuro.core.security.biometric.authenticate
import javax.crypto.Cipher

/** Shows BiometricPrompt whenever [cipher] becomes non-null, and reports the outcome once. */
@Composable
internal fun BiometricPromptEffect(
    cipher: Cipher?,
    text: BiometricPromptText,
    onResult: (BiometricResult) -> Unit,
) {
    val activity = LocalActivity.current as? FragmentActivity
    val currentOnResult by rememberUpdatedState(onResult)
    val currentText by rememberUpdatedState(text)

    LaunchedEffect(cipher) {
        if (cipher == null) return@LaunchedEffect
        val result = activity?.authenticate(cipher, currentText)
            ?: BiometricResult.Error("BiometricPrompt needs a FragmentActivity")
        currentOnResult(result)
    }
}
