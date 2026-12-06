package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.feature.transactions.ui.PendingTransactionDelete
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.auth.repositoryapi.AuthRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.groups.repositoryapi.GroupsRepository
import com.usesecuro.feature.groups.repositoryapi.GroupsResult
import com.usesecuro.feature.groups.repositoryapi.MemberDraft
import com.usesecuro.feature.payees.repositoryapi.PayeesRepository
import com.usesecuro.feature.recurring.repositoryapi.RecurringDraft
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.recurring.repositoryapi.RecurringRepository
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import com.usesecuro.feature.transactions.navigation.TransactionEditorKind
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.settings.repositoryapi.SettingsRepository
import com.usesecuro.feature.transactions.repositoryapi.AttachmentQueue
import com.usesecuro.feature.transactions.repositoryapi.SeriesScope
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionAttachmentsRepository
import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository
import com.usesecuro.feature.transactions.ui.attachments.QueuedAttachments
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toKotlinLocalDate

/**
 * The transaction form. A container for processors: [TransactionSuggestions] (past transactions to
 * copy, searched off the main thread), [TransactionValidator] (errors before saving),
 * [TransactionSaver] (drafts and repositories) and [QueuedAttachments] (files kept on the device
 * until Securo has the transaction). It loads the form's data and keeps its state.
 */
