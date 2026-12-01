package com.usesecuro.feature.assets.ui.performance

import com.usesecuro.feature.assets.repositoryapi.Benchmark
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the Performance tab compares with, shared with the Compare screen that adds to it; kept
 * while the app runs, like the tab's other choices.
 */
@Singleton
internal class BenchmarkSelection @Inject constructor() {
    private val _benchmarks = MutableStateFlow<List<Benchmark>>(emptyList())
    val benchmarks: StateFlow<List<Benchmark>> = _benchmarks.asStateFlow()

    val canAdd: Boolean get() = _benchmarks.value.size < MAX_BENCHMARKS

    /** Once each (Securo reads symbols case-insensitively), five at most. */
    fun add(benchmark: Benchmark) = _benchmarks.update { current ->
        if (current.size >= MAX_BENCHMARKS || current.any { it.key.equals(benchmark.key, ignoreCase = true) }) current else current + benchmark
    }

    fun remove(key: String) = _benchmarks.update { current -> current.filterNot { it.key == key } }
}

/** Securo compares with five at most. */
internal const val MAX_BENCHMARKS = 5
