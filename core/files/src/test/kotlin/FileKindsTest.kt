package com.usesecuro.core.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileKindsTest {

    private val pdf = "%PDF-1.7 rest".toByteArray()
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0)
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0)
    private val heic = byteArrayOf(0, 0, 0, 0x18) + "ftypheic".toByteArray()
    private val webp = "RIFF".toByteArray() + byteArrayOf(0, 0, 0, 0) + "WEBPVP8 ".toByteArray()

    @Test
    fun filesAreRecognisedByTheirContent() {
        assertEquals(FileKind.PDF, sniffKind(pdf))
        assertEquals(FileKind.PNG, sniffKind(png))
        assertEquals(FileKind.JPG, sniffKind(jpeg))
        assertEquals(FileKind.HEIC, sniffKind(heic))
        assertEquals(FileKind.WEBP, sniffKind(webp))
        assertEquals(FileKind.GIF, sniffKind("GIF89a....".toByteArray()))
        assertEquals(FileKind.XML, sniffKind("""<?xml version="1.0"?><invoice/>""".toByteArray()))
        assertEquals(
            FileKind.XML,
            sniffKind(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "<?xml ?>".toByteArray()),
        )
        assertNull(sniffKind("hello".toByteArray()))
        assertNull(sniffKind(ByteArray(0)))
    }

    @Test
    fun extensionsNameKindsAndTypes() {
        assertEquals("pdf", extensionOf("Receipt.PDF"))
        assertEquals("", extensionOf("README"))
        assertEquals(FileKind.JPG, kindOf("jpeg"))
        assertEquals(FileKind.HEIC, kindOf("HEIF"))
        assertNull(kindOf("csv"))
        assertEquals(FileKind.XML, kindOf("xml"))
        assertEquals("application/pdf", mimeTypeFor("pdf"))
        assertEquals("image/jpeg", mimeTypeFor("jpeg"))
        assertEquals("application/xml", mimeTypeFor("xml"))
        assertEquals(GENERIC_MIME_TYPE, mimeTypeFor("csv"))
    }

    @Test
    fun sizesForTheUser() {
        assertEquals("512 B", formatFileSize(512))
        assertEquals("830 KB", formatFileSize(830L * 1024))
        assertEquals("2.5 MB", formatFileSize(5L * 1024 * 1024 / 2))
    }

    @Test
    fun textIsToldFromBinary() {
        assertTrue(looksLikeText("date,amount\r\n2026-10-01,12.50\n".toByteArray()))
        assertTrue(looksLikeText("Café;Crème\tÄ".toByteArray(Charsets.UTF_8)))
        assertTrue(looksLikeText("Café".toByteArray(Charsets.ISO_8859_1)))
        assertFalse(looksLikeText(pdf + byteArrayOf(0, 1, 2)))
        assertFalse(looksLikeText(png))
        assertFalse(looksLikeText("a,b".toByteArray(Charsets.UTF_16LE)))
        assertFalse(looksLikeText(ByteArray(0)))
    }

    @Test
    fun namesLoseTheirFolders() {
        assertEquals("x.pdf", safeFileName("../../x.pdf", "file"))
        assertEquals("x.pdf", safeFileName("..\\..\\x.pdf", "file"))
        assertEquals("passwd", safeFileName("/etc/passwd", "file"))
        assertEquals("file", safeFileName("..", "file"))
        assertEquals("file", safeFileName("../", "file"))
    }

    @Test
    fun namesLoseControlAndReservedCharacters() {
        assertEquals("receipt.pdf", safeFileName("rec\u0000ei\npt.pdf", "file"))
        assertEquals("ab.pdf", safeFileName("a:*?\"<>|b.pdf", "file"))
        assertEquals("my receipt.pdf", safeFileName("  my \t  receipt.pdf. ", "file"))
        assertEquals("hidden", safeFileName(".hidden", "file"))
        assertEquals("file", safeFileName("   ", "file"))
        assertEquals("file", safeFileName(null, "file"))
    }

    @Test
    fun longNamesKeepTheirExtension() {
        val name = safeFileName("a".repeat(300) + ".pdf", "file")
        assertEquals(MAX_FILE_NAME_LENGTH, name.length)
        assertTrue(name.endsWith(".pdf"))
        // A cut never splits an emoji (a surrogate pair) in half.
        val emoji = safeFileName("a" + "😀".repeat(100), "file", maxLength = 10)
        assertFalse(emoji.last().isHighSurrogate())
        assertTrue(emoji.length <= 10)
    }
}
