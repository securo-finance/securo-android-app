package com.usesecuro.feature.categories.ui.editor

import com.usesecuro.core.common.text.normalizedForSearch
import com.usesecuro.feature.settings.repositoryapi.SettingsRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.core.ui.category.DEFAULT_CATEGORY_ICON
import com.usesecuro.feature.categories.repositoryapi.CategoriesError
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesResult
import com.usesecuro.feature.categories.repositoryapi.Category
import com.usesecuro.feature.categories.repositoryapi.CategoryDraft
import com.usesecuro.feature.categories.repositoryapi.CategoryGroup
import com.usesecuro.feature.categories.repositoryapi.CategoryUsage
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class CategoryForm(
    val name: String = "",
    val icon: String = DEFAULT_CATEGORY_ICON,
    val color: String = "#6B7280",
    val groupId: String? = null,
    val treatAsTransfer: Boolean = false,
    val isIgnored: Boolean = false,
    val isHidden: Boolean = false,
)

/**
 * The delete confirmation. [usage] is what Securo still files under the category (`null` when the
 * server can't say, before 0.16.3: then Securo itself refuses one in use); when it isn't empty the
 * user picks [moveTo] among [targets] (every other visible category).
 */
internal data class DeleteCheck(
    val usage: CategoryUsage?,
    val targets: List<CategoryOption> = emptyList(),
    val moveTo: String? = null,
) {
    val needsTarget: Boolean get() = usage?.isEmpty == false
    val canConfirm: Boolean get() = !needsTarget || moveTo != null
}

internal data class CategoryEditorUiState(
    val isLoading: Boolean = true,
    /** The user changed something in the form: leaving asks first. */
    val hasChanges: Boolean = false,
    val isNew: Boolean = true,
    val form: CategoryForm = CategoryForm(),
    val groups: List<CategoryGroup> = emptyList(),
    val category: Category? = null,
    /** Preferences' "Lock the Taxes & Fees category": while on, that category can't be deleted here. */
    val lockFeeCategory: Boolean = true,
    val nameMissing: Boolean = false,
    /** Another category already has this name (ignoring case and accents): pickers couldn't tell them apart. */
    val nameTaken: Boolean = false,
    val isSaving: Boolean = false,
    /** Hiding it would leave these rules assigning a hidden category: ask what to do. */
    val rulesToConfirm: List<String>? = null,
    val deleteCheck: DeleteCheck? = null,
    val error: CategoriesError? = null,
    val errorDetail: String? = null,
    val isDone: Boolean = false,
) {
    /** The name is the only required field: Save stays disabled without it. */
    val hasRequiredFields: Boolean get() = !isLoading && form.name.isNotBlank()
}

