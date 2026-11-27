package com.usesecuro.feature.settings.ui.twofactor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter

/**
 * [content] as a QR code, drawn module by module. Always black on white with a quiet zone, whatever
 * the theme, so every scanner reads it.
 */
@Composable
internal fun QrCode(content: String, contentDescription: String, modifier: Modifier = Modifier) {
    val matrix = remember(content) { encode(content) }
    Canvas(modifier.aspectRatio(1f).semantics { this.contentDescription = contentDescription }) {
        drawRect(Color.White)
        val cells = matrix.width + QUIET_ZONE * 2
        val cell = size.width / cells
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix[x, y]) {
                    // A hair wider than the cell, so neighbors meet without seams.
                    drawRect(Color.Black, Offset((x + QUIET_ZONE) * cell, (y + QUIET_ZONE) * cell), Size(cell + SEAM, cell + SEAM))
                }
            }
        }
    }
}

private fun encode(content: String): BitMatrix =
    QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))

/** The blank border scanners need, in modules (the QR standard asks for 4). */
private const val QUIET_ZONE = 4
private const val SEAM = 0.5f
