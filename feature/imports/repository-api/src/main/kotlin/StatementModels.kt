package com.usesecuro.feature.imports.repositoryapi

import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/** The statement formats Securo reads, as its `detected_format` names them. */
enum class StatementFormat(val serverName: String) {
    OFX("ofx"),
    QIF("qif"),
    CAMT("camt"),
    CSV("csv"),
    ;

    companion object {
        fun fromServer(name: String?): StatementFormat? = entries.firstOrNull { it.serverName.equals(name, ignoreCase = true) }
    }
}

/** Money in or out of the account. */
enum class RowDirection { CREDIT, DEBIT }

/**
 * A transaction Securo read from the statement (`TransactionImport`), sent back as it came with
 * the user's choices ([excluded], [categoryId], [forceUncategorized]).
 */
data class StatementRow(
    val description: String,
    /** Always positive; [direction] says which way the money went. */
    val amount: BigDecimal,
    val date: LocalDate,
    val direction: RowDirection,
    val externalId: String? = null,
    /** ISO code from the file; `null` is the account's. */
    val currency: String? = null,
    val fxRate: BigDecimal? = null,
    val payeeRaw: String? = null,
    val categoryName: String? = null,
    /** The category Securo's rules would give it. */
    val suggestedCategoryId: String? = null,
    val suggestedCategoryName: String? = null,
    val notes: String? = null,
    val excluded: Boolean = false,
    /** The category the user picked instead of the suggestion. */
    val categoryId: String? = null,
    /** "No category": no suggestion, rule or file category applies. */
    val forceUncategorized: Boolean = false,
)

/** A row Securo couldn't read; [reason] is its code (`invalid_date`, `invalid_amount`, ...). */
data class FailedRow(val lineNumber: Int, val description: String?, val rawValue: String?, val reason: String)

/** What Securo read from a statement. */
data class StatementPreview(
    val rows: List<StatementRow>,
    val format: StatementFormat?,
    /** The CSV's headers (empty for other formats), for the column mapping. */
    val csvColumns: List<String> = emptyList(),
    /** CSV only: the columns couldn't be told apart, so the user maps them ([rows] is empty). */
    val parseError: String? = null,
    val failedRows: List<FailedRow> = emptyList(),
)

/** How Securo should read a CSV or QIF; the defaults let it detect everything. */
data class StatementOptions(
    /** `DD/MM/YYYY`, `MM/DD/YYYY` or `YYYY-MM-DD`; `null` detects it. */
    val dateFormat: String? = null,
    /** Amounts with the opposite sign (a card statement listing purchases as positive). */
    val flipAmount: Boolean = false,
    /** Separate money-in and money-out columns; both or neither. */
    val inflowColumn: String? = null,
    val outflowColumn: String? = null,
    /** Securo field (`date`, `description`, `amount`, ...) → the CSV header holding it. */
    val columnMapping: Map<String, String> = emptyMap(),
) {
    companion object {
        /** The date formats Securo accepts. */
        val DateFormats = listOf("DD/MM/YYYY", "MM/DD/YYYY", "YYYY-MM-DD")

        /** Securo fields a CSV column can be mapped to, in the web's order. */
        val MappingFields = listOf("date", "description", "amount", "type", "category", "currency", "fx_rate", "payee", "external_id", "notes")
    }
}

/** What to import: every row of the preview, the excluded ones flagged. */
data class StatementImport(
    val accountId: String,
    val rows: List<StatementRow>,
    val fileName: String,
    val format: StatementFormat?,
    /** CSV only; Securo always skips duplicates for the other formats. */
    val detectDuplicates: Boolean = true,
)

data class ImportOutcome(val imported: Int, val skipped: Int, val excluded: Int, val importLogId: String?)

/** A past statement import; deleting it (Undo) deletes its transactions. */
data class ImportLog(
    val id: String,
    val accountId: String?,
    val accountName: String?,
    /** The account's ISO currency, when Securo knows it. */
    val currency: String?,
    val fileName: String,
    val format: String,
    val transactionCount: Int,
    val totalCredit: BigDecimal,
    val totalDebit: BigDecimal,
    /** Epoch milliseconds. */
    val createdAt: Long,
)
