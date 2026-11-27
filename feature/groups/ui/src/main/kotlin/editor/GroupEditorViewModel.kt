package com.usesecuro.feature.groups.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.auth.repositoryapi.AuthRepository
import com.usesecuro.feature.groups.repositoryapi.GroupDraft
import com.usesecuro.feature.groups.repositoryapi.GroupKind
import com.usesecuro.feature.groups.repositoryapi.GroupsError
import com.usesecuro.feature.groups.repositoryapi.GroupsRepository
import com.usesecuro.feature.groups.repositoryapi.GroupsResult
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

internal data class GroupForm(
    val name: String = "",
    val kind: GroupKind = GroupKind.SOCIAL,
    val currency: String = "USD",
    val notes: String = "",
    val isArchived: Boolean = false,
)

internal data class GroupEditorUiState(
    val isLoading: Boolean = true,
    /** The user changed something in the form: leaving asks first. */
    val hasChanges: Boolean = false,
    val isNew: Boolean = true,
    val form: GroupForm = GroupForm(),
    val currencies: List<SupportedCurrency> = SupportedCurrency.Defaults,
    val isSaving: Boolean = false,
    /** Save was tapped without a name. */
    val nameMissing: Boolean = false,
    val error: GroupsError? = null,
    val errorDetail: String? = null,
    val isDone: Boolean = false,
    val isDeleted: Boolean = false,
) {
    /** Save is always tappable (but once at a time): without a name the tap says so. */
    val canSave: Boolean get() = !isLoading && !isSaving
}

@HiltViewModel(assistedFactory = GroupEditorViewModel.Factory::class)
internal class GroupEditorViewModel @AssistedInject constructor(
    @Assisted private val groupId: String?,
    private val repository: GroupsRepository,
    private val accountsRepository: AccountsRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(groupId: String?): GroupEditorViewModel
    }

    private val _uiState = MutableStateFlow(GroupEditorUiState(isNew = groupId == null))
    val uiState: StateFlow<GroupEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val group = groupId?.let { repository.observeGroup(it).first() }
            val currencies = authRepository.supportedCurrencies()
            val codes = currencies.map { it.code }
            // Like the web: the user's currency by default.
            val primary = accountsRepository.primaryCurrency.first()?.value?.takeIf { it in codes }
                ?: codes.firstOrNull() ?: "USD"
            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    currencies = currencies,
                    form = group?.let {
                        GroupForm(
                            it.name,
                            it.kind,
                            it.defaultCurrency.value,
                            it.notes.orEmpty(),
                            it.isArchived
                        )
                    } ?: state.form.copy(currency = primary),
                )
            }
        }
    }

    fun onFormChange(form: GroupForm) = _uiState.update {
        it.copy(
            form = form,
            hasChanges = it.hasChanges || form != it.form,
            nameMissing = false,
            error = null,
            errorDetail = null
        )
    }

    fun save() {
        val state = _uiState.value
        if (!state.canSave || state.isDone) return
        if (state.form.name.isBlank()) {
            _uiState.update { it.copy(nameMissing = true) }
            return
        }
        val form = state.form
        val draft = GroupDraft(
            form.name,
            form.kind,
            CurrencyCode(form.currency),
            form.notes,
            form.isArchived
        )
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result: GroupsResult<*> =
                if (groupId == null) repository.createGroup(draft) else repository.updateGroup(
                    groupId,
                    draft
                )
            when (result) {
                is GroupsResult.Success -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        isDone = true
                    )
                }

                is GroupsResult.Failure -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        error = result.error,
                        errorDetail = result.message
                    )
                }
            }
        }
    }

    fun delete() {
        val id = groupId ?: return
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            when (val result = repository.deleteGroup(id)) {
                is GroupsResult.Success -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        isDeleted = true
                    )
                }

                is GroupsResult.Failure -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        error = result.error,
                        errorDetail = result.message
                    )
                }
            }
        }
    }
}
