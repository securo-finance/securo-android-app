package com.usesecuro.feature.assets.ui.trades

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * Tells the Transactions tab and an open holding that a buy or sell was recorded, changed or
 * deleted on its own screen ("Add transaction" or the trade form), so they read the ledger again.
 */
@Singleton
internal class TradeEvents @Inject constructor() {
    private val _changed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val changed: SharedFlow<Unit> = _changed

    fun notifyChanged() {
        _changed.tryEmit(Unit)
    }
}
