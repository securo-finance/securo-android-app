package com.usesecuro.feature.auth.ui.signin

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.net.toUri
import com.usesecuro.feature.auth.ui.R
import com.usesecuro.feature.auth.ui.component.ErrorText

/** Opens [url], once, in a browser tab over the app. */
@Composable
internal fun OpenSingleSignOnEffect(url: String?, onAction: (SignInAction) -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(url) {
        if (url != null) onAction(SignInAction.SingleSignOnOpened(opened = context.openTab(url)))
    }
}

private fun Context.openTab(url: String): Boolean = try {
    CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(this, url.toUri())
    true
} catch (_: ActivityNotFoundException) {
    false
}

/** Beside the password form, the provider is the second way in. */
@Composable
internal fun ProviderButton(provider: String, enabled: Boolean, onAction: (SignInAction) -> Unit) {
    OutlinedButton(
        onClick = { onAction(SignInAction.StartSingleSignOn) },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    ) {
        ProviderLabel(provider)
    }
}

/** A server without passwords: the provider is the way in, or the person learns why there is none. */
@Composable
internal fun ColumnScope.ProviderOnly(provider: String?, error: SignInError?, onAction: (SignInAction) -> Unit) {
    if (provider == null) {
        Text(
            stringResource(R.string.feature_auth_ui_error_sso_only),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        return
    }
    // A password just refused because the server no longer takes any: the button is the answer.
    error?.takeUnless { it == SignInError.SSO_ONLY }?.let { ErrorText(stringResource(it.messageRes())) }
    Button(onClick = { onAction(SignInAction.StartSingleSignOn) }, modifier = Modifier.fillMaxWidth()) {
        ProviderLabel(provider)
    }
}

@Composable
private fun ProviderLabel(provider: String) {
    Text(
        stringResource(R.string.feature_auth_ui_sso_continue, provider),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
