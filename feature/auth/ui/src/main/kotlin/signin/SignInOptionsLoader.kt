package com.usesecuro.feature.auth.ui.signin

import com.usesecuro.feature.auth.repositoryapi.AuthRepository
import com.usesecuro.feature.auth.repositoryapi.SignInOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/** How long the form waits to know whether the server takes passwords, so it doesn't show and vanish. */
private val OPTIONS_WAIT = 1.seconds

/** Asks the server which ways in it offers, for [SignInViewModel]. */
internal class SignInOptionsLoader(
    private val authRepository: AuthRepository,
    private val scope: CoroutineScope,
) {
    private val _options = MutableStateFlow<SignInOptions?>(null)

    /** `null` for a moment, while the server is asked. */
    val options: StateFlow<SignInOptions?> = _options.asStateFlow()

    /** The server answered with [options]; until then they are a guess. */
    private var known = false
    private var request: Job? = null

    init {
        load()
        scope.launch {
            delay(OPTIONS_WAIT)
            _options.compareAndSet(null, SignInOptions())
        }
    }

    fun load() {
        if (request?.isActive == true) return
        request = scope.launch {
            val offered = authRepository.signInOptions()
            known = offered != null
            // Without an answer, the password form: what nearly every server takes.
            _options.update { offered ?: it ?: SignInOptions() }
        }
    }

    fun loadIfUnknown() {
        if (!known) load()
    }
}
