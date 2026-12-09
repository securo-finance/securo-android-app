package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.account.AccountKind
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.groups.repositoryapi.SplitGroup
import kotlinx.datetime.toKotlinLocalDate
import com.usesecuro.core.ui.form.CreateStatus
import com.usesecuro.feature.transactions.repositoryapi.SplitMethod
import com.usesecuro.feature.transactions.repositoryapi.TransactionStatus
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.recurring.repositoryapi.RecurringTransaction
import com.usesecuro.feature.transactions.repositoryapi.FeeMode
import com.usesecuro.feature.transactions.repositoryapi.FeeSpec
import com.usesecuro.feature.transactions.navigation.TransactionEditorKind
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import java.math.BigDecimal
import kotlinx.datetime.LocalDate

internal enum class TransactionKind { EXPENSE, INCOME, TRANSFER }

/**
 * The kind the form opens in: the [preset] one (e.g. from a Home shortcut) only for a blank new
 * transaction, an expense without one. An edit or a duplicate takes its transaction's kind on load.
 */
internal fun formKindFor(preset: TransactionEditorKind?, transactionId: String?, duplicateOf: String?): TransactionKind =
    when (preset?.takeIf { transactionId == null && duplicateOf == null }) {
        TransactionEditorKind.INCOME -> TransactionKind.INCOME
        TransactionEditorKind.TRANSFER -> TransactionKind.TRANSFER
        TransactionEditorKind.EXPENSE, null -> TransactionKind.EXPENSE
    }

/** Text as typed; parsed on save. */
internal data class TransactionForm(
    val kind: TransactionKind = TransactionKind.EXPENSE,
    val amount: String = "",
    val description: String = "",
    val accountId: String? = null,
    val toAccountId: String? = null,
    val categoryId: String? = null,
    /** `null` is "No payee"; not for transfers. */
    val payeeId: String? = null,
    val date: LocalDate,
    val isPending: Boolean = false,
    val payInInstallments: Boolean = false,
    val installments: String = "2",
    val notes: String = "",
    val isIgnored: Boolean = false,
    val excludeFromReports: Boolean = false,
    /** Securo 0.21: flag this transaction with an optional reminder date and note. */
    val isFlagged: Boolean = false,
    val flagDueDate: LocalDate? = null,
    val flagNote: String = "",
    /** Securo 0.22: whether the money has moved (edit only). */
    val isPaid: Boolean = true,
    /** Create only: also add a recurring rule starting after this transaction (the web's "Make recurring"). */
    val makeRecurring: Boolean = false,
    val recurringFrequency: RecurringFrequency = RecurringFrequency.MONTHLY,
    val recurringEndDate: LocalDate? = null,
    /** Also record a fee or tax on this transaction, as its own expense in "Taxes & Fees". */
    val addFee: Boolean = false,
    val feeMode: FeeMode = FeeMode.PERCENT,
    /** 1 to 50: that many percent, or tenths of a percent with [feeFine]. */
    val feePercent: Int = FeeSpec.MIN_PERCENT,
    /** The sheet's smaller factor: 1–50 read as 0.1%–5.0% (amount × 0.00x instead of × 0.0x). */
    val feeFine: Boolean = false,
    val feeFixed: String = "",
    /** The fee's category, picked while "Lock the Taxes & Fees category" is off; `null` is "Taxes & Fees". */
    val feeCategoryId: String? = null,
    /** ISO code the user picked; `null` follows the account's currency. */
    val currency: String? = null,
    /** Another currency than the primary one: the conversion, optional (blank lets Securo work it out). */
    val convertedAmount: String = "",
    val fxRate: String = "",
    /** Editing: the transaction had a conversion, so blanking both fields clears it. */
    val hadConversion: Boolean = false,
    /** "Split this transaction": shared with members of [splitGroupId]. */
    val split: Boolean = false,
    val splitGroupId: String? = null,
    val splitMethod: SplitMethod = SplitMethod.EQUAL,
    val splitMembers: Set<String> = emptySet(),
    /** Exact splits: each member's amount, as typed. */
    val splitAmounts: Map<String, String> = emptyMap(),
    /** Percentage splits: each member's percentage, as typed. */
    val splitPercents: Map<String, String> = emptyMap(),
    /** Securo 0.22: "Settle a group debt": this income pays back members of [paybackGroupId]. */
    val payback: Boolean = false,
    val paybackGroupId: String? = null,
    /** The members paying back, each with the amount they paid (as typed in [paybackAmounts]). */
    val paybackPayers: Set<String> = emptySet(),
    val paybackAmounts: Map<String, String> = emptyMap(),
    /** Credit cards: the bill's due date picked by hand; `null` is automatic (the card's cycle). */
    val billDate: LocalDate? = null,
    /** Securo 0.18: split across categories, by amount or by percentage, with its parts as typed. */
    val splitCategories: Boolean = false,
    val categoryLinesByPercent: Boolean = false,
    val categoryLines: List<CategoryLineForm> = emptyList(),
    /** Securo 0.19's reporting date; `null` counts the row on its own (or its bill's) date. */
    val reportingDate: LocalDate? = null,
    /** A transfer between accounts in different currencies: what reached the destination account, in its currency. */
    val amountReceived: String = "",
)