@HiltViewModel(assistedFactory = TransactionEditorViewModel.Factory::class)
internal class TransactionEditorViewModel @AssistedInject constructor(
    @Assisted("transactionId") private val transactionId: String?,
    @Assisted("date") presetDate: String?,
    @Assisted("accountId") private val presetAccountId: String?,
    @Assisted("duplicateOf") private val duplicateOf: String?,
    private val repository: TransactionsRepository,
    private val accountsRepository: AccountsRepository,
    private val categoriesRepository: CategoriesRepository,
    private val recurringRepository: RecurringRepository,
    private val authRepository: AuthRepository,
    private val payeesRepository: PayeesRepository,
    private val groupsRepository: GroupsRepository,
    settingsRepository: SettingsRepository,
    @Dispatcher(SecuroDispatchers.Default) defaultDispatcher: CoroutineDispatcher,
    attachmentQueue: AttachmentQueue,
    attachmentsRepository: TransactionAttachmentsRepository,
    documentFiles: DocumentFiles,
    private val pendingDelete: PendingTransactionDelete = PendingTransactionDelete(repository),
    @Assisted("kind") presetKind: TransactionEditorKind? = null,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(
            @Assisted("transactionId") transactionId: String?,
            @Assisted("date") date: String?,
            @Assisted("accountId") accountId: String?,
            @Assisted("duplicateOf") duplicateOf: String?,
            @Assisted("kind") kind: TransactionEditorKind?,
        ): TransactionEditorViewModel
    }

    private val _uiState = MutableStateFlow(
        TransactionEditorUiState(
            isNew = transactionId == null,
            form = TransactionForm(
                kind = formKindFor(presetKind, transactionId, duplicateOf),
                date = presetDate?.let(LocalDate::parse) ?: java.time.LocalDate.now().toKotlinLocalDate()
            ),
        ),
    )
    val uiState: StateFlow<TransactionEditorUiState> = _uiState.asStateFlow()

    private val suggestions = TransactionSuggestions(defaultDispatcher)
    private val saver = TransactionSaver(repository, recurringRepository)
    private val creation =
        PickerCreation(categoriesRepository, payeesRepository, _uiState, viewModelScope)
    private var suggestionSearch: Job? = null

    /** Files picked before Securo has the transaction; the section's state. */
    val queuedAttachments = QueuedAttachments(
        attachmentQueue,
        attachmentsRepository,
        settingsRepository,
        documentFiles,
        viewModelScope
    )

    init {
        // Server currencies (picker under "More details", hidden while empty) never hold the form back.
        viewModelScope.launch {
            authRepository.supportedCurrencies().let { list -> _uiState.update { it.copy(currencies = list) } }
        }
        viewModelScope.launch {
            // Independent loads run side by side (all on the device); the form shows once they're in.
            val accounts = async { accountsRepository.observeAccounts().first() }
            val categories = async { categoriesRepository.observeCategories().first() }
            val groups = async {
                categoriesRepository.observeGroups().first().associate { it.id to it.name }
            }
            val transaction =
                async { transactionId?.let { repository.observeTransaction(it).first() } }
            // Duplicating: the transaction to copy, and the groups its split may name.
            val source = async {
                duplicateOf?.takeIf { transactionId == null }
                    ?.let { repository.observeTransaction(it).first() }
            }
            val sourceGroups = async {
                if (duplicateOf != null) groupsRepository.observeGroups().first() else emptyList()
            }
            val primary = async { accountsRepository.primaryCurrency.first()?.value }
            val payees = async {
                payeesRepository.observePayees().first()
                    .map { PayeeOption(it.id, it.name, it.isFavorite) }
                    .sortedWith(PayeeOrder)
            }
            val loaded = transaction.await()
            loaded?.takeIf { !it.isRead }?.let { r -> viewModelScope.launch { repository.markReviewed(r.id) } }
            val linkedRule = loaded?.recurringId?.let { recurringRepository.observe(it).first() }
            val feeOf = loaded?.feeOfId?.let { repository.observeTransaction(it).first() }
            // Only a side already on the device opens; nothing is fetched for it.
            val otherSideId = loaded?.transfer?.counterpartId?.let { id ->
                repository.observeTransaction(id).first()?.id
            }
            val options = accounts.await()
                .filter { !it.isClosed || it.id == loaded?.accountId }
                .map { account ->
                    AccountOption(
                        account.id,
                        account.name,
                        account.currency.value,
                        account.currentBalance,
                        account.institutionName,
                        // Credit cards only: their details carry the cycle.
                        billing = account.creditCard?.let { BillingCycle(it.statementCloseDay, it.paymentDueDay) },
                        balanceInPrimary = account.balanceInPrimaryCurrency,
                        isLoan = account.type == AccountType.LOAN,
                    )
                }
            val allCategories = categories.await()
            val groupNames = groups.await()
            val copySource = source.await()
            val copyGroups = sourceGroups.await()
            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    accounts = options,
                    categories = allCategories
                        .filter { !it.isHidden || it.id == loaded?.categoryId }
                        .map {
                            CategoryOption(
                                it.id,
                                it.name,
                                it.color,
                                it.groupId?.let(groupNames::get),
                                it.icon
                            )
                        },
                    payees = payees.await(),
                    transaction = loaded,
                    linkedRule = linkedRule,
                    feeOf = feeOf,
                    otherSideId = otherSideId,
                    primaryCurrency = primary.await(),
                    // Like Securo 0.16.5, a new transaction has no account until the user picks one,
                    // unless the form was opened from an account.
                    form = loaded?.toForm()?.withSplitGroupFrom(state.splitGroups)
                        ?: state.form.copy(
                            accountId = presetAccountId?.takeIf { id -> options.any { it.id == id } },
                        ),
                ).let { loadedState ->
                    // A duplicate: a new form filled from the copied transaction, amount included.
                    copySource?.let { copy ->
                        val members = copy.split?.shares?.map { it.memberId }.orEmpty()
                        val withGroups = loadedState.copy(
                            splitGroups = splitGroupOptions(
                                copyGroups,
                                members,
                                inUse = null
                            )
                        )
                        withGroups.withCopied(
                            withGroups.form.duplicatedFrom(
                                copy,
                                today(),
                                options
                            )
                        )
                    } ?: loadedState
                }
            }
            queuedAttachments.start(loaded)
            // The category its fee is in, for the fee section's picker (the lock off).
            loaded?.feeId?.let { id -> repository.observeTransaction(id).first()?.categoryId }
                ?.let { category ->
                    _uiState.update { it.copy(form = it.form.copy(feeCategoryId = category)) }
                }
            // Suggestions are for new transactions; the history loads after the form shows.
            if (transactionId == null) suggestions.load(repository.observeAll().first())
        }
    }

    init {
        viewModelScope.launch {
            settingsRepository.preferences.collect { preferences ->
                _uiState.update {
                    it.copy(
                        attachmentsEnabled = preferences.attachmentsEnabled,
                        lockFeeCategory = preferences.lockFeeCategory
                    )
                }
            }
        }
        // Live, so a group made with "+ Add group" (or a member added) shows when the user is back.
        viewModelScope.launch {
            groupsRepository.observeGroups().collect { groups ->
                _uiState.update { state ->
                    val options =
                        splitGroupOptions(groups, state.form.splitMembers, state.form.splitGroupId)
                    state.copy(
                        splitGroups = options,
                        form = state.form.withSplitGroupFrom(options).withOnlyGroup(options)
                    )
                }
            }
        }
    }

    /** Splits with a member added to the chosen group (online, like the Groups screen). */
    fun addSplitMember(name: String, email: String? = null) {
        val groupId = _uiState.value.form.splitGroupId ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            val result = groupsRepository.addMember(
                groupId,
                MemberDraft(name.trim(), email?.trim()?.ifEmpty { null })
            )
            _uiState.update { it.copy(addMemberFailed = result is GroupsResult.Failure) }
        }
    }

    /** "Create “…”" in the category list: Securo makes the category, then the form selects it. */
    fun createCategory(name: String) = creation.createCategory(name)

    /** "Create “…”" in the payee sheet: Securo makes the payee, then the form selects it. */
    fun createPayee(name: String) = creation.createPayee(name)
    fun editPayee(id: String, name: String) = creation.editPayee(id, name)
    fun clearCreateErrors() = creation.clearErrors()

    /** The category a rule set on this transaction once saved from its editor, when the form offers it. */
    fun assignRuleCategory(categoryId: String) {
        val state = _uiState.value
        if (state.categories.any { it.id == categoryId }) onFormChange(state.form.copy(categoryId = categoryId))
    }

    fun onFormChange(form: TransactionForm) {
        val previous = _uiState.value
        _uiState.update { state ->
            state.copy(
                form = form.withOnlyGroup(state.splitGroups)
                    .keepingAmountReceivedFrom(previous.form, state.accounts), errors = emptySet(),
                hasChanges = state.hasChanges || form != previous.form
            )
        }
        if (form.description != previous.form.description && previous.isNew) searchSuggestions(form.description)
    }

    /** Searches the history once typing pauses, off the main thread; a newer search cancels this one. */
    private fun searchSuggestions(query: String) {
        suggestionSearch?.cancel()
        suggestionSearch = viewModelScope.launch {
            delay(SUGGESTION_DEBOUNCE_MILLIS.milliseconds)
            val found = suggestions.search(query)
            _uiState.update { it.copy(suggestions = found) }
        }
    }

    /**
     * Fills the form from a past transaction: everything but the amount (left empty), its fee
     * (off) and the date (today). An account, a second account or a category that's no longer
     * offered keeps what the form had.
     */
    fun pickSuggestion(transaction: Transaction) {
        suggestionSearch?.cancel()
        _uiState.update { state -> state.withCopied(state.form.copiedFrom(transaction, today())) }
    }

    fun dismissSuggestions() {
        suggestionSearch?.cancel()
        _uiState.update { it.copy(suggestions = emptyList()) }
    }

    /** A save running (it may wait for picked files): a second tap does nothing. */
    private var saving: Job? = null

    /** For a series, [scope] says which installments change; ignored otherwise. */
    fun save(scope: SeriesScope = SeriesScope.THIS, feeTexts: FeeTexts? = null) {
        val state = _uiState.value
        if (state.isLoading || state.isDone || state.isReadOnly || saving?.isActive == true) return
        val (errors, amount) = TransactionValidator.validate(state)
        if (errors.isNotEmpty() || amount == null) {
            _uiState.update { it.copy(errors = errors) }
            return
        }
        saving = viewModelScope.launch {
            // A new transaction takes the files picked for it (once those still being read are
            // kept); they upload once it syncs.
            saver.save(state, amount, scope, feeTexts)?.let { queuedAttachments.attachTo(it) }
            _uiState.update { it.copy(isDone = true, isSaved = true) }
        }
    }

    /** Left without saving: files picked for a new transaction go. */
    override fun onCleared() {
        queuedAttachments.discardDrafts()
    }

    /** A series deletes at once (its dialog was the confirmation); one transaction waits for Undo. */
    fun delete(scope: SeriesScope = SeriesScope.THIS) {
        val state = _uiState.value
        val transaction = state.transaction ?: return
        viewModelScope.launch {
            if (state.isSeries) repository.delete(transaction.id, scope)
            else pendingDelete.hold(transaction.id, isTransfer = state.isTransfer)
            _uiState.update { it.copy(isDone = true) }
        }
    }

    /**
     * Creates a recurring bill or income from this saved transaction (Securo 0.21's "Make recurring"),
     * starting after it so it isn't recorded twice. A clash with an existing rule adds nothing.
     */
    fun makeRecurring(frequency: RecurringFrequency, endDate: LocalDate?) {
        val state = _uiState.value
        val transaction = state.transaction ?: return
        if (!state.canMakeRecurring) return
        viewModelScope.launch {
            recurringRepository.create(
                RecurringDraft(
                    description = transaction.description,
                    amount = transaction.amount.amount,
                    currency = transaction.amount.currency,
                    type = if (transaction.type == TransactionType.CREDIT) RecurringType.INCOME else RecurringType.EXPENSE,
                    frequency = frequency,
                    startDate = transaction.date,
                    endDate = endDate,
                    accountId = transaction.accountId,
                    categoryId = transaction.categoryId,
                    skipFirst = true,
                ),
            )
            _uiState.update { it.copy(recurringCreated = true) }
        }
    }

    fun dismissRecurringCreated() = _uiState.update { it.copy(recurringCreated = false) }

    /** Unlinks the transaction from its recurring rule; the notice goes at once, the sync tells Securo. */
    fun unlinkRecurring() {
        val state = _uiState.value
        val transaction = state.transaction ?: return
        if (!state.canUnlinkRecurring) return
        val unlinked = transaction.copy(recurringId = null, isRecurring = false)
        _uiState.update { it.copy(linkedRule = null, transaction = unlinked) }
        viewModelScope.launch { repository.unlinkRecurring(transaction.id) }
    }

    fun discardLocalChanges() {
        val transaction = _uiState.value.transaction ?: return
        viewModelScope.launch {
            repository.discardLocalChanges(transaction.id)
            _uiState.update { it.copy(isDone = true) }
        }
    }
}
