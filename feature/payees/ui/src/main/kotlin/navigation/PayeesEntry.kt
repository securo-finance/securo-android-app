package com.usesecuro.feature.payees.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.payees.navigation.PayeeDetailKey
import com.usesecuro.feature.payees.navigation.PayeeEditorKey
import com.usesecuro.feature.payees.navigation.PayeeSearchKey
import com.usesecuro.feature.payees.navigation.PayeesKey
import com.usesecuro.feature.payees.ui.PayeesRoute
import com.usesecuro.feature.payees.ui.detail.PayeeDetailRoute
import com.usesecuro.feature.payees.ui.editor.PayeeEditorRoute
import com.usesecuro.feature.payees.ui.search.PayeeSearchRoute

/**
 * Registers the payee screens. The app owns the back stack, so this feature asks it to
 * [navigate] to a key or go [back].
 */
internal fun EntryProviderScope<NavKey>.payeesEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit,
) {
    entry<PayeesKey> {
        PayeesRoute(onNavigate = navigate, onBack = back)
    }
    entry<PayeeDetailKey> { key ->
        PayeeDetailRoute(payeeId = key.payeeId, onEdit = { navigate(PayeeEditorKey(key.payeeId)) }, onBack = back)
    }
    entry<PayeeEditorKey> { key ->
        PayeeEditorRoute(payeeId = key.payeeId, onDone = back, onBack = back)
    }
    entry<PayeeSearchKey> {
        PayeeSearchRoute(onOpenPayee = { navigate(PayeeDetailKey(it)) }, onBack = back)
    }
}
