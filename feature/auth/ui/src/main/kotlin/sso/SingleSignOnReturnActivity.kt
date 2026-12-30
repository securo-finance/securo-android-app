package com.usesecuro.feature.auth.ui.sso

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * The address the browser opens after a single sign-on. It shows nothing: it keeps the result and
 * brings the app's own screen forward, which also closes the browser tab above it. A filter on
 * MainActivity itself would open a second copy of the app inside the browser's task.
 */
@AndroidEntryPoint
internal class SingleSignOnReturnActivity : ComponentActivity() {
    @Inject
    lateinit var returns: SingleSignOnReturns

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val address = intent.data?.takeIf { it.isHierarchical }
        singleSignOnReturn(
            code = address?.getQueryParameter("code"),
            error = address?.getQueryParameter("error"),
            description = address?.getQueryParameter("error_description"),
        )?.let(returns::offer)
        packageManager.getLaunchIntentForPackage(packageName)?.let { app ->
            startActivity(
                app.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
                ),
            )
        }
        finish()
    }
}
