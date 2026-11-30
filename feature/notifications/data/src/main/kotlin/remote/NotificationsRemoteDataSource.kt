package com.usesecuro.feature.notifications.data.remote

import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.notifications.repositoryapi.NotificationsError
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import javax.inject.Inject

/** The server's notifications, or why there are none. */
sealed interface NotificationsFetch {
    data class Success(val notifications: List<NotificationDto>) : NotificationsFetch

    /** The route doesn't exist: a server older than Securo 0.23. */
    data object Unsupported : NotificationsFetch

    data class Failure(val error: NotificationsError) : NotificationsFetch
}

/** The server's notification settings, or why there are none. */
sealed interface PreferencesFetch {
    data class Success(val preferences: List<NotificationPreferenceDto>) : PreferencesFetch

    /** A server older than Securo 0.23. */
    data object Unsupported : PreferencesFetch

    data class Failure(val error: NotificationsError) : PreferencesFetch
}

/** Talks to `/api/notifications` with the session token, in the active workspace. */
class NotificationsRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun list(): NotificationsFetch = withContext(ioDispatcher) {
        val api = api() ?: return@withContext NotificationsFetch.Failure(NotificationsError.OFFLINE)
        try {
            NotificationsFetch.Success(api.list().items)
        } catch (exception: HttpException) {
            if (exception.code() == HttpStatus.NOT_FOUND) NotificationsFetch.Unsupported else NotificationsFetch.Failure(exception.toError())
        } catch (_: SerializationException) {
            NotificationsFetch.Failure(NotificationsError.SERVER_ERROR)
        } catch (exception: IOException) {
            NotificationsFetch.Failure(exception.toError())
        }
    }

    /** `null` once read. One the server no longer has (resolved and cleaned up) counts as read. */
    suspend fun markRead(id: String): NotificationsError? = send { it.markRead(id) }

    suspend fun markAllRead(): NotificationsError? = send { it.markAllRead() }

    suspend fun preferences(): PreferencesFetch = withContext(ioDispatcher) {
        val api = api() ?: return@withContext PreferencesFetch.Failure(NotificationsError.OFFLINE)
        try {
            PreferencesFetch.Success(api.preferences())
        } catch (exception: HttpException) {
            if (exception.code() == HttpStatus.NOT_FOUND) PreferencesFetch.Unsupported else PreferencesFetch.Failure(exception.toError())
        } catch (_: SerializationException) {
            PreferencesFetch.Failure(NotificationsError.SERVER_ERROR)
        } catch (exception: IOException) {
            PreferencesFetch.Failure(exception.toError())
        }
    }

    /** Whether [kind] shows inside the app. */
    suspend fun setInAppPreference(kind: String, enabled: Boolean): NotificationsError? =
        send { it.setPreference(kind, NotificationsApi.CHANNEL_IN_APP, PreferenceUpdateDto(enabled)) }

    private suspend fun send(block: suspend (NotificationsApi) -> Response<Unit>): NotificationsError? =
        withContext(ioDispatcher) {
            val api = api() ?: return@withContext NotificationsError.OFFLINE
            try {
                val response = block(api)
                when {
                    response.isSuccessful || response.code() == HttpStatus.NOT_FOUND -> null
                    else -> HttpException(response).toError()
                }
            } catch (exception: IOException) {
                exception.toError()
            }
        }

    private suspend fun api(): NotificationsApi? {
        val config = serverConfigDataSource.serverConfig.first() ?: return null
        return clientFactory.retrofit(config, authenticated = true).create(NotificationsApi::class.java)
    }

    // A 401 ends the session elsewhere (the client's authenticator); here it reads as offline.
    private fun HttpException.toError(): NotificationsError =
        if (code() == HttpStatus.UNAUTHORIZED) NotificationsError.OFFLINE else NotificationsError.SERVER_ERROR

    private fun IOException.toError(): NotificationsError = when (toNetworkFailure()) {
        NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> NotificationsError.UNTRUSTED_CERTIFICATE
        else -> NotificationsError.OFFLINE
    }
}