internal enum class TransactionFormError {
    INVALID_AMOUNT,
    DESCRIPTION_REQUIRED,
    ACCOUNT_REQUIRED,
    TO_ACCOUNT_INVALID,
    INVALID_INSTALLMENTS,
    RECURRING_END_BEFORE_DATE,

    /** A fixed fee that isn't a positive amount, or a percentage that rounds to nothing. */
    INVALID_FEE,

    /** A conversion field that isn't a number. */
    INVALID_CONVERSION,

    /** A cross-currency transfer without a positive amount received. */
    INVALID_AMOUNT_RECEIVED,
    SPLIT_GROUP,
    SPLIT_MEMBERS,

    /** Exact parts that don't add up to the amount. */
    SPLIT_AMOUNTS,

    /** Percentages that don't add up to 100. */
    SPLIT_PERCENT,

    /** The split across categories doesn't add up, or has a category missing or twice. */
    CATEGORY_LINES,

    /** A payback with no group chosen. */
    PAYBACK_GROUP,

    /** A payback with no one paying back. */
    PAYBACK_PAYERS,

    /** Payback amounts that don't total a positive amount within the income. */
    PAYBACK_AMOUNTS,
}

/** The fee's texts, written in the user's language by the screen. */
internal class FeeTexts(
    /** `%1$s`: the transaction's description. */
    val description: String,
    /** `%1$s`: the description, `%2$s`: the percentage. */
    val percentNote: String,
    /** `%1$s`: the description. */
    val fixedNote: String,
    /** `%1$s`: the description, `%2$s`: the percentage, `%3$s`: the fixed amount. */
    val bothNote: String,
)

internal data class AccountOption(
    val id: String,
    val name: String,
    val currency: String,
    val balance: Money? = null,
    val institution: String? = null,
    /** Credit cards: its bills; `null` for other accounts. */
    val billing: BillingCycle? = null,
    /** [balance] in the primary currency, when the account uses another (its implied exchange rate). */
    val balanceInPrimary: Money? = null,
    val isLoan: Boolean = false,
    /** Its kind and bank logo, so the picker shows the mark Accounts gives it. */
    val kind: AccountKind? = null,
    val logoUrl: String? = null,
)

/** An account as the form's picker shows it, with the mark Accounts gives it. */
internal fun Account.toEditorOption() = AccountOption(
    id,
    name,
    currency.value,
    currentBalance,
    institutionName,
    // Credit cards only: their details carry the cycle.
    billing = creditCard?.let { BillingCycle(it.statementCloseDay, it.paymentDueDay) },
    balanceInPrimary = balanceInPrimaryCurrency,
    isLoan = type == AccountType.LOAN,
    kind = AccountKind.fromName(type.name),
    logoUrl = institutionLogoUrl,
)

/** A credit card's statement close day and payment due day (either may be unset). */
internal data class BillingCycle(val closeDay: Int?, val dueDay: Int?)

/** A payee to pick: favorites come first. */
internal data class PayeeOption(val id: String, val name: String, val isFavorite: Boolean)

/** What "Create “…”" in the category list and the payee sheet calls; nothing by default (previews). */
internal class PickerCreateActions(
    val category: (name: String) -> Unit = {},
    val payee: (name: String) -> Unit = {},
    val payeeEdit: (id: String, name: String) -> Unit = { _, _ -> },
    val clearErrors: () -> Unit = {},
)

