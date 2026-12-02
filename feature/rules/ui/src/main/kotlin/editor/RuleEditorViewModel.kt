package com.usesecuro.feature.rules.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.ui.account.AccountOption
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.core.ui.form.CreateFailure
import com.usesecuro.core.ui.form.CreateStatus
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesError
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesResult
import com.usesecuro.feature.categories.repositoryapi.createNamed
import com.usesecuro.feature.payees.repositoryapi.PayeesRepository
import com.usesecuro.feature.rules.navigation.RuleFromTransaction
import com.usesecuro.feature.rules.repositoryapi.ActionOp
import com.usesecuro.feature.rules.repositoryapi.ConditionField
import com.usesecuro.feature.rules.repositoryapi.JoinOp
import com.usesecuro.feature.rules.repositoryapi.Rule
import com.usesecuro.feature.rules.repositoryapi.RuleAction
import com.usesecuro.feature.rules.repositoryapi.RuleDraft
import com.usesecuro.feature.rules.repositoryapi.RuleNode
import com.usesecuro.feature.rules.repositoryapi.RulePreviewItem
import com.usesecuro.feature.rules.repositoryapi.RulesError
import com.usesecuro.feature.rules.repositoryapi.RulesRepository
import com.usesecuro.feature.rules.repositoryapi.RulesResult
import com.usesecuro.feature.rules.ui.RuleMessages
import com.usesecuro.feature.rules.ui.RulesMessage
import com.usesecuro.feature.rules.ui.hasBlankValue
import com.usesecuro.feature.rules.ui.isComplete
import com.usesecuro.feature.rules.ui.leaves
import com.usesecuro.feature.rules.ui.newAction
import com.usesecuro.feature.rules.ui.newCondition
import com.usesecuro.feature.rules.ui.parsePriority
import com.usesecuro.feature.rules.ui.previewable
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class RuleForm(
    val name: String = "",
    val priority: String = "0",
    val conditionsOp: JoinOp = JoinOp.AND,
    val conditions: List<RuleNode> = listOf(newCondition()),
    val actions: List<RuleAction> = listOf(newAction()),
    /** Kept as it was: the list's power button owns it. */
    val isActive: Boolean = true,
    val applyToExisting: Boolean = true,
    val overwriteExistingCategories: Boolean = false,
) {
    val hasBlankCondition: Boolean get() = conditions.hasBlankValue()

    fun toDraft(actions: List<RuleAction> = this.actions) = RuleDraft(
        name = name,
        conditionsOp = conditionsOp,
        conditions = conditions,
        actions = actions,
        priority = parsePriority(priority),
        isActive = isActive,
        applyToExisting = applyToExisting,
        overwriteExistingCategories = overwriteExistingCategories,
    )
}

/** The expandable "what would this rule do?" panel. */
internal data class PreviewState(
    val isOpen: Boolean = false,
    val isLoading: Boolean = false,
    val failed: Boolean = false,
    val matched: Int? = null,
    val willChange: Int = 0,
    val willApply: Boolean = true,
    val sample: List<RulePreviewItem> = emptyList(),
) {
    val hasMore: Boolean get() = matched != null && sample.size < matched
}

internal data class RuleEditorUiState(
    val isLoading: Boolean = true,
    val isNew: Boolean = true,
    val form: RuleForm = RuleForm(),
    val categories: List<CategoryOption> = emptyList(),
    val payees: List<DropdownOption> = emptyList(),
    val assignedPayeeIds: Set<String> = emptySet(), // Payees other rules' conditions use (Securo 0.24 hides them).
    val accounts: List<AccountOption> = emptyList(),
    val preview: PreviewState = PreviewState(),
    val isSaving: Boolean = false,
    val error: RulesError? = null,
    val errorDetail: String? = null,
    val isDone: Boolean = false,
    /** "Add to existing rule" found the transaction's description already matched. */
    val alreadyMatches: Boolean = false,
    /** "Create “…”" in a "Set category" action's list. */
    val categoryCreate: CreateStatus = CreateStatus(),
) {
    /** Like the web: a name, a value in every condition, and complete actions. */
    val canSave: Boolean
        get() = !isLoading && !isSaving && form.name.isNotBlank() && conditionsReady && actionsReady

    /** Every condition filled in (and at least one). */
    val conditionsReady: Boolean
        get() = form.conditions.leaves().isNotEmpty() && !form.hasBlankCondition

    /** Every action complete (and at least one). */
    val actionsReady: Boolean get() = form.actions.isNotEmpty() && form.actions.all { it.isComplete() }
}

