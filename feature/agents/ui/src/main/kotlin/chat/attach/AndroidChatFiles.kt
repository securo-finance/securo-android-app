package com.usesecuro.feature.agents.ui.chat.attach

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.Default
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.FileKind
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.files.FileResult
import com.usesecuro.core.files.sniffKind
import com.usesecuro.feature.agents.repositoryapi.OutgoingAttachment
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * [ChatFiles] with Android's decoders. [ImageDecoder] turns a photo the right way up (its EXIF
 * orientation) and reads HEIC; the JPEG made from it carries no metadata, so the place and device
 * a photo was taken with never leave the phone. A photo is read up to [MAX_READ_BYTES], far above
 * any camera's, and comes out well under the server's limit.
 */
internal class AndroidChatFiles @Inject constructor(
    @ApplicationContext private val context: Context,
    private val files: DocumentFiles,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
    @Dispatcher(Default) private val defaultDispatcher: CoroutineDispatcher,
) : ChatFiles {

    override suspend fun prepare(uri: String): PreparedFile {
        val name = when (val info = files.describe(uri, DEFAULT_NAME)) {
            is FileResult.Ok -> info.value.name
            is FileResult.Failed -> return PreparedFile.Refused(info.problem.toAttachProblem())
        }
        val bytes = when (val read = files.read(uri, MAX_READ_BYTES, DEFAULT_NAME)) {
            is FileResult.Ok -> read.value.bytes
            is FileResult.Failed -> return PreparedFile.Refused(read.problem.toAttachProblem())
        }
        // By content, not name: a photo from the gallery may have no extension at all.
        return when (sniffKind(bytes)) {
            FileKind.PDF -> if (bytes.size > OutgoingAttachment.MAX_TOTAL_BYTES) {
                PreparedFile.Refused(AttachProblem.SIZE)
            } else {
                PreparedFile.Ready(name, OutgoingAttachment.PDF_MEDIA_TYPE, bytes, thumbnail = null)
            }
            FileKind.JPG, FileKind.PNG, FileKind.WEBP, FileKind.HEIC -> photo(name, bytes)
            FileKind.GIF, FileKind.XML, null -> PreparedFile.Refused(AttachProblem.TYPE)
        }
    }

    override suspend fun cameraTarget(): String? = withContext(ioDispatcher) {
        try {
            val folder = File(context.cacheDir, CAMERA_FOLDER).apply { mkdirs() }
            // One photo at a time: the last one is replaced, so nothing piles up in the cache.
            val file = File(folder, CAMERA_FILE).apply { delete() }
            FileProvider.getUriForFile(context, "${context.packageName}$AUTHORITY_SUFFIX", file).toString()
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private suspend fun photo(name: String, bytes: ByteArray): PreparedFile = withContext(defaultDispatcher) {
        val decoded = try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
                val longSide = maxOf(info.size.width, info.size.height)
                if (longSide > MAX_PHOTO_SIDE) {
                    val ratio = MAX_PHOTO_SIDE.toFloat() / longSide
                    decoder.setTargetSize((info.size.width * ratio).roundToInt(), (info.size.height * ratio).roundToInt())
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } ?: return@withContext PreparedFile.Refused(AttachProblem.UNREADABLE)
        val opaque = decoded.onWhite()
        val jpeg = ByteArrayOutputStream().use { out ->
            opaque.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            out.toByteArray()
        }
        val thumbnail = opaque.thumbnail().asImageBitmap()
        PreparedFile.Ready(name.asJpegName(), FileKind.JPG.mimeType, jpeg, thumbnail)
    }

    private companion object {
        /** Longer side of a photo sent: a receipt's small print still reads, at a fraction of the bytes. */
        const val MAX_PHOTO_SIDE = 2048
        const val JPEG_QUALITY = 85
        const val THUMBNAIL_SIDE = 256

        /** The most read of one picked file (a 50 MP photo is about 25 MB). */
        const val MAX_READ_BYTES = 40L * 1024 * 1024
        const val DEFAULT_NAME = "photo.jpg"
        const val CAMERA_FOLDER = "chat-camera"
        const val CAMERA_FILE = "photo.jpg"

        /** Matches the provider in this module's manifest. */
        const val AUTHORITY_SUFFIX = ".chatfiles"
    }

    /** A JPEG has no transparency: a transparent screenshot goes on white instead of black. */
    private fun Bitmap.onWhite(): Bitmap {
        if (!hasAlpha()) return this
        return createBitmap(width, height).applyCanvas {
            drawColor(Color.WHITE)
            drawBitmap(this@onWhite, 0f, 0f, null)
        }
    }

    private fun Bitmap.thumbnail(): Bitmap {
        val longSide = maxOf(width, height)
        if (longSide <= THUMBNAIL_SIDE) return this
        val ratio = THUMBNAIL_SIDE.toFloat() / longSide
        return scale((width * ratio).roundToInt().coerceAtLeast(1), (height * ratio).roundToInt().coerceAtLeast(1))
    }
}

/** "IMG_2041.HEIC" goes as "IMG_2041.jpg": the name says what the bytes are. */
internal fun String.asJpegName(): String = substringBeforeLast('.').ifBlank { "photo" } + ".jpg"

private fun FileProblem.toAttachProblem(): AttachProblem = when (this) {
    FileProblem.TOO_LARGE -> AttachProblem.SIZE
    FileProblem.NOT_ALLOWED, FileProblem.WRONG_CONTENT -> AttachProblem.TYPE
    FileProblem.EMPTY, FileProblem.UNREADABLE, FileProblem.WRITE_FAILED, FileProblem.NO_SPACE, FileProblem.LOST -> AttachProblem.UNREADABLE
}
