package com.usesecuro.feature.invoices.data.remote

import com.usesecuro.core.network.filePart
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.READ_ONLY_ROLE_DETAIL
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.bytesAtMost
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.invoices.repositoryapi.INVOICE_DOCUMENT_LIMIT_BYTES
import com.usesecuro.feature.invoices.repositoryapi.LOGO_DOWNLOAD_LIMIT_BYTES
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MultipartBody
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/** Talks to `/api/invoices` with the session token. */
class InvoicesRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun settings(): InvoicesResult<InvoiceSettingsDto> = call { it.settings() }

    suspend fun summary(direction: String): InvoicesResult<InvoiceSummaryDto> = call { it.summary(direction) }

    suspend fun facets(direction: String, year: Int?): InvoicesResult<InvoiceFacetsDto> = call { it.facets(direction, year) }

    suspend fun list(direction: String, state: String?, year: Int?, limit: Int, offset: Int): InvoicesResult<List<InvoiceDto>> =
        call { it.list(direction, state, year, limit, offset) }

    suspend fun invoice(id: String): InvoicesResult<InvoiceDto> = call { it.invoice(id) }

    suspend fun create(body: InvoiceCreateDto): InvoicesResult<InvoiceDto> = call { it.create(body) }

    suspend fun updateDraft(id: String, body: InvoiceUpdateDto): InvoicesResult<InvoiceDto> = call { it.updateDraft(id, body) }

    suspend fun updateNotes(id: String, body: InvoiceNotesDto): InvoicesResult<InvoiceDto> = call { it.updateNotes(id, body) }

    suspend fun delete(id: String): InvoicesResult<Unit> = call { api ->
        val response = api.delete(id)
        if (!response.isSuccessful) throw HttpException(response)
    }

    suspend fun transition(id: String, transition: String): InvoicesResult<InvoiceDto> = call { it.transition(id, transition) }

    /** The invoice's PDF (or filed document), read with a limit: never more than [INVOICE_DOCUMENT_LIMIT_BYTES] in memory. */
    suspend fun pdf(id: String): InvoicesResult<ByteArray> = call { api -> api.pdf(id).use { it.bytesAtMost(INVOICE_DOCUMENT_LIMIT_BYTES) } }

    suspend fun statement(id: String): InvoicesResult<ByteArray> = call { api -> api.statement(id).use { it.bytesAtMost(INVOICE_DOCUMENT_LIMIT_BYTES) } }

    suspend fun share(id: String): InvoicesResult<ShareLinkDto> = call { it.share(id) }

    suspend fun revokeShare(id: String): InvoicesResult<Unit> = call { api ->
        val response = api.revokeShare(id)
        if (!response.isSuccessful) throw HttpException(response)
    }

    suspend fun transactions(type: String, limit: Int): InvoicesResult<CandidatePageDto> = call { it.transactions(type, limit) }

    suspend fun allocate(id: String, body: AllocationCreateDto): InvoicesResult<InvoiceDto> = call { it.allocate(id, body) }

    suspend fun unallocate(id: String, allocationId: String): InvoicesResult<InvoiceDto> = call { it.unallocate(id, allocationId) }

    suspend fun deduct(id: String, body: DeductionCreateDto): InvoicesResult<InvoiceDto> = call { it.deduct(id, body) }

    suspend fun removeDeduction(id: String, deductionId: String): InvoicesResult<InvoiceDto> = call { it.removeDeduction(id, deductionId) }

    suspend fun attachments(id: String): InvoicesResult<List<InvoiceAttachmentDto>> = call { it.attachments(id) }

    /** Multipart: the file, its `kind` and `is_primary`, and the number and date when given. */
    suspend fun uploadAttachment(
        id: String,
        filename: String,
        contentType: String,
        bytes: ByteArray,
        fields: Map<String, String>,
    ): InvoicesResult<InvoiceAttachmentDto> = call { api ->
        val parts = listOf(filePart(bytes, filename, contentType, fallbackName = DOCUMENT_NAME)) +
            fields.map { (name, value) -> MultipartBody.Part.createFormData(name, value) }
        api.uploadAttachment(id, parts)
    }

    suspend fun updateAttachment(id: String, attachmentId: String, body: JsonObject): InvoicesResult<InvoiceAttachmentDto> =
        call { it.updateAttachment(id, attachmentId, body) }

    suspend fun deleteAttachment(id: String, attachmentId: String): InvoicesResult<Unit> = call { api ->
        val response = api.deleteAttachment(id, attachmentId)
        if (!response.isSuccessful) throw HttpException(response)
    }

    /** Never more than [limit] bytes in memory, whatever the server sends. */
    suspend fun downloadAttachment(id: String, attachmentId: String, limit: Long): InvoicesResult<ByteArray> =
        call { api -> api.downloadAttachment(id, attachmentId).use { it.bytesAtMost(limit) } }

    suspend fun updateSettings(body: JsonObject): InvoicesResult<InvoiceSettingsDto> = call { it.updateSettings(body) }

    suspend fun issuer(): InvoicesResult<IssuerProfileDto> = call { it.issuer() }

    suspend fun updateIssuer(body: JsonObject): InvoicesResult<IssuerProfileDto> = call { it.updateIssuer(body) }

    suspend fun uploadLogo(filename: String, contentType: String, bytes: ByteArray): InvoicesResult<InvoiceSettingsDto> = call { api ->
        api.uploadLogo(filePart(bytes, filename, contentType, fallbackName = LOGO_NAME))
    }

    suspend fun removeLogo(): InvoicesResult<InvoiceSettingsDto> = call { it.removeLogo() }

    suspend fun logo(logoId: String): InvoicesResult<ByteArray> = call { api -> api.logo(logoId).use { it.bytesAtMost(LOGO_DOWNLOAD_LIMIT_BYTES) } }

    /**
     * [path] (Securo's `/i/<token>`) on the configured server: a path resolves against its origin.
     * `null` without a server, or for anything that isn't a plain path (never another host).
     */
    suspend fun absoluteUrl(path: String): String? {
        if (!path.startsWith("/") || path.startsWith("//")) return null
        val base = serverConfigDataSource.serverConfig.first()?.baseUrl?.toHttpUrlOrNull() ?: return null
        return base.resolve(path)?.takeIf { it.host == base.host && it.scheme == base.scheme }?.toString()
    }

    private suspend fun <T> call(block: suspend (InvoicesApi) -> T): InvoicesResult<T> = callApi(InvoicesApi::class.java, block)

    /** Calls one of invoicing's APIs ([type]: invoices, schedules, products, fiscal) with the same failures. */
    internal suspend fun <A : Any, T> callApi(type: Class<A>, block: suspend (A) -> T): InvoicesResult<T> = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first()
            ?: return@withContext InvoicesResult.Failure(InvoicesError.OFFLINE)
        val api = clientFactory.retrofit(config, authenticated = true).create(type)
        try {
            InvoicesResult.Success(block(api))
        } catch (exception: HttpException) {
            exception.toFailure()
        } catch (_: SerializationException) {
            InvoicesResult.Failure(InvoicesError.SERVER_ERROR)
        } catch (_: IllegalArgumentException) {
            // A date or decimal in the answer that isn't one.
            InvoicesResult.Failure(InvoicesError.SERVER_ERROR)
        } catch (exception: IOException) {
            InvoicesResult.Failure(
                when (exception.toNetworkFailure()) {
                    NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> InvoicesError.UNTRUSTED_CERTIFICATE
                    NetworkFailure.TOO_LARGE -> InvoicesError.TOO_LARGE
                    else -> InvoicesError.OFFLINE
                },
            )
        }
    }

    /**
     * Securo answers `{"detail": "text"}`, or `{"detail": {"code", "message"}}` for a ledger rule.
     * A 404 is the module being off (`"Not found"`, or an older server's `"Not Found"`) unless it
     * names the invoice.
     */
    private fun HttpException.toFailure(): InvoicesResult.Failure {
        val detail = try {
            response()?.errorBody()?.string()?.let { json.decodeFromString(ErrorDto.serializer(), it).detail.sanitizedServerText() }
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IOException) {
            null
        }
        val code = (detail as? JsonObject)?.text("code")
        val text = (detail as? JsonObject)?.text("message") ?: (detail as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
        val error = when (code()) {
            HttpStatus.FORBIDDEN -> if (text == READ_ONLY_ROLE_DETAIL) InvoicesError.READ_ONLY else InvoicesError.REJECTED
            HttpStatus.NOT_FOUND -> when {
                code != null -> InvoicesError.REJECTED
                text in GONE_TEXTS -> InvoicesError.NOT_FOUND
                // A document, logo, term or price removed elsewhere: the module is still on.
                text in REMOVED_PART_TEXTS -> InvoicesError.REJECTED
                else -> InvoicesError.NOT_AVAILABLE
            }
            // The proxy in front of Securo refused the upload's size (not JSON).
            HttpStatus.PAYLOAD_TOO_LARGE -> InvoicesError.TOO_LARGE
            HttpStatus.BAD_REQUEST, HttpStatus.CONFLICT, HttpStatus.UNPROCESSABLE_ENTITY -> InvoicesError.REJECTED
            HttpStatus.UNAUTHORIZED -> InvoicesError.OFFLINE
            else -> InvoicesError.SERVER_ERROR
        }
        // A 422's detail is a list of field errors (not text); only a refusal's words are shown.
        return InvoicesResult.Failure(error, code = code, message = text.takeIf { error == InvoicesError.REJECTED })
    }

    private fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    private companion object {
        /** Securo's 404s for an invoice, agreement or product that isn't in the workspace. */
        val GONE_TEXTS = setOf("Invoice not found", "Schedule not found", "Product not found")

        /** Securo's 404s for part of something that's still there (a document, the logo, a term, a price). */
        val REMOVED_PART_TEXTS = setOf("Attachment not found", "Logo not found", "Term not found", "Price not found")

        /** Names sent when an upload's own had nothing usable. */
        const val DOCUMENT_NAME = "document"
        const val LOGO_NAME = "logo"
    }
}
