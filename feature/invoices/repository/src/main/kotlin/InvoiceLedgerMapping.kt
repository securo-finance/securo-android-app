package com.usesecuro.feature.invoices.repository

import com.usesecuro.core.model.Money
import com.usesecuro.feature.invoices.data.remote.CandidateDto
import com.usesecuro.feature.invoices.data.remote.DeductionCreateDto
import com.usesecuro.feature.invoices.data.remote.InvoiceAttachmentDto
import com.usesecuro.feature.invoices.data.remote.IssuerProfileDto
import com.usesecuro.feature.invoices.repositoryapi.AttachmentDetails
import com.usesecuro.feature.invoices.repositoryapi.DeductionInput
import com.usesecuro.feature.invoices.repositoryapi.DeductionKind
import com.usesecuro.feature.invoices.repositoryapi.InvoiceAttachment
import com.usesecuro.feature.invoices.repositoryapi.InvoiceAttachmentKind
import com.usesecuro.feature.invoices.repositoryapi.InvoiceLink
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettingsUpdate
import com.usesecuro.feature.invoices.repositoryapi.IssuerProfile
import com.usesecuro.feature.invoices.repositoryapi.IssuerTaxId
import com.usesecuro.feature.invoices.repositoryapi.PaymentCandidate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.math.BigDecimal
import java.math.RoundingMode

/** Securo's `initial_state` for invoices issued on creation. */
internal const val INITIAL_STATE_OPEN = "open"
private const val INITIAL_STATE_DRAFT = "draft"

/** Cents, as Securo stores money. */
internal fun BigDecimal.cents(): BigDecimal = setScale(Money.SCALE, RoundingMode.HALF_EVEN)

/** `null` when the date isn't one. */
internal fun CandidateDto.toModel(): PaymentCandidate? = PaymentCandidate(
    transactionId = id,
    description = description.orEmpty(),
    date = isoDate(date) ?: return null,
    amount = amount.abs(),
    currency = currency,
    links = invoiceLinks.map { InvoiceLink(it.invoiceId, it.amount) },
)

internal fun DeductionInput.toDto() = DeductionCreateDto(
    kind = kind.wireName,
    amount = amount.cents(),
    // Only a withholding names a tax, like the web.
    taxKind = taxKind?.trim()?.takeIf { it.isNotEmpty() && kind == DeductionKind.WITHHOLDING_TAX },
    note = note?.trim()?.takeIf { it.isNotEmpty() },
    transactionId = transactionId,
)

internal fun InvoiceAttachmentDto.toModel() = InvoiceAttachment(
    id = id,
    kind = InvoiceAttachmentKind.fromWire(kind),
    isPrimary = isPrimary,
    documentNumber = documentNumber?.takeIf { it.isNotBlank() },
    issuedOn = issuedAt?.let(::isoDate),
    filename = filename,
    contentType = contentType,
    size = size,
    createdOn = createdAt?.let(::isoDate),
    source = source,
)

/** Multipart text fields of an upload: a blank number and no date are left out (Securo keeps none). */
internal fun AttachmentDetails.toFormFields(): Map<String, String> = buildMap {
    put("kind", kind.wireName)
    put("is_primary", isPrimary.toString())
    documentNumber?.trim()?.takeIf { it.isNotEmpty() }?.let { put("document_number", it) }
    issuedOn?.let { put("issued_at", it.toString()) }
}

/** Every detail, so a cleared number or date is cleared on the server too. */
internal fun AttachmentDetails.toJson(): JsonObject = buildJsonObject {
    put("kind", JsonPrimitive(kind.wireName))
    put("is_primary", JsonPrimitive(isPrimary))
    put("document_number", documentNumber.blankAsNull())
    put("issued_at", issuedOn?.let { JsonPrimitive(it.toString()) } ?: JsonNull)
}

/**
 * Every editable setting. The preset goes first in meaning: Securo refills the three fields it
 * owns, then the explicit values here win, which is what the form shows.
 */
internal fun InvoiceSettingsUpdate.toJson(): JsonObject = buildJsonObject {
    put("preset", JsonPrimitive(preset.wireName))
    put("document_required", JsonPrimitive(documentRequired))
    put("initial_state", JsonPrimitive(if (issuesOnCreate) INITIAL_STATE_OPEN else INITIAL_STATE_DRAFT))
    put("tax_fields", JsonPrimitive(taxFields.wireName))
    put("default_payment_terms_days", JsonPrimitive(paymentTermsDays))
    put("number_prefix", numberPrefix.blankAsNull())
    put("series", series.blankAsNull())
    put("issuer_display_name", issuerDisplayName.blankAsNull())
    put("footer_note", footerNote.blankAsNull())
    put("payment_details", paymentDetails.blankAsNull())
    put("accent_color", accentColor.blankAsNull())
}

/** The name and address (blank clears them) and the whole set of tax registrations. */
internal fun IssuerProfile.toJson(): JsonObject = buildJsonObject {
    put("legal_name", legalName.blankAsNull())
    put("address", address.blankAsNull())
    put(
        "tax_ids",
        JsonArray(
            taxIds.filter { it.value.isNotBlank() }.map { taxId ->
                buildJsonObject {
                    put("kind", JsonPrimitive(taxId.kind))
                    put("value", JsonPrimitive(taxId.value.trim()))
                }
            },
        ),
    )
}

internal fun IssuerProfileDto.toModel() = IssuerProfile(
    legalName = legalName,
    address = address,
    taxJurisdiction = taxJurisdiction,
    taxIds = taxIds.map { IssuerTaxId(it.kind, it.value) },
)

/** [date] under a name no DTO property shadows. */
private fun isoDate(text: String) = date(text)

private fun String?.blankAsNull() = this?.trim()?.takeIf { it.isNotEmpty() }?.let(::JsonPrimitive) ?: JsonNull
