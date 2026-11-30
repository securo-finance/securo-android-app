package com.usesecuro.feature.rules.ui

import com.usesecuro.core.files.FileProblem
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A one-time note for the list's snackbar, like the web's toasts. */
internal sealed interface RulesMessage {
    data class Saved(val isNew: Boolean, val applied: Int) : RulesMessage
    data class TurnedOn(val on: Boolean) : RulesMessage
    data object Deleted : RulesMessage
    data class BulkTurnedOn(val on: Boolean, val count: Int) : RulesMessage
    data class BulkDeleted(val count: Int) : RulesMessage
    data class Applied(val count: Int) : RulesMessage
    data class TransfersLinked(val pairs: Int) : RulesMessage
    data object Exported : RulesMessage
    data class Imported(val imported: Int, val skipped: Int) : RulesMessage
    data class PackInstalled(val rules: Int, val categories: Int) : RulesMessage
    data object PackAlreadyInstalled : RulesMessage
    data object PackMissingCategories : RulesMessage
    data object MatchSaved : RulesMessage
    data object MatchDeleted : RulesMessage
    data object MatchRestored : RulesMessage
    data object MatchExported : RulesMessage
    data class MatchImported(val imported: Int, val skipped: Int) : RulesMessage
    data object Linked : RulesMessage
    data object Declined : RulesMessage

    /** A matching change Securo refused, with its reason when it gave one. */
    data class Failed(
        val error: com.usesecuro.feature.rules.repositoryapi.RulesError,
        val detail: String?
    ) : RulesMessage

    /** An export that couldn't be saved, or an import file that couldn't be read ([limitBytes]: its size limit). */
    data class FileFailed(val problem: FileProblem, val limitBytes: Long? = null) : RulesMessage
}

/** Carries what the editor did back to the list, which shows it once. */
@Singleton
internal class RuleMessages @Inject constructor() {
    private val _message = MutableStateFlow<RulesMessage?>(null)
    val message: StateFlow<RulesMessage?> = _message.asStateFlow()

    fun post(message: RulesMessage) {
        _message.value = message
    }

    fun consume() {
        _message.value = null
    }
}
