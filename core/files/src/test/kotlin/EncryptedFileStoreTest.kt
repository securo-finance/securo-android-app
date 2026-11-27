package com.usesecuro.core.files

import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.streamingaead.PredefinedStreamingAeadParameters
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.GeneralSecurityException
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EncryptedFileStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val key: StreamingAead by lazy {
        StreamingAeadConfig.register()
        KeysetHandle.newBuilder().addEntry(KeysetHandle.generateEntryFromParameters(PredefinedStreamingAeadParameters.AES256_GCM_HKDF_4KB).withRandomId().makePrimary()).build().getPrimitive(RegistryConfiguration.get(), StreamingAead::class.java)
    }

    private fun store(keys: StreamingAeadSource = StreamingAeadSource { key }) = EncryptedFileStore({ temp.root }, keys, Dispatchers.IO)

    private val folder = EncryptedFileStore.workspaceFolder(null)

    /** Several segments, so streaming is exercised. */
    private val content = Random(1).nextBytes(20_000)

    @Test
    fun aFileComesBackAsItWasAndIsEncryptedOnDisk() = runTest {
        val store = store()
        val id = store.newId()

        assertEquals(FileResult.Ok(content.size.toLong()), store.put(folder, id, ByteArrayInputStream(content), limit = 50_000))

        assertArrayEquals(content, store.readBytes(folder, id, limit = 50_000).getOrNull())
        val onDisk = File(temp.root, "$folder/$id.bin").readBytes()
        assertFalse(onDisk.toList().windowed(16).contains(content.take(16)))
        assertEquals(setOf(id), store.ids(folder))
    }

    @Test
    fun aKeystoreFailureFailsTheWriteAndKeepsTheFileForLater() = runTest {
        var keystoreDown = false
        val store = store(StreamingAeadSource { if (keystoreDown) throw ProviderException("Keystore busy") else key })
        val id = store.newId()
        store.put(folder, id, ByteArrayInputStream(content), limit = 50_000)
        keystoreDown = true

        assertEquals(FileResult.Failed(FileProblem.WRITE_FAILED), store.put(folder, store.newId(), ByteArrayInputStream(content), limit = 50_000))
        assertEquals(FileResult.Failed(FileProblem.UNREADABLE), store.readBytes(folder, id, limit = 50_000))

        keystoreDown = false
        assertArrayEquals(content, store.readBytes(folder, id, limit = 50_000).getOrNull())
    }

    @Test
    fun onlyAKeyThatIsGoneStartsTheKeysetOver() {
        assertTrue(isKeyGone(GeneralSecurityException("wrapped", AEADBadTagException())))
        assertTrue(isKeyGone(UnrecoverableKeyException()))
        assertFalse(isKeyGone(ProviderException("Keystore busy")))
        assertFalse(isKeyGone(IOException("disk")))
    }

    @Test
    fun aChangedByteMakesTheFileLost() = runTest {
        val store = store()
        val id = store.newId()
        store.put(folder, id, ByteArrayInputStream(content), limit = 50_000)
        val file = File(temp.root, "$folder/$id.bin")
        val bytes = file.readBytes()
        bytes[bytes.size / 2] = (bytes[bytes.size / 2].toInt() xor 1).toByte()
        file.writeBytes(bytes)

        assertEquals(FileProblem.LOST, store.readBytes(folder, id, limit = 50_000).problemOrNull)
    }

    @Test
    fun aFileCopiedToAnotherIdDoesNotOpen() = runTest {
        val store = store()
        val id = store.newId()
        val other = store.newId()
        store.put(folder, id, ByteArrayInputStream(content), limit = 50_000)
        File(temp.root, "$folder/$id.bin").copyTo(File(temp.root, "$folder/$other.bin"))

        // The id is the associated data: the copy fails to decrypt.
        assertEquals(FileProblem.LOST, store.readBytes(folder, other, limit = 50_000).problemOrNull)
        assertEquals(FileProblem.LOST, store.readBytes(folder, store.newId(), limit = 50_000).problemOrNull)
    }

    @Test
    fun aLostKeyMakesFilesLostNotACrash() = runTest {
        val id = store().newId()
        store().put(folder, id, ByteArrayInputStream(content), limit = 50_000)

        // A new key (the Keystore dropped the old one) can't open what the old one wrote.
        StreamingAeadConfig.register()
        val newKey = KeysetHandle.newBuilder().addEntry(KeysetHandle.generateEntryFromParameters(PredefinedStreamingAeadParameters.AES256_GCM_HKDF_4KB).withRandomId().makePrimary()).build().getPrimitive(RegistryConfiguration.get(), StreamingAead::class.java)
        assertEquals(FileProblem.LOST, store { newKey }.readBytes(folder, id, limit = 50_000).problemOrNull)
        // No key right now (the source throws only when it may come back): a typed problem, file kept.
        val broken = store { throw GeneralSecurityException("Keystore") }
        assertEquals(FileProblem.UNREADABLE, broken.readBytes(folder, id, limit = 50_000).problemOrNull)
        assertEquals(FileProblem.WRITE_FAILED, broken.put(folder, broken.newId(), ByteArrayInputStream(content), limit = 50_000).problemOrNull)
    }

    @Test
    fun overTheLimitNothingIsKept() = runTest {
        val store = store()
        val id = store.newId()

        assertEquals(FileProblem.TOO_LARGE, store.put(folder, id, ByteArrayInputStream(content), limit = 1_000).problemOrNull)
        assertEquals(FileProblem.EMPTY, store.put(folder, id, ByteArrayInputStream(ByteArray(0)), limit = 1_000).problemOrNull)

        assertTrue(File(temp.root, folder).listFiles().orEmpty().isEmpty())
        store.put(folder, id, ByteArrayInputStream(content), limit = 50_000)
        assertEquals(FileProblem.TOO_LARGE, store.readBytes(folder, id, limit = 1_000).problemOrNull)
    }

    @Test
    fun aSourceThatFailsIsUnreadable() = runTest {
        val store = store()
        val failing = object : InputStream() {
            override fun read(): Int = throw IOException("provider")
        }

        assertEquals(FileProblem.UNREADABLE, store.put(folder, store.newId(), failing, limit = 1_000).problemOrNull)
        assertTrue(File(temp.root, folder).listFiles().orEmpty().isEmpty())
    }

    @Test
    fun cancellingAWriteLeavesNoFile() = runTest {
        val store = store()
        val id = store.newId()
        val started = CompletableDeferred<Unit>()
        // Endless: the copy only ends when cancelled.
        val endless = object : InputStream() {
            override fun read(): Int = 1

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                started.complete(Unit)
                b.fill(1, off, off + len)
                return len
            }
        }

        val write = async(Dispatchers.IO) { store.put(folder, id, endless, limit = Long.MAX_VALUE) }
        started.await()
        write.cancel()
        val outcome = runCatching { write.await() }

        assertTrue(outcome.exceptionOrNull() is CancellationException)
        assertTrue(File(temp.root, folder).listFiles().orEmpty().isEmpty())
    }

    @Test
    fun draftsAndPartialCopiesFromAnEarlierRunAreSwept() = runTest {
        val earlier = store()
        val draft = earlier.newId()
        val queued = earlier.newId()
        earlier.put(EncryptedFileStore.DRAFTS, draft, ByteArrayInputStream(content), limit = 50_000)
        earlier.put(folder, queued, ByteArrayInputStream(content), limit = 50_000)
        File(temp.root, "$folder/${earlier.newId()}.bin.part").writeText("half")

        val now = store()
        val current = now.newId()
        now.put(EncryptedFileStore.DRAFTS, current, ByteArrayInputStream(content), limit = 50_000)
        now.sweep()

        assertEquals(setOf(current), now.ids(EncryptedFileStore.DRAFTS))
        assertEquals(setOf(queued), now.ids(folder))
        assertEquals(1, File(temp.root, folder).listFiles()!!.size)
    }

    @Test
    fun aDraftMovesToItsWorkspaceAndStillOpens() = runTest {
        val store = store()
        val id = store.newId()
        store.put(EncryptedFileStore.DRAFTS, id, ByteArrayInputStream(content), limit = 50_000)

        assertTrue(store.move(id, EncryptedFileStore.DRAFTS, folder))

        assertArrayEquals(content, store.readBytes(folder, id, limit = 50_000).getOrNull())
        assertFalse(store.move(id, EncryptedFileStore.DRAFTS, folder))
        store.deleteFolder(folder)
        assertFalse(store.exists(folder, id))
    }

    @Test
    fun workspaceFoldersNeverCarryAPath() {
        assertEquals("workspace", EncryptedFileStore.workspaceFolder(null))
        assertEquals("workspace-family-1", EncryptedFileStore.workspaceFolder("family-1"))
        val odd = EncryptedFileStore.workspaceFolder("../../x")
        assertFalse('/' in odd || '.' in odd)
        assertNotEquals(odd, EncryptedFileStore.workspaceFolder("../../y"))
    }
}
