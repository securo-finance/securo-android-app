package com.usesecuro.core.testing.files

import android.graphics.Bitmap
import com.usesecuro.core.files.DocumentRenderer

/**
 * Renders nothing (JVM tests can't make bitmaps) and records what it was asked: [images] and
 * [pdfs] hold the bytes of each call, in order.
 */
class FakeDocumentRenderer : DocumentRenderer {
    val images = mutableListOf<ByteArray>()
    val pdfs = mutableListOf<ByteArray>()

    override suspend fun image(bytes: ByteArray, maxSide: Int): Bitmap? {
        images += bytes
        return null
    }

    override suspend fun pdfPages(bytes: ByteArray, width: Int, maxPages: Int): List<Bitmap> {
        pdfs += bytes
        return emptyList()
    }
}
