package com.usesecuro.feature.reports.data.remote

import kotlinx.datetime.LocalDate
import com.usesecuro.core.network.ISO_MONTH_LENGTH
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.feature.reports.repositoryapi.StatementRow
import com.usesecuro.feature.reports.repositoryapi.StatementSection
import com.usesecuro.feature.reports.repositoryapi.StatementResult
import com.usesecuro.feature.reports.repositoryapi.CategoryStatement
import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.reports.repositoryapi.ReportQuery
import com.usesecuro.feature.reports.repositoryapi.ReportRange
import com.usesecuro.feature.reports.repositoryapi.ReportType
import com.usesecuro.feature.reports.repositoryapi.ReportsError
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

sealed interface ReportFetch {
    data class Success(val report: ReportDto) : ReportFetch

    data class Failure(val error: ReportsError) : ReportFetch
}

class ReportsRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun fetch(query: ReportQuery): ReportFetch = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first()
            ?: return@withContext ReportFetch.Failure(ReportsError.OFFLINE)
        val api =
            clientFactory.retrofit(config, authenticated = true).create(ReportsApi::class.java)
        try {
            val filters = query.filterParams()
            ReportFetch.Success(
                api.report(
                    query.type.path,
                    query.toParams(),
                    filters[ACCOUNT_IDS].orEmpty(),
                    filters[ASSET_GROUP_IDS].orEmpty()
                ),
            )
        } catch (exception: HttpException) {
            ReportFetch.Failure(if (exception.code() == HttpStatus.UNPROCESSABLE_ENTITY || exception.code() == HttpStatus.BAD_REQUEST) ReportsError.INVALID_RANGE else ReportsError.SERVER_ERROR)
        } catch (_: SerializationException) {
            ReportFetch.Failure(ReportsError.SERVER_ERROR)
        } catch (exception: IOException) {
            ReportFetch.Failure(
                when (exception.toNetworkFailure()) {
                    NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> ReportsError.UNTRUSTED_CERTIFICATE
                    else -> ReportsError.OFFLINE
                },
            )
        }
    }

    /** Securo 0.19's income & expense statement for [month] (its first day) and the months before it. */
    suspend fun categoryStatement(month: LocalDate, months: Int): StatementResult =
        withContext(ioDispatcher) {
            val config = serverConfigDataSource.serverConfig.first()
                ?: return@withContext StatementResult.Failure(ReportsError.OFFLINE)
            val api =
                clientFactory.retrofit(config, authenticated = true).create(ReportsApi::class.java)
            try {
                StatementResult.Success(
                    api.categoryStatement(
                        month.toString().take(ISO_MONTH_LENGTH), months
                    ).toModel()
                )
            } catch (exception: HttpException) {
                StatementResult.Failure(
                    when (exception.code()) {
                        HttpStatus.UNPROCESSABLE_ENTITY -> ReportsError.INVALID_RANGE
                        // Securo before 0.19 has no statement.
                        HttpStatus.NOT_FOUND -> ReportsError.NOT_AVAILABLE
                        else -> ReportsError.SERVER_ERROR
                    },
                )
            } catch (_: SerializationException) {
                StatementResult.Failure(ReportsError.SERVER_ERROR)
            } catch (_: IllegalArgumentException) {
                StatementResult.Failure(ReportsError.SERVER_ERROR)
            } catch (exception: IOException) {
                StatementResult.Failure(
                    when (exception.toNetworkFailure()) {
                        NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> ReportsError.UNTRUSTED_CERTIFICATE
                        else -> ReportsError.OFFLINE
                    },
                )
            }
        }

    /**
     * The workspace's collections; `null` when they couldn't be read. A server before collections
     * (404) has none.
     */
    suspend fun collections(): List<CollectionDto>? = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first() ?: return@withContext null
        val api =
            clientFactory.retrofit(config, authenticated = true).create(ReportsApi::class.java)
        try {
            api.collections()
        } catch (exception: HttpException) {
            if (exception.code() == HttpStatus.NOT_FOUND) emptyList() else null
        } catch (_: SerializationException) {
            null
        } catch (_: IOException) {
            null
        }
    }
}

/** The web's query parameters for each preset. */
fun ReportQuery.toParams(): Map<String, String> = buildMap {
    put("interval", interval.wireName)
    when (val range = range) {
        is ReportRange.Months -> put("months", range.count.toString())
        ReportRange.YearToDate -> put("period", "ytd")
        is ReportRange.Days -> {
            val today = java.time.LocalDate.now()
            put("start_date", today.minusDays(range.count - 1L).toString())
            put("end_date", today.toString())
        }

        is ReportRange.Custom -> {
            put("start_date", range.from.toString())
            put("end_date", range.to.toString())
        }
    }
    if (type == ReportType.CASH_FLOW && includeEstimate) put("baseline", "true")
}

const val ACCOUNT_IDS = "account_ids"
const val ASSET_GROUP_IDS = "asset_group_ids"

/**
 * The account filter's list parameters, sorted (only those set). Wallets go to net worth alone:
 * the other reports don't take them.
 */
fun ReportQuery.filterParams(): Map<String, List<String>> = buildMap {
    if (accountIds.isNotEmpty()) put(ACCOUNT_IDS, accountIds.sorted())
    if (type == ReportType.NET_WORTH && walletIds.isNotEmpty()) put(
        ASSET_GROUP_IDS,
        walletIds.sorted()
    )
}

private fun CategoryStatementDto.toModel() = CategoryStatement(
    currency = CurrencyCode(currency),
    // "YYYY-MM", newest first.
    months = months.map { LocalDate.parse("$it-01") },
    income = income.toModel(),
    expenses = expenses.toModel(),
)

private fun StatementSectionDto.toModel() = StatementSection(totals, rows.map { it.toModel() })

private fun StatementRowDto.toModel(): StatementRow =
    StatementRow(key, label, color, icon, values, children.map { it.toModel() })
