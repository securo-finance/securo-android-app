package com.usesecuro.feature.workspaces.data.remote

import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceDetails
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesError
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesResult
import retrofit2.HttpException

/** Talks to `/api/workspaces` with the session token. */
class WorkspacesRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun list(): WorkspacesResult<List<WorkspaceDto>> = call { it.list() }

    suspend fun current(): WorkspacesResult<WorkspaceDto> = call { it.current() }

    suspend fun create(name: String, kind: String): WorkspacesResult<WorkspaceDto> = call { it.create(WorkspaceCreateDto(name, kind)) }

    suspend fun update(id: String, details: WorkspaceDetails): WorkspacesResult<WorkspaceDto> = call {
        it.update(id, WorkspaceUpdateDto(details.name, details.icon, details.color, details.defaultCurrency, details.locale))
    }

    suspend fun stats(id: String): WorkspacesResult<WorkspaceStatsDto> = call { it.stats(id) }

    suspend fun members(id: String): WorkspacesResult<List<MemberDto>> = call { it.members(id) }

    /**
     * Invites [email] (Securo 0.24); `null` from an older server, which has no invitations and adds
     * an existing account at once.
     */
    suspend fun invite(id: String, email: String, role: WorkspaceRole): WorkspacesResult<InvitationDto?> = call { api ->
        val body = InviteDto(email, role.wireName)
        try {
            api.createInvitation(id, body)
        } catch (exception: HttpException) {
            if (!exception.isMissingRoute()) throw exception
            api.invite(id, body)
            null
        }
    }

    /** Pending invitations; `null` from a server before 0.24, which has none. */
    suspend fun invitations(id: String): WorkspacesResult<List<InvitationDto>?> = call { api ->
        try {
            api.invitations(id)
        } catch (exception: HttpException) {
            if (exception.isMissingRoute()) null else throw exception
        }
    }

    suspend fun revokeInvitation(id: String, invitationId: String): WorkspacesResult<Unit> = call {
        val response = it.revokeInvitation(id, invitationId)
        if (!response.isSuccessful) throw HttpException(response)
    }

    suspend fun changeRole(id: String, userId: String, role: WorkspaceRole): WorkspacesResult<Unit> = call {
        it.changeRole(id, userId, RoleDto(role.wireName))
        Unit
    }

    suspend fun removeMember(id: String, userId: String): WorkspacesResult<Unit> = call {
        val response = it.removeMember(id, userId)
        if (!response.isSuccessful) throw HttpException(response)
    }

    suspend fun archive(id: String): WorkspacesResult<Unit> = call {
        it.archive(id)
        Unit
    }

    private suspend fun <T> call(block: suspend (WorkspacesApi) -> T): WorkspacesResult<T> = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first()
            ?: return@withContext WorkspacesResult.Failure(WorkspacesError.OFFLINE)
        val api = clientFactory.retrofit(config, authenticated = true).create(WorkspacesApi::class.java)
        try {
            WorkspacesResult.Success(block(api))
        } catch (exception: HttpException) {
            exception.toFailure()
        } catch (_: SerializationException) {
            WorkspacesResult.Failure(WorkspacesError.SERVER_ERROR)
        } catch (exception: IOException) {
            WorkspacesResult.Failure(
                when (exception.toNetworkFailure()) {
                    NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> WorkspacesError.UNTRUSTED_CERTIFICATE
                    else -> WorkspacesError.OFFLINE
                },
            )
        }
    }

    /**
     * The server has no such route (a version before it): FastAPI's bare "Not Found", or a method the
     * path doesn't take. Peeked, not read, so a real 404 ("Workspace not found") still says why.
     */
    private fun HttpException.isMissingRoute(): Boolean {
        if (code() == HttpStatus.METHOD_NOT_ALLOWED) return true
        if (code() != HttpStatus.NOT_FOUND) return false
        val source = response()?.errorBody()?.source() ?: return false
        return try {
            source.request(MISSING_ROUTE_PEEK)
            source.buffer.clone().readUtf8().contains(MISSING_ROUTE_DETAIL)
        } catch (_: IOException) {
            false
        }
    }

    private fun HttpException.toFailure(): WorkspacesResult.Failure {
        val detail = try {
            response()?.errorBody()?.string()?.let { json.decodeFromString(ErrorDto.serializer(), it).detail.sanitizedServerText() }
        } catch (_: SerializationException) {
            null
        } catch (_: IOException) {
            null
        }
        val message = (detail as? JsonPrimitive)?.contentOrNull
        val error = when (code()) {
            HttpStatus.FORBIDDEN -> WorkspacesError.FORBIDDEN
            HttpStatus.NOT_FOUND -> WorkspacesError.NOT_FOUND
            HttpStatus.BAD_REQUEST, HttpStatus.UNPROCESSABLE_ENTITY, HttpStatus.CONFLICT -> WorkspacesError.REJECTED
            else -> WorkspacesError.SERVER_ERROR
        }
        return WorkspacesResult.Failure(error, message)
    }
}

/** FastAPI's `detail` for a path it has no route for. */
private const val MISSING_ROUTE_DETAIL = "\"Not Found\""

/** Enough of an error body to see its `detail`. */
private const val MISSING_ROUTE_PEEK = 1_024L