internal data class TransactionEditorUiState(
    val isLoading: Boolean = true,
    /** The user changed something in the form: leaving asks first. */
    val hasChanges: Boolean = false,
    /** The workspace is view-only (Securo's viewer role): shown like a shared row. */
    val workspaceReadOnly: Boolean = false,
    val isNew: Boolean = true,
    val form: TransactionForm,
    val accounts: List<AccountOption> = emptyList(),
    val categories: List<CategoryOption> = emptyList(),
    /** Setup › Payees; empty hides the field unless one can be created from it. */
    val payees: List<PayeeOption> = emptyList(),
    /** "Create “…”" in the category list and the payee sheet. */
    val categoryCreate: CreateStatus = CreateStatus(),
    val payeeCreate: CreateStatus = CreateStatus(),
    /** Renaming a payee from its picker (Securo 0.22). */
    val payeeEdit: CreateStatus = CreateStatus(),
    /** Groups the transaction can be split with. */
    val splitGroups: List<SplitGroupOption> = emptyList(),
    /** "+ Add member" didn't reach Securo. */
    val addMemberFailed: Boolean = false,
    /** Preferences › Attachments. */
    val attachmentsEnabled: Boolean = true,
    /** Preferences' "Lock the Taxes & Fees category": off, the fee section offers a category. */
    val lockFeeCategory: Boolean = true,
    /** The server's currencies and the user's primary one. */
    val currencies: List<SupportedCurrency> = emptyList(),
    val primaryCurrency: String? = null,
    val transaction: Transaction? = null,
    /** The recurring rule this transaction belongs to, if any. */
    val linkedRule: RecurringTransaction? = null,
    /** When this transaction is a fee: the one it was charged on. */
    val feeOf: Transaction? = null,
    /** A synced transfer: the other side's id, when it's on the device ("Open the other side"). */
    val otherSideId: String? = null,
    val errors: Set<TransactionFormError> = emptySet(),
    val isDone: Boolean = false,
    /** Done by saving (not deleting or discarding): Save shows its check before the form closes. */
    val isSaved: Boolean = false,
    /** "Make recurring" just created a rule from this transaction: shown once as a toast. */
    val recurringCreated: Boolean = false,
    /** New transactions: past ones whose description matches what's typed (5 at most). */
    val suggestions: List<Transaction> = emptyList(),
) {
    /** Bank-synced or shared: amount, date and account can't change (as on the web); see [canRename]. */
    val isRestricted: Boolean get() = transaction?.allowsFullEdit == false

    val isReadOnly: Boolean get() = transaction?.isShared == true || workspaceReadOnly

    /** "Create “…”" from the category and payee searches: never for viewers, shared rows or fees. */
    val canCreateFromPickers: Boolean get() = !isReadOnly && !isFee

    /** Bank-synced, on a server that keeps the bank's text (Securo 0.16.3+): the description can be renamed. */
    val canRename: Boolean get() = transaction?.allowsRename == true && !workspaceReadOnly

    /** The description can be typed in: a full edit, or a bank-synced rename. */
    val canEditDescription: Boolean get() = (!isRestricted && !isReadOnly) || canRename

    /**
     * The bank's text, offered back under a renamed description: the kept original, else the
     * description it had (not renamed yet). `null` while the field already says it.
     */
    val originalToRestore: String?
        get() = transaction?.takeIf { canRename }?.let { it.originalDescription ?: it.description }
            ?.takeIf { it != form.description.trim() }

    val isTransfer: Boolean get() = form.kind == TransactionKind.TRANSFER || transaction?.transfer != null

    /** Part of a Securo installment series: edits and deletes ask which installments. */
    val isSeries: Boolean get() = transaction?.installment?.seriesId != null

    /** Split across categories on Securo (0.18). */
    val isCategorySplit: Boolean get() = transaction?.isSplitByCategory == true

    /** Expenses and incomes can be split across categories; not with a group split (Securo keeps them apart). */
    val canSplitCategories: Boolean
        get() = !isReadOnly && !isFee && !isTransfer && !form.split && transaction?.installment == null && !(isNew && form.payInInstallments)

    /**
     * Save waits for an amount and an account (a new transaction starts without one), and for the
     * amount received of a transfer between currencies.
     */
    val hasRequiredFields: Boolean
        get() = form.amount.isNotEmpty() && form.accountId != null && !(editsAmountReceived && form.amountReceived.isBlank())

    /** The currency of the transfer's other account: the one picked, else the other side's. */
    val toCurrency: String?
        get() = accounts.firstOrNull { it.id == form.toAccountId }?.currency
            ?: transaction?.transfer?.counterpartAmount?.currency?.value

    /** A transfer between accounts in different currencies: each side has its own amount (Securo 0.14.2). */
    val isCrossCurrencyTransfer: Boolean
        get() {
            val from = accounts.firstOrNull { it.id == form.accountId }?.currency
                ?: transaction?.amount?.currency?.value
            val to = toCurrency
            return isTransfer && from != null && to != null && from != to
        }

    /**
     * The amount received can be typed: a new cross-currency transfer, or one not sent yet. A synced
     * side's own amount is its "Amount"; the other side's is shown and edited from there.
     */
    val editsAmountReceived: Boolean
        get() = isCrossCurrencyTransfer && !isReadOnly && (isNew || transaction?.transfer?.pairId == null)

    /** The other side's amount is shown, read-only: a synced cross-currency transfer. */
    val showsOtherSideAmount: Boolean
        get() = isCrossCurrencyTransfer && !editsAmountReceived && transaction?.transfer?.counterpartAmount != null

    /** The credit card chosen in the form, with its bills; `null` for other accounts. */
    val billing: BillingCycle? get() = accounts.firstOrNull { it.id == form.accountId }?.billing

    /**
     * Like the web: a credit-card purchase or refund can be put on another bill, bank-synced ones
     * too. Not transfers, fees (they follow their transaction) or a new installment series.
     */
    val showsBillDate: Boolean
        get() = billing != null && !isTransfer && !isFee && !(isNew && form.payInInstallments)

    /** An existing row's reporting date (Securo 0.19), bank-synced ones too; not a fee, which follows its transaction. */
    val showsReportingDate: Boolean get() = transaction != null && !isFee && !isReadOnly

    /** Saving changes the reporting date: the field shows another one than the row has. */
    val changesReportingDate: Boolean get() = showsReportingDate && form.reportingDate != transaction?.reportingDate

    /** The bill Securo works out from the card's cycle, when it has both days; shown while automatic. */
    val automaticBillDate: LocalDate? get() = billing?.let { automaticBillDate(form.date, it) }

    /**
     * Saving changes the bill date: the field shows another one than the row has, or the row moved
     * to an account without bills (its bill date would be meaningless there).
     */
    val changesBillDate: Boolean
        get() = when {
            transaction == null || isReadOnly -> false
            showsBillDate -> form.billDate != transaction.billDate
            else -> transaction.billDate != null && !isTransfer && !isFee && form.accountId != transaction.accountId && billing == null
        }

    /**
     * The transaction's currency: the one picked, else the account's, else (no account yet) the
     * main currency, so the field isn't blank (the account form shows it from the start too).
     */
    val currency: String?
        get() = form.currency ?: accounts.firstOrNull { it.id == form.accountId }?.currency
        ?: primaryCurrency

    /** Like the web: another currency than the primary one offers its conversion (never for synced rows). */
    val showsConversion: Boolean
        get() = !isRestricted && !isReadOnly && !isFee && !isTransfer && primaryCurrency != null && currency != null && currency != primaryCurrency

    /** Transactions in "Taxes & Fees" can't be saved from here: that category is the app's. */

    /** A fee follows its transaction: its amount, account, date and category can't change here. */
    val isFee: Boolean get() = transaction?.feeOfId != null

    /**
     * A saved transaction can be duplicated into a new one; not fees (they follow their
     * transaction), installment series, shared rows or a view-only workspace.
     */
    val canDuplicate: Boolean
        get() = !isNew && !isLoading && !isReadOnly && !isFee && transaction != null && transaction.installment == null

    /**
     * A rule can start from a saved transaction, or take its description (Securo's "Create rule" and
     * "Add to existing rule"); not from fees, shared rows or a view-only workspace.
     */
    val canMakeRule: Boolean
        get() = !isNew && !isLoading && !isReadOnly && !isFee && transaction != null

    /**
     * A recurring bill or income can start from a saved transaction (Securo 0.21's "Make recurring");
     * not transfers, installment series, fees, shared rows or a view-only workspace.
     */
    val canMakeRecurring: Boolean
        get() = canMakeRule && !isTransfer && transaction?.installment == null

    /**
     * Securo 0.23's loan breakdown: a posted payment out of a non-loan account, not a transfer,
     * ignored or split across categories, when a loan account shares its currency (like the web).
     */
    val canSplitLoanPayment: Boolean
        get() = transaction?.let { t ->
            canMakeRule && t.type == TransactionType.DEBIT && t.status == TransactionStatus.POSTED && !t.isIgnored &&
                t.transfer == null && !t.isSplitByCategory && t.amount.amount.signum() > 0 &&
                accounts.none { it.id == t.accountId && it.isLoan } &&
                accounts.any { it.isLoan && it.currency == t.amount.currency.value }
        } == true

    /**
     * Securo 0.24's "Reimbursements & refunds": a saved row the server knows (synced) and could
     * link, so not a transfer, nor left out of reports, nor in an ignored or transfer category (the
     * server refuses those). A view-only workspace still sees the summary, without the buttons.
     */
    val showsReimbursements: Boolean
        get() = transaction?.let { t ->
            !isNew && !isLoading && t.reimbursementsSupported && t.syncState == SyncState.SYNCED && t.transfer == null &&
                !t.isIgnored && !t.excludeFromReports && !t.categoryIsNeutral && t.amount.amount.signum() > 0
        } == true

    /**
     * The linked-rule notice offers "Unlink" (Securo's `unlink-recurring`), bank-synced rows
     * included as on the web; not shared rows or a view-only workspace.
     */
    val canUnlinkRecurring: Boolean
        get() = !isNew && !isReadOnly && linkedRule != null && transaction?.recurringId != null

    /** Expenses and incomes can be split; transfers, fees, installment series and shared rows can't. */
    val canSplit: Boolean
        get() = !isReadOnly && !isFee && !isTransfer && !form.splitCategories && transaction?.installment == null && !(isNew && form.payInInstallments)

    /**
     * Securo 0.22: an existing income (money coming in) can settle a group debt. The server takes
     * `payback` only when updating a transaction (like `is_paid`), so it's edit-only: not on a new
     * row, an expense, a transfer, a fee, a shared row, a split row or an installment.
     */
    val canPayback: Boolean
        get() = !isNew && transaction != null && form.kind == TransactionKind.INCOME &&
            !isReadOnly && !isFee && !isTransfer && !form.split && !form.splitCategories &&
            transaction.installment == null

    /** Expenses, incomes and transfers can carry a fee; installment series and fees themselves can't. */
    val canHaveFee: Boolean
        get() = !isReadOnly && !isFee && transaction?.installment == null && !(isNew && form.payInInstallments)

    /** The fee the form would record, or `null` without a valid amount. */
    val feeAmount: BigDecimal?
        get() {
            val amount =
                if (isRestricted) transaction?.amount?.amount else parseAmount(form.amount)?.takeIf { it.signum() > 0 }
            return form.feeSpec()?.let { spec -> amount?.let(spec::amountFor) }
        }
}

