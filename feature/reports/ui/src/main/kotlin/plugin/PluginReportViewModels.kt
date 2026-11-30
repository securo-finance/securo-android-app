package com.usesecuro.feature.reports.ui.plugin

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.reports.repositoryapi.PluginReport
import com.usesecuro.feature.reports.repositoryapi.PluginReportInfo
import com.usesecuro.feature.reports.repositoryapi.PluginReportPeriod
import com.usesecuro.feature.reports.repositoryapi.PluginReportResult
import com.usesecuro.feature.reports.repositoryapi.ReportRange
import com.usesecuro.feature.reports.repositoryapi.ReportsError
import com.usesecuro.feature.reports.repositoryapi.ReportsRepository
import com.usesecuro.feature.reports.ui.lastMonth
import com.usesecuro.feature.reports.ui.periodOf
import com.usesecuro.feature.reports.ui.thisMonth
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toKotlinLocalDate
import java.util.Locale
import javax.inject.Inject

/** The installed plugins' reports; `null` until asked. */
@HiltViewModel
internal class PluginReportsViewModel @Inject constructor(
    private val repository: ReportsRepository,
) : ViewModel() {
    private val _reports = MutableStateFlow<List<PluginReportInfo>?>(null)
    val reports: StateFlow<List<PluginReportInfo>?> = _reports.asStateFlow()

    init {
        viewModelScope.launch { _reports.value = repository.pluginReports(Locale.getDefault().toLanguageTag()) }
    }
}

/** The periods a plugin report offers, like the reports' presets. */
internal enum class PluginPeriod { THIS_MONTH, LAST_MONTH, MONTHS_3, MONTHS_6, YEAR_TO_DATE, YEAR_1 }

@Immutable
internal data class PluginReportUiState(
    val info: PluginReportInfo? = null,
    val period: PluginPeriod = PluginPeriod.MONTHS_6,
    val isLoading: Boolean = true,
    val report: PluginReport? = null,
    val error: ReportsError? = null,
    /** Securo's own words, when it refused (the plugin failed, for one). */
    val errorDetail: String? = null,
)

/** One plugin report over a period, read online each time. */
@HiltViewModel(assistedFactory = PluginReportViewModel.Factory::class)
internal class PluginReportViewModel @AssistedInject constructor(
    @Assisted("plugin") private val pluginId: String,
    @Assisted("key") private val key: String,
    private val repository: ReportsRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(@Assisted("plugin") pluginId: String, @Assisted("key") key: String): PluginReportViewModel
    }

    /** Injectable for tests. */
    internal var today: () -> LocalDate = { java.time.LocalDate.now().toKotlinLocalDate() }

    private val _uiState = MutableStateFlow(PluginReportUiState())
    val uiState: StateFlow<PluginReportUiState> = _uiState.asStateFlow()
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            val info = repository.pluginReports(Locale.getDefault().toLanguageTag()).firstOrNull { it.pluginId == pluginId && it.key == key }
            if (info == null) {
                _uiState.update { it.copy(isLoading = false, error = ReportsError.NOT_AVAILABLE) }
            } else {
                _uiState.update { it.copy(info = info) }
                load()
            }
        }
    }

    fun selectPeriod(period: PluginPeriod) {
        if (period == _uiState.value.period) return
        _uiState.update { it.copy(period = period) }
        load()
    }

    fun load() {
        val info = _uiState.value.info ?: return
        loadJob?.cancel()
        _uiState.update { it.copy(isLoading = true, error = null, errorDetail = null) }
        loadJob = viewModelScope.launch {
            val period = periodFor(_uiState.value.period, today())
            when (val result = repository.pluginReport(info, PluginReportPeriod(period.from, period.to))) {
                is PluginReportResult.Success -> _uiState.update { it.copy(isLoading = false, report = result.report) }
                is PluginReportResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, report = null, error = result.error, errorDetail = result.detail)
                }
            }
        }
    }
}

internal fun periodFor(period: PluginPeriod, today: LocalDate) = when (period) {
    PluginPeriod.THIS_MONTH -> thisMonth(today)
    PluginPeriod.LAST_MONTH -> lastMonth(today)
    PluginPeriod.MONTHS_3 -> periodOf(ReportRange.Months(THREE), today)
    PluginPeriod.MONTHS_6 -> periodOf(ReportRange.Months(SIX), today)
    PluginPeriod.YEAR_TO_DATE -> periodOf(ReportRange.YearToDate, today)
    PluginPeriod.YEAR_1 -> periodOf(ReportRange.Months(TWELVE), today)
}

private const val THREE = 3
private const val SIX = 6
private const val TWELVE = 12
