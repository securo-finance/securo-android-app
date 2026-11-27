package com.usesecuro.core.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PickedFilesTest {

    private val pdf = "%PDF-1.7 rest".toByteArray()
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0)
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0)
    private val rules = PickRules(listOf("jpg", "jpeg", "png", "webp", "gif", "heic", "pdf"), maxFileSizeBytes = 1_000, maxCount = 10)

    @Test
    fun checksFollowTheServersRules() {
        assertNull(checkPicked("receipt.pdf", pdf, rules, attached = 0))
        assertNull(checkPicked("photo.JPEG", jpeg, rules, attached = 0))
        assertEquals(PickProblem.TYPE, checkPicked("notes.txt", "hi".toByteArray(), rules, attached = 0))
        // A renamed file is caught by its content, not its name.
        assertEquals(PickProblem.CONTENT, checkPicked("receipt.pdf", png, rules, attached = 0))
        assertEquals(PickProblem.SIZE, checkPicked("big.pdf", pdf, rules.copy(maxFileSizeBytes = 4), attached = 0))
        assertEquals(PickProblem.COUNT, checkPicked("one.pdf", pdf, rules, attached = 10))
        assertEquals(PickProblem.UNREADABLE, checkPicked("gone.pdf", null, rules, attached = 0))
        assertEquals(PickProblem.EMPTY, checkPicked("blank.pdf", ByteArray(0), rules, attached = 0))
        // A type the server allows but the app can't recognise is left to the server.
        assertNull(checkPicked("data.csv", "a,b".toByteArray(), rules.copy(extensions = rules.extensions + "csv"), attached = 0))
    }

    @Test
    fun theNameAloneDecidesCountAndType() {
        assertEquals(PickProblem.COUNT, checkPickedName("one.pdf", rules, attached = 10))
        assertEquals(PickProblem.TYPE, checkPickedName("setup.exe", rules, attached = 0))
        assertNull(checkPickedName("receipt.pdf", rules, attached = 0))
    }

    @Test
    fun fileProblemsBecomePickProblems() {
        assertEquals(PickProblem.SIZE, FileProblem.TOO_LARGE.toPickProblem())
        assertEquals(PickProblem.EMPTY, FileProblem.EMPTY.toPickProblem())
        assertEquals(PickProblem.UNREADABLE, FileProblem.UNREADABLE.toPickProblem())
    }
}
