package com.usesecuro.feature.categories.data.remote

import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.READ_ONLY_ROLE_DETAIL
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.categories.data.local.CategoryEntity
import com.usesecuro.feature.categories.data.local.CategoryGroupEntity
import com.usesecuro.feature.categories.repositoryapi.CategoriesError
import com.usesecuro.feature.categories.repositoryapi.CategoriesResult
import com.usesecuro.feature.categories.repositoryapi.CategoryUsage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

sealed interface CategoriesFetch {
    data class Success(val categories: List<CategoryEntity>, val groups: List<CategoryGroupEntity>) : CategoriesFetch

    data class Failure(val error: CategoriesError) : CategoriesFetch
}

class CategoriesRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    /** Categories and groups, hidden ones included, fetched in parallel. */
    suspend fun fetch(): CategoriesFetch = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first()
            ?: return@withContext CategoriesFetch.Failure(CategoriesError.OFFLINE)
        val api = clientFactory.retrofit(config, authenticated = true).create(CategoriesApi::class.java)
        try {
            coroutineScope {
                val categories = async { api.categories() }
                val groups = async { api.groups() }
                CategoriesFetch.Success(
                    categories = categories.await().map {
                        CategoryEntity(it.id, it.name, it.icon, it.color, it.groupId, it.isSystem, it.isHidden, it.treatAsTransfer, it.isIgnored)
                    },
                    groups = groups.await().map { CategoryGroupEntity(it.id, it.name, it.icon, it.color, it.position, it.isHidden, it.isSystem) },
                )
            }
        } catch (_: HttpException) {
            CategoriesFetch.Failure(CategoriesError.SERVER_ERROR)
        } catch (_: SerializationException) {
            CategoriesFetch.Failure(CategoriesError.SERVER_ERROR)
        } catch (exception: IOException) {
            CategoriesFetch.Failure(
                when (exception.toNetworkFailure()) {
                    NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> CategoriesError.UNTRUSTED_CERTIFICATE
                    else -> CategoriesError.OFFLINE
                },
            )
        }
    }

    // --- Changes (online) ---

    suspend fun createCategory(body: JsonObject): CategoriesResult<String> = write { api -> api.createCategory(body).id }

    suspend fun updateCategory(id: String, body: JsonObject, deactivateRules: Boolean = false): CategoriesResult<Unit> =
        write { api -> api.updateCategory(id, body, deactivateRules) }

    suspend fun ruleUsage(id: String): CategoriesResult<List<String>> = write { api -> api.ruleUsage(id).rules.map { it.name } }

    suspend fun usage(id: String): CategoriesResult<CategoryUsage> = write { api ->
        api.usage(id).let { CategoryUsage(it.transactions, it.budgets, it.recurringTransactions, it.rules.map { rule -> rule.name }) }
    }

    suspend fun deleteCategory(id: String, transferTo: String?): CategoriesResult<Unit> = write { api -> api.deleteCategory(id, transferTo).orThrow() }

    suspend fun createGroup(body: JsonObject): CategoriesResult<String> = write { api -> api.createGroup(body).id }

    suspend fun updateGroup(id: String, body: JsonObject): CategoriesResult<Unit> = write { api -> api.updateGroup(id, body) }

    suspend fun deleteGroup(id: String): CategoriesResult<Unit> = write { api -> api.deleteGroup(id).orThrow() }

    private fun retrofit2.Response<Unit>.orThrow() {
        if (!isSuccessful) throw HttpException(this)
    }

    private suspend fun <T> write(block: suspend (CategoriesApi) -> T): CategoriesResult<T> = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first()
            ?: return@withContext CategoriesResult.Failure(CategoriesError.OFFLINE)
        val api = clientFactory.retrofit(config, authenticated = true).create(CategoriesApi::class.java)
        try {
            CategoriesResult.Success(block(api))
        } catch (exception: HttpException) {
            val detail = try {
                exception.response()?.errorBody()?.string()
                    ?.let { json.decodeFromString(ErrorDto.serializer(), it).detail.sanitizedServerText() as? JsonPrimitive }
                    ?.contentOrNull
            } catch (_: SerializationException) {
                null
            } catch (_: IOException) {
                null
            }
            val error = when (exception.code()) {
                HttpStatus.FORBIDDEN -> if (detail == READ_ONLY_ROLE_DETAIL) CategoriesError.READ_ONLY else CategoriesError.REJECTED
                HttpStatus.NOT_FOUND -> CategoriesError.NOT_FOUND
                HttpStatus.CONFLICT -> CategoriesError.IN_USE
                HttpStatus.BAD_REQUEST, HttpStatus.UNPROCESSABLE_ENTITY -> CategoriesError.REJECTED
                HttpStatus.UNAUTHORIZED -> CategoriesError.OFFLINE
                else -> CategoriesError.SERVER_ERROR
            }
            CategoriesResult.Failure(error, detail)
        } catch (_: SerializationException) {
            CategoriesResult.Failure(CategoriesError.SERVER_ERROR)
        } catch (exception: IOException) {
            CategoriesResult.Failure(
                when (exception.toNetworkFailure()) {
                    NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> CategoriesError.UNTRUSTED_CERTIFICATE
                    else -> CategoriesError.OFFLINE
                },
            )
        }
    }
}
