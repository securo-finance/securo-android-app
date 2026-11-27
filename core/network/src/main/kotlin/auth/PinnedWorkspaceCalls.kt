package com.usesecuro.core.network.auth

import com.usesecuro.core.common.session.PinnedWorkspace
import com.usesecuro.core.common.session.WorkspaceTarget
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Retrofit's call factory: a request made by a coroutine pinned to a workspace ([PinnedWorkspace])
 * carries that [WorkspaceTarget] as a tag, so [AuthInterceptor] sends its id even though OkHttp
 * runs the call on another thread. Retrofit creates the call on the caller's thread, where the pin
 * is visible.
 */
internal class PinnedWorkspaceCalls(private val client: OkHttpClient) : Call.Factory {
    override fun newCall(request: Request): Call {
        val pinned = PinnedWorkspace.current() ?: return client.newCall(request)
        return client.newCall(request.newBuilder().tag(WorkspaceTarget::class.java, pinned).build())
    }
}
