package com.usesecuro.core.session

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Remembers which user the cached data belongs to (the JWT `sub`), so another user never sees it. */
interface SessionDataOwner {
    var userId: String?

    /** The workspace the cached data belongs to; `null` means the server's default one. */
    var workspaceId: String?
        get() = null
        set(_) = Unit

    /** The id of the user's default workspace, once known; its data lives in the original database. */
    var defaultWorkspaceId: String?
        get() = null
        set(_) = Unit
}

@Singleton
internal class SharedPreferencesSessionDataOwner @Inject constructor(
    @ApplicationContext context: Context,
) : SessionDataOwner {
    // Opened on first use rather than when Hilt builds this (on the main thread).
    private val prefs by lazy { context.getSharedPreferences("securo.session", Context.MODE_PRIVATE) }

    override var userId: String?
        get() = prefs.getString(KEY_USER_ID, null)
        set(value) = prefs.edit { if (value == null) remove(KEY_USER_ID) else putString(KEY_USER_ID, value) }

    override var workspaceId: String?
        get() = prefs.getString(KEY_WORKSPACE_ID, null)
        set(value) = prefs.edit { if (value == null) remove(KEY_WORKSPACE_ID) else putString(KEY_WORKSPACE_ID, value) }

    override var defaultWorkspaceId: String?
        get() = prefs.getString(KEY_DEFAULT_WORKSPACE_ID, null)
        set(value) = prefs.edit { if (value == null) remove(KEY_DEFAULT_WORKSPACE_ID) else putString(KEY_DEFAULT_WORKSPACE_ID, value) }

    private companion object {
        const val KEY_USER_ID = "data_owner"
        const val KEY_WORKSPACE_ID = "workspace"
        const val KEY_DEFAULT_WORKSPACE_ID = "default_workspace"
    }
}
