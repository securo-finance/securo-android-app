package com.usesecuro.feature.transactions.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

/**
 * The saved transaction as the device has it now. The form reads it once, to edit it; what Securo
 * computes about it (its reimbursement net, after the links screen saved and a sync ran) follows here.
 */
@HiltViewModel(assistedFactory = LiveTransactionViewModel.Factory::class)
internal class LiveTransactionViewModel @AssistedInject constructor(
    @Assisted transactionId: String?,
    repository: TransactionsRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(transactionId: String?): LiveTransactionViewModel
    }

    val transaction: StateFlow<Transaction?> = (transactionId?.let(repository::observeTransaction) ?: flowOf(null))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)
}

/** How long it keeps watching after the editor closes (a rotation keeps it). */
private const val STOP_AFTER_MILLIS = 5_000L
