package com.usesecuro.core.model

/** Whether the user can reach their data right now. Owned by `:core:session`. */
sealed interface SessionState {
    /** The token vault is being read at startup. */
    data object Loading : SessionState

    data class SignedOut(val reason: SignOutReason? = null) : SessionState

    /**
     * The token expired and "Use fingerprint" is on: confirming with biometrics or the device
     * credential signs the user back in with the stored credentials. Cached data is kept.
     */
    data object Expired : SessionState

    data object SignedIn : SessionState
}

enum class SignOutReason {
    /** The user signed out. */
    USER,

    /** The token expired (it lasts 24 hours and cannot be refreshed) and fingerprint sign-in is off. */
    EXPIRED,

    /** A new fingerprint or face was enrolled, which permanently invalidates the vault key. */
    KEY_INVALIDATED,
}
