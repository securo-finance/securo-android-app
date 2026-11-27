package com.usesecuro.feature.transactions.ui.export

import com.usesecuro.core.files.safeFileName
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import kotlinx.datetime.LocalDate

/**
 * Securo's export columns (`GET /api/transactions/export`), so a file from the app reads like one
 * from the web: amounts positive with `type` giving the sign, `payee` the free-text payee and
 * `payee_name` the one picked in Setup › Payees.
 */
internal val TransactionsCsvColumns = listOf(
    "date", "description", "amount", "type", "currency", "category", "account", "payee", "payee_name",
    "notes", "status", "source", "amount_primary", "fx_rate_used",
)

/**
 * [rows] as CSV, newest first: a UTF-8 byte order mark (for spreadsheet apps, like Securo's), CRLF
 * line ends, and every cell through [csvCell].
 */
internal fun transactionsCsv(rows: List<Transaction>): String = buildString {
    append(BYTE_ORDER_MARK)
    appendCsvLine(TransactionsCsvColumns)
    rows.sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.listDate }).forEach { row ->
        appendCsvLine(
            listOf(
                row.date.toString(),
                row.description,
                row.amount.amount.toPlainString(),
                row.type.wireName,
                row.amount.currency.value,
                row.categoryName.orEmpty(),
                row.accountName.orEmpty(),
                row.payeeName.takeIf { row.payeeId == null }.orEmpty(),
                row.payeeName.takeIf { row.payeeId != null }.orEmpty(),
                row.notes.orEmpty(),
                row.status.wireName,
                row.source.wireName,
                row.amountInPrimaryCurrency?.amount?.toPlainString().orEmpty(),
                row.fxRate?.toPlainString().orEmpty(),
            ),
        )
    }
}

/**
 * One CSV cell (RFC 4180): quoted when it holds a comma, quote or line break, quotes doubled. A
 * cell a spreadsheet would run as a formula (starting with `=`, `+`, `-`, `@`, a tab or a carriage
 * return, OWASP's CSV injection list) gets a leading `'`, so it opens as text.
 */
internal fun csvCell(value: String): String {
    val safe = if (value.firstOrNull() in FORMULA_STARTS) "'$value" else value
    val needsQuotes = safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
    return if (needsQuotes) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
}

/** `transactions-2026-10-29.csv`, through [safeFileName] like every name the app suggests. */
internal fun exportFileName(today: LocalDate): String = safeFileName("transactions-$today.csv", fallback = "transactions.csv")

private fun StringBuilder.appendCsvLine(cells: List<String>) {
    cells.joinTo(this, separator = ",") { csvCell(it) }
    append("\r\n")
}

private const val BYTE_ORDER_MARK = '\uFEFF'

private val FORMULA_STARTS = setOf('=', '+', '-', '@', '\t', '\r')

/** The type the system's "Save as" offers. */
internal const val CSV_MIME_TYPE = "text/csv"
