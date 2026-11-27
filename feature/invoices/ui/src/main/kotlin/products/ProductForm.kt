package com.usesecuro.feature.invoices.ui.products

import androidx.compose.runtime.Immutable
import com.usesecuro.core.common.money.parseDecimal
import com.usesecuro.core.common.unit.PERCENT_WHOLE
import com.usesecuro.feature.invoices.repositoryapi.FiscalProductField
import com.usesecuro.feature.invoices.repositoryapi.PriceBilling
import com.usesecuro.feature.invoices.repositoryapi.PriceInput
import com.usesecuro.feature.invoices.repositoryapi.Product
import com.usesecuro.feature.invoices.repositoryapi.ProductInput
import com.usesecuro.feature.invoices.repositoryapi.ProductKind
import com.usesecuro.feature.invoices.repositoryapi.ProductPrice
import com.usesecuro.feature.invoices.repositoryapi.ScheduleFrequency
import java.math.BigDecimal

/** Longest texts Securo takes. */
internal const val MAX_PRODUCT_NAME = 200
internal const val MAX_PRODUCT_UNIT = 20
internal const val MAX_PRICE_NICKNAME = 100

/** A product's own fields as typed; [fiscalRefs] by key. */
@Immutable
internal data class ProductForm(
    val name: String = "",
    val description: String = "",
    val kind: ProductKind = ProductKind.SERVICE,
    val unit: String = "",
    val fiscalRefs: Map<String, String> = emptyMap(),
) {
    fun toInput() = ProductInput(
        name = name.trim(),
        description = description.trim().takeIf { it.isNotEmpty() },
        kind = kind,
        unit = unit.trim().takeIf { it.isNotEmpty() },
        fiscalRefs = fiscalRefs.mapValues { it.value.trim() }.filterValues { it.isNotEmpty() },
    )

    companion object {
        fun from(product: Product) = ProductForm(product.name, product.description.orEmpty(), product.kind, product.unit.orEmpty(), product.fiscalRefs)
    }
}

/** One price as typed: [id] `null` until Securo has it; [key] tells unsaved ones apart. */
@Immutable
internal data class PriceForm(
    val key: Int,
    val id: String? = null,
    val currency: String = "",
    val unitPrice: String = "",
    val taxRate: String = "",
    val billing: PriceBilling = PriceBilling.ONE_TIME,
    val interval: ScheduleFrequency? = null,
    val nickname: String = "",
    val active: Boolean = true,
) {
    fun toInput() = PriceInput(
        currency = currency,
        unitPrice = parseDecimal(unitPrice) ?: BigDecimal.ZERO,
        taxRate = parseDecimal(taxRate),
        billing = billing,
        interval = interval.takeIf { billing == PriceBilling.RECURRING },
        nickname = nickname.trim().takeIf { it.isNotEmpty() },
    )

    companion object {
        fun from(price: ProductPrice, key: Int) = PriceForm(
            key = key,
            id = price.id,
            currency = price.currency,
            unitPrice = price.unitPrice.toPlainString(),
            taxRate = price.taxRate?.stripTrailingZeros()?.toPlainString().orEmpty(),
            billing = price.billing,
            interval = price.interval,
            nickname = price.nickname.orEmpty(),
            active = price.active,
        )
    }
}

internal enum class PriceFormError { CURRENCY_MISSING, AMOUNT_INVALID, TAX_RATE_INVALID, INTERVAL_MISSING }

internal fun PriceForm.firstError(): PriceFormError? = when {
    currency.isBlank() -> PriceFormError.CURRENCY_MISSING
    parseDecimal(unitPrice)?.takeIf { it.signum() >= 0 } == null -> PriceFormError.AMOUNT_INVALID
    taxRate.isNotBlank() && parseDecimal(taxRate)?.takeIf { it.signum() >= 0 && it <= BigDecimal(PERCENT_WHOLE) } == null -> PriceFormError.TAX_RATE_INVALID
    billing == PriceBilling.RECURRING && interval == null -> PriceFormError.INTERVAL_MISSING
    else -> null
}

/**
 * The fiscal reference keys the form shows for [kind]: the jurisdiction's for that kind, then
 * any other key the product already has (a different country's, or one set on the web).
 */
internal fun fiscalKeysFor(kind: ProductKind, fields: List<FiscalProductField>, refs: Map<String, String>): List<String> {
    val asked = fields.filter { kind in it.kinds }.map { it.key }
    return asked + refs.keys.filter { it !in asked && refs[it].orEmpty().isNotBlank() }.sorted()
}
