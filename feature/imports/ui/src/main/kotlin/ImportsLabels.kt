package com.usesecuro.feature.imports.ui

import androidx.compose.runtime.ReadOnlyComposable
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.ui.file.fileProblemText
import com.usesecuro.feature.imports.repositoryapi.ImportsError

@get:StringRes
internal val ImportsError.messageRes: Int
    get() = when (this) {
        ImportsError.OFFLINE -> R.string.feature_imports_ui_error_offline
        ImportsError.UNTRUSTED_CERTIFICATE -> R.string.feature_imports_ui_error_certificate
        ImportsError.SERVER_ERROR -> R.string.feature_imports_ui_error_server
        ImportsError.READ_ONLY -> R.string.feature_imports_ui_error_read_only
        ImportsError.NOT_FOUND -> R.string.feature_imports_ui_error_not_found
        ImportsError.REJECTED -> R.string.feature_imports_ui_error_rejected
        ImportsError.TOO_LARGE -> R.string.feature_imports_ui_error_too_large
    }

/** Securo's text when it gave one (already made safe), else the error's own words. */
@Composable
@ReadOnlyComposable
internal fun importsErrorText(error: ImportsError, detail: String?): String =
    detail ?: stringResource(error.messageRes)

/** A picked file's problem, in this screen's words where they say more. */
@Composable
@ReadOnlyComposable
internal fun statementProblemText(problem: FileProblem): String = when (problem) {
    FileProblem.NOT_ALLOWED -> stringResource(R.string.feature_imports_ui_not_allowed)
    FileProblem.WRONG_CONTENT -> stringResource(R.string.feature_imports_ui_wrong_content)
    else -> fileProblemText(problem, STATEMENT_LIMIT_BYTES)
}

/** Securo's `error_reason` for a row it couldn't read. */
@StringRes
internal fun failedReasonRes(reason: String): Int = when (reason) {
    "invalid_date" -> R.string.feature_imports_ui_reason_invalid_date
    "invalid_amount" -> R.string.feature_imports_ui_reason_invalid_amount
    "ambiguous_amount" -> R.string.feature_imports_ui_reason_ambiguous_amount
    "no_amount" -> R.string.feature_imports_ui_reason_no_amount
    "invalid_fx_rate" -> R.string.feature_imports_ui_reason_invalid_fx_rate
    "conflicting_amount" -> R.string.feature_imports_ui_reason_conflicting_amount
    "invalid_direction" -> R.string.feature_imports_ui_reason_invalid_direction
    else -> R.string.feature_imports_ui_reason_other
}

/** The label of a Securo field in the column mapping. */
@StringRes
internal fun mappingFieldRes(field: String): Int = when (field) {
    "date" -> R.string.feature_imports_ui_field_date
    "description" -> R.string.feature_imports_ui_field_description
    "amount" -> R.string.feature_imports_ui_field_amount
    "type" -> R.string.feature_imports_ui_field_type
    "category" -> R.string.feature_imports_ui_field_category
    "currency" -> R.string.feature_imports_ui_field_currency
    "fx_rate" -> R.string.feature_imports_ui_field_fx_rate
    "payee" -> R.string.feature_imports_ui_field_payee
    "external_id" -> R.string.feature_imports_ui_field_external_id
    else -> R.string.feature_imports_ui_field_notes
}
