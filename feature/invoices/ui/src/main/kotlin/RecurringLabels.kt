package com.usesecuro.feature.invoices.ui

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.invoices.repositoryapi.PriceBilling
import com.usesecuro.feature.invoices.repositoryapi.ProductKind
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndReason
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndType
import com.usesecuro.feature.invoices.repositoryapi.ScheduleFrequency
import com.usesecuro.feature.invoices.repositoryapi.ScheduleStatus

@get:StringRes
internal val ScheduleFrequency.labelRes: Int
    get() = when (this) {
        ScheduleFrequency.WEEKLY -> R.string.feature_invoices_ui_frequency_weekly
        ScheduleFrequency.BIWEEKLY -> R.string.feature_invoices_ui_frequency_biweekly
        ScheduleFrequency.MONTHLY -> R.string.feature_invoices_ui_frequency_monthly
        ScheduleFrequency.QUARTERLY -> R.string.feature_invoices_ui_frequency_quarterly
        ScheduleFrequency.SEMIANNUAL -> R.string.feature_invoices_ui_frequency_semiannual
        ScheduleFrequency.YEARLY -> R.string.feature_invoices_ui_frequency_yearly
    }

@get:StringRes
internal val ScheduleStatus.labelRes: Int
    get() = when (this) {
        ScheduleStatus.ACTIVE -> R.string.feature_invoices_ui_schedule_active
        ScheduleStatus.PAUSED -> R.string.feature_invoices_ui_schedule_paused
        ScheduleStatus.ENDED -> R.string.feature_invoices_ui_schedule_ended
    }

@Composable
@ReadOnlyComposable
internal fun ScheduleStatus.color(): Color = when (this) {
    ScheduleStatus.ACTIVE -> SecuroTheme.extendedColors.income
    ScheduleStatus.PAUSED -> SecuroTheme.extendedColors.warning
    ScheduleStatus.ENDED -> MaterialTheme.colorScheme.onSurfaceVariant
}

@get:StringRes
internal val ScheduleEndType.labelRes: Int
    get() = when (this) {
        ScheduleEndType.NEVER -> R.string.feature_invoices_ui_end_never
        ScheduleEndType.ON_DATE -> R.string.feature_invoices_ui_end_on_date
        ScheduleEndType.AFTER_COUNT -> R.string.feature_invoices_ui_end_after_count
    }

@get:StringRes
internal val ScheduleEndReason.labelRes: Int
    get() = when (this) {
        ScheduleEndReason.CANCELED_BY_CLIENT -> R.string.feature_invoices_ui_end_reason_client
        ScheduleEndReason.CANCELED_BY_US -> R.string.feature_invoices_ui_end_reason_us
        ScheduleEndReason.COMPLETED -> R.string.feature_invoices_ui_end_reason_completed
        ScheduleEndReason.UNPAID -> R.string.feature_invoices_ui_end_reason_unpaid
        ScheduleEndReason.OTHER -> R.string.feature_invoices_ui_end_reason_other
    }

@get:StringRes
internal val ProductKind.labelRes: Int
    get() = when (this) {
        ProductKind.SERVICE -> R.string.feature_invoices_ui_product_kind_service
        ProductKind.PRODUCT -> R.string.feature_invoices_ui_product_kind_product
    }

@get:StringRes
internal val PriceBilling.labelRes: Int
    get() = when (this) {
        PriceBilling.ONE_TIME -> R.string.feature_invoices_ui_price_one_time
        PriceBilling.RECURRING -> R.string.feature_invoices_ui_price_recurring
    }

