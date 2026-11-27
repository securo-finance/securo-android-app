package com.usesecuro.feature.categories.ui

import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.usesecuro.feature.settings.repositoryapi.SettingsRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesResult
import com.usesecuro.feature.categories.repositoryapi.CategoryGroupDraft
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
internal class CategoriesViewModel @Inject constructor(
    private val repository: CategoriesRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val status = MutableStateFlow(CategoriesUiState())
    private var refreshJob: Job? = null

    val uiState: StateFlow<CategoriesUiState> = combine(
        repository.observeCategories(),
        repository.observeGroups(),
        status,
        settingsRepository.preferences.map { it.lockFeeCategory }.distinctUntilChanged(),
    ) { categories, groups, status, lockFeeCategory ->
        status.copy(
            sections = buildSections(categories, groups, status.showHidden),
            hasHidden = categories.any { it.isHidden } || groups.any { it.isHidden },
            groups = groups,
            lockFeeCategory = lockFeeCategory
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoriesUiState())

    init {
        refresh()
    }

    fun setShowHidden(show: Boolean) = status.update { it.copy(showHidden = show) }

    /** Only a pull-to-refresh passes [showProgress]; opening the screen refreshes quietly. */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        status.update { it.copy(isRefreshing = showProgress) }
        refreshJob = viewModelScope.launch {
            val error = repository.refresh()
            status.update { it.copy(isRefreshing = false, error = error) }
        }
    }

    fun saveGroup(id: String?, draft: CategoryGroupDraft) = write {
        if (id == null) repository.createGroup(draft) else repository.updateGroup(id, draft)
    }

    fun setGroupHidden(id: String, hidden: Boolean) =
        write { repository.setGroupHidden(id, hidden) }

    fun deleteGroup(id: String) = write { repository.deleteGroup(id) }

    private fun write(block: suspend () -> CategoriesResult<*>) {
        status.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = block()
            status.update {
                val failure = result as? CategoriesResult.Failure
                it.copy(isSaving = false, error = failure?.error, errorDetail = failure?.message)
            }
        }
    }

    fun dismissError() = status.update { it.copy(error = null, errorDetail = null) }
}
