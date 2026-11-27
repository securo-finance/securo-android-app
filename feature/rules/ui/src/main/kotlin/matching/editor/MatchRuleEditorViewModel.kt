package com.usesecuro.feature.rules.ui.matching.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.payees.repositoryapi.PayeesRepository
import com.usesecuro.feature.rules.repositoryapi.MatchRule
import com.usesecuro.feature.rules.repositoryapi.MatchingRepository
import com.usesecuro.feature.rules.repositoryapi.RulesError
import com.usesecuro.feature.rules.repositoryapi.RulesResult
import com.usesecuro.feature.rules.ui.RuleMessages
import com.usesecuro.feature.rules.ui.RulesMessage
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

internal data class PickOption(val id: String, val label: String)

internal data class MatchEditorUiState(
    val isLoading: Boolean = true,
    val node: String = "",
    /** `null` for a new rule. */
    val rule: MatchRule? = null,
    val form: MatchForm = MatchForm(),
    val accounts: List<PickOption> = emptyList(),
    val payees: List<PickOption> = emptyList(),
    val isSaving: Boolean = false,
    val error: RulesError? = null,
    val errorDetail: String? = null,
    val isDone: Boolean = false,
) {
    val isNew: Boolean get() = rule == null
    val canSave: Boolean get() = !isLoading && !isSaving && form.isValid(creating = isNew)

    /** A new rule without its name: Save stays tappable and says so (other problems show at their fields). */
    val nameMissing: Boolean get() = isNew && form.name.isBlank()
}

@HiltViewModel(assistedFactory = MatchRuleEditorViewModel.Factory::class)
internal class MatchRuleEditorViewModel @AssistedInject constructor(
    @Assisted("node") private val node: String,
    @Assisted("ruleId") private val ruleId: String?,
    private val repository: MatchingRepository,
    accountsRepository: AccountsRepository,
    payeesRepository: PayeesRepository,
    private val messages: RuleMessages,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(
            @Assisted("node") node: String,
            @Assisted("ruleId") ruleId: String?
        ): MatchRuleEditorViewModel
    }

    private val _uiState = MutableStateFlow(MatchEditorUiState(node = node))
    val uiState: StateFlow<MatchEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            if (ruleId != null && repository.sets.value == null) repository.refreshSets()
            val rule =
                ruleId?.let { id -> repository.sets.value?.firstOrNull { it.node == node }?.rules?.firstOrNull { it.id == id } }
            val accounts =
                accountsRepository.observeAccounts().first().sortedBy { it.name.lowercase() }
                    .map { PickOption(it.id, it.name) }
            val payees = payeesRepository.observePayees().first().map { PickOption(it.id, it.name) }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    rule = rule,
                    form = rule?.let(MatchForm::of) ?: MatchForm.blank(node),
                    accounts = accounts,
                    payees = payees,
                    // The rule is gone (deleted elsewhere): say so instead of creating a new one.
                    error = if (ruleId != null && rule == null) RulesError.NOT_FOUND else null,
                )
            }
        }
    }

    fun onFormChange(form: MatchForm) =
        _uiState.update { it.copy(form = form, error = null, errorDetail = null) }

    fun save() {
        val state = _uiState.value
        if (!state.canSave || state.isDone) return
        val draft = state.form.toDraft(node)
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val rule = state.rule
            val result = if (rule == null) repository.createRule(
                node,
                draft
            ) else repository.updateRule(node, rule.id, draft)
            finish(result, RulesMessage.MatchSaved)
        }
    }

    fun restore() = act(RulesMessage.MatchRestored) { rule -> repository.resetRule(node, rule.id) }

    fun delete() = act(RulesMessage.MatchDeleted) { rule -> repository.deleteRule(node, rule.id) }

    private fun act(message: RulesMessage, block: suspend (MatchRule) -> RulesResult<Unit>) {
        val rule = _uiState.value.rule ?: return
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch { finish(block(rule), message) }
    }

    private fun finish(result: RulesResult<Unit>, message: RulesMessage) {
        when (result) {
            is RulesResult.Success -> {
                messages.post(message)
                _uiState.update { it.copy(isSaving = false, isDone = true) }
            }

            is RulesResult.Failure -> _uiState.update {
                it.copy(
                    isSaving = false,
                    error = result.error,
                    errorDetail = result.message
                )
            }
        }
    }
}
