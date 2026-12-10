package com.usesecuro.feature.assets.ui.editor

import com.usesecuro.feature.assets.ui.EditorArchives
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.assets.repositoryapi.Asset
import com.usesecuro.feature.assets.repositoryapi.AssetDraft
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.AssetType
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.AssetsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import com.usesecuro.feature.assets.repositoryapi.GrowthFrequency
import com.usesecuro.feature.assets.repositoryapi.GrowthRule
import com.usesecuro.feature.assets.repositoryapi.GrowthType
import com.usesecuro.feature.assets.repositoryapi.MarketHoldingDraft
import com.usesecuro.feature.assets.repositoryapi.MarketQuote
import com.usesecuro.feature.assets.repositoryapi.MarketSymbol
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod
import com.usesecuro.feature.assets.ui.shared.SymbolSearch
import com.usesecuro.feature.assets.ui.shared.parseQuantity
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** Text as typed; parsed on save. */
internal data class AssetForm(
    val name: String = "",
    val type: AssetType = AssetType.REAL_ESTATE,
    val currency: String = "USD",
    val method: ValuationMethod = ValuationMethod.MANUAL,
    val groupId: String? = null,
    /** New manual assets: the value today. */
    val currentValue: String = "",
    val purchaseDate: LocalDate? = null,
    val purchasePrice: String = "",
    val sellDate: LocalDate? = null,
    val sellPrice: String = "",
    val growthType: GrowthType = GrowthType.PERCENTAGE,
    val growthRate: String = "",
    val growthFrequency: GrowthFrequency = GrowthFrequency.YEARLY,
    val growthStartDate: LocalDate? = null,
    val isArchived: Boolean = false,
    /** New market-priced holdings. */
    val ticker: String = "",
    val exchange: String? = null,
    val quantity: String = "",
    /** Blank buys at the live quote. */
    val unitPrice: String = "",
)

internal enum class AssetFormError {
    NAME_REQUIRED,
    INVALID_CURRENT_VALUE,
    INVALID_PURCHASE_PRICE,
    INVALID_SELL_PRICE,
    INVALID_GROWTH_RATE,

    /** A growth rule grows from the purchase price. */
    PURCHASE_PRICE_REQUIRED,
    SELL_BEFORE_PURCHASE,
    TICKER_REQUIRED,
    INVALID_QUANTITY,
    INVALID_UNIT_PRICE,
}

internal data class AssetEditorUiState(
    val isLoading: Boolean = true,
    /** The user changed something in the form: leaving asks first. */
    val hasChanges: Boolean = false,
    val isNew: Boolean = true,
    val form: AssetForm = AssetForm(),
    val wallets: List<AssetGroup> = emptyList(),
    val currencies: List<SupportedCurrency> = SupportedCurrency.Defaults,
    val asset: Asset? = null,
    val errors: Set<AssetFormError> = emptySet(),
    val isDone: Boolean = false,
    val isDeleted: Boolean = false,
    /** The live quote of the chosen ticker (market-priced holdings). */
    val quote: MarketQuote? = null,
    val isQuoting: Boolean = false,
    val quoteFailed: Boolean = false,
    val isSaving: Boolean = false,
    /** Why Securo refused to create the holding. */
    val saveError: String? = null,
    val saveFailed: AssetsError? = null,
) {
    /** Market-priced holdings (made on the web) only edit name, type, wallet and archive. */
    val isMarketPriced: Boolean get() = asset?.valuationMethod == ValuationMethod.MARKET_PRICE

    /** Imported from a connection: Securo keeps it up to date, so only its wallet and archive change. */
    val isSynced: Boolean get() = asset?.isSynced == true

    /**
     * Every required field has something in it, so Save can be tapped: the ticker and quantity of a
     * new market holding (its name is optional), otherwise the name, plus the rate and purchase
     * price of a growth rule. Whether the values are valid is still checked on save.
     */
    val hasRequiredFields: Boolean get() = missingFields.isEmpty()

    /** The required fields still empty, in the form's order (Save says which). */
    val missingFields: List<AssetField>
        get() = when {
            isNew && form.method == ValuationMethod.MARKET_PRICE -> listOfNotNull(
                AssetField.TICKER.takeIf { form.ticker.isBlank() },
                AssetField.QUANTITY.takeIf { form.quantity.isBlank() },
            )

            else -> listOfNotNull(
                AssetField.NAME.takeIf { form.name.isBlank() },
                AssetField.RATE.takeIf {
                    !isMarketPriced && form.method == ValuationMethod.GROWTH_RULE && form.growthRate.isBlank()
                },
                AssetField.PURCHASE_PRICE.takeIf {
                    !isMarketPriced && form.method == ValuationMethod.GROWTH_RULE && form.purchasePrice.isBlank()
                },
            )
        }
}

