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

    suspend fun invite(id: String, email: String, role: WorkspaceRole): WorkspacesResult<Unit> = call {
        it.invite(id, InviteDto(email, role.wireName))
        Unit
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