@HiltViewModel(assistedFactory = RuleEditorViewModel.Factory::class)
internal class RuleEditorViewModel @AssistedInject constructor(
    @Assisted private val ruleId: String?,
    @Assisted private val fromTransaction: RuleFromTransaction?,
    private val repository: RulesRepository,
    private val categoriesRepository: CategoriesRepository,
    payeesRepository: PayeesRepository,
    accountsRepository: AccountsRepository,
    private val messages: RuleMessages,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(ruleId: String?, fromTransaction: RuleFromTransaction?): RuleEditorViewModel
    }

    private val _uiState = MutableStateFlow(RuleEditorUiState(isNew = ruleId == null))
    val uiState: StateFlow<RuleEditorUiState> = _uiState.asStateFlow()
    private var previewJob: Job? = null

    init {
        viewModelScope.launch {
            val rule = ruleId?.let { repository.observeRule(it).first() }
            val referenced = rule?.let { r ->
                r.conditions.leaves().map { it.value } + r.actions.mapNotNull { it.value }
            }.orEmpty().toSet() +
                    listOfNotNull(fromTransaction?.categoryId, fromTransaction?.payeeId)
            // A transaction starts a new rule, or widens the existing one (never a rule that's gone).
            val (form, alreadyMatches) = when {
                rule != null -> if (fromTransaction == null) rule.toForm() to false else rule.toForm()
                    .widenedFor(rule, fromTransaction)

                ruleId == null && fromTransaction != null -> fromTransaction.toNewForm() to false
                else -> RuleForm() to false
            }
            val groups = categoriesRepository.observeGroups().first().associate { it.id to it.name }
            val categories = categoriesRepository.observeCategories().first()
                .filter { !it.isHidden || it.id in referenced }
                .map {
                    CategoryOption(
                        it.id,
                        it.name,
                        it.color,
                        it.groupId?.let(groups::get),
                        it.icon
                    )
                }
            val payees =
                payeesRepository.observePayees().first().map { DropdownOption(it.id, it.name) }
            val accounts = accountsRepository.observeAccounts().first()
                .filter { !it.isClosed || it.id in referenced }
                .sortedBy { it.name.lowercase() }
                .map {
                    AccountOption(
                        it.id,
                        it.name,
                        it.currency.value,
                        it.currentBalance,
                        it.institutionName
                    )
                }
            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    form = form,
                    alreadyMatches = alreadyMatches,
                    categories = categories,
                    payees = payees,
                    assignedPayeeIds = assignedConditionPayeeIds(repository.observeRules().first(), rule),
                    accounts = accounts,
                )
            }
        }
    }

    /**
     * Editing conditions or actions closes the preview, so it never describes a draft the user moved
     * on from; the apply flags keep it open and refresh it, since watching the numbers move is the point.
     */
    fun onFormChange(form: RuleForm) {
        val old = _uiState.value.form
        val ruleChanged =
            old.conditions != form.conditions || old.conditionsOp != form.conditionsOp || old.actions != form.actions
        val flagsChanged =
            old.applyToExisting != form.applyToExisting || old.overwriteExistingCategories != form.overwriteExistingCategories
        _uiState.update { it.copy(form = form, error = null, errorDetail = null) }
        if (ruleChanged) {
            previewJob?.cancel()
            _uiState.update { it.copy(preview = PreviewState()) }
        } else if (flagsChanged && _uiState.value.preview.isOpen) {
            loadPreview(reset = true)
        }
    }

    /**
     * "Create “…”" in the category list of the action at [actionIndex] (Securo 0.16.2, online only):
     * Securo makes the category, and that action sets it.
     */
    fun createCategory(actionIndex: Int, name: String) {
        if (_uiState.value.categoryCreate.isCreating || name.isBlank()) return
        _uiState.update { it.copy(categoryCreate = CreateStatus(isCreating = true)) }
        viewModelScope.launch {
            when (val result = categoriesRepository.createNamed(name)) {
                is CategoriesResult.Success -> {
                    val category = result.value
                    val option = CategoryOption(
                        category.id,
                        category.name,
                        category.color,
                        groupName = null,
                        icon = category.icon
                    )
                    _uiState.update { state ->
                        state.copy(
                            categories = if (state.categories.any { it.id == option.id }) state.categories else state.categories + option,
                            categoryCreate = CreateStatus(),
                        )
                    }
                    val form = _uiState.value.form
                    onFormChange(
                        form.copy(
                            actions = form.actions.mapIndexed { index, action ->
                                if (index == actionIndex && action.knownOp == ActionOp.SET_CATEGORY) action.copy(
                                    value = category.id
                                ) else action
                            },
                        ),
                    )
                }

                is CategoriesResult.Failure -> _uiState.update {
                    it.copy(
                        categoryCreate = when (result.error) {
                            CategoriesError.OFFLINE -> CreateStatus(failure = CreateFailure.OFFLINE)
                            CategoriesError.READ_ONLY -> CreateStatus(failure = CreateFailure.READ_ONLY)
                            else -> CreateStatus(
                                failure = CreateFailure.FAILED,
                                detail = result.message
                            )
                        },
                    )
                }
            }
        }
    }

    /** A new search forgets the last failure; a creation still running keeps its spinner. */
    fun clearCreateError() {
        _uiState.update { if (it.categoryCreate.isCreating) it else it.copy(categoryCreate = CreateStatus()) }
    }

    fun togglePreview() {
        if (_uiState.value.preview.isOpen) {
            previewJob?.cancel()
            _uiState.update {
                it.copy(
                    preview = it.preview.copy(
                        isOpen = false,
                        isLoading = false
                    )
                )
            }
        } else {
            _uiState.update { it.copy(preview = PreviewState(isOpen = true)) }
            loadPreview(reset = true)
        }
    }

    fun loadMorePreview() {
        val preview = _uiState.value.preview
        if (preview.isLoading || !preview.hasMore) return
        loadPreview(reset = false)
    }

    private fun loadPreview(reset: Boolean) {
        val state = _uiState.value
        if (state.form.hasBlankCondition || state.form.conditions.leaves().isEmpty()) return
        val offset = if (reset) 0 else state.preview.sample.size
        previewJob?.cancel()
        _uiState.update { it.copy(preview = it.preview.copy(isLoading = true, failed = false)) }
        previewJob = viewModelScope.launch {
            val draft = state.form.toDraft(actions = state.form.actions.previewable())
            when (val result = repository.preview(draft, offset = offset, limit = PREVIEW_PAGE)) {
                is RulesResult.Success -> _uiState.update {
                    val page = result.value
                    it.copy(
                        preview = it.preview.copy(
                            isLoading = false,
                            matched = page.matched,
                            willChange = page.willChange,
                            willApply = page.willApply,
                            sample = if (reset) page.sample else it.preview.sample + page.sample,
                        ),
                    )
                }

                is RulesResult.Failure -> _uiState.update {
                    it.copy(
                        preview = it.preview.copy(
                            isLoading = false,
                            failed = true
                        )
                    )
                }
            }
        }
    }

    fun save() {
        val state = _uiState.value
        if (!state.canSave || state.isDone) return
        val draft = state.form.toDraft()
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result =
                if (ruleId == null) repository.create(draft) else repository.update(ruleId, draft)
            when (result) {
                is RulesResult.Success -> {
                    // Opened from a transaction, the editor returns there, not to the list that shows the note.
                    if (fromTransaction == null) messages.post(
                        RulesMessage.Saved(
                            isNew = ruleId == null,
                            applied = result.value
                        )
                    )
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

    fun delete() {
        val id = ruleId ?: return
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            when (val result = repository.delete(id)) {
                is RulesResult.Success -> {
                    messages.post(RulesMessage.Deleted)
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

    private companion object {
        /** Each page re-runs the rule over the whole ledger, so pages are large (Securo caps them at 100). */
        const val PREVIEW_PAGE = 50
    }
}

/** An edit keeps the rule's switch and doesn't touch existing transactions unless asked, like the web. */
private fun Rule.toForm() = RuleForm(
    name = name,
    priority = priority.toString(),
    conditionsOp = conditionsOp,
    conditions = conditions.ifEmpty { listOf(newCondition()) },
    actions = actions.ifEmpty { listOf(newAction()) },
    isActive = isActive,
    applyToExisting = false,
)

/** Fields the app can edit; used by the screen to pick a value editor. */
internal val RuleNode.isKnownField: Boolean
    get() = this !is com.usesecuro.feature.rules.repositoryapi.RuleCondition || ConditionField.fromWire(
        field
    ) != null

internal val RuleAction.knownOp: ActionOp? get() = ActionOp.fromWire(op)
