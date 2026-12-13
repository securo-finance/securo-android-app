package com.usesecuro.feature.accounts.data.remote

import java.math.RoundingMode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.feature.accounts.repositoryapi.LoanBalanceInput
import com.usesecuro.feature.accounts.repositoryapi.LoanBalanceAdjustment
import com.usesecuro.feature.accounts.repositoryapi.LoanSchedule
import com.usesecuro.core.network.READ_ONLY_ROLE_DETAIL
import com.usesecuro.core.network.MissingRouteException
import com.usesecuro.core.network.newerRoute
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.model.DateRange
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.accounts.data.local.AccountEntity
import com.usesecuro.feature.accounts.data.mapper.toCreateDto
import com.usesecuro.feature.accounts.data.mapper.toEntity
import com.usesecuro.feature.accounts.data.mapper.toModel
import com.usesecuro.feature.accounts.data.mapper.toUpdateDto
import com.usesecuro.feature.accounts.repositoryapi.AccountSummary
import com.usesecuro.feature.accounts.repositoryapi.AccountsError
import com.usesecuro.feature.accounts.repositoryapi.AccountsResult
import com.usesecuro.feature.accounts.repositoryapi.CreditCardBill
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/** Talks to `/api/accounts` with the session token. Every call maps failures to [AccountsError]. */
class AccountsRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun fetchAll(): AccountsResult<List<AccountEntity>> =
        call { api -> api.list().map { it.toEntity() } }

    suspend fun create(local: AccountEntity): AccountsResult<AccountEntity> =
        call { api -> api.create(local.toCreateDto()).toEntity() }

    suspend fun update(local: AccountEntity): AccountsResult<AccountEntity> =
        call { api -> api.update(local.id, local.toUpdateDto()).toEntity() }

    suspend fun delete(id: String): AccountsResult<Unit> = call { api ->
        val response = api.delete(id)
        if (!response.isSuccessful) throw HttpException(response)
    }

    suspend fun close(id: String): AccountsResult<AccountEntity> =
        call { api -> api.close(id).toEntity() }

    suspend fun reopen(id: String): AccountsResult<AccountEntity> =
        call { api -> api.reopen(id).toEntity() }

    suspend fun summary(
        id: String,
        currency: String,
        range: DateRange
    ): AccountsResult<AccountSummary> =
        call { api ->
            api.summary(id, range.from.toString(), range.to.toString()).toModel(currency, range)
        }

    suspend fun bills(id: String): AccountsResult<List<CreditCardBill>> =
        call { api -> api.bills(id).map { it.toModel() } }

    suspend fun loanSchedule(id: String): AccountsResult<LoanSchedule> =
        call { api -> newerRoute { api.loanSchedule(id).toModel() } }

    /** Amounts are in the loan's [currency]. */
    suspend fun adjustLoanBalance(
        id: String,
        currency: String,
        input: LoanBalanceInput,
    ): AccountsResult<LoanBalanceAdjustment> = call { api ->
        val body = LoanBalanceDto(
            balance = input.balance,
            date = input.date.toString(),
            description = input.description,
            categoryId = input.categoryId,
        )
        val answer = newerRoute { api.adjustLoanBalance(id, body) }
        val code = CurrencyCode(currency)
        LoanBalanceAdjustment(
            adjustment = Money(answer.adjustment.setScale(Money.SCALE, RoundingMode.HALF_EVEN), code),
            currentDebt = Money(answer.currentDebt.setScale(Money.SCALE, RoundingMode.HALF_EVEN), code),
        )
    }

    /** `preferences.currency_display`, or `null` when the server does not say. */
    suspend fun primaryCurrency(): AccountsResult<String?> = call { api ->
        (api.me().preferences?.get("currency_display") as? JsonPrimitive)?.contentOrNull
    }

    private suspend fun <T> call(block: suspend (AccountsApi) -> T): AccountsResult<T> =
        withContext(ioDispatcher) {
            val config = serverConfigDataSource.serverConfig.first()
                ?: return@withContext AccountsResult.Failure(AccountsError.OFFLINE)
            val api =
                clientFactory.retrofit(config, authenticated = true).create(AccountsApi::class.java)
            try {
                AccountsResult.Success(block(api))
            } catch (exception: HttpException) {
                exception.toFailure()
            } catch (_: MissingRouteException) {
                AccountsResult.Failure(AccountsError.UNSUPPORTED)
            } catch (_: SerializationException) {
                AccountsResult.Failure(AccountsError.SERVER_ERROR)
            } catch (exception: IOException) {
                AccountsResult.Failure(
                    when (exception.toNetworkFailure()) {
                        NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH ->
                            AccountsError.UNTRUSTED_CERTIFICATE

                        else -> AccountsError.OFFLINE
                    },
                )
            }
        }

    /** Maps Securo's answers (`accounts.py`, `workspace_context.require_write`). */
    private fun HttpException.toFailure(): AccountsResult.Failure {
        val detail = try {
            response()?.errorBody()?.string()
                ?.let {
                    json.decodeFromString(
                        ErrorDto.serializer(),
                        it
                    ).detail.sanitizedServerText() as? JsonPrimitive
                }
                ?.contentOrNull
        } catch (_: SerializationException) {
            null
        } catch (_: IOException) {
            null
        }
        val error = when (code()) {
            StatusCodes.FORBIDDEN.code -> if (detail == READ_ONLY_ROLE_DETAIL) AccountsError.READ_ONLY else AccountsError.REJECTED
            StatusCodes.NOT_FOUND.code -> AccountsError.NOT_FOUND
            StatusCodes.BAD_REQUEST.code, StatusCodes.REJECTED.code, StatusCodes.INVALID_ENTITY.code -> AccountsError.REJECTED
            // 401 already ended the session through the auth interceptor.
            StatusCodes.UNAUTHORIZED.code -> AccountsError.OFFLINE
            else -> AccountsError.SERVER_ERROR
        }
        return AccountsResult.Failure(error, detail)
    }

    enum class StatusCodes(val code: Int) {
        BAD_REQUEST(400),
        FORBIDDEN(403),
        NOT_FOUND(404),
        UNAUTHORIZED(401),
        INVALID_ENTITY(422),
        REJECTED(409)
    }
}
