package com.usesecuro.core.network

import com.usesecuro.core.files.GENERIC_MIME_TYPE
import com.usesecuro.core.files.safeFileName
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * A multipart file part named [name] (Securo's `file`): [bytes] as [contentType] (or
 * `application/octet-stream`), under [filename] made safe ([safeFileName]: no folders, control
 * or reserved characters), [fallbackName] when nothing usable is left. Every upload builds its part here.
 */
fun filePart(bytes: ByteArray, filename: String?, contentType: String?, fallbackName: String, name: String = FILE_PART_NAME): MultipartBody.Part =
    MultipartBody.Part.createFormData(
        name,
        safeFileName(filename, fallbackName),
        bytes.toRequestBody((contentType ?: GENERIC_MIME_TYPE).toMediaTypeOrNull()),
    )

/** The part Securo reads uploads from. */
const val FILE_PART_NAME = "file"
