package com.usesecuro.securoapp

import com.usesecuro.feature.accounts.navigation.AccountDetailKey
import com.usesecuro.feature.accounts.navigation.AccountEditorKey
import com.usesecuro.feature.payees.navigation.PayeeDetailKey
import com.usesecuro.feature.transactions.navigation.TransactionEditorKey
import com.usesecuro.securoapp.navigation.AccountsHubKey
import com.usesecuro.securoapp.ui.isDetailPane
import com.usesecuro.securoapp.ui.replacesOpenDetail
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptivePanesTest {
    @Test
    fun anotherItemOfTheSameKindReplacesTheOpenOne() {
        assertTrue(replacesOpenDetail(AccountDetailKey("a"), AccountDetailKey("b")))
    }

    @Test
    fun formsOpenFullScreenNotBesideTheirList() {
        assertFalse(isDetailPane(TransactionEditorKey(transactionId = "a")))
        assertFalse(
            replacesOpenDetail(
                TransactionEditorKey(transactionId = "a"),
                TransactionEditorKey(transactionId = "b")
            )
        )
        assertTrue(isDetailPane(AccountDetailKey("a")))
    }

    @Test
    fun otherScreensGoOverTheTopOne() {
        // Opening the first item, from the list.
        assertFalse(replacesOpenDetail(AccountsHubKey, AccountDetailKey("a")))
        // A screen that isn't a detail (the editor) and a detail of another kind.
        assertFalse(replacesOpenDetail(AccountDetailKey("a"), AccountEditorKey("a")))
        assertFalse(replacesOpenDetail(AccountDetailKey("a"), PayeeDetailKey("p")))
        assertFalse(replacesOpenDetail(null, AccountDetailKey("a")))
    }
}
