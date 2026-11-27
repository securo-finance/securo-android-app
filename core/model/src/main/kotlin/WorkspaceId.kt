package com.usesecuro.core.model

/** Id of a Securo workspace. Sent as the `X-Workspace-Id` header on every data call. */
@JvmInline
value class WorkspaceId(val value: String)
