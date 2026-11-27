package com.usesecuro.feature.invoices.ui.settings

import androidx.compose.runtime.Immutable
import com.usesecuro.feature.invoices.repositoryapi.InvoicePreset
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettings
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettingsLimits
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettingsUpdate
import com.usesecuro.feature.invoices.repositoryapi.IssuerProfile
import com.usesecuro.feature.invoices.repositoryapi.IssuerTaxId
import com.usesecuro.feature.invoices.repositoryapi.TaxFields

/** One tax registration being edited; [key] keeps its row while others come and go. */
@Immutable
internal data class TaxIdRow(val key: Int, val kind: String, val value: String)

internal enum class SettingsFormError {
    TERMS_INVALID,
    PREFIX_TOO_LONG,
    SERIES_TOO_LONG,
    DISPLAY_NAME_TOO_LONG,
    LEGAL_NAME_TOO_LONG,
    ADDRESS_TOO_LONG,
    TAX_ID_TOO_LONG,
    TAX_ID_REPEATED,
    COLOR_INVALID,
}

/** `#RRGGBB`, the only accent Securo's documents take from the app. */
private val HexColor = Regex("^#[0-9A-Fa-f]{6}$")

/** The settings and issuer as typed; texts are kept as typed and trimmed when sent. */
@Immutable
internal data class InvoiceSettingsForm(
    val preset: InvoicePreset = InvoicePreset.TRACKING,
    val documentRequired: Boolean = false,
    val issuesOnCreate: Boolean = true,
    val taxFields: TaxFields = TaxFields.HIDDEN,
    val paymentTerms: String = InvoiceSettings.DEFAULT_PAYMENT_TERMS_DAYS.toString(),
    val numberPrefix: String = "",
    val series: String = "",
    val issuerDisplayName: String = "",
    val footerNote: String = "",
    val paymentDetails: String = "",
    /** `null`: Securo's default accent. */
    val accentColor: String? = null,
    val legalName: String = "",
    val address: String = "",
    val taxIds: List<TaxIdRow> = emptyList(),
) {
    /** Picking a preset refills the three fields it owns, like Securo; they can still be changed after. */
    fun withPreset(preset: InvoicePreset) = copy(
        preset = preset,
        documentRequired = preset.documentRequired,
        issuesOnCreate = preset.issuesOnCreate,
        taxFields = preset.taxFields,
    )

    fun withTaxIdAdded(kind: String) = copy(taxIds = taxIds + TaxIdRow((taxIds.maxOfOrNull { it.key } ?: -1) + 1, kind, ""))

    fun withTaxId(row: TaxIdRow) = copy(taxIds = taxIds.map { if (it.key == row.key) row else it })

    fun withoutTaxId(key: Int) = copy(taxIds = taxIds.filterNot { it.key == key })

    /** The first thing Securo would refuse. */
    fun firstError(): SettingsFormError? {
        val filledIds = taxIds.filter { it.value.isNotBlank() }
        return when {
            paymentTerms.trim().toIntOrNull()?.takeIf { it in 0..InvoiceSettingsLimits.MAX_PAYMENT_TERMS_DAYS } == null -> SettingsFormError.TERMS_INVALID
            numberPrefix.trim().length > InvoiceSettingsLimits.PREFIX_LENGTH -> SettingsFormError.PREFIX_TOO_LONG
            series.trim().length > InvoiceSettingsLimits.SERIES_LENGTH -> SettingsFormError.SERIES_TOO_LONG
            issuerDisplayName.trim().length > InvoiceSettingsLimits.DISPLAY_NAME_LENGTH -> SettingsFormError.DISPLAY_NAME_TOO_LONG
            legalName.trim().length > InvoiceSettingsLimits.LEGAL_NAME_LENGTH -> SettingsFormError.LEGAL_NAME_TOO_LONG
            address.trim().length > InvoiceSettingsLimits.ADDRESS_LENGTH -> SettingsFormError.ADDRESS_TOO_LONG
            filledIds.any { it.value.trim().length > InvoiceSettingsLimits.TAX_ID_LENGTH } -> SettingsFormError.TAX_ID_TOO_LONG
            // Securo keeps one number per kind: a second would silently replace the first.
            filledIds.map { it.kind }.distinct().size < filledIds.size -> SettingsFormError.TAX_ID_REPEATED
            accentColor != null && !HexColor.matches(accentColor) -> SettingsFormError.COLOR_INVALID
            else -> null
        }
    }

    /** Every setting; blank texts become `null`, which Securo clears. `null` until [firstError] passes. */
    fun toUpdate(): InvoiceSettingsUpdate? {
        val terms = paymentTerms.trim().toIntOrNull() ?: return null
        return InvoiceSettingsUpdate(
            preset = preset,
            documentRequired = documentRequired,
            issuesOnCreate = issuesOnCreate,
            taxFields = taxFields,
            paymentTermsDays = terms,
            numberPrefix = numberPrefix.blankAsNull(),
            series = series.blankAsNull(),
            issuerDisplayName = issuerDisplayName.blankAsNull(),
            footerNote = footerNote.blankAsNull(),
            paymentDetails = paymentDetails.blankAsNull(),
            accentColor = accentColor?.uppercase(),
        )
    }

    /** The issuer as it would be saved: blank rows left out (Securo drops them anyway). */
    fun toIssuer(jurisdiction: String?): IssuerProfile = IssuerProfile(
        legalName = legalName.blankAsNull(),
        address = address.blankAsNull(),
        taxJurisdiction = jurisdiction,
        taxIds = taxIds.filter { it.value.isNotBlank() }.map { IssuerTaxId(it.kind, it.value.trim()) },
    )

    companion object {
        fun from(settings: InvoiceSettings, issuer: IssuerProfile) = InvoiceSettingsForm(
            preset = settings.preset,
            documentRequired = settings.documentRequired,
            issuesOnCreate = settings.issuesOnCreate,
            taxFields = settings.taxFields,
            paymentTerms = settings.paymentTermsDays.toString(),
            numberPrefix = settings.numberPrefix.orEmpty(),
            series = settings.series.orEmpty(),
            issuerDisplayName = settings.issuerDisplayName.orEmpty(),
            footerNote = settings.footerNote.orEmpty(),
            paymentDetails = settings.paymentDetails.orEmpty(),
            accentColor = settings.accentColor,
            legalName = issuer.legalName.orEmpty(),
            address = issuer.address.orEmpty(),
            taxIds = issuer.taxIds.mapIndexed { index, taxId -> TaxIdRow(index, taxId.kind, taxId.value) },
        )
    }
}

