package com.usesecuro.feature.invoices.ui.editor

import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettings
import com.usesecuro.feature.invoices.repositoryapi.TaxFields
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

/** The form's totals (rounded as Securo rounds) and the checks made before anything is sent. */
class InvoiceFormTest {

    private val issue = LocalDate(2026, 10, 1)
    private val settings = InvoiceSettings()

    private fun lines(vararg lines: LineForm, discount: String = "") =
        InvoiceForm(issueDate = issue, currency = "USD", useLines = true, lines = lines.toList(), discount = discount)

    @Test
    fun linesAddUpLikeSecuroRoundingEachLineAndItsTax() {
        // 3 × 0.335 = 1.005 → 1.00 (half-even); its 10% tax 0.10. 1 × 2.25 at 5% → tax 0.1125 → 0.11.
        val form = lines(
            LineForm(0, "A", quantity = "3", unitPrice = "0.335", taxRate = "10"),
            LineForm(1, "B", quantity = "1", unitPrice = "2.25", taxRate = "5"),
            discount = "0.50",
        )

        val totals = form.totals()

        assertEquals(BigDecimal("3.25"), totals.subtotal)
        assertEquals(BigDecimal("0.21"), totals.tax)
        assertEquals(BigDecimal("0.50"), totals.discount)
        assertEquals(BigDecimal("2.96"), totals.total)
    }

    @Test
    fun aSingleTotalIsTheAmountTyped() {
        val form = InvoiceForm(issueDate = issue, currency = "USD", total = "1234.50")

        assertEquals(BigDecimal("1234.50"), form.totals().total)
        assertNull(form.firstError(settings, issuing = true))
    }

    @Test
    fun checksWhatSecuroWouldRefuse() {
        val ok = lines(LineForm(0, "A", unitPrice = "10"))
        assertNull(ok.firstError(settings, issuing = true))

        assertEquals(InvoiceFormError.TOTAL_INVALID, InvoiceForm(issueDate = issue, total = "abc").firstError(settings, issuing = false))
        assertEquals(InvoiceFormError.LINE_DESCRIPTION_MISSING, lines(LineForm(0, " ", unitPrice = "1")).firstError(settings, issuing = false))
        assertEquals(InvoiceFormError.LINE_NUMBER_INVALID, lines(LineForm(0, "A", quantity = "-1", unitPrice = "1")).firstError(settings, issuing = false))
        assertEquals(InvoiceFormError.TAX_RATE_INVALID, lines(LineForm(0, "A", unitPrice = "1", taxRate = "101")).firstError(settings, issuing = false))
        assertEquals(
            InvoiceFormError.TAX_RATE_REQUIRED,
            lines(LineForm(0, "A", unitPrice = "1")).firstError(InvoiceSettings(taxFields = TaxFields.REQUIRED), issuing = false),
        )
        assertEquals(InvoiceFormError.DISCOUNT_EXCEEDS_TOTAL, lines(LineForm(0, "A", unitPrice = "10"), discount = "11").firstError(settings, issuing = false))
        assertEquals(InvoiceFormError.DUE_BEFORE_ISSUE, ok.copy(dueDate = LocalDate(2026, 9, 30)).firstError(settings, issuing = false))
    }

    @Test
    fun issuingNeedsSomethingToBillAndLinesWhenTheWorkspaceSaysSo() {
        val zero = InvoiceForm(issueDate = issue, total = "0")

        // A draft may be empty.
        assertNull(zero.firstError(settings, issuing = false))
        assertEquals(InvoiceFormError.TOTAL_EMPTY, zero.firstError(settings, issuing = true))
        assertEquals(
            InvoiceFormError.LINES_REQUIRED,
            zero.copy(total = "10").firstError(InvoiceSettings(documentRequired = true), issuing = true),
        )
    }

    @Test
    fun installmentsNeedTwoDatesNoneBeforeIssueAddingUpToTheCent() {
        val base = InvoiceForm(issueDate = issue, total = "100.00")
        fun with(vararg rows: InstallmentForm) = base.copy(installments = rows.toList())
        val nov = LocalDate(2026, 11, 1)
        val dec = LocalDate(2026, 12, 1)

        assertNull(with(InstallmentForm(0, nov, "40.00"), InstallmentForm(1, dec, "60.00")).firstError(settings, issuing = true))
        assertEquals(InvoiceFormError.INSTALLMENTS_TOO_FEW, with(InstallmentForm(0, nov, "100.00")).firstError(settings, issuing = true))
        assertEquals(InvoiceFormError.INSTALLMENT_DATE_MISSING, with(InstallmentForm(0, nov, "40"), InstallmentForm(1, null, "60")).firstError(settings, issuing = true))
        assertEquals(InvoiceFormError.INSTALLMENT_AMOUNT_INVALID, with(InstallmentForm(0, nov, "0"), InstallmentForm(1, dec, "100")).firstError(settings, issuing = true))
        assertEquals(
            InvoiceFormError.INSTALLMENT_BEFORE_ISSUE,
            with(InstallmentForm(0, LocalDate(2026, 9, 1), "40"), InstallmentForm(1, dec, "60")).firstError(settings, issuing = true),
        )
        assertEquals(InvoiceFormError.INSTALLMENTS_MISMATCH, with(InstallmentForm(0, nov, "40.00"), InstallmentForm(1, dec, "59.99")).firstError(settings, issuing = true))
    }

    @Test
    fun aNewScheduleSplitsTheTotalAMonthApartWithTheCentsOnTheLast() {
        val rows = splitInstallments(BigDecimal("100.00"), count = 3, firstDue = LocalDate(2026, 1, 31), firstKey = 5)

        assertEquals(listOf("33.33", "33.33", "33.34"), rows.map { it.amount })
        assertEquals(listOf(LocalDate(2026, 1, 31), LocalDate(2026, 2, 28), LocalDate(2026, 3, 31)), rows.map { it.dueDate })
        assertEquals(listOf(5, 6, 7), rows.map { it.key })
    }

    @Test
    fun theDraftCarriesParsedValuesAndLeavesOutWhatIsBlank() {
        val form = lines(LineForm(0, " Design ", quantity = "1,5", unit = " ", unitPrice = "100", taxRate = ""), discount = "")
            .copy(payeeId = "p1", dueDate = LocalDate(2026, 10, 20), notes = "  ", internalNotes = " ref 12 ")

        val draft = form.toDraft(InvoiceDirection.PAYABLE)

        assertEquals(InvoiceDirection.PAYABLE, draft.direction)
        assertEquals("USD", draft.currency)
        assertNull(draft.total)
        assertNull(draft.discount)
        assertEquals("Design", draft.lines.single().description)
        assertEquals(BigDecimal("1.5"), draft.lines.single().quantity)
        assertNull(draft.lines.single().unit)
        assertNull(draft.lines.single().taxRate)
        assertEquals(LocalDate(2026, 10, 20), draft.dueDate)
        assertNull(draft.installments)
        assertNull(draft.notes)
        assertEquals("ref 12", draft.internalNotes)
        // With installments, the last one is the due date: none is sent.
        assertNull(form.copy(installments = listOf(InstallmentForm(9, LocalDate(2026, 11, 1), "150"))).toDraft(InvoiceDirection.PAYABLE).dueDate)
    }
}
