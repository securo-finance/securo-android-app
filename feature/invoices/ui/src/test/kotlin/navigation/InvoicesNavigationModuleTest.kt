package com.usesecuro.feature.invoices.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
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
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every invoice screen, so navigating to one of its keys never fails at runtime. */
class InvoicesNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = InvoicesNavigationModule.invoicesEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            InvoicesKey,
            InvoiceDetailKey("inv-1"),
            InvoiceEditorKey(),
            InvoiceEditorKey(invoiceId = "inv-1"),
            InvoiceEditorKey(payable = true),
            RecordPaymentKey("inv-1"),
            RecordDeductionKey("inv-1"),
            InvoiceSettingsKey,
            InvoiceSchedulesKey,
            InvoiceScheduleDetailKey("sch-1"),
            InvoiceScheduleEditorKey(),
            InvoiceScheduleEditorKey("sch-1"),
            ScheduleTermEditorKey("sch-1"),
            ScheduleTermEditorKey("sch-1", "term-1"),
            MakeRecurringKey("inv-1"),
            ProductsKey,
            ProductEditorKey(),
            ProductEditorKey("prod-1"),
        // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