/** A fiscal reference's name: the ones Securo's packs ask for in the app's words, any other by its key. */
@Composable
@ReadOnlyComposable
internal fun fiscalFieldLabel(key: String): String = when (key) {
    "ncm" -> stringResource(R.string.feature_invoices_ui_fiscal_ncm)
    "cest" -> stringResource(R.string.feature_invoices_ui_fiscal_cest)
    "gtin" -> stringResource(R.string.feature_invoices_ui_fiscal_gtin)
    "hs_code" -> stringResource(R.string.feature_invoices_ui_fiscal_hs_code)
    "service_code" -> stringResource(R.string.feature_invoices_ui_fiscal_service_code)
    "nbs" -> stringResource(R.string.feature_invoices_ui_fiscal_nbs)
    "municipal_service_code" -> stringResource(R.string.feature_invoices_ui_fiscal_municipal_service_code)
    "sat_product_code" -> stringResource(R.string.feature_invoices_ui_fiscal_sat_product_code)
    "sat_unit_code" -> stringResource(R.string.feature_invoices_ui_fiscal_sat_unit_code)
    else -> key.replace('_', ' ').replaceFirstChar { it.titlecase(java.util.Locale.ROOT) }
}

/** Codes from agreements and the catalog, in the app's words; `null` for one the app doesn't know. */
@StringRes
internal fun recurringCodeRes(code: String?): Int? = when (code) {
    "term_lines_required" -> R.string.feature_invoices_ui_code_term_lines_required
    "negative_discount" -> R.string.feature_invoices_ui_form_discount_invalid
    "term_empty" -> R.string.feature_invoices_ui_code_term_empty
    "term_in_use" -> R.string.feature_invoices_ui_code_term_in_use
    "term_before_start" -> R.string.feature_invoices_ui_code_term_before_start
    "schedule_ended" -> R.string.feature_invoices_ui_code_schedule_ended
    "term_not_found" -> R.string.feature_invoices_ui_code_term_not_found
    "first_term" -> R.string.feature_invoices_ui_code_first_term
    "term_date_taken" -> R.string.feature_invoices_ui_code_term_date_taken
    "last_term" -> R.string.feature_invoices_ui_code_last_term
    "end_date_required" -> R.string.feature_invoices_ui_code_end_date_required
    "end_count_required" -> R.string.feature_invoices_ui_code_end_count_required
    "end_before_start" -> R.string.feature_invoices_ui_code_end_before_start
    "name_required" -> R.string.feature_invoices_ui_code_name_required
    "schedule_locked" -> R.string.feature_invoices_ui_code_schedule_locked
    "schedule_has_invoices" -> R.string.feature_invoices_ui_code_schedule_has_invoices
    "schedule_not_active" -> R.string.feature_invoices_ui_code_schedule_not_active
    "invoice_not_found" -> R.string.feature_invoices_ui_error_not_found
    "not_receivable" -> R.string.feature_invoices_ui_code_not_receivable
    "already_linked" -> R.string.feature_invoices_ui_code_already_linked
    "invoice_void" -> R.string.feature_invoices_ui_code_invoice_void
    "payee_mismatch" -> R.string.feature_invoices_ui_code_payee_mismatch
    "not_a_period" -> R.string.feature_invoices_ui_code_not_a_period
    "beyond_end" -> R.string.feature_invoices_ui_code_beyond_end
    "period_taken", "period_already_issued" -> R.string.feature_invoices_ui_code_period_taken
    "not_issued" -> R.string.feature_invoices_ui_code_not_issued
    "start_after_invoice" -> R.string.feature_invoices_ui_code_start_after_invoice
    "no_term" -> R.string.feature_invoices_ui_code_no_term
    "no_author" -> R.string.feature_invoices_ui_code_no_author
    "product_in_use" -> R.string.feature_invoices_ui_code_product_in_use
    "price_in_use" -> R.string.feature_invoices_ui_code_price_in_use
    "product_not_found" -> R.string.feature_invoices_ui_code_product_not_found
    "price_not_found" -> R.string.feature_invoices_ui_code_price_not_found
    "negative_price", "unit_price_required" -> R.string.feature_invoices_ui_code_price_amount
    "interval_required" -> R.string.feature_invoices_ui_code_interval_required
    "currency_required" -> R.string.feature_invoices_ui_code_currency_required
    "price_key_taken" -> R.string.feature_invoices_ui_code_price_key_taken
    "invalid_fiscal_refs" -> R.string.feature_invoices_ui_code_invalid_fiscal_refs
    else -> null
}