/**
 * The state with [copied] (a suggestion or a duplicate) as its form. An account, a second account,
 * a category or a payee that's no longer offered keeps what the form had, or none.
 */
internal fun TransactionEditorUiState.withCopied(copied: TransactionForm) = copy(
    form = copied.copy(
        accountId = copied.accountId?.takeIf { id -> accounts.any { it.id == id } }
            ?: form.accountId,
        toAccountId = copied.toAccountId?.takeIf { id -> accounts.any { it.id == id } },
        categoryId = copied.categoryId?.takeIf { id -> categories.any { it.id == id } },
        payeeId = copied.payeeId?.takeIf { id -> payees.any { it.id == id } },
    ).withSplitGroupFrom(splitGroups).let { form ->
        // Members no longer in any group can't be split with: the split starts over.
        if (form.split && form.splitGroupId == null) form.withSplitFrom(null) else form
    }.copy(
        currency = copied.currency?.takeIf { code -> currencies.isEmpty() || currencies.any { it.code == code } },
    ),
    suggestions = emptyList(),
    errors = emptySet(),
)

/** Groups to split with: ones you own and haven't archived, the one in use, or one with [members]. */
internal fun splitGroupOptions(
    groups: List<SplitGroup>,
    members: Collection<String>,
    inUse: String?
): List<SplitGroupOption> = groups
    .filter { (it.isOwner && !it.isArchived) || it.id == inUse || members.any { id -> it.members.any { member -> member.id == id } } }
    .map { it.toSplitOption() }

internal fun today() = java.time.LocalDate.now().toKotlinLocalDate()

/** Typing pauses this long before the history is searched, like the transaction search. */
internal const val SUGGESTION_DEBOUNCE_MILLIS = 150
