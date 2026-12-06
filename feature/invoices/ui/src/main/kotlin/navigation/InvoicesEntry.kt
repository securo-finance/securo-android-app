package com.usesecuro.feature.invoices.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.invoices.navigation.InvoiceDetailKey
import com.usesecuro.feature.invoices.navigation.InvoiceEditorKey
import com.usesecuro.feature.invoices.navigation.InvoiceScheduleDetailKey
import com.usesecuro.feature.invoices.navigation.InvoiceScheduleEditorKey
import com.usesecuro.feature.invoices.navigation.InvoiceSchedulesKey
import com.usesecuro.feature.invoices.navigation.MakeRecurringKey
import com.usesecuro.feature.invoices.navigation.ProductEditorKey
import com.usesecuro.feature.invoices.navigation.ProductsKey
import com.usesecuro.feature.invoices.navigation.ScheduleTermEditorKey
import com.usesecuro.feature.invoices.navigation.InvoiceSettingsKey
import com.usesecuro.feature.invoices.navigation.InvoicesKey
import com.usesecuro.feature.invoices.navigation.RecordDeductionKey
import com.usesecuro.feature.invoices.navigation.RecordPaymentKey
import com.usesecuro.feature.invoices.ui.detail.InvoiceDetailRoute
import com.usesecuro.feature.invoices.ui.editor.InvoiceEditorRoute
import com.usesecuro.feature.invoices.ui.list.InvoicesRoute
import com.usesecuro.feature.invoices.ui.products.ProductEditorRoute
import com.usesecuro.feature.invoices.ui.products.ProductsRoute
import com.usesecuro.feature.invoices.ui.recurring.MakeRecurringRoute
import com.usesecuro.feature.invoices.ui.recurring.ScheduleDetailRoute
import com.usesecuro.feature.invoices.ui.recurring.ScheduleEditorRoute
import com.usesecuro.feature.invoices.ui.recurring.SchedulesRoute
import com.usesecuro.feature.invoices.ui.recurring.TermEditorRoute
import com.usesecuro.feature.invoices.ui.settings.InvoiceSettingsRoute
import com.usesecuro.feature.invoices.ui.settle.RecordDeductionRoute
import com.usesecuro.feature.invoices.ui.settle.RecordPaymentRoute

/** The invoices as a pane of the Plan section, under its bar and switch. */
@Composable
fun InvoicesPane(navigate: (NavKey) -> Unit, modifier: Modifier = Modifier) {
    InvoicesRoute(
        onOpen = { navigate(InvoiceDetailKey(it)) },
        onCreate = { payable -> navigate(InvoiceEditorKey(payable = payable)) },
        onSettings = { navigate(InvoiceSettingsKey) },
        onSchedules = { navigate(InvoiceSchedulesKey) },
        onProducts = { navigate(ProductsKey) },
        modifier = modifier,
        embedded = true,
    )
}

/**
 * Registers the invoice screens. The app owns the back stack, so this feature asks it to
 * [navigate] to a key or go [back].
 */
internal fun EntryProviderScope<NavKey>.invoicesEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit,
) {
    entry<InvoicesKey> {
        InvoicesRoute(
            onOpen = { navigate(InvoiceDetailKey(it)) },
            onCreate = { payable -> navigate(InvoiceEditorKey(payable = payable)) },
            onSettings = { navigate(InvoiceSettingsKey) },
            onSchedules = { navigate(InvoiceSchedulesKey) },
            onProducts = { navigate(ProductsKey) },
            onBack = back,
        )
    }
    entry<InvoiceDetailKey> { key ->
        InvoiceDetailRoute(
            invoiceId = key.invoiceId,
            onEdit = { navigate(InvoiceEditorKey(key.invoiceId)) },
            onRecordPayment = { navigate(RecordPaymentKey(key.invoiceId)) },
            onRecordDeduction = { navigate(RecordDeductionKey(key.invoiceId)) },
            onOpenSchedule = { navigate(InvoiceScheduleDetailKey(it)) },
            onMakeRecurring = { navigate(MakeRecurringKey(key.invoiceId)) },
            onBack = back,
        )
    }
    entry<InvoiceEditorKey> { key ->
        InvoiceEditorRoute(invoiceId = key.invoiceId, payable = key.payable, onDone = back, onBack = back)
    }
    entry<RecordPaymentKey> { key ->
        RecordPaymentRoute(invoiceId = key.invoiceId, onDone = back, onBack = back)
    }
    entry<RecordDeductionKey> { key ->
        RecordDeductionRoute(invoiceId = key.invoiceId, onDone = back, onBack = back)
    }
    entry<InvoiceSettingsKey> {
        InvoiceSettingsRoute(onBack = back)
    }
    recurringEntries(navigate, back)
    entry<ProductsKey> {
        ProductsRoute(onOpen = { navigate(ProductEditorKey(it)) }, onCreate = { navigate(ProductEditorKey()) }, onBack = back)
    }
    entry<ProductEditorKey> { key ->
        ProductEditorRoute(productId = key.productId, onDone = back, onBack = back)
    }
}

/** Recurring agreements: the list, an agreement, its form, a price term, and "Make recurring". */
private fun EntryProviderScope<NavKey>.recurringEntries(navigate: (NavKey) -> Unit, back: () -> Unit) {
    entry<InvoiceSchedulesKey> {
        SchedulesRoute(onOpen = { navigate(InvoiceScheduleDetailKey(it)) }, onCreate = { navigate(InvoiceScheduleEditorKey()) }, onBack = back)
    }
    entry<InvoiceScheduleDetailKey> { key ->
        ScheduleDetailRoute(
            scheduleId = key.scheduleId,
            onEdit = { navigate(InvoiceScheduleEditorKey(key.scheduleId)) },
            onEditTerm = { navigate(ScheduleTermEditorKey(key.scheduleId, it)) },
            onOpenInvoice = { navigate(InvoiceDetailKey(it)) },
            onBack = back,
        )
    }
    entry<InvoiceScheduleEditorKey> { key ->
        ScheduleEditorRoute(scheduleId = key.scheduleId, onDone = back, onBack = back)
    }
    entry<ScheduleTermEditorKey> { key ->
        TermEditorRoute(scheduleId = key.scheduleId, termId = key.termId, onDone = back, onBack = back)
    }
    entry<MakeRecurringKey> { key ->
        MakeRecurringRoute(invoiceId = key.invoiceId, onCreated = { back() }, onBack = back)
    }
}
