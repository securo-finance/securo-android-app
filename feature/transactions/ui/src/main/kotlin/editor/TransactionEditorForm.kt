package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.ui.form.SegmentedLabel
import androidx.compose.runtime.LaunchedEffect
import com.usesecuro.core.ui.form.AmountInput
import com.usesecuro.core.designsystem.theme.contentWidth
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.foundation.layout.wrapContentWidth
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.designsystem.theme.ExpandMotion
import com.usesecuro.core.ui.layout.ExpandChevron
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.usesecuro.core.ui.form.SaveLabel
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.ui.calculator.CalculatorButton
import com.usesecuro.core.ui.calculator.CalculatorSheet
import com.usesecuro.core.ui.calculator.toFieldText
import com.usesecuro.core.ui.category.CategoryPicker
import com.usesecuro.core.ui.currency.CurrencyPicker
import com.usesecuro.core.ui.form.CreateFromSearch
import com.usesecuro.core.ui.form.DatePickerField
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.ui.R

/**
 * The form, section by section. Each section reads only what it shows from [uiState]
 * (PERFORMANCE_IMPROVEMENT.md, step 3: sections that can be skipped on their own).
 */
@Composable
internal fun EditorContent(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit,
    onDelete: () -> Unit,
    onDiscard: () -> Unit,
    save: () -> Unit,
    onPickSuggestion: (Transaction) -> Unit,
    onDismissSuggestions: () -> Unit,
    onAddGroup: () -> Unit,
    onAddSplitMember: (name: String, email: String?) -> Unit,
    attachments: @Composable () -> Unit,
    onOpenOtherSide: (transactionId: String) -> Unit,
    createActions: PickerCreateActions = PickerCreateActions(),
    onUnlinkRecurring: () -> Unit = {},
    onOpenReimbursements: (asReimbursement: Boolean) -> Unit = {},
    liveTransaction: Transaction? = null,
    accountCollections: List<CollectionTag> = emptyList(),
) {
    val dims = MaterialTheme.dims
    // The description hands the keyboard to the amount once a suggestion is picked.
    val amountFocus = remember { FocusRequester() }
    val scroll = rememberScrollState()
    // Save is pinned under the form: a mistake in the form's first fields is scrolled into view,
    // so the tap shows why nothing was saved.
    LaunchedEffect(uiState.errors) {
        if (uiState.errors.any { it in TopFormErrors }) scroll.animateScrollTo(0)
    }
    // Save stays in reach above the keyboard: a quick expense is description, amount, Save, with
    // no closing the keyboard and scrolling past the options first.
    // The screen's padding already holds the navigation bar, which the keyboard's inset includes too.
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scroll)
                // Centered, at most the content width, on tablets; the whole width still scrolls.
                .wrapContentWidth()
                .contentWidth()
                .padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            Notices(uiState, onDiscard, onOpenOtherSide, onUnlinkRecurring)
            // A saved transaction: where it came from, as on the web (Securo 0.24).
            uiState.transaction?.takeIf { !uiState.isNew }?.let { transaction ->
                AccountOrigin(
                    account = transaction.accountName ?: stringResource(R.string.feature_transactions_ui_unknown_account),
                    institution = uiState.accounts.firstOrNull { it.id == transaction.accountId }?.institution,
                    collections = accountCollections,
                )
            }
            DescriptionSection(
                uiState,
                onFormChange,
                onPickSuggestion,
                onDismissSuggestions,
                amountFocus
            )
            KindSection(uiState, onFormChange)
            AmountSection(uiState, onFormChange, amountFocus)
            // What every expense needs comes right after the amount, so account and category are
            // still in view above the keyboard; currency, fee and notes wait under "More details".
            AccountsSection(uiState, onFormChange, createActions)
            DateSection(uiState, onFormChange)
            // Room between the fields and the details below.
            Spacer(Modifier.height(dims.spacing.m))
            MoreDetailsSection(uiState, onFormChange)

            // Split and attachments last, after the switches.
            if (uiState.canSplit) {
                SplitSection(
                    uiState,
                    onFormChange,
                    onAddGroup = onAddGroup,
                    onAddMember = onAddSplitMember
                )
                // Room between the split and the attachments under it.
                if (uiState.attachmentsEnabled && !uiState.isReadOnly) Spacer(Modifier.height(dims.spacing.m))
            }
            if (uiState.canPayback) {
                PaybackSection(uiState, onFormChange, onAddGroup = onAddGroup)
                if (uiState.attachmentsEnabled && !uiState.isReadOnly) Spacer(Modifier.height(dims.spacing.m))
            }
            // Securo's summary as it is now: it changes when the links screen saves and a sync runs.
            (liveTransaction ?: uiState.transaction)?.takeIf { uiState.showsReimbursements }?.let { transaction ->
                ReimbursementSection(transaction, canEdit = !uiState.isReadOnly, onOpen = onOpenReimbursements)
            }
            attachments()
            EndActions(uiState, onDelete)
        }
        if (!uiState.workspaceReadOnly) {
            SaveBar(
                save,
                enabled = !uiState.isLoading,
                divided = scroll.canScrollForward,
                saved = uiState.isSaved,
                problems = { SaveProblems(uiState.errors, uiState.primaryCurrency) },
            )
        }
    }
}