/** Whether saving [form] changes the issuer Securo has ([saved]): it's only sent then. */
internal fun issuerChanged(form: InvoiceSettingsForm, saved: IssuerProfile): Boolean {
    val next = form.toIssuer(saved.taxJurisdiction)
    val before = saved.copy(
        legalName = saved.legalName?.trim()?.takeIf { it.isNotEmpty() },
        address = saved.address?.trim()?.takeIf { it.isNotEmpty() },
        taxIds = saved.taxIds.filter { it.value.isNotBlank() },
    )
    return next != before
}

private fun String.blankAsNull(): String? = trim().takeIf { it.isNotEmpty() }

/**
 * The tax registrations Securo knows (its `TaxIdKind`), for the issuer's rows; a kind the server
 * sends that isn't here is kept and shown by its code.
 */
internal val TaxIdKinds = listOf(
    "vat", "ein", "cnpj", "cpf", "ie", "im", "pt_nif", "es_nif", "steuernummer", "partita_iva", "codice_fiscale", "sdi", "siret",
    "nip", "se_orgnr", "no_orgnr", "cvr", "ico", "adoszam", "ro_cui", "ch_uid", "inn", "kz_biniin", "edrpou", "cuit", "rfc",
    "cl_rut", "uy_rut", "co_nit", "gt_nit", "pe_ruc", "cr_cedula", "rnc", "ca_bn", "abn", "nzbn", "jp_corporate", "gstin",
    "pan", "npwp", "ph_tin", "vn_mst", "sg_uen", "uscc", "az_voen", "other",
)
