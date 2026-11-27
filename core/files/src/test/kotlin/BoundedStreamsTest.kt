package com.usesecuro.core.files

import com.usesecuro.core.common.unit.COPY_BUFFER_BYTES
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoundedStreamsTest {

    private fun bytes(size: Int) = ByteArray(size) { it.toByte() }

    @Test
    fun readsAFileUnderOrAtTheLimit() {
        assertArrayEquals(bytes(99), readAtMost(ByteArrayInputStream(bytes(99)), limit = 100))
        assertArrayEquals(bytes(100), readAtMost(ByteArrayInputStream(bytes(100)), limit = 100))
        // Larger than one copy buffer.
        assertArrayEquals(bytes(200_000), readAtMost(ByteArrayInputStream(bytes(200_000)), limit = 200_000))
    }

    @Test
    fun refusesAFileOverTheLimit() {
        assertNull(readAtMost(ByteArrayInputStream(bytes(101)), limit = 100))
        assertNull(readAtMost(ByteArrayInputStream(bytes(1)), limit = 0))
    }

    @Test
    fun readsAnEmptyFile() {
        assertEquals(0, readAtMost(ByteArrayInputStream(ByteArray(0)), limit = 100)?.size)
    }

    @Test
    fun stopsAnEndlessStreamOneBytePastTheLimit() {
        var served = 0L
        val endless = object : InputStream() {
            override fun read(): Int = 0.also { served++ }

            override fun read(b: ByteArray, off: Int, len: Int): Int = len.also { served += it }
        }
        assertNull(readAtMost(endless, limit = 100_000))
        assertEquals(100_001L, served)
    }

    @Test
    fun copiesWithProgressAndStopsPastTheLimit() = runTest {
        val out = ByteArrayOutputStream()
        val progress = mutableListOf<Long>()
        assertEquals(10L, copyAtMost(ByteArrayInputStream(bytes(10)), out, limit = 10) { progress += it })
        assertArrayEquals(bytes(10), out.toByteArray())
        assertEquals(listOf(10L), progress)

        val tooLarge = runCatching { copyAtMost(ByteArrayInputStream(bytes(11)), ByteArrayOutputStream(), limit = 10) }.exceptionOrNull()
        assertTrue(tooLarge is FileTooLargeException)
    }

    @Test
    fun copyStopsWhenCancelled() = runTest {
        var copied = 0L
        val job = launch {
            copyAtMost(ByteArrayInputStream(bytes(200_000)), ByteArrayOutputStream(), limit = 200_000) {
                copied = it
                cancel()
            }
        }
        job.join()
        assertTrue(job.isCancelled)
        // Only the first chunk went through.
        assertEquals(COPY_BUFFER_BYTES.toLong(), copied)
    }

    @Test
    fun recognisesAFullDisk() {
        assertTrue(isNoSpace(IOException("write failed: ENOSPC (No space left on device)")))
        assertTrue(isNoSpace(IOException("wrapped", IOException("No space left on device"))))
        assertFalse(isNoSpace(IOException("Broken pipe")))
    }
}
