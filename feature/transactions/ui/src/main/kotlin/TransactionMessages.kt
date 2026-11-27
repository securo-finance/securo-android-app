package com.usesecuro.feature.transactions.ui

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Carries what the transaction form did back to the list, which says it once ("1 transaction deleted"). */
@Singleton
class TransactionMessages @Inject constructor() {
    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    fun postDeleted() {
        _deleted.value = true
    }

    fun consumeDeleted() {
        _deleted.value = false
    }
}
