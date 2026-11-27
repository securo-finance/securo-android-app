package com.usesecuro.feature.transactions.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.rules.navigation.RuleFromTransaction
import com.usesecuro.feature.rules.repositoryapi.RuleCondition
import com.usesecuro.feature.rules.repositoryapi.RulesRepository
import com.usesecuro.feature.rules.repositoryapi.acceptsAnotherMatch
import com.usesecuro.feature.rules.repositoryapi.assignedCategoryId
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A rule "Add to existing rule" offers: its name and what its conditions look for. */
internal data class RuleChoice(val id: String, val name: String, val matches: String)

/** Rules setting the same category, under its name and group (`null` name when it isn't on the device). */
internal data class RuleChoiceGroup(val categoryName: String?, val groupName: String?, val rules: List<RuleChoice>)

internal data class AddToRuleUiState(val isLoading: Boolean = true, val groups: List<RuleChoiceGroup> = emptyList())

/**
 * The web's "Add to existing rule": the cached rules a description match can widen, grouped by the
 * category they set. Once the picked rule comes back changed from its editor, [appliedCategoryId]
 * says which category it set, so the form shows what Securo gave the transaction.
 */
@HiltViewModel
internal class AddToRuleViewModel @Inject constructor(
    private val rulesRepository: RulesRepository,
    categoriesRepository: CategoriesRepository,
) : ViewModel() {

    val uiState: StateFlow<AddToRuleUiState> = combine(
        rulesRepository.observeRules(),
        categoriesRepository.observeCategories(),
        categoriesRepository.observeGroups(),
    ) { rules, categories, groups ->
        val groupNames = groups.associate { it.id to it.name }
        val byId = categories.associateBy { it.id }
        val choices = rules.filter { it.acceptsAnotherMatch }.groupBy { it.assignedCategoryId }
        AddToRuleUiState(
            isLoading = false,
            groups = choices.map { (categoryId, inCategory) ->
                val category = categoryId?.let(byId::get)
                RuleChoiceGroup(
                    categoryName = category?.name,
                    groupName = category?.groupId?.let(groupNames::get),
                    rules = inCategory.map { rule ->
                        RuleChoice(rule.id, rule.name, rule.conditions.filterIsInstance<RuleCondition>().joinToString(", ") { it.value })
                    },
                )
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AddToRuleUiState())

    private val _appliedCategoryId = MutableStateFlow<String?>(null)
    val appliedCategoryId: StateFlow<String?> = _appliedCategoryId.asStateFlow()
    private var watch: Job? = null

    /** Waits for the rule [ruleId] to be saved from its editor (the cache then holds Securo's answer). */
    fun watch(ruleId: String) {
        watch?.cancel()
        watch = viewModelScope.launch {
            val before = rulesRepository.observeRule(ruleId).first()
            val saved = rulesRepository.observeRule(ruleId).filterNotNull().first { it != before }
            _appliedCategoryId.value = saved.assignedCategoryId
        }
    }

    fun consumeAppliedCategory() {
        _appliedCategoryId.value = null
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

/** What a rule takes from a saved transaction. */
internal fun Transaction.toRuleSource() = RuleFromTransaction(
    description = description,
    payeeId = payeeId,
    categoryId = categoryId,
    notes = notes,
)