/** What it was, first; past descriptions are suggested while typing (new transactions). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DescriptionSection(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit,
    onPickSuggestion: (Transaction) -> Unit,
    onDismissSuggestions: () -> Unit,
    amountFocus: FocusRequester
) {
    val form = uiState.form
    val errors = uiState.errors
    val editable = uiState.canEditDescription
    // Only a new transaction opens with the keyboard: a saved one is opened mostly to check it, and
    // the keyboard would cover half of what the user came to read.
    val autoFocus = rememberAutoFocus(enabled = editable && uiState.isNew)
    var descriptionFocused by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val showSuggestions = uiState.isNew && descriptionFocused && uiState.suggestions.isNotEmpty()
    Column {
        ExposedDropdownMenuBox(
            expanded = showSuggestions,
            onExpandedChange = { if (!it) onDismissSuggestions() }) {
            SecuroTextField(
                value = form.description,
                onValueChange = { onFormChange(form.copy(description = it)) },
                label = { Text(stringResource(R.string.feature_transactions_ui_description)) },
                enabled = editable,
                isError = TransactionFormError.DESCRIPTION_REQUIRED in errors,
                supportingText = errorText(
                    TransactionFormError.DESCRIPTION_REQUIRED in errors,
                    R.string.feature_transactions_ui_error_description
                ),
                singleLine = true,
                // Next goes straight to the amount, the field every entry still needs: the thumb is
                // already on the keyboard, and Done would close it only to reopen it as numeric.
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(onNext = {
                    onDismissSuggestions()
                    amountFocus.requestFocus()
                }),
                modifier = Modifier
                    .focusRequester(autoFocus)
                    .fillMaxWidth()
                    // Editable anchor: the keyboard stays up and typing goes on while the menu shows.
                    .menuAnchor(
                        ExposedDropdownMenuAnchorType.PrimaryEditable,
                        enabled = uiState.isNew
                    )
                    .onFocusChanged { descriptionFocused = it.isFocused },
            )
            ExposedDropdownMenu(
                expanded = showSuggestions,
                onDismissRequest = onDismissSuggestions
            ) {
                uiState.suggestions.forEach { suggestion ->
                    SuggestionItem(suggestion, onClick = {
                        onPickSuggestion(suggestion)
                        // The amount is what's left to fill in; asked once the menu has closed, which
                        // would otherwise hand the focus back to the description.
                        scope.launch {
                            awaitFrame()
                            amountFocus.requestFocus()
                        }
                    })
                }
            }
        }
        uiState.originalToRestore?.let { original ->
            OriginalDescription(
                original,
                onRestore = { onFormChange(form.copy(description = original)) })
        }
    }
}

/**
 * Expense, income or transfer for a new transaction. Editing switches only between expense and
 * income (Securo's PATCH takes `type`); transfers, fees, bank-synced and read-only rows keep theirs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun KindSection(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit
) {
    val form = uiState.form
    val kinds = when {
        uiState.isNew -> TransactionKind.entries
        uiState.isTransfer || uiState.isFee || uiState.isRestricted || uiState.isReadOnly -> return
        else -> listOf(TransactionKind.EXPENSE, TransactionKind.INCOME)
    }
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        kinds.forEachIndexed { index, kind ->
            SegmentedButton(
                selected = form.kind == kind,
                onClick = { onFormChange(form.copy(kind = kind)) },
                shape = SegmentedButtonDefaults.itemShape(index, kinds.size),
            ) { SegmentedLabel(stringResource(kind.labelRes)) }
        }
    }
}

/** The amount, with the calculator. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AmountSection(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit,
    amountFocus: FocusRequester
) {
    val form = uiState.form
    val errors = uiState.errors
    // A split across categories keeps its amount: Securo would need new parts with it.
    val restricted = uiState.isRestricted || uiState.isReadOnly || uiState.isCategorySplit
    var showCalculator by rememberSaveable { mutableStateOf(false) }
    SecuroTextField(
        value = form.amount,
        onValueChange = { onFormChange(form.withAmount(it)) },
        label = { Text(stringResource(R.string.feature_transactions_ui_amount)) },
        // Always a suffix: the field ignored one that only arrived with the account (null at first).
        suffix = { uiState.currency?.let { Text(it) } },
        trailingIcon = {
            CalculatorButton(
                onClick = { showCalculator = true },
                enabled = !restricted && !uiState.isFee
            )
        },
        textStyle = MaterialTheme.typography.headlineSmall,
        enabled = !restricted && !uiState.isFee,
        isError = TransactionFormError.INVALID_AMOUNT in errors,
        supportingText = errorText(
            TransactionFormError.INVALID_AMOUNT in errors,
            R.string.feature_transactions_ui_error_amount
        ),
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Done
        ),
        modifier = Modifier.focusRequester(amountFocus).fillMaxWidth(),
        inputTransformation = AmountInput,
    )
    if (showCalculator) {
        CalculatorSheet(
            initial = parseAmount(form.amount),
            onResult = { result ->
                showCalculator = false
                // Expense or income gives the sign; the amount itself is always positive.
                onFormChange(form.withAmount(result.abs().toFieldText()))
            },
            onDismiss = { showCalculator = false },
        )
    }
}

/** Like the web: the currency next to the amount, and its conversion when it isn't the primary one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CurrencySection(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit
) {
    val dims = MaterialTheme.dims
    val form = uiState.form
    val errors = uiState.errors
    val restricted = uiState.isRestricted || uiState.isReadOnly
    if (!uiState.isTransfer && uiState.currencies.isNotEmpty()) {
        CurrencyPicker(
            selectedCode = uiState.currency.orEmpty(),
            currencies = uiState.currencies,
            onSelect = { onFormChange(form.withCurrency(it.code, uiState.primaryCurrency)) },
            label = stringResource(R.string.feature_transactions_ui_currency),
            enabled = !restricted && !uiState.isFee,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (uiState.showsConversion) {
        val invalid = TransactionFormError.INVALID_CONVERSION in errors
        Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
            SecuroTextField(
                value = form.convertedAmount,
                onValueChange = { onFormChange(form.withConvertedAmount(it)) },
                label = {
                    Text(
                        stringResource(
                            R.string.feature_transactions_ui_converted_amount,
                            uiState.primaryCurrency.orEmpty()
                        )
                    )
                },
                placeholder = { Text(stringResource(R.string.feature_transactions_ui_auto)) },
                isError = invalid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Unspecified
                ),
                modifier = Modifier.weight(1f),
                inputTransformation = NoLeadingZeros,
            )
            SecuroTextField(
                value = form.fxRate,
                onValueChange = { onFormChange(form.withFxRate(it)) },
                label = { Text(stringResource(R.string.feature_transactions_ui_fx_rate)) },
                placeholder = { Text(stringResource(R.string.feature_transactions_ui_auto)) },
                isError = invalid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.weight(1f),
                inputTransformation = NoLeadingZeros,
            )
        }
        Text(
            stringResource(if (invalid) R.string.feature_transactions_ui_error_conversion else R.string.feature_transactions_ui_conversion_hint),
            style = MaterialTheme.typography.bodySmall,
            color = if (invalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (uiState.transaction?.isFxEstimate == true) {
            Text(
                stringResource(R.string.feature_transactions_ui_fx_fallback),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

/** The account (or from and to accounts), then category and payee. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountsSection(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit,
    createActions: PickerCreateActions = PickerCreateActions()
) {
    val form = uiState.form
    val errors = uiState.errors
    val restricted = uiState.isRestricted || uiState.isReadOnly
    AccountField(
        label = stringResource(if (uiState.isTransfer) R.string.feature_transactions_ui_from_account else R.string.feature_transactions_ui_account),
        selectedId = form.accountId,
        accounts = uiState.accounts,
        enabled = !restricted && !uiState.isFee && !(uiState.isTransfer && !uiState.isNew),
        isError = TransactionFormError.ACCOUNT_REQUIRED in errors,
        onSelect = { onFormChange(form.copy(accountId = it)) },
    )
    // The card this bank-synced purchase was made with (Securo 0.21); read-only.
    uiState.transaction?.cardMaskedNumber?.takeIf { !uiState.isTransfer }?.let { card ->
        Text(
            stringResource(R.string.feature_transactions_ui_card_hint, card),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m, top = MaterialTheme.dims.spacing.xs),
        )
    }
    if (uiState.isTransfer) {
        AccountField(
            label = stringResource(R.string.feature_transactions_ui_to_account),
            selectedId = form.toAccountId,
            accounts = uiState.accounts.filter { it.id != form.accountId || !uiState.isNew },
            enabled = uiState.isNew,
            isError = TransactionFormError.TO_ACCOUNT_INVALID in errors,
            onSelect = { onFormChange(form.copy(toAccountId = it)) },
            // Nothing picked, or the same account as the money leaves.
            errorRes = if (form.toAccountId == null) {
                R.string.feature_transactions_ui_error_account_required
            } else {
                R.string.feature_transactions_ui_error_account
            },
        )
        // Accounts in different currencies: each gets its own amount.
        if (uiState.editsAmountReceived) AmountReceivedField(uiState, onFormChange)
        if (uiState.showsOtherSideAmount) OtherSideAmountField(uiState)
    } else {
        val splitting = form.splitCategories && uiState.canSplitCategories
        when {
            // While split, the switch comes first and its parts below it (the one category hides).
            splitting -> Unit
            // Split on Securo, but this row can't change here (shared, read only): its parts, read only.
            uiState.isCategorySplit && !uiState.canSplitCategories -> CategoryLinesField(uiState.transaction?.categoryLines.orEmpty())
            else -> CategoryChoice(uiState, onFormChange, createActions)
        }
        if (uiState.canSplitCategories) CategorySplitSwitch(uiState, onFormChange)
        if (splitting) CategoryLinesSection(uiState, onFormChange)
        // Once there are payees (Setup › Payees), or one can be made from its search; a fee has none.
        if ((uiState.payees.isNotEmpty() || uiState.canCreateFromPickers) && !uiState.isFee) {
            PayeeField(
                uiState,
                onSelect = { onFormChange(form.copy(payeeId = it)) },
                create = if (uiState.canCreateFromPickers) CreateFromSearch(
                    uiState.payeeCreate,
                    createActions.payee,
                    createActions.clearErrors
                ) else null,
                onEditPayee = createActions.payeeEdit.takeIf { uiState.canCreateFromPickers },
            )
        }
    }
}

/** The one category of an expense or income. */
@Composable
private fun CategoryChoice(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit,
    createActions: PickerCreateActions
) {
    val form = uiState.form
    run {
        CategoryPicker(
            selectedId = form.categoryId,
            options = uiState.categories,
            onSelect = { onFormChange(form.copy(categoryId = it.id)) },
            label = stringResource(R.string.feature_transactions_ui_category),
            searchHint = stringResource(R.string.feature_transactions_ui_category_search),
            emptyText = stringResource(R.string.feature_transactions_ui_category_none),
            // A fee always stays in "Taxes & Fees".
            enabled = !uiState.isReadOnly && !uiState.isFee,
            supportingText = if (form.categoryId != null && !uiState.isReadOnly && !uiState.isFee) {
                { TextClearCategory { onFormChange(form.copy(categoryId = null)) } }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth(),
            create = if (uiState.canCreateFromPickers) CreateFromSearch(
                uiState.categoryCreate,
                createActions.category,
                createActions.clearErrors
            ) else null,
        )
    }
}

/** The date, and the bill and reporting dates when they apply. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateSection(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit
) {
    val form = uiState.form
    val restricted = uiState.isRestricted || uiState.isReadOnly
    DatePickerField(
        label = stringResource(R.string.feature_transactions_ui_date),
        value = form.date,
        onChange = { onFormChange(form.copy(date = it)) },
        enabled = !restricted && !uiState.isFee,
        modifier = Modifier.fillMaxWidth(),
    )
    // A new expense is nearly always from today or yesterday: one tap, no calendar.
    if (uiState.isNew && !restricted) {
        DateShortcutChips(
            date = form.date,
            today = today(),
            onPick = { onFormChange(form.copy(date = it)) },
        )
    }
    if (uiState.showsBillDate) {
        BillDateField(
            uiState,
            onChange = { onFormChange(form.copy(billDate = it)) },
            modifier = Modifier.fillMaxWidth()
        )
    }
    if (uiState.showsReportingDate) {
        ReportingDateField(
            value = form.reportingDate,
            onChange = { onFormChange(form.copy(reportingDate = it)) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Free-text notes, before the switches (pending, installments, recurring). */
@Composable
private fun NotesField(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit
) {
    val form = uiState.form
    SecuroTextField(
        value = form.notes,
        onValueChange = { onFormChange(form.copy(notes = it.take(NOTES_MAX))) },
        label = { Text(stringResource(R.string.feature_transactions_ui_notes)) },
        supportingText = { Text(stringResource(R.string.feature_transactions_ui_notes_hint)) },
        enabled = !uiState.isReadOnly,
        minLines = 2,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * The fields most transactions leave as they are: currency (and its conversion), fee, notes and the
 * switches (pending, installments, make recurring, and ignore / exclude / paid / flag when editing),
 * under one collapsible "More details" header so the fields every transaction needs stay in view.
 */
@Composable
internal fun MoreDetailsSection(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit
) {
    val dims = MaterialTheme.dims
    // Open when something here is already set or wrong, so it's never hidden behind the header.
    val hasDetails = uiState.hasMoreDetails
    var expanded by rememberSaveable { mutableStateOf(hasDetails) }
    // A saved transaction loads after the first frame, and a suggestion or an error can set a detail later.
    LaunchedEffect(hasDetails) { if (hasDetails) expanded = true }
    MoreDetailsHeader(expanded = expanded) { expanded = !expanded }
    AnimatedVisibility(visible = expanded, enter = ExpandMotion.enter(), exit = ExpandMotion.exit()) {
        Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
            CurrencySection(uiState, onFormChange)
            if (uiState.canHaveFee) FeeSection(uiState, onFormChange)
            NotesField(uiState, onFormChange)
            OptionsSwitches(uiState, onFormChange)
        }
    }
}

/**
 * Something under "More details" differs from its default or has a mistake: another currency than
 * the account's, a fee, notes, a switch turned on (or "paid" off), or an error on one of them.
 */
internal val TransactionEditorUiState.hasMoreDetails: Boolean
    get() {
        val accountCurrency = accounts.firstOrNull { it.id == form.accountId }?.currency
        val otherCurrency = form.currency != null && accountCurrency != null && form.currency != accountCurrency
        val switches = form.isPending || form.payInInstallments || form.makeRecurring ||
            form.isIgnored || form.excludeFromReports || !form.isPaid || form.isFlagged
        return otherCurrency || showsConversion || (canHaveFee && form.addFee) || form.notes.isNotBlank() ||
            switches || errors.any { it in MoreDetailsErrors }
    }

/** Errors on the fields under "More details". */
private val MoreDetailsErrors = setOf(
    TransactionFormError.INVALID_FEE,
    TransactionFormError.INVALID_CONVERSION,
    TransactionFormError.INVALID_INSTALLMENTS,
    TransactionFormError.RECURRING_END_BEFORE_DATE,
)

/**
 * A tappable "More details" header saying what it holds; the chevron turns as the fields below
 * expand or collapse.
 */
@Composable
private fun MoreDetailsHeader(expanded: Boolean, onToggle: () -> Unit) {
    val dims = MaterialTheme.dims
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(vertical = dims.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.feature_transactions_ui_more_details),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            // Says what's inside, so nobody has to open it to find out whether the currency is there.
            if (!expanded) {
                Text(
                    stringResource(R.string.feature_transactions_ui_more_details_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        ExpandChevron(expanded, tint = MaterialTheme.colorScheme.primary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OptionsSwitches(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit
) {
    val form = uiState.form
    val errors = uiState.errors
    val restricted = uiState.isRestricted || uiState.isReadOnly
    if (!restricted && !uiState.isTransfer && !uiState.isFee) {
        SwitchRow(
            title = R.string.feature_transactions_ui_pending,
            body = R.string.feature_transactions_ui_pending_body,
            checked = form.isPending,
            onChange = { onFormChange(form.copy(isPending = it)) },
        )
    }

    if (uiState.isNew && form.kind == TransactionKind.EXPENSE) {
        SwitchRow(
            title = R.string.feature_transactions_ui_installments,
            body = R.string.feature_transactions_ui_installments_body,
            checked = form.payInInstallments,
            onChange = { onFormChange(form.copy(payInInstallments = it)) },
        )
        if (form.payInInstallments) {
            SecuroTextField(
                value = form.installments,
                onValueChange = {
                    onFormChange(
                        form.copy(
                            installments = it.filter(Char::isDigit).take(INSTALLMENT_DIGITS)
                        )
                    )
                },
                label = { Text(stringResource(R.string.feature_transactions_ui_installment_count)) },
                isError = TransactionFormError.INVALID_INSTALLMENTS in errors,
                supportingText = {
                    Text(
                        stringResource(
                            if (TransactionFormError.INVALID_INSTALLMENTS in errors) R.string.feature_transactions_ui_error_installments else R.string.feature_transactions_ui_installment_hint,
                        ),
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                inputTransformation = NoLeadingZeros,
            )
        }
    }

    if (uiState.isNew && form.kind != TransactionKind.TRANSFER && !form.payInInstallments) {
        SwitchRow(
            title = R.string.feature_transactions_ui_make_recurring,
            body = R.string.feature_transactions_ui_make_recurring_body,
            checked = form.makeRecurring,
            onChange = { onFormChange(form.copy(makeRecurring = it)) },
        )
        if (form.makeRecurring) {
            DropdownField(
                label = stringResource(R.string.feature_transactions_ui_repeats),
                selectedId = form.recurringFrequency.name,
                options = RecurringFrequency.entries.map {
                    DropdownOption(
                        it.name,
                        stringResource(it.labelRes)
                    )
                },
                onSelect = {
                    onFormChange(
                        form.copy(
                            recurringFrequency = RecurringFrequency.valueOf(
                                it
                            )
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            DatePickerField(
                label = stringResource(R.string.feature_transactions_ui_repeat_until),
                value = form.recurringEndDate,
                onChange = { onFormChange(form.copy(recurringEndDate = it)) },
                onClear = { onFormChange(form.copy(recurringEndDate = null)) },
                isError = TransactionFormError.RECURRING_END_BEFORE_DATE in errors,
                supportingText = if (TransactionFormError.RECURRING_END_BEFORE_DATE in errors) {
                    { Text(stringResource(R.string.feature_transactions_ui_error_repeat_until)) }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (!uiState.isNew && !uiState.isReadOnly) {
        SwitchRow(
            title = R.string.feature_transactions_ui_ignore,
            body = R.string.feature_transactions_ui_ignore_body,
            checked = form.isIgnored,
            onChange = { onFormChange(form.copy(isIgnored = it)) },
        )
        SwitchRow(
            title = R.string.feature_transactions_ui_exclude,
            body = R.string.feature_transactions_ui_exclude_body,
            checked = form.excludeFromReports,
            onChange = { onFormChange(form.copy(excludeFromReports = it)) },
        )
        SwitchRow(
            title = R.string.feature_transactions_ui_paid,
            body = R.string.feature_transactions_ui_paid_body,
            checked = form.isPaid,
            onChange = { onFormChange(form.copy(isPaid = it)) },
        )
        SwitchRow(
            title = R.string.feature_transactions_ui_flag,
            body = R.string.feature_transactions_ui_flag_body,
            checked = form.isFlagged,
            onChange = { onFormChange(form.copy(isFlagged = it)) },
        )
        if (form.isFlagged) {
            DatePickerField(
                label = stringResource(R.string.feature_transactions_ui_flag_date),
                value = form.flagDueDate,
                onChange = { onFormChange(form.copy(flagDueDate = it)) },
                onClear = { onFormChange(form.copy(flagDueDate = null)) },
                modifier = Modifier.fillMaxWidth(),
            )
            SecuroTextField(
                value = form.flagNote,
                onValueChange = { onFormChange(form.copy(flagNote = it.take(FLAG_NOTE_MAX))) },
                label = { Text(stringResource(R.string.feature_transactions_ui_flag_note)) },
                minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Save, pinned under the form and above the keyboard, in the thumb's reach. A line over it once
 * the form scrolls under it, so the fields don't seem cut off. Once [saved], its label turns into
 * a check before the form closes. [problems] sits right above it: what a tap that didn't save
 * still needs fixed.
 */
@Composable
internal fun SaveBar(
    save: () -> Unit,
    enabled: Boolean,
    divided: Boolean,
    saved: Boolean = false,
    problems: @Composable () -> Unit = {},
) {
    val dims = MaterialTheme.dims
    Column(Modifier.fillMaxWidth()) {
        val lineAlpha by animateFloatAsState(if (divided) 1f else 0f, label = "saveBarLine")
        HorizontalDivider(Modifier.alpha(lineAlpha))
        problems()
        Button(
            onClick = save,
            // Always tappable: a tap with something missing shows what (a disabled button gave no reason).
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentWidth()
                .contentWidth()
                .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m)
        ) {
            SaveLabel(stringResource(R.string.feature_transactions_ui_save), saved)
        }
    }
}

/** At the end of the form: why nothing can be saved here, or Delete for a saved transaction. */
@Composable
internal fun EndActions(
    uiState: TransactionEditorUiState,
    onDelete: () -> Unit
) {
    if (uiState.workspaceReadOnly) return ReadOnlyNotice()
    if (!uiState.isNew && !uiState.isReadOnly) {
        Spacer(Modifier.height(MaterialTheme.dims.spacing.m))
        OutlinedButton(
            onClick = onDelete,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.feature_transactions_ui_delete)) }
    }
}

/** Errors on the fields at the top of the form, far from Save. */
private val TopFormErrors = setOf(
    TransactionFormError.INVALID_AMOUNT,
    TransactionFormError.DESCRIPTION_REQUIRED,
    TransactionFormError.ACCOUNT_REQUIRED,
    TransactionFormError.TO_ACCOUNT_INVALID,
    TransactionFormError.INVALID_AMOUNT_RECEIVED,
)