@HiltViewModel(assistedFactory = CategoryEditorViewModel.Factory::class)
internal class CategoryEditorViewModel @AssistedInject constructor(
    @Assisted("categoryId") private val categoryId: String?,
    @Assisted("groupId") private val groupId: String?,
    private val repository: CategoriesRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(
            @Assisted("categoryId") categoryId: String?,
            @Assisted("groupId") groupId: String?
        ): CategoryEditorViewModel
    }

    private val _uiState = MutableStateFlow(CategoryEditorUiState(isNew = categoryId == null))
    val uiState: StateFlow<CategoryEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val category = categoryId?.let { id ->
                repository.observeCategories().first().firstOrNull { it.id == id }
            }
            val groups = repository.observeGroups().first()
                .filter { !it.isHidden || it.id == category?.groupId || it.id == groupId }
            val lockFeeCategory = settingsRepository.preferences.first().lockFeeCategory
            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    groups = groups,
                    category = category,
                    lockFeeCategory = lockFeeCategory,
                    form = category?.toForm() ?: state.form.copy(
                        groupId = groupId?.takeIf { id -> groups.any { it.id == id } },
                        color = groups.firstOrNull { it.id == groupId }?.color ?: state.form.color,
                    ),
                )
            }
        }
    }

    fun onFormChange(form: CategoryForm) = _uiState.update {
        it.copy(
            form = form,
            hasChanges = it.hasChanges || form != it.form,
            nameMissing = false,
            nameTaken = false,
            error = null,
            errorDetail = null
        )
    }

    fun save() {
        val state = _uiState.value
        if (state.isLoading || state.isSaving || state.isDone) return
        if (state.form.name.isBlank()) {
            _uiState.update { it.copy(nameMissing = true) }
            return
        }
        val hiding = state.category != null && !state.category.isHidden && state.form.isHidden
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val name = state.form.name.trim().normalizedForSearch()
            val taken = repository.observeCategories().first()
                .any { it.id != categoryId && it.name.trim().normalizedForSearch() == name }
            if (taken) {
                _uiState.update { it.copy(isSaving = false, nameTaken = true) }
                return@launch
            }
            if (hiding) {
                // Like the web: rules that assign it are named before hiding.
                val rules =
                    (repository.rulesUsing(categoryId!!) as? CategoriesResult.Success)?.value.orEmpty()
                if (rules.isNotEmpty()) {
                    _uiState.update { it.copy(isSaving = false, rulesToConfirm = rules) }
                    return@launch
                }
            }
            persist(deactivateRules = false)
        }
    }

    /** The answer to [CategoryEditorUiState.rulesToConfirm]; `null` cancels. */
    fun confirmRules(deactivate: Boolean?) {
        _uiState.update { it.copy(rulesToConfirm = null) }
        if (deactivate == null) return
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch { persist(deactivateRules = deactivate) }
    }

    private suspend fun persist(deactivateRules: Boolean) {
        val state = _uiState.value
        val form = state.form
        val draft = CategoryDraft(
            form.name,
            form.icon,
            form.color,
            form.groupId,
            form.treatAsTransfer,
            form.isIgnored
        )
        val result: CategoriesResult<*> = if (categoryId == null) {
            repository.createCategory(draft)
        } else {
            val updated = repository.updateCategory(categoryId, draft)
            if (updated is CategoriesResult.Success && state.category?.isHidden != form.isHidden) {
                repository.setCategoryHidden(categoryId, form.isHidden, deactivateRules)
            } else {
                updated
            }
        }
        when (result) {
            is CategoriesResult.Success -> _uiState.update {
                it.copy(
                    isSaving = false,
                    isDone = true
                )
            }

            is CategoriesResult.Failure -> _uiState.update {
                it.copy(
                    isSaving = false,
                    error = result.error,
                    errorDetail = result.message
                )
            }
        }
    }

    /** Asks Securo what still uses the category, then shows [CategoryEditorUiState.deleteCheck]. */
    fun requestDelete() {
        val id = categoryId ?: return
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true, error = null, errorDetail = null) }
        viewModelScope.launch {
            when (val usage = repository.usage(id)) {
                is CategoriesResult.Success -> {
                    val targets = if (usage.value.isEmpty) emptyList() else targetsFor(id)
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            deleteCheck = DeleteCheck(usage.value, targets)
                        )
                    }
                }
                // A server before 0.16.3 has no usage count: a plain confirmation, and Securo decides.
                is CategoriesResult.Failure -> _uiState.update {
                    if (usage.error == CategoriesError.NOT_FOUND) {
                        it.copy(isSaving = false, deleteCheck = DeleteCheck(usage = null))
                    } else {
                        it.copy(isSaving = false, error = usage.error, errorDetail = usage.message)
                    }
                }
            }
        }
    }

    fun selectMoveTarget(categoryId: String) = _uiState.update { state ->
        state.copy(deleteCheck = state.deleteCheck?.copy(moveTo = categoryId))
    }

    fun dismissDelete() = _uiState.update { it.copy(deleteCheck = null) }

    fun confirmDelete() {
        val id = categoryId ?: return
        val check = _uiState.value.deleteCheck ?: return
        if (!check.canConfirm) return
        _uiState.update { it.copy(isSaving = true, deleteCheck = null) }
        viewModelScope.launch {
            val moveTo = check.moveTo.takeIf { check.needsTarget }
            when (val result = repository.deleteCategory(id, moveTo)) {
                is CategoriesResult.Success -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        isDone = true
                    )
                }

                is CategoriesResult.Failure -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        error = result.error,
                        errorDetail = result.message
                    )
                }
            }
        }
    }

    /** Like the web: any other category that isn't hidden, in the list's order, under its group. */
    private suspend fun targetsFor(id: String): List<CategoryOption> {
        val groups = repository.observeGroups().first().associateBy { it.id }
        return repository.observeCategories().first()
            .filter { it.id != id && !it.isHidden }
            .map {
                CategoryOption(
                    it.id,
                    it.name,
                    it.color,
                    groupName = it.groupId?.let(groups::get)?.name,
                    icon = it.icon
                )
            }
    }
}

private fun Category.toForm() = CategoryForm(
    name = name,
    icon = icon,
    color = color,
    groupId = groupId,
    treatAsTransfer = treatAsTransfer,
    isIgnored = isIgnored,
    isHidden = isHidden,
)
