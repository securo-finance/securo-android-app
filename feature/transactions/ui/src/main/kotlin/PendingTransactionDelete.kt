package com.usesecuro.feature.transactions.ui

import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate

/** A transaction deleted from its form, still hidden rather than deleted while it can be undone. */
data class PendingDelete(val id: String, val isTransfer: Boolean)

/**
 * The undoable delete of one transaction: the form hides it ([hold]) and closes, and the app's
 * snackbar ([TransactionUndoHost]) offers Undo until it goes, when the delete happens ([commit]).
 * One at a time: a second delete commits the first. If the app dies in between, nothing was
 * deleted and the transaction stays.
 */
@Singleton
class PendingTransactionDelete @Inject constructor(
    private val repository: TransactionsRepository,
) {
    private val _pending = MutableStateFlow<PendingDelete?>(null)
    val pending: StateFlow<PendingDelete?> = _pending.asStateFlow()

    suspend fun hold(id: String, isTransfer: Boolean) {
        // Already held: holding it again would delete it for real behind its own Undo.
        if (_pending.value?.id == id) return
        _pending.getAndUpdate { null }?.let { repository.deleteHeld(it.id) }
        repository.holdForDelete(id)
        _pending.value = PendingDelete(id, isTransfer)
    }

    /** The snackbar went without Undo: deletes it for real (queued for Securo). */
    suspend fun commit(delete: PendingDelete) {
        if (_pending.compareAndSet(delete, null)) repository.deleteHeld(delete.id)
    }

    /** Undo: the transaction shows again, untouched. */
    fun undo(delete: PendingDelete) {
        if (_pending.compareAndSet(delete, null)) repository.releaseHeld(delete.id)
    }
}
