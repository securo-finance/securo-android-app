package com.usesecuro.feature.rules.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.files.DEFAULT_IMPORT_LIMIT_BYTES
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.FileResult
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.categories.repositoryapi.Category
import com.usesecuro.feature.payees.repositoryapi.PayeesRepository
import com.usesecuro.feature.rules.repositoryapi.ActionOp
import com.usesecuro.feature.rules.repositoryapi.Rule
import com.usesecuro.feature.rules.repositoryapi.RulePack
import com.usesecuro.feature.rules.repositoryapi.RulesError
import com.usesecuro.feature.rules.repositoryapi.RulesRepository
import com.usesecuro.feature.rules.repositoryapi.RulesResult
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

/** Names for the summaries: categories, payees and accounts by id. */
internal data class RuleNames(
    val categories: Map<String, Category> = emptyMap(),
    val payees: Map<String, String> = emptyMap(),
    val accounts: Map<String, String> = emptyMap(),
)

/** An export file picked for import, waiting for the overwrite confirmation. */
internal data class PendingImport(val fileName: String, val ruleCount: Int)

internal data class RulesUiState(
    val filters: RuleFilters = RuleFilters(),
    /** `null` until the cache is read. */
    val rules: List<Rule>? = null,
    val all: List<Rule> = emptyList(),
    val names: RuleNames = RuleNames(),
    val isRefreshing: Boolean = false,
    val isWorking: Boolean = false,
    /** `null` while loading; shown in the packs sheet. */
    val packs: List<RulePack>? = null,
    val pendingImport: PendingImport? = null,
    val message: RulesMessage? = null,
    val error: RulesError? = null,
    val errorDetail: String? = null,
    /** Rules picked by a long press, for turning on or off or deleting together. */
    val selected: Set<String> = emptySet(),
) {
    val isSelecting: Boolean get() = selected.isNotEmpty()

    /** Categories that some rule assigns, for the category filter. */
    val usedCategories: List<Category>
        get() = all.mapNotNull { it.categoryId }.distinct().mapNotNull(names.categories::get)
            .sortedBy { it.name.normalized() }
}

