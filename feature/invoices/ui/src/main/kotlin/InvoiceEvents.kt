package com.usesecuro.feature.invoices.ui

import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toKotlinLocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tells the list and an open detail that an invoice changed on another screen (created, edited,
 * issued, deleted, paid), so they read it again: nothing is cached to observe.
 */
@Singleton
internal class InvoiceEvents @Inject constructor() {
    private val _changed = MutableSharedFlow<String>(extraBufferCapacity = 1)

    /** The id of the invoice that changed. */
    val changed: SharedFlow<String> = _changed

    fun notifyChanged(id: String) {
        _changed.tryEmit(id)
    }

    private val _notices = MutableSharedFlow<Pair<String, InvoiceNotice>>(extraBufferCapacity = 1)

    /** What a screen that closed after a change wants the invoice's detail to say (with the invoice's id). */
    val notices: SharedFlow<Pair<String, InvoiceNotice>> = _notices

    fun notify(id: String, notice: InvoiceNotice) {
        _notices.tryEmit(id to notice)
    }

    private val _settingsChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** The invoicing settings were saved (the list shows numbers with their prefix). */
    val settingsChanged: SharedFlow<Unit> = _settingsChanged

    fun notifySettingsChanged() {
        _settingsChanged.tryEmit(Unit)
    }

    private val _scheduleChanged = MutableSharedFlow<String>(extraBufferCapacity = 1)

    /** A recurring agreement changed (created, edited, priced, ended, deleted): its id. */
    val scheduleChanged: SharedFlow<String> = _scheduleChanged

    fun notifyScheduleChanged(id: String) {
        _scheduleChanged.tryEmit(id)
    }

    private val _productsChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** The catalog changed: the products list reads it again. */
    val productsChanged: SharedFlow<Unit> = _productsChanged

    fun notifyProductsChanged() {
        _productsChanged.tryEmit(Unit)
    }
}

/** A change made on a pushed screen, said on the detail once it's back. */
internal sealed interface InvoiceNotice {
    /** A payment was linked; [withDeduction] when its difference was recorded too. */
    data class PaymentRecorded(val withDeduction: Boolean) : InvoiceNotice

    /** The payment was linked, but recording the difference failed: says why. */
    data class DifferenceFailed(val error: InvoicesError, val code: String?, val detail: String?) : InvoiceNotice

    data object DeductionRecorded : InvoiceNotice
}

/** Today's date, injected so tests don't depend on the day they run. */
internal fun interface Today {
    fun date(): LocalDate
}

@Module
@InstallIn(SingletonComponent::class)
internal object InvoicesUiModule {
    @Provides
    fun providesToday(): Today = Today { java.time.LocalDate.now().toKotlinLocalDate() }
}
