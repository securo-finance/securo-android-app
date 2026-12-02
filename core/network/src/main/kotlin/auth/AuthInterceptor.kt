package com.usesecuro.core.network.auth

import com.usesecuro.core.common.session.WorkspaceTarget
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * Supplies the signed-in user's token to authenticated clients. Implemented by `:core:session`,
 * which keeps the token in memory only while the session is unlocked.
 */
interface SessionTokenProvider {
    fun currentToken(): String?

    /** The server rejected [token]; the session ends unless a newer token replaced it already. */
    fun onUnauthorized(token: String)

    /**
     * The server answered a request made with [issuedFor] with a new session token (Securo 0.24 sends
     * one in `X-Session-Token` when the password changes: it ends every older session, this one too).
     */
    fun onTokenIssued(issuedFor: String, newToken: String) = Unit

    /** The workspace data calls address (`X-Workspace-Id`); `null` lets the server use the default one. */
    fun currentWorkspaceId(): String? = null

    /**
     * Blocks while the session is expired and can be renewed ("Use fingerprint"), or still holds
     * [rejected], for at most [timeout] or until [isCanceled]: the renewed token, or `null` when
     * there is none (signed out, not renewed in time, canceled). Returns at once when signed in
     * with another token or signed out. Called on OkHttp's threads, never on the main thread.
     */
    fun awaitRenewedToken(
        timeout: Duration,
        rejected: String?,
        isCanceled: () -> Boolean
    ): String? = null
}

/**
 * Adds `Authorization: Bearer <jwt>` and the workspace (`X-Workspace-Id`), and ends the session
 * when the server answers 401. The workspace is the active one, unless the request was made while
 * pinned to another ([PinnedWorkspaceCalls] tags it with that [WorkspaceTarget]).
 *
 * An expired session that "Use fingerprint" can renew doesn't fail requests: a request made while
 * it's expired, or answered 401 because it just expired, waits for the renewal and goes out (again)
 * with the new token, so screens and sync carry on instead of reporting the server unreachable.
 * Sign-in calls never wait (the renewal itself is one).
 */
internal class AuthInterceptor(
    private val tokenProvider: SessionTokenProvider,
    /** The configured server: the token goes to no other host (`null` doesn't restrict it). */
    private val serverHost: String? = null,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val host = chain.request().url.host
        if (serverHost != null && !host.equals(serverHost, ignoreCase = true)) return chain.proceed(
            chain.request()
        )
        val token = tokenProvider.currentToken()
            ?: renewedToken(chain, rejected = null)
            ?: return chain.proceed(chain.request())
        val response = chain.proceed(chain.request().authorized(token))
        if (response.code != HTTP_UNAUTHORIZED) {
            // Taken before anything else reads the response, so no later call goes out with the ended token.
            response.header(SESSION_TOKEN_HEADER)?.takeIf { it.isNotBlank() }?.let { tokenProvider.onTokenIssued(token, it) }
            return response
        }
        tokenProvider.onUnauthorized(token)
        val renewed = renewedToken(chain, rejected = token) ?: return response
        response.close()
        return chain.proceed(chain.request().authorized(renewed))
    }

    /** The token after a renewal, waited for; `null` at once for sign-in calls. */
    private fun renewedToken(chain: Interceptor.Chain, rejected: String?): String? =
        if (chain.request().isSignIn()) {
            null
        } else {
            tokenProvider.awaitRenewedToken(RENEWAL_WAIT, rejected) { chain.call().isCanceled() }
        }

    private fun Request.authorized(token: String): Request {
        val request = newBuilder().header("Authorization", "Bearer $token")
        val pinned = tag(WorkspaceTarget::class.java)
        val workspace =
            if (pinned != null) pinned.workspaceId else tokenProvider.currentWorkspaceId()
        workspace?.let { request.header(WORKSPACE_HEADER, it) }
        return request.build()
    }

    /** Calls made without a session: signing in, its second step, registering. */
    private fun Request.isSignIn(): Boolean = SIGN_IN_PATHS.any { url.encodedPath.contains(it) }

    private companion object {
        const val HTTP_UNAUTHORIZED = 401
        const val WORKSPACE_HEADER = "X-Workspace-Id"
        const val SESSION_TOKEN_HEADER = "X-Session-Token"
        val SIGN_IN_PATHS = listOf(
            "/api/auth/login",
            "/api/auth/2fa/verify",
            "/api/auth/register",
            "/api/auth/oidc/"
        )

        /** How long a request waits for the user to renew an expired session before it fails. */
        val RENEWAL_WAIT: Duration = 2.minutes
    }
}
