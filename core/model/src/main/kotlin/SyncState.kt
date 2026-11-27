package com.usesecuro.core.model

/** Sync status of a locally cached row (spec section 6). */
enum class SyncState {
    SYNCED,
    PENDING_CREATE,
    PENDING_UPDATE,
    PENDING_DELETE,
    CONFLICT,
}