@HiltViewModel(assistedFactory = AssetEditorViewModel.Factory::class)
internal class AssetEditorViewModel @AssistedInject constructor(
    @Assisted("assetId") private val assetId: String?,
    @Assisted("groupId") private val groupId: String?,
    private val repository: AssetsRepository,
    private val accountsRepository: AccountsRepository,
    private val authRepository: com.usesecuro.feature.auth.repositoryapi.AuthRepository,
    private val editorArchives: EditorArchives,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(
            @Assisted("assetId") assetId: String?,
            @Assisted("groupId") groupId: String?
        ): AssetEditorViewModel
    }

    private val _uiState = MutableStateFlow(AssetEditorUiState(isNew = assetId == null))
    val uiState: StateFlow<AssetEditorUiState> = _uiState.asStateFlow()
    val symbols = SymbolSearch(viewModelScope, repository)

    init {
        viewModelScope.launch {
            val asset = assetId?.let { repository.observeAsset(it).first() }
            val wallets = repository.observeGroups().first()
            val currencies = authRepository.supportedCurrencies()
            val primary = accountsRepository.primaryCurrency.first()?.value
            val codes = currencies.map { it.code }
            val currency =
                listOfNotNull(primary).firstOrNull { it in codes } ?: codes.firstOrNull() ?: "USD"
            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    wallets = wallets,
                    currencies = currencies,
                    asset = asset,
                    form = asset?.toForm() ?: state.form.copy(
                        currency = currency,
                        groupId = groupId?.takeIf { id -> wallets.any { it.id == id } }),
                )
            }
        }
    }

    fun onFormChange(form: AssetForm) = _uiState.update {
        it.copy(
            form = form,
            hasChanges = it.hasChanges || form != it.form,
            errors = emptySet(),
            saveError = null,
            saveFailed = null
        )
    }

    fun onTickerChange(text: String) {
        onFormChange(_uiState.value.form.copy(ticker = text, exchange = null))
        _uiState.update { it.copy(quote = null, quoteFailed = false) }
        symbols.search(text)
    }

    /** Fills the ticker and fetches its quote: currency, type and name follow it, like the web. */
    fun pickSymbol(symbol: MarketSymbol) {
        symbols.clear()
        onFormChange(_uiState.value.form.copy(ticker = symbol.symbol, exchange = symbol.exchange))
        _uiState.update { it.copy(isQuoting = true, quote = null, quoteFailed = false) }
        viewModelScope.launch {
            when (val quote = repository.quote(symbol.symbol)) {
                is AssetsResult.Success -> _uiState.update { state ->
                    val q = quote.value
                    state.copy(
                        isQuoting = false,
                        quote = q,
                        form = state.form.copy(
                            currency = q.price.currency.value,
                            type = q.assetType,
                            name = state.form.name.ifBlank { q.name ?: q.symbol },
                            exchange = q.exchange ?: state.form.exchange,
                        ),
                    )
                }

                is AssetsResult.Failure -> _uiState.update {
                    it.copy(
                        isQuoting = false,
                        quoteFailed = true
                    )
                }
            }
        }
    }

    /** "+ New wallet" in the wallet field: created (offline too) and chosen. */
    fun createWallet(name: String, color: String) {
        viewModelScope.launch {
            val id = (repository.createGroup(name, color) as? AssetsResult.Success)?.value
                ?: return@launch
            val wallets = repository.observeGroups().first()
            _uiState.update { it.copy(wallets = wallets, form = it.form.copy(groupId = id)) }
        }
    }

    private fun saveMarketHolding(state: AssetEditorUiState) {
        val form = state.form
        val errors = mutableSetOf<AssetFormError>()
        if (form.ticker.isBlank()) errors += AssetFormError.TICKER_REQUIRED
        val quantity = parseQuantity(form.quantity)?.takeIf { it.signum() > 0 }
        if (quantity == null) errors += AssetFormError.INVALID_QUANTITY
        val unitPrice =
            form.unitPrice.takeIf { it.isNotBlank() }?.let { parseAmount(it) ?: parseQuantity(it) }
        if (form.unitPrice.isNotBlank() && (unitPrice == null || unitPrice.signum() < 0)) errors += AssetFormError.INVALID_UNIT_PRICE
        if (errors.isNotEmpty() || quantity == null) {
            _uiState.update { it.copy(errors = errors) }
            return
        }
        _uiState.update { it.copy(isSaving = true, saveError = null, saveFailed = null) }
        viewModelScope.launch {
            val draft = MarketHoldingDraft(
                ticker = form.ticker,
                exchange = form.exchange,
                name = form.name.ifBlank { state.quote?.name ?: form.ticker },
                type = form.type,
                currency = state.quote?.price?.currency ?: CurrencyCode(form.currency),
                quantity = quantity,
                unitPrice = unitPrice,
                purchaseDate = form.purchaseDate,
                groupId = form.groupId,
            )
            when (val result = repository.createMarketHolding(draft)) {
                is AssetsResult.Success -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        isDone = true
                    )
                }

                is AssetsResult.Failure -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        saveError = result.message,
                        saveFailed = result.error
                    )
                }
            }
        }
    }

    fun save() {
        val state = _uiState.value
        if (state.isLoading || state.isDone || state.isSaving) return
        if (state.isNew && state.form.method == ValuationMethod.MARKET_PRICE) {
            if (state.form.name.isBlank() && state.form.ticker.isBlank()) {
                _uiState.update { it.copy(errors = setOf(AssetFormError.TICKER_REQUIRED)) }
            } else {
                saveMarketHolding(state)
            }
            return
        }
        val form = state.form
        val errors = mutableSetOf<AssetFormError>()
        fun optionalAmount(text: String, error: AssetFormError): BigDecimal? {
            if (text.isBlank()) return null
            return parseAmount(text)?.takeIf { it.signum() >= 0 } ?: null.also { errors += error }
        }
        if (form.name.isBlank()) errors += AssetFormError.NAME_REQUIRED
        val editable = !state.isMarketPriced
        val growth = editable && form.method == ValuationMethod.GROWTH_RULE
        val currentValue = if (state.isNew && form.method == ValuationMethod.MANUAL) optionalAmount(
            form.currentValue,
            AssetFormError.INVALID_CURRENT_VALUE
        ) else null
        val purchasePrice = if (editable) optionalAmount(
            form.purchasePrice,
            AssetFormError.INVALID_PURCHASE_PRICE
        ) else null
        val sellPrice = if (editable) optionalAmount(
            form.sellPrice,
            AssetFormError.INVALID_SELL_PRICE
        ) else null
        // A rate may be negative (depreciation, e.g. a car).
        val rate =
            if (growth) form.growthRate.takeIf { it.isNotBlank() }?.let(::parseRate) else null
        if (growth && rate == null) errors += AssetFormError.INVALID_GROWTH_RATE
        if (growth && purchasePrice == null && AssetFormError.INVALID_PURCHASE_PRICE !in errors) errors += AssetFormError.PURCHASE_PRICE_REQUIRED
        if (editable && form.purchaseDate != null && form.sellDate != null && form.sellDate < form.purchaseDate) errors += AssetFormError.SELL_BEFORE_PURCHASE
        if (errors.isNotEmpty()) {
            _uiState.update { it.copy(errors = errors) }
            return
        }
        val draft = AssetDraft(
            name = form.name.trim(),
            type = form.type,
            currency = CurrencyCode(form.currency),
            valuationMethod = form.method,
            groupId = form.groupId,
            purchaseDate = form.purchaseDate.takeIf { editable },
            purchasePrice = purchasePrice,
            sellDate = form.sellDate.takeIf { editable },
            sellPrice = sellPrice,
            growth = rate?.let {
                GrowthRule(
                    form.growthType,
                    it,
                    form.growthFrequency,
                    form.growthStartDate
                )
            },
            currentValue = currentValue,
            isArchived = form.isArchived,
        )
        // The list behind says where an archived holding went (only for this editor's archives).
        if (assetId != null && form.isArchived && state.asset?.isArchived == false) editorArchives.mark(assetId)
        viewModelScope.launch {
            if (assetId == null) repository.createAsset(draft) else repository.updateAsset(
                assetId,
                draft
            )
            _uiState.update { it.copy(isDone = true) }
        }
    }

    fun delete() {
        val id = assetId ?: return
        viewModelScope.launch {
            repository.deleteAsset(id)
            _uiState.update { it.copy(isDeleted = true) }
        }
    }
}

