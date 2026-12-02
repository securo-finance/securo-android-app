package com.usesecuro.securoapp

import com.usesecuro.feature.accounts.navigation.AccountDetailKey
import com.usesecuro.feature.assets.navigation.AssetDetailKey
import com.usesecuro.feature.groups.navigation.GroupDetailKey
import com.usesecuro.feature.groups.navigation.GroupEditorKey
import com.usesecuro.feature.groups.navigation.GroupsKey
import com.usesecuro.feature.payees.navigation.PayeeDetailKey
import com.usesecuro.feature.settings.navigation.LicensesKey
import com.usesecuro.feature.transactions.navigation.TransactionEditorKey
import com.usesecuro.securoapp.ui.isDetailPane
import com.usesecuro.securoapp.ui.replacesOpenDetail
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptivePanesTest {
    @Test
    fun anotherItemOfTheSameKindReplacesTheOpenOne() {
        assertTrue(replacesOpenDetail(GroupDetailKey("a"), GroupDetailKey("b")))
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
        assertTrue(isDetailPane(GroupDetailKey("a")))
    }

    @Test
    fun anAccountAHoldingOrAPayeeOpensFullScreenLikeTheTilesItLeaves() {
        assertFalse(isDetailPane(AccountDetailKey("a")))
        assertFalse(replacesOpenDetail(AccountDetailKey("a"), AccountDetailKey("b")))
        assertFalse(isDetailPane(AssetDetailKey("h")))
        assertFalse(isDetailPane(PayeeDetailKey("p")))
    }

    @Test
    fun otherScreensGoOverTheTopOne() {
        // Opening the first item, from the list.
        assertFalse(replacesOpenDetail(GroupsKey, GroupDetailKey("a")))
        // A screen that isn't a detail (the editor) and a detail of another kind.
        assertFalse(replacesOpenDetail(GroupDetailKey("a"), GroupEditorKey("a")))
        assertFalse(replacesOpenDetail(GroupDetailKey("a"), LicensesKey))
        assertFalse(replacesOpenDetail(null, GroupDetailKey("a")))
    }
}
