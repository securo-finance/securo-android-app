package com.usesecuro.feature.goals.data.remote

import com.usesecuro.core.model.Money
import kotlinx.datetime.LocalDate
import com.usesecuro.feature.goals.repositoryapi.GoalHistory
import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.ISO_DATE_LENGTH
import com.usesecuro.core.network.READ_ONLY_ROLE_DETAIL
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.goals.data.local.GoalEntity
import com.usesecuro.feature.goals.repositoryapi.GoalsError
import com.usesecuro.feature.goals.repositoryapi.GoalsResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import retrofit2.HttpException
import java.io.IOException
import java.math.RoundingMode
import javax.inject.Inject

/** Talks to `/api/goals` with the session token. */
class GoalsRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun fetchAll(): GoalsResult<List<GoalEntity>> = call { api -> api.list().map { it.toEntity() } }

    suspend fun create(local: GoalEntity): GoalsResult<GoalEntity> = call { api ->
        val created = api.create(
            GoalCreateDto(
                name = local.name,
                targetAmount = local.targetAmount,
                currentAmount = local.currentAmount,
                currency = local.currency,
                targetDate = local.targetDate,
                trackingType = local.trackingType,
                accountId = local.accountId,
                assetId = local.assetId,
                assetGroupId = local.assetGroupId,
                icon = local.icon,
                color = local.color,
            ),
        ).toEntity()
        // A goal made offline as paused, completed or archived keeps that status.
        if (local.status != created.status) api.update(created.id, buildJsonObject { put("status", JsonPrimitive(local.status)) }).toEntity() else created
    }

    /**
     * Sends every field, as the web does; `null`s clear the target date and links. The saved amount
     * is sent only for manual goals: Securo computes it for tracked ones.
     */
    suspend fun update(local: GoalEntity): GoalsResult<GoalEntity> = call { api ->
        val body = buildJsonObject {
            put("name", JsonPrimitive(local.name))
            put("target_amount", JsonUnquotedLiteral(local.targetAmount.toPlainString()))
            if (local.trackingType == MANUAL) put("current_amount", JsonUnquotedLiteral(local.currentAmount.toPlainString()))
            put("currency", JsonPrimitive(local.currency))
            put("target_date", local.targetDate?.let(::JsonPrimitive) ?: JsonNull)
            put("tracking_type", JsonPrimitive(local.trackingType))
            put("account_id", local.accountId?.let(::JsonPrimitive) ?: JsonNull)
            put("asset_id", local.assetId?.let(::JsonPrimitive) ?: JsonNull)
            put("asset_group_id", local.assetGroupId?.let(::JsonPrimitive) ?: JsonNull)
            put("status", JsonPrimitive(local.status))
            put("icon", local.icon?.let(::JsonPrimitive) ?: JsonNull)
            put("color", local.color?.let(::JsonPrimitive) ?: JsonNull)
        }
        api.update(local.id, body).toEntity()
    }

    suspend fun delete(id: String): GoalsResult<Unit> = call { api ->
        val response = api.delete(id)
        if (!response.isSuccessful) throw HttpException(response)
    }

    suspend fun history(source: HistorySource, today: LocalDate): GoalsResult<GoalHistory> = call { it.history(source, today) }

    private suspend fun <T> call(block: suspend (GoalsApi) -> T): GoalsResult<T> = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first()
            ?: return@withContext GoalsResult.Failure(GoalsError.OFFLINE)
        val api = clientFactory.retrofit(config, authenticated = true).create(GoalsApi::class.java)
        try {
            GoalsResult.Success(block(api))
        } catch (exception: HttpException) {
            exception.toFailure()
        } catch (_: SerializationException) {
            GoalsResult.Failure(GoalsError.SERVER_ERROR)
        } catch (exception: IOException) {
            GoalsResult.Failure(
                when (exception.toNetworkFailure()) {
                    NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> GoalsError.UNTRUSTED_CERTIFICATE
                    else -> GoalsError.OFFLINE
                },
            )
        }
    }

    private fun HttpException.toFailure(): GoalsResult.Failure {
        val detail = try {
            response()?.errorBody()?.string()
                ?.let { json.decodeFromString(ErrorDto.serializer(), it).detail.sanitizedServerText() as? JsonPrimitive }
                ?.contentOrNull
        } catch (_: SerializationException) {
            null
        } catch (_: IOException) {
            null
        }
        val error = when (code()) {
            HttpStatus.FORBIDDEN -> if (detail == READ_ONLY_ROLE_DETAIL) GoalsError.READ_ONLY else GoalsError.REJECTED
            HttpStatus.NOT_FOUND -> GoalsError.NOT_FOUND
            HttpStatus.BAD_REQUEST, HttpStatus.CONFLICT, HttpStatus.UNPROCESSABLE_ENTITY -> GoalsError.REJECTED
            HttpStatus.UNAUTHORIZED -> GoalsError.OFFLINE
            else -> GoalsError.SERVER_ERROR
        }
        return GoalsResult.Failure(error, detail)
    }

    private companion object {
        const val MANUAL = "manual"
    }
}

private fun GoalDto.toEntity() = GoalEntity(
    id = id,
    name = name,
    targetAmount = targetAmount.setScale(Money.SCALE, RoundingMode.HALF_EVEN),
    currentAmount = currentAmount.setScale(Money.SCALE, RoundingMode.HALF_EVEN),
    currency = currency,
    targetDate = targetDate?.take(ISO_DATE_LENGTH),
    trackingType = trackingType,
    accountId = accountId,
    assetId = assetId,
    assetGroupId = assetGroupId,
    status = status,
    icon = icon,
    color = color,
    position = position,
    createdAt = createdAt,
    monthlyContribution = monthlyContribution?.setScale(Money.SCALE, RoundingMode.HALF_EVEN),
    onTrack = onTrack,
    accountName = accountName,
    assetName = assetName,
    assetGroupName = assetGroupName,
    syncState = SyncState.SYNCED,
)
