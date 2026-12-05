package com.usesecuro.feature.transactions.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Check: …" above Save names each field with an error once, in the form's order. */
class SaveProblemsTest {

    @Test
    fun noErrorsNamesNothing() {
        assertTrue(emptySet<TransactionFormError>().problemFields().isEmpty())
    }

    @Test
    fun fieldsFollowTheFormOrderWhateverTheSetOrder() {
        val errors = linkedSetOf(
            TransactionFormError.ACCOUNT_REQUIRED,
            TransactionFormError.INVALID_FEE,
            TransactionFormError.INVALID_AMOUNT,
            TransactionFormError.DESCRIPTION_REQUIRED,
        )
        assertEquals(
            listOf(ProblemField.DESCRIPTION, ProblemField.AMOUNT, ProblemField.ACCOUNT, ProblemField.FEE),
            errors.problemFields(),
        )
    }

    @Test
    fun severalErrorsInOneSectionNameItOnce() {
        val errors = setOf(
            TransactionFormError.SPLIT_MEMBERS,
            TransactionFormError.SPLIT_AMOUNTS,
            TransactionFormError.PAYBACK_GROUP,
            TransactionFormError.PAYBACK_PAYERS,
        )
        assertEquals(listOf(ProblemField.SPLIT, ProblemField.PAYBACK), errors.problemFields())
    }

    @Test
    fun everyErrorHasAField() {
        val all = TransactionFormError.entries.toSet().problemFields()
        assertEquals(ProblemField.entries.toSet(), all.toSet())
    }
}
