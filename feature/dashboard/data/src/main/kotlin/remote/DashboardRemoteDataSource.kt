package com.usesecuro.feature.dashboard.data.remote

import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.dashboard.repositoryapi.DashboardError
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

sealed interface DashboardFetch {
    /**
     * [layoutKnown] is `false` when the arrangement couldn't be read (an older server, a network
     * blip): the bundle's layout is then not the answer, and the last known one should stay.
     */
    data class Success(val bundle: DashboardBundleDto, val layoutKnown: Boolean = true) : DashboardFetch
    data class Failure(val error: DashboardError) : DashboardFetch
}

class DashboardRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    /**
     * Fetches the five dashboard endpoints in parallel; all must succeed. The web's arrangement comes
     * alongside, but a failure there only leaves it unknown: the figures still arrive.
     */
    suspend fun fetch(month: LocalDate): DashboardFetch = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first()
            ?: return@withContext DashboardFetch.Failure(DashboardError.OFFLINE)
        val api = clientFactory.retrofit(config, authenticated = true).create(DashboardApi::class.java)
        val monthParam = month.toString()
        try {
            coroutineScope {
                val summary = async { api.summary(monthParam) }
                val spending = async { api.spendingByCategory(monthParam) }
                val trend = async { api.monthlyTrend() }
                val history = async { api.balanceHistory(monthParam) }
                val upcoming = async { api.projectedTransactions(monthParam) }
                val layout = async { layoutOrUnknown(api) }
                DashboardFetch.Success(
                    DashboardBundleDto(
                        month = monthParam,
                        summary = summary.await(),
                        spending = spending.await(),
                        trend = trend.await(),
                        balanceHistory = history.await(),
                        upcoming = upcoming.await(),
                        layout = (layout.await() as? LayoutRead.Known)?.items,
                    ),
                    layoutKnown = layout.await() is LayoutRead.Known,
                )
            }
        } catch (_: HttpException) {
            DashboardFetch.Failure(DashboardError.SERVER_ERROR)
        } catch (_: SerializationException) {
            DashboardFetch.Failure(DashboardError.SERVER_ERROR)
        } catch (exception: IOException) {
            DashboardFetch.Failure(
                when (exception.toNetworkFailure()) {
                    NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> DashboardError.UNTRUSTED_CERTIFICATE
                    else -> DashboardError.OFFLINE
                },
            )
        }
    }

    private suspend fun layoutOrUnknown(api: DashboardApi): LayoutRead = try {
        LayoutRead.Known(api.layouts().dashboard)
    } catch (_: HttpException) {
        // Servers before saved arrangements answer 404; a viewer's token might not reach it.
        LayoutRead.Unknown
    } catch (_: SerializationException) {
        LayoutRead.Unknown
    } catch (_: IOException) {
        LayoutRead.Unknown
    }

    private sealed interface LayoutRead {
        data class Known(val items: List<LayoutItemDto>?) : LayoutRead
        data object Unknown : LayoutRead
    }
}
