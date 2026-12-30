package com.usesecuro.feature.auth.ui.sso

import com.usesecuro.feature.auth.repositoryapi.SingleSignOnReturn
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Hands what the browser brought back from [SingleSignOnReturnActivity] to the sign-in screen. */
@Singleton
internal class SingleSignOnReturns @Inject constructor() {
    private val _pending = MutableStateFlow<SingleSignOnReturn?>(null)
    val pending: StateFlow<SingleSignOnReturn?> = _pending.asStateFlow()

    fun offer(result: SingleSignOnReturn) {
        _pending.value = result
    }

    /** [result] was used; a newer one stays. */
    fun consume(result: SingleSignOnReturn) {
        _pending.compareAndSet(result, null)
    }
}

private const val ACCESS_DENIED = "access_denied"

/**
 * Reads the return address's parameters; `null` when it carries neither a code nor an error. The
 * [description] is never shown, since any page can write one: it only tells a refusal (the server
 * gives a reason) from a person who gave up (it gives none).
 */
internal fun singleSignOnReturn(code: String?, error: String?, description: String?): SingleSignOnReturn? = when {
    error == ACCESS_DENIED && description.isNullOrBlank() -> SingleSignOnReturn.Canceled
    error == ACCESS_DENIED -> SingleSignOnReturn.Refused
    !error.isNullOrBlank() -> SingleSignOnReturn.Failed
    !code.isNullOrBlank() -> SingleSignOnReturn.Code(code)
    else -> null
}
