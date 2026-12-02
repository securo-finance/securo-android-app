package com.usesecuro.securoapp

import com.usesecuro.feature.accounts.navigation.AccountDetailKey
import com.usesecuro.feature.assets.navigation.AssetDetailKey
import com.usesecuro.feature.payees.navigation.PayeeDetailKey
import com.usesecuro.feature.payees.navigation.PayeeEditorKey
import com.usesecuro.feature.groups.navigation.GroupDetailKey
import com.usesecuro.feature.payees.navigation.PayeesKey
import com.usesecuro.feature.transactions.navigation.TransactionEditorKey
import com.usesecuro.securoapp.ui.isDetailPane
import com.usesecuro.securoapp.ui.replacesOpenDetail
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptivePanesTest {
    @Test
    fun anotherItemOfTheSameKindReplacesTheOpenOne() {
        assertTrue(replacesOpenDetail(PayeeDetailKey("a"), PayeeDetailKey("b")))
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
        assertTrue(isDetailPane(PayeeDetailKey("a")))
    }

    @Test
    fun anAccountOrAHoldingOpensFullScreenLikeTheTilesItLeaves() {
        assertFalse(isDetailPane(AccountDetailKey("a")))
        assertFalse(replacesOpenDetail(AccountDetailKey("a"), AccountDetailKey("b")))
        assertFalse(isDetailPane(AssetDetailKey("h")))
    }

    @Test
    fun otherScreensGoOverTheTopOne() {
        // Opening the first item, from the list.
        assertFalse(replacesOpenDetail(PayeesKey, PayeeDetailKey("a")))
        // A screen that isn't a detail (the editor) and a detail of another kind.
        assertFalse(replacesOpenDetail(PayeeDetailKey("a"), PayeeEditorKey("a")))
        assertFalse(replacesOpenDetail(PayeeDetailKey("a"), GroupDetailKey("g")))
        assertFalse(replacesOpenDetail(null, PayeeDetailKey("a")))
    }
}
