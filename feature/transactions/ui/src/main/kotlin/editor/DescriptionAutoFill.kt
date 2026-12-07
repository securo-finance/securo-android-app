package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.feature.transactions.repositoryapi.Transaction

/**
 * Remembers what a typed description filled in by itself ([prefilledFrom]), so the next
 * description can take it back: "Uber" then "Uber Eats" follows the second, and a description
 * with no past match leaves the form as it was before typing. Anything changed by hand since
 * (a category picked, an account switched) stays.
 */
internal class DescriptionAutoFill {
    private data class Filled(val accountBefore: String?, val accountId: String?, val categoryId: String?)

    private var filled: Filled? = null

    fun apply(
        form: TransactionForm,
        match: Transaction?,
        accounts: List<AccountOption>,
        categories: List<CategoryOption>
    ): TransactionForm {
        val base = filled?.takeIf { it.categoryId == form.categoryId }?.let { last ->
            form.copy(
                categoryId = null,
                accountId = if (form.accountId == last.accountId) last.accountBefore else form.accountId
            )
        } ?: form
        val result = match?.let { base.prefilledFrom(it, accounts, categories) } ?: base
        filled = if (result.categoryId != base.categoryId) Filled(base.accountId, result.accountId, result.categoryId) else null
        return result
    }

    /** A whole past transaction was picked: nothing left to take back. */
    fun forget() {
        filled = null
    }
}