@HiltViewModel
internal class RulesViewModel @Inject constructor(
    private val repository: RulesRepository,
    private val categoriesRepository: CategoriesRepository,
    payeesRepository: PayeesRepository,
    accountsRepository: AccountsRepository,
    private val messages: RuleMessages,
    private val documentFiles: DocumentFiles,
) : ViewModel() {

    private val status = MutableStateFlow(RulesUiState())
    private var refreshJob: Job? = null
    private var importFile: ByteArray? = null

    private val names = combine(
        categoriesRepository.observeCategories(),
        payeesRepository.observePayees(),
        accountsRepository.observeAccounts(),
    ) { categories, payees, accounts ->
        RuleNames(
            categories.associateBy { it.id },
            payees.associate { it.id to it.name },
            accounts.associate { it.id to it.name })
    }

    val uiState: StateFlow<RulesUiState> = combine(
        repository.observeRules(),
        names,
        messages.message,
        status
    ) { rules, names, message, status ->
        val categoryNames = names.categories.mapValues { it.value.name }
        // A selected rule that's gone (deleted elsewhere) leaves the selection.
        val ids = rules.mapTo(HashSet()) { it.id }
        status.copy(
            rules = rules.filteredBy(status.filters, categoryNames),
            all = rules,
            names = names,
            message = status.message ?: message,
            selected = status.selected.filterTo(HashSet()) { it in ids },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RulesUiState())

    init {
        refresh()
    }

    fun onFiltersChange(filters: RuleFilters) = status.update { it.copy(filters = filters) }

    /** Only a pull-to-refresh passes [showProgress]; opening the screen refreshes quietly. */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        status.update { it.copy(isRefreshing = showProgress) }
        refreshJob = viewModelScope.launch {
            val error = repository.refresh()
            status.update { it.copy(isRefreshing = false, error = error) }
        }
    }

    fun setActive(rule: Rule, active: Boolean) = work {
        repository.setActive(rule.id, active)
            .also { if (it is RulesResult.Success) say(RulesMessage.TurnedOn(active)) }
    }

    fun toggleSelection(id: String) =
        status.update { it.copy(selected = if (id in it.selected) it.selected - id else it.selected + id) }

    fun clearSelection() = status.update { it.copy(selected = emptySet()) }

    /** Turns the selected rules on or off (only those not already so), then ends the selection. */
    fun setSelectedActive(active: Boolean) {
        val chosen = selectedRules()
        work {
            each(chosen.filter { it.isActive != active }) { repository.setActive(it.id, active) }
                .also {
                    if (it is RulesResult.Success) say(
                        RulesMessage.BulkTurnedOn(
                            active,
                            chosen.size
                        )
                    )
                }
        }
    }

    /** Deletes the selected rules (confirmed by the screen), then ends the selection. */
    fun deleteSelected() {
        val chosen = selectedRules()
        work {
            each(chosen) { repository.delete(it.id) }
                .also { if (it is RulesResult.Success) say(RulesMessage.BulkDeleted(chosen.size)) }
        }
    }

    private fun selectedRules(): List<Rule> =
        uiState.value.all.filter { it.id in status.value.selected }

    /** Runs [step] on each rule in turn, stopping at the first failure; success clears the selection. */
    private suspend fun each(
        rules: List<Rule>,
        step: suspend (Rule) -> RulesResult<Unit>
    ): RulesResult<Unit> {
        for (rule in rules) {
            val result = step(rule)
            if (result is RulesResult.Failure) return result
        }
        status.update { it.copy(selected = emptySet()) }
        return RulesResult.Success(Unit)
    }

    fun applyAll() = work {
        repository.applyAll()
            .also { if (it is RulesResult.Success) say(RulesMessage.Applied(it.value)) }
    }

    fun scanForTransfers() = work {
        repository.scanForTransfers()
            .also { if (it is RulesResult.Success) say(RulesMessage.TransfersLinked(it.value)) }
    }

    /** Saves the rules export where the user chose ([uri], from the system picker). */
    fun export(uri: String) = work {
        repository.export().also { result ->
            if (result is RulesResult.Success) {
                say(
                    when (val written = documentFiles.write(uri, result.value)) {
                        is FileResult.Ok -> RulesMessage.Exported
                        is FileResult.Failed -> RulesMessage.FileFailed(written.problem)
                    },
                )
            }
        }
    }

    /** Reads the picked file ([uri]) and checks it is a rules export, then asks to confirm. */
    fun pickImport(uri: String) = work {
        when (val read = documentFiles.read(uri, DEFAULT_IMPORT_LIMIT_BYTES, IMPORT_FILE_NAME)) {
            is FileResult.Failed -> {
                say(RulesMessage.FileFailed(read.problem, DEFAULT_IMPORT_LIMIT_BYTES))
                RulesResult.Success(Unit)
            }

            is FileResult.Ok -> repository.inspectImport(read.value.bytes).also { result ->
                if (result is RulesResult.Success) {
                    importFile = read.value.bytes
                    status.update {
                        it.copy(
                            pendingImport = PendingImport(
                                read.value.name,
                                result.value
                            )
                        )
                    }
                }
            }
        }
    }

    fun confirmImport() {
        val file = importFile ?: return
        status.update { it.copy(pendingImport = null) }
        work {
            repository.import(file).also { result ->
                importFile = null
                if (result is RulesResult.Success) say(
                    RulesMessage.Imported(
                        result.value.imported,
                        result.value.skipped
                    )
                )
            }
        }
    }

    fun cancelImport() {
        importFile = null
        status.update { it.copy(pendingImport = null) }
    }

    fun loadPacks() {
        status.update { it.copy(packs = null) }
        viewModelScope.launch {
            when (val result = repository.packs()) {
                is RulesResult.Success -> status.update { it.copy(packs = result.value) }
                is RulesResult.Failure -> status.update {
                    it.copy(
                        packs = emptyList(),
                        error = result.error,
                        errorDetail = result.message
                    )
                }
            }
        }
    }

    fun installPack(code: String, createMissingCategories: Boolean) = work {
        repository.installPack(code, createMissingCategories).also { result ->
            if (result is RulesResult.Success) {
                val installed = result.value
                if (installed.categoriesCreated > 0) categoriesRepository.refresh()
                say(
                    when {
                        installed.installed == 0 && installed.unresolved > 0 -> RulesMessage.PackMissingCategories
                        installed.installed == 0 -> RulesMessage.PackAlreadyInstalled
                        else -> RulesMessage.PackInstalled(
                            installed.installed,
                            installed.categoriesCreated
                        )
                    },
                )
                repository.packs()
                    .let { packs -> if (packs is RulesResult.Success) status.update { it.copy(packs = packs.value) } }
            }
        }
    }

    private fun say(message: RulesMessage) = status.update { it.copy(message = message) }

    private fun work(block: suspend () -> RulesResult<*>) {
        if (status.value.isWorking) return
        status.update { it.copy(isWorking = true) }
        viewModelScope.launch {
            val failure = block() as? RulesResult.Failure
            status.update {
                it.copy(
                    isWorking = false,
                    error = failure?.error,
                    errorDetail = failure?.message
                )
            }
        }
    }

    fun dismissMessage() {
        messages.consume()
        status.update { it.copy(message = null, error = null, errorDetail = null) }
    }

    fun filterByAction(action: ActionOp?) =
        status.update { it.copy(filters = it.filters.copy(action = action)) }

    private companion object {
        /** The name of a picked file whose provider gives none. */
        const val IMPORT_FILE_NAME = "rules.json"
    }
}
