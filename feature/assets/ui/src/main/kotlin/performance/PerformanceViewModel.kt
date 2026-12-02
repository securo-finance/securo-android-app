package com.usesecuro.feature.assets.ui.performance

import com.usesecuro.feature.assets.repositoryapi.PerformanceMethod
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.AssetsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import com.usesecuro.feature.assets.repositoryapi.Benchmark
import com.usesecuro.feature.assets.repositoryapi.PerformancePeriod
import com.usesecuro.feature.assets.repositoryapi.PortfolioPerformance
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
internal data class PerformanceUiState(
    val period: PerformancePeriod = PerformancePeriod.YEAR_1,
    /** Time-weighted unless the user picks money-weighted (Securo 0.24). */
    val method: PerformanceMethod = PerformanceMethod.TIME_WEIGHTED,
    /** The server measured with a method (0.24+): the choice is offered. */
    val methodsSupported: Boolean = false,
    /** What the portfolio is compared with, in the order added (five at most). */
    val benchmarks: List<Benchmark> = emptyList(),
    val isLoading: Boolean = true,
    val result: PortfolioPerformance? = null,
    /** The server is older than Securo 0.23: no Performance tab there. */
    val unsupported: Boolean = false,
    val error: AssetsError? = null,
) {
    val canAddBenchmark: Boolean get() = benchmarks.size < MAX_BENCHMARKS
}

/** Securo 0.23's Performance tab: the portfolio's return over a period, next to the chosen benchmarks. */
@HiltViewModel
internal class PerformanceViewModel @Inject constructor(
    private val repository: AssetsRepository,
    private val selection: BenchmarkSelection,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PerformanceUiState())
    val uiState: StateFlow<PerformanceUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        // The Compare screen adds to the selection: each change asks Securo again.
        viewModelScope.launch {
            selection.benchmarks.collect { benchmarks ->
                _uiState.update { it.copy(benchmarks = benchmarks) }
                load()
            }
        }
    }

    fun selectPeriod(period: PerformancePeriod) {
        if (period == _uiState.value.period) return
        _uiState.update { it.copy(period = period) }
        load()
    }

    fun selectMethod(method: PerformanceMethod) {
        if (method == _uiState.value.method) return
        _uiState.update { it.copy(method = method) }
        load()
    }

    fun removeBenchmark(key: String) = selection.remove(key)

    fun load() {
        loadJob?.cancel()
        _uiState.update { it.copy(isLoading = true, error = null) }
        loadJob = viewModelScope.launch {
            val state = _uiState.value
            when (val result = repository.performance(state.period, state.benchmarks, state.method)) {
                is AssetsResult.Success -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        result = result.value,
                        unsupported = result.value == null,
                        // Once seen, kept: a later failure doesn't take the choice away.
                        methodsSupported = it.methodsSupported || result.value?.method != null,
                    )
                }

                is AssetsResult.Failure -> _uiState.update { it.copy(isLoading = false, error = result.error) }
            }
        }
    }
}
