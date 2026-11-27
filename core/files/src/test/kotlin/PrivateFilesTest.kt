package com.usesecuro.core.files

import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PrivateFilesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun TestScope.files() = PrivateFiles(root = { temp.root }, ioDispatcher = StandardTestDispatcher(testScheduler), scope = this)

    @Test
    fun newFilesHaveRandomNamesInTheirArea() = runTest {
        val files = files()
        val first = files.newFile(FileArea.PREVIEW, "PDF")
        val second = files.newFile(FileArea.PREVIEW, "../../evil")
        assertEquals(File(temp.root, "preview"), first.parentFile)
        assertTrue(first.name.endsWith(".pdf"))
        // An extension that isn't a plain one is dropped, never used in the path.
        assertFalse('.' in second.name)
        assertNotEquals(first.name, second.name)
    }

    @Test
    fun tempFilesAreDeletedAfterwardsEvenOnFailure() = runTest {
        val files = files()
        var used: File? = null
        files.withTempFile(FileArea.PREVIEW, "pdf") { file ->
            file.writeText("page")
            used = file
        }
        assertFalse(checkNotNull(used).exists())

        val failure = runCatching {
            files.withTempFile(FileArea.IMPORT) { file ->
                file.writeText("csv")
                used = file
                throw IOException("boom")
            }
        }
        assertTrue(failure.exceptionOrNull() is IOException)
        assertFalse(checkNotNull(used).exists())
    }

    @Test
    fun sweepRemovesLeftoversButNotFilesInUse() = runTest {
        val leftover = File(temp.newFolder("preview"), "old").apply { writeText("x") }
        val partial = File(temp.newFolder("import"), "copy.part").apply { writeText("x") }
        val files = files()
        val inUse = files.newFile(FileArea.PREVIEW).apply { writeText("x") }

        files.sweep()

        assertFalse(leftover.exists())
        assertFalse(partial.exists())
        assertTrue(inUse.exists())
    }

    @Test
    fun clearEmptiesEveryArea() = runTest {
        val preview = File(temp.newFolder("preview"), "a").apply { writeText("x") }
        val import = File(temp.newFolder("import"), "b").apply { writeText("x") }

        files().clear()

        assertFalse(preview.exists())
        assertFalse(import.exists())
    }
}
