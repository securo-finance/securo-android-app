package com.usesecuro.feature.payees.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.payees.repositoryapi.Payee
import com.usesecuro.feature.payees.repositoryapi.PayeeDraft
import com.usesecuro.feature.payees.repositoryapi.PayeeType
import com.usesecuro.feature.payees.repositoryapi.PayeesError
import com.usesecuro.feature.payees.repositoryapi.PayeesRepository
import com.usesecuro.feature.payees.repositoryapi.PayeesResult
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

internal data class PayeeForm(
    val name: String = "",
    val type: PayeeType? = null,
    val notes: String = "",
)

internal data class PayeeEditorUiState(
    val isLoading: Boolean = true,
    /** The user changed something in the form: leaving asks first. */
    val hasChanges: Boolean = false,
    val isNew: Boolean = true,
    val form: PayeeForm = PayeeForm(),
    val nameMissing: Boolean = false,
    val isSaving: Boolean = false,
    val error: PayeesError? = null,
    val errorDetail: String? = null,
    val isDone: Boolean = false,
) {
    /** Save stays disabled until there is a name. */
    val canSave: Boolean get() = !isLoading && !isSaving && form.name.isNotBlank()
}

@HiltViewModel(assistedFactory = PayeeEditorViewModel.Factory::class)
internal class PayeeEditorViewModel @AssistedInject constructor(
    @Assisted private val payeeId: String?,
    private val repository: PayeesRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(payeeId: String?): PayeeEditorViewModel
    }

    private val _uiState = MutableStateFlow(PayeeEditorUiState(isNew = payeeId == null))
    val uiState: StateFlow<PayeeEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val payee = payeeId?.let { repository.observePayee(it).first() }
            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    form = payee?.toForm() ?: state.form
                )
            }
        }
    }

    fun onFormChange(form: PayeeForm) = _uiState.update {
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
        if (state.isLoading || state.isSaving || state.isDone) return
        if (state.form.name.isBlank()) {
            _uiState.update { it.copy(nameMissing = true) }
            return
        }
        val form = state.form
        val draft = PayeeDraft(form.name, form.type, form.notes)
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result: PayeesResult<*> =
                if (payeeId == null) repository.create(draft) else repository.update(payeeId, draft)
            when (result) {
                is PayeesResult.Success -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        isDone = true
                    )
                }

                is PayeesResult.Failure -> _uiState.update {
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
        val id = payeeId ?: return
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            when (val result = repository.delete(listOf(id))) {
                is PayeesResult.Success -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        isDone = true
                    )
                }

                is PayeesResult.Failure -> _uiState.update {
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

private fun Payee.toForm() = PayeeForm(name = name, type = type, notes = notes.orEmpty())