/** A signed number in either decimal style ("-2,5" or "3.75"). */
internal fun parseRate(text: String): BigDecimal? {
    val trimmed = text.trim()
    val negative = trimmed.startsWith("-") || trimmed.startsWith("−")
    val magnitude =
        parseAmount(trimmed.trimStart('-', '−')) ?: trimmed.trimStart('-', '−').replace(',', '.')
            .toBigDecimalOrNull() ?: return null
    return if (negative) magnitude.negate() else magnitude
}

private fun Asset.toForm() = AssetForm(
    name = name,
    type = type,
    currency = currency.value,
    method = valuationMethod,
    groupId = groupId,
    purchaseDate = purchaseDate,
    purchasePrice = purchasePrice?.amount?.stripTrailingZeros()?.toPlainString().orEmpty(),
    sellDate = sellDate,
    sellPrice = sellPrice?.amount?.stripTrailingZeros()?.toPlainString().orEmpty(),
    growthType = growth?.type ?: GrowthType.PERCENTAGE,
    growthRate = growth?.rate?.stripTrailingZeros()?.toPlainString().orEmpty(),
    growthFrequency = growth?.frequency ?: GrowthFrequency.YEARLY,
    growthStartDate = growth?.startDate,
    isArchived = isArchived,
)

/** A field the asset form can't be saved without. */
internal enum class AssetField { NAME, TICKER, QUANTITY, RATE, PURCHASE_PRICE }
