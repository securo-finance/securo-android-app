package com.usesecuro.feature.groups.data.remote

import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.READ_ONLY_ROLE_DETAIL
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.groups.repositoryapi.GroupsError
import com.usesecuro.feature.groups.repositoryapi.GroupsResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/** Talks to `/api/groups` with the session token. */
class GroupsRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun list(): GroupsResult<List<GroupDto>> = call { it.list() }

    suspend fun get(id: String): GroupsResult<GroupDto> = call { it.get(id) }

    suspend fun create(body: JsonObject): GroupsResult<GroupDto> = call { it.create(body) }

    suspend fun update(id: String, body: JsonObject): GroupsResult<GroupDto> = call { it.update(id, body) }

    suspend fun delete(id: String): GroupsResult<Unit> = call { it.delete(id).orThrow() }

    suspend fun addMember(id: String, body: JsonObject): GroupsResult<MemberDto> = call { it.addMember(id, body) }

    suspend fun updateMember(id: String, member: String, body: JsonObject): GroupsResult<MemberDto> = call { it.updateMember(id, member, body) }

    suspend fun removeMember(id: String, member: String): GroupsResult<Unit> = call { it.removeMember(id, member).orThrow() }

    suspend fun balances(id: String): GroupsResult<BalancesDto> = call { it.balances(id) }

    suspend fun transactions(id: String, limit: Int): GroupsResult<List<GroupTransactionDto>> = call { it.transactions(id, limit) }

    suspend fun settlements(id: String): GroupsResult<List<SettlementDto>> = call { it.settlements(id) }

    suspend fun settle(id: String, body: JsonObject): GroupsResult<SettlementDto> = call { it.settle(id, body) }

    suspend fun deleteSettlement(id: String, settlement: String): GroupsResult<Unit> = call { it.deleteSettlement(id, settlement).orThrow() }

    private fun retrofit2.Response<Unit>.orThrow() {
        if (!isSuccessful) throw HttpException(this)
    }

    private suspend fun <T> call(block: suspend (GroupsApi) -> T): GroupsResult<T> = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first()
            ?: return@withContext GroupsResult.Failure(GroupsError.OFFLINE)
        val api = clientFactory.retrofit(config, authenticated = true).create(GroupsApi::class.java)
        try {
            GroupsResult.Success(block(api))
        } catch (exception: HttpException) {
            val detail = try {
                exception.response()?.errorBody()?.string()?.let { json.decodeFromString(ErrorDto.serializer(), it).detail.sanitizedServerText() as? JsonPrimitive }?.contentOrNull
            } catch (_: SerializationException) {
                null
            } catch (_: IOException) {
                null
            }
            val error = when (exception.code()) {
                HttpStatus.FORBIDDEN -> if (detail == READ_ONLY_ROLE_DETAIL) GroupsError.READ_ONLY else GroupsError.REJECTED
                HttpStatus.NOT_FOUND -> GroupsError.NOT_FOUND
                HttpStatus.BAD_REQUEST, HttpStatus.CONFLICT, HttpStatus.UNPROCESSABLE_ENTITY -> GroupsError.REJECTED
                HttpStatus.UNAUTHORIZED -> GroupsError.OFFLINE
                else -> GroupsError.SERVER_ERROR
            }
            GroupsResult.Failure(error, detail)
        } catch (_: SerializationException) {
            GroupsResult.Failure(GroupsError.SERVER_ERROR)
        } catch (exception: IOException) {
            GroupsResult.Failure(
                when (exception.toNetworkFailure()) {
                    NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> GroupsError.UNTRUSTED_CERTIFICATE
                    else -> GroupsError.OFFLINE
                },
            )
        }
    }
}
