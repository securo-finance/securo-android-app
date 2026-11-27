package com.usesecuro.feature.rules.ui.matching

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.files.DEFAULT_IMPORT_LIMIT_BYTES
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.FileResult
import com.usesecuro.feature.rules.repositoryapi.MatchEvent
import com.usesecuro.feature.rules.repositoryapi.MatchRule
import com.usesecuro.feature.rules.repositoryapi.MatchSuggestion
import com.usesecuro.feature.rules.repositoryapi.MatchingRepository
import com.usesecuro.feature.rules.repositoryapi.MatchingSet
import com.usesecuro.feature.rules.repositoryapi.RulesError
import com.usesecuro.feature.rules.repositoryapi.RulesResult
import com.usesecuro.feature.rules.ui.RuleMessages
import com.usesecuro.feature.rules.ui.RulesMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A matching-rules file picked for one set, waiting for the overwrite confirmation. */
internal data class PendingMatchImport(val node: String, val fileName: String, val ruleCount: Int)

internal data class MatchingUiState(
    /** `null` until loaded. */
    val sets: List<MatchingSet>? = null,
    val setsFailed: RulesError? = null,
    val suggestions: List<MatchSuggestion>? = null,
    val queueFailed: RulesError? = null,
    val events: List<MatchEvent>? = null,
    val historyFailed: RulesError? = null,
    val isRefreshing: Boolean = false,
    /** Suggestions being answered, so their buttons wait. */
    val answering: Set<String> = emptySet(),
    val isWorking: Boolean = false,
    val pendingImport: PendingMatchImport? = null,
)

/** Securo's matching: its rule sets (shown under the categorization rules), the queue and the history. */
@HiltViewModel
internal class MatchingViewModel @Inject constructor(
    private val repository: MatchingRepository,
    private val messages: RuleMessages,
    private val documentFiles: DocumentFiles,
) : ViewModel() {

    private val status = MutableStateFlow(MatchingUiState())
    private var importFile: ByteArray? = null

    val uiState: StateFlow<MatchingUiState> = combine(repository.sets, status) { sets, status ->
        status.copy(sets = sets)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MatchingUiState())

    init {
        loadSets()
        loadQueue()
        loadHistory()
    }

    fun loadSets() {
        viewModelScope.launch {
            val error = repository.refreshSets()
            status.update { it.copy(setsFailed = error) }
        }
    }

    /** Only a pull-to-refresh passes [showProgress]. */
    fun loadQueue(showProgress: Boolean = false) {
        if (showProgress) status.update { it.copy(isRefreshing = true) }
        viewModelScope.launch {
            val result = repository.suggestions()
            status.update {
                when (result) {
                    is RulesResult.Success -> it.copy(isRefreshing = false, suggestions = result.value, queueFailed = null)
                    is RulesResult.Failure -> it.copy(isRefreshing = false, queueFailed = result.error)
                }
            }
        }
    }

    fun loadHistory(showProgress: Boolean = false) {
        if (showProgress) status.update { it.copy(isRefreshing = true) }
        viewModelScope.launch {
            val result = repository.history()
            status.update {
                when (result) {
                    is RulesResult.Success -> it.copy(isRefreshing = false, events = result.value, historyFailed = null)
                    is RulesResult.Failure -> it.copy(isRefreshing = false, historyFailed = result.error)
                }
            }
        }
    }

    fun setEnabled(rule: MatchRule, enabled: Boolean) = work { repository.setEnabled(rule.node, rule.id, enabled) }

    /** Moves a rule one place earlier ([by] = -1) or later (+1); the first that matches wins. */
    fun move(set: MatchingSet, index: Int, by: Int) {
        val target = index + by
        if (target !in set.rules.indices) return
        val ids = set.rules.map { it.id }.toMutableList().apply { add(target, removeAt(index)) }
        work { repository.reorder(set.node, ids) }
    }

    fun reset(node: String, id: String) = work {
        repository.resetRule(node, id).also { if (it is RulesResult.Success) messages.post(RulesMessage.MatchRestored) }
    }

    fun delete(rule: MatchRule) = work {
        repository.deleteRule(rule.node, rule.id).also { if (it is RulesResult.Success) messages.post(RulesMessage.MatchDeleted) }
    }

    /** Saves [node]'s export where the user chose ([uri], from the system picker). */
    fun export(node: String, uri: String) = work {
        repository.export(node).also { result ->
            if (result is RulesResult.Success) {
                messages.post(
                    when (val written = documentFiles.write(uri, result.value)) {
                        is FileResult.Ok -> RulesMessage.MatchExported
                        is FileResult.Failed -> RulesMessage.FileFailed(written.problem)
                    },
                )
            }
        }
    }

    /** Reads the picked file ([uri]) and checks it is a matching-rules export, then asks to confirm. */
    fun pickImport(node: String, uri: String) = work {
        when (val read = documentFiles.read(uri, DEFAULT_IMPORT_LIMIT_BYTES, IMPORT_FILE_NAME)) {
            is FileResult.Failed -> {
                messages.post(RulesMessage.FileFailed(read.problem, DEFAULT_IMPORT_LIMIT_BYTES))
                RulesResult.Success(Unit)
            }
            is FileResult.Ok -> repository.inspectImport(read.value.bytes).also { result ->
                if (result is RulesResult.Success) {
                    importFile = read.value.bytes
                    status.update { it.copy(pendingImport = PendingMatchImport(node, read.value.name, result.value)) }
                }
            }
        }
    }

    fun confirmImport() {
        val pending = status.value.pendingImport ?: return
        val file = importFile ?: return
        status.update { it.copy(pendingImport = null) }
        work {
            repository.import(pending.node, file).also { result ->
                importFile = null
                if (result is RulesResult.Success) messages.post(RulesMessage.MatchImported(result.value.first, result.value.second))
            }
        }
    }

    fun cancelImport() {
        importFile = null
        status.update { it.copy(pendingImport = null) }
    }

    fun accept(id: String) = answer(id, accept = true)

    fun decline(id: String) = answer(id, accept = false)

    private fun answer(id: String, accept: Boolean) {
        if (id in status.value.answering) return
        status.update { it.copy(answering = it.answering + id) }
        viewModelScope.launch {
            val result = if (accept) repository.accept(id) else repository.decline(id)
            status.update { it.copy(answering = it.answering - id) }
            when (result) {
                is RulesResult.Success -> {
                    status.update { state -> state.copy(suggestions = state.suggestions?.filterNot { it.id == id }) }
                    messages.post(if (accept) RulesMessage.Linked else RulesMessage.Declined)
                    loadHistory()
                }
                is RulesResult.Failure -> {
                    messages.post(RulesMessage.Failed(result.error, result.message))
                    // Answered elsewhere, or changed since: show the queue as it is now.
                    loadQueue()
                }
            }
        }
    }

    private fun work(block: suspend () -> RulesResult<*>) {
        if (status.value.isWorking) return
        status.update { it.copy(isWorking = true) }
        viewModelScope.launch {
            val failure = block() as? RulesResult.Failure
            status.update { it.copy(isWorking = false) }
            failure?.let { messages.post(RulesMessage.Failed(it.error, it.message)) }
        }
    }

    private companion object {
        /** The name of a picked file whose provider gives none. */
        const val IMPORT_FILE_NAME = "matching.json"
    }
}
