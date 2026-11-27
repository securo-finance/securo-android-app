package com.usesecuro.core.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.IOException

/** Tallest page bitmap rendered, in pixels (about 4 screens). */
const val MAX_PAGE_HEIGHT = 8192

/** Most pages a full-screen preview renders. */
const val MAX_PREVIEW_PAGES = 20

/**
 * Turns downloaded files into pictures for previews and thumbnails. Main-safe: decoding and
 * rendering run on a background dispatcher. Never throws for a broken file: it gives `null` or
 * no pages, and the caller says the preview failed.
 */
interface DocumentRenderer {
    /** An image file, about [maxSide] pixels on its longer side; `null` if it can't be decoded. */
    suspend fun image(bytes: ByteArray, maxSide: Int): Bitmap?

    /** Up to [maxPages] pages of a PDF, each [width] pixels wide (narrower when very tall), on white. */
    suspend fun pdfPages(bytes: ByteArray, width: Int, maxPages: Int = MAX_PREVIEW_PAGES): List<Bitmap>

    /** A file of [kind] as pages: a PDF's pages, an image as one page; nothing for other kinds. */
    suspend fun pages(bytes: ByteArray, kind: FileKind, width: Int, maxPages: Int = MAX_PREVIEW_PAGES): List<Bitmap> = when (kind) {
        FileKind.PDF -> pdfPages(bytes, width, maxPages)
        FileKind.JPG, FileKind.PNG, FileKind.GIF, FileKind.WEBP, FileKind.HEIC -> listOfNotNull(image(bytes, width))
        // Not a picture: the caller shows a "can't be shown" message and offers Download instead.
        FileKind.XML -> emptyList()
    }
}

/**
 * [DocumentRenderer] with Android's decoders: images through [BitmapFactory] with sampling (a huge
 * image is never decoded at full size), PDFs through [PdfRenderer], which needs a file: it goes
 * through a temporary one in [FileArea.PREVIEW] (`noBackupFilesDir`), deleted right after, or at
 * the next start after a crash (spec STORAGE-1: nothing kept, nothing backed up). A page's height
 * is capped at [MAX_PAGE_HEIGHT], so a hostile file can't ask for a huge bitmap.
 */
class AndroidDocumentRenderer(
    private val privateFiles: PrivateFiles,
    private val ioDispatcher: CoroutineDispatcher,
    private val defaultDispatcher: CoroutineDispatcher,
) : DocumentRenderer {

    override suspend fun image(bytes: ByteArray, maxSide: Int): Bitmap? = withContext(defaultDispatcher) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    override suspend fun pdfPages(bytes: ByteArray, width: Int, maxPages: Int): List<Bitmap> =
        privateFiles.withTempFile(FileArea.PREVIEW, "pdf") { file ->
            withContext(ioDispatcher) {
                try {
                    file.writeBytes(bytes)
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                        PdfRenderer(descriptor).use { renderer ->
                            (0 until minOf(renderer.pageCount, maxPages)).map { index -> renderer.renderPage(index, width) }
                        }
                    }
                } catch (_: IOException) {
                    emptyList()
                } catch (_: SecurityException) {
                    emptyList()
                } catch (_: IllegalStateException) {
                    emptyList()
                }
            }
        }

    private fun PdfRenderer.renderPage(index: Int, width: Int): Bitmap = openPage(index).use { page ->
        // A page's shape comes from the file: a very tall, thin one would ask for a huge bitmap.
        // Cap the height and narrow the page instead.
        val ratio = page.height.toFloat() / page.width.coerceAtLeast(1)
        val height = (width * ratio).toInt().coerceIn(1, MAX_PAGE_HEIGHT)
        val pageWidth = if (width * ratio > MAX_PAGE_HEIGHT) (MAX_PAGE_HEIGHT / ratio).toInt().coerceAtLeast(1) else width
        createBitmap(pageWidth, height).also { bitmap ->
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }
    }
}
