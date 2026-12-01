package com.usesecuro.feature.assets.ui.performance

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.AssetsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import com.usesecuro.feature.assets.repositoryapi.Benchmark
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
internal data class BenchmarkSearchUiState(
    val query: String = "",
    val matches: List<Benchmark> = emptyList(),
    val isSearching: Boolean = false,
    val error: AssetsError? = null,
    /** Already compared: shown as such, not added twice. */
    val chosen: Set<String> = emptySet(),
) {
    /** Typed enough to ask the server (it wants two characters). */
    val isActive: Boolean get() = query.trim().length >= MIN_QUERY
}

/** The Compare screen: searches Securo's benchmark catalogs as the user types. */
@HiltViewModel
internal class BenchmarkSearchViewModel @Inject constructor(
    private val repository: AssetsRepository,
    private val selection: BenchmarkSelection,
) : ViewModel() {
    private val _uiState = MutableStateFlow(BenchmarkSearchUiState(chosen = selection.benchmarks.value.map { it.key.lowercase() }.toSet()))
    val uiState: StateFlow<BenchmarkSearchUiState> = _uiState.asStateFlow()
    private var searchJob: Job? = null

    fun onQueryChange(query: String) {
        searchJob?.cancel()
        _uiState.update { it.copy(query = query, error = null) }
        if (!_uiState.value.isActive) {
            _uiState.update { it.copy(matches = emptyList(), isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MILLIS)
            _uiState.update { it.copy(isSearching = true) }
            val result = repository.searchBenchmarks(query.trim())
            _uiState.update { state ->
                when (result) {
                    is AssetsResult.Success -> state.copy(matches = result.value, isSearching = false)
                    is AssetsResult.Failure -> state.copy(matches = emptyList(), isSearching = false, error = result.error)
                }
            }
        }
    }

    /** Adds it to the comparison; the screen then closes. */
    fun pick(benchmark: Benchmark) = selection.add(benchmark)
}

private const val MIN_QUERY = 2
private const val SEARCH_DEBOUNCE_MILLIS = 300L
