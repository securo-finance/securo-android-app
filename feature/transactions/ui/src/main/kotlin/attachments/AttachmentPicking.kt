package com.usesecuro.feature.transactions.ui.attachments

import com.usesecuro.core.common.unit.BYTES_PER_MB
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.PickRules
import com.usesecuro.core.files.PickedFile
import com.usesecuro.core.files.pickChecked
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRules

/** The name of a picked file whose provider gives none. */
internal const val DEFAULT_ATTACHMENT_NAME = "attachment"

/** The server's rules as a transaction's pick checks see them. */
internal fun AttachmentRules.pickRules() = PickRules(extensions, maxFileSizeBytes, maxPerTransaction)

/**
 * The file at [uri] (from the system picker), checked against [rules] with [attached] files
 * already on the transaction ([pickChecked]). Uploads and queued files share it.
 */
internal suspend fun DocumentFiles.pickAttachment(uri: String, rules: AttachmentRules, attached: Int): PickedFile =
    pickChecked(uri, rules.pickRules(), attached, DEFAULT_ATTACHMENT_NAME)

/** The server's limit or the one chosen in Preferences, whichever is smaller. */
internal fun AttachmentRules.limitedTo(megabytes: Int) = copy(maxFileSizeBytes = minOf(maxFileSizeBytes, megabytes * BYTES_PER_MB))
