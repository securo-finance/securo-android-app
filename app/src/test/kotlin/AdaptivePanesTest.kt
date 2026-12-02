package com.usesecuro.securoapp

import com.usesecuro.feature.accounts.navigation.AccountDetailKey
import com.usesecuro.feature.assets.navigation.AssetDetailKey
import com.usesecuro.feature.groups.navigation.GroupDetailKey
import com.usesecuro.feature.dashboard.navigation.DashboardChartKey
import com.usesecuro.feature.dashboard.navigation.DashboardKey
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
        assertTrue(replacesOpenDetail(DashboardChartKey("2026-11-01"), DashboardChartKey("2026-12-01")))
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
        assertTrue(isDetailPane(DashboardChartKey("2026-12-01")))
    }

    @Test
    fun anAccountAHoldingAPayeeOrAGroupOpensFullScreenLikeTheTilesItLeaves() {
        assertFalse(isDetailPane(AccountDetailKey("a")))
        assertFalse(replacesOpenDetail(AccountDetailKey("a"), AccountDetailKey("b")))
        assertFalse(isDetailPane(AssetDetailKey("h")))
        assertFalse(isDetailPane(PayeeDetailKey("p")))
        assertFalse(isDetailPane(GroupDetailKey("g")))
    }

    @Test
    fun otherScreensGoOverTheTopOne() {
        // Opening the first item, from the list.
        assertFalse(replacesOpenDetail(DashboardKey, DashboardChartKey("2026-12-01")))
        // A screen that isn't a detail (a form) and a detail of another kind.
        assertFalse(replacesOpenDetail(DashboardChartKey("2026-12-01"), TransactionEditorKey(transactionId = "a")))
        assertFalse(replacesOpenDetail(DashboardChartKey("2026-12-01"), LicensesKey))
        assertFalse(replacesOpenDetail(null, DashboardChartKey("2026-12-01")))
    }
}
