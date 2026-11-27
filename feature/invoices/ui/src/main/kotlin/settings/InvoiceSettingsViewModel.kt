package com.usesecuro.feature.invoices.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.DocumentRenderer
import com.usesecuro.feature.invoices.repositoryapi.InvoicePreset
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettings
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.IssuerProfile
import com.usesecuro.feature.invoices.repositoryapi.ProductsRepository
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import com.usesecuro.feature.invoices.ui.settle.SettleFailure
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
internal data class InvoiceSettingsUiState(
    val form: InvoiceSettingsForm = InvoiceSettingsForm(),
    /** As Securo has them: the next number and the logo come from here. */
    val settings: InvoiceSettings = InvoiceSettings(),
    val issuer: IssuerProfile = IssuerProfile(legalName = null, address = null),
    val isLoading: Boolean = true,
    val loadError: InvoicesError? = null,
    val isSaving: Boolean = false,
    val showErrors: Boolean = false,
    val failure: SettleFailure? = null,
    /** Saved: the screen says so and stays. */
    val saved: Boolean = false,
    /** The tax registration kinds, the workspace's country's first (Securo's list; the app's own when it can't be read). */
    val taxIdKinds: List<String> = TaxIdKinds,
)

/**
 * The workspace's invoicing settings and issuer, like the web's settings dialog: one Save sends
 * every setting (blanked texts cleared) and, when it changed, the issuer (its tax registrations
 * replaced as a set). The logo changes at once ([logo]). New invoices read these when their form
 * opens, so the invoice form follows them.
 */
@HiltViewModel
internal class InvoiceSettingsViewModel @Inject constructor(
    private val repository: InvoicesRepository,
    private val products: ProductsRepository,
    private val events: InvoiceEvents,
    documentFiles: DocumentFiles,
    renderer: DocumentRenderer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(InvoiceSettingsUiState())
    val uiState: StateFlow<InvoiceSettingsUiState> = _uiState.asStateFlow()

    val logo: InvoiceLogo = InvoiceLogo(repository, documentFiles, renderer, viewModelScope) { settings ->
        _uiState.update { it.copy(settings = settings) }
        logoShown(settings)
        events.notifySettingsChanged()
    }

    init {
        load()
    }

    fun load() {
        _uiState.update { it.copy(isLoading = true, loadError = null) }
        viewModelScope.launch {
            val settings = async { repository.settings() }
            val issuer = async { repository.issuer() }
            val kinds = async { products.taxIdKinds() }
            val loadedSettings = settings.await()
            val loadedIssuer = issuer.await()
            when {
                loadedSettings is InvoicesResult.Failure -> _uiState.update { it.copy(isLoading = false, loadError = loadedSettings.error) }
                loadedIssuer is InvoicesResult.Failure -> _uiState.update { it.copy(isLoading = false, loadError = loadedIssuer.error) }
                else -> {
                    val value = (loadedSettings as InvoicesResult.Success).value
                    val profile = (loadedIssuer as InvoicesResult.Success).value
                    _uiState.update { it.copy(form = InvoiceSettingsForm.from(value, profile), settings = value, issuer = profile, isLoading = false) }
                    logoShown(value)
                }
            }
            (kinds.await() as? InvoicesResult.Success)?.value?.all?.takeIf { it.isNotEmpty() }?.let { list -> _uiState.update { it.copy(taxIdKinds = list) } }
        }
    }

    fun updateForm(form: InvoiceSettingsForm) = _uiState.update { it.copy(form = form, failure = null, saved = false) }

    /** Picks a preset: the three fields it owns are refilled, like Securo. */
    fun selectPreset(preset: InvoicePreset) = updateForm(_uiState.value.form.withPreset(preset))

    fun save() {
        val state = _uiState.value
        if (state.isSaving || state.isLoading) return
        val update = state.form.toUpdate()
        if (state.form.firstError() != null || update == null) return _uiState.update { it.copy(showErrors = true) }
        _uiState.update { it.copy(isSaving = true, failure = null, showErrors = true, saved = false) }
        viewModelScope.launch {
            val settings = when (val result = repository.updateSettings(update)) {
                is InvoicesResult.Success -> result.value
                is InvoicesResult.Failure -> return@launch failed(result)
            }
            _uiState.update { it.copy(settings = settings) }
            events.notifySettingsChanged()
            if (issuerChanged(state.form, state.issuer)) {
                when (val result = repository.updateIssuer(state.form.toIssuer(state.issuer.taxJurisdiction))) {
                    is InvoicesResult.Success -> _uiState.update { it.copy(issuer = result.value) }
                    is InvoicesResult.Failure -> return@launch failed(result)
                }
            }
            _uiState.update { it.copy(isSaving = false, saved = true) }
        }
    }

    fun dismissSaved() = _uiState.update { it.copy(saved = false) }

    private fun failed(result: InvoicesResult.Failure) = _uiState.update {
        it.copy(isSaving = false, failure = SettleFailure(result.error, result.code, result.message))
    }

    private fun logoShown(settings: InvoiceSettings) = logo.show(settings.logoId)
}
