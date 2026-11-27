package com.usesecuro.feature.transactions.ui

import com.usesecuro.core.files.PickProblem
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.testing.files.FakeDocumentFiles
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository.Companion.account
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.groups.testing.FakeGroupsRepository
import com.usesecuro.feature.payees.testing.FakePayeesRepository
import com.usesecuro.feature.recurring.testing.FakeRecurringRepository
import com.usesecuro.feature.settings.testing.FakeSettingsRepository
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRefusal
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRules
import com.usesecuro.feature.transactions.repositoryapi.RefusedAttachment
import com.usesecuro.feature.transactions.testing.FakeAttachmentQueue
import com.usesecuro.feature.transactions.testing.FakeTransactionAttachmentsRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import com.usesecuro.feature.transactions.ui.attachments.AttachmentMessage
import com.usesecuro.feature.transactions.ui.editor.TransactionEditorViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Files picked before Securo has the transaction: drafts for a new one, queued on one not synced. */
@OptIn(ExperimentalCoroutinesApi::class)
class QueuedAttachmentsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeTransactionsRepository()
    private val accounts = FakeAccountsRepository().apply { accounts.value = listOf(account(id = "wallet", name = "Wallet")) }
    private val queue = FakeAttachmentQueue()
    private val attachments = FakeTransactionAttachmentsRepository()
    private val settings = FakeSettingsRepository()
    private val files = FakeDocumentFiles().apply {
        put("content://receipt", "receipt.pdf", "%PDF-1.7 receipt".toByteArray())
        put("content://photo", "photo.png", byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1))
        put("content://fake", "fake.pdf", "not a pdf".toByteArray())
    }

    private fun editor(id: String? = null) = TransactionEditorViewModel(
        id, "2026-09-12", "wallet", null, repository, accounts, FakeCategoriesRepository(), FakeRecurringRepository(),
        FakeAuthRepository(), FakePayeesRepository(), FakeGroupsRepository(), settings, Dispatchers.Main,
        queue, attachments, files,
    )

    @Test
    fun aNewTransactionKeepsPickedFilesAsDraftsAndQueuesThemOnSave() = runTest {
        val viewModel = editor()
        advanceUntilIdle()

        viewModel.queuedAttachments.add(listOf("content://receipt", "content://photo"))
        advanceUntilIdle()

        val state = viewModel.queuedAttachments.uiState.value
        assertTrue(state.isDraft)
        assertEquals(listOf("receipt.pdf", "photo.png"), state.files.map { it.filename })
        assertEquals(listOf("application/pdf", "image/png"), state.files.map { it.contentType })
        assertEquals(2, queue.drafts.size)

        viewModel.onFormChange(viewModel.uiState.value.form.copy(description = "Lunch", amount = "12"))
        viewModel.save()
        advanceUntilIdle()

        // Tied to the transaction the save made; nothing left to discard.
        assertEquals(listOf("receipt.pdf", "photo.png"), queue.queued.value.getValue("local-1").map { it.filename })
        assertTrue(queue.drafts.isEmpty())
        assertTrue(viewModel.queuedAttachments.uiState.value.files.isEmpty())
    }

    @Test
    fun saveWaitsForAFileStillBeingKept() = runTest {
        val viewModel = editor()
        advanceUntilIdle()
        val gate = CompletableDeferred<Unit>()
        queue.holdKeeps = gate
        viewModel.queuedAttachments.add(listOf("content://receipt"))
        advanceUntilIdle()

        viewModel.onFormChange(viewModel.uiState.value.form.copy(description = "Lunch", amount = "12"))
        viewModel.save()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isDone)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("receipt.pdf"), queue.queued.value.getValue("local-1").map { it.filename })
        assertTrue(viewModel.uiState.value.isDone)
    }

    @Test
    fun leavingTheFormWithoutSavingDiscardsItsDrafts() = runTest {
        val store = ViewModelStore()
        val viewModel = editor()
        ViewModelProvider(store, SingleFactory(viewModel))[TransactionEditorViewModel::class.java]
        advanceUntilIdle()
        viewModel.queuedAttachments.add(listOf("content://receipt"))
        advanceUntilIdle()
        val draft = viewModel.queuedAttachments.uiState.value.files.single()

        store.clear()

        assertEquals(listOf(draft.id), queue.discarded)
        assertTrue(queue.drafts.isEmpty())
        assertTrue(queue.queued.value.isEmpty())
    }

    @Test
    fun aRemovedDraftIsDiscardedAtOnce() = runTest {
        val viewModel = editor()
        advanceUntilIdle()
        viewModel.queuedAttachments.add(listOf("content://receipt"))
        advanceUntilIdle()
        val draft = viewModel.queuedAttachments.uiState.value.files.single()

        viewModel.queuedAttachments.remove(draft)

        assertTrue(viewModel.queuedAttachments.uiState.value.files.isEmpty())
        assertEquals(listOf(draft.id), queue.discarded)
    }

    @Test
    fun pickedFilesGetTheUploadChecks() = runTest {
        // The server allows one file of at most 1 MB; Preferences says 1 MB too.
        attachments.rules = AttachmentRules.Defaults.copy(maxPerTransaction = 2)
        settings.setAttachmentMaxSize(1)
        files.put("content://big", "big.pdf", "%PDF-".toByteArray() + ByteArray(1_100_000))
        val viewModel = editor()
        advanceUntilIdle()
        assertEquals(1_048_576L, viewModel.queuedAttachments.uiState.value.rules.maxFileSizeBytes)

        viewModel.queuedAttachments.add(listOf("content://fake"))
        advanceUntilIdle()
        assertEquals(AttachmentMessage.Rejected("fake.pdf", PickProblem.CONTENT), viewModel.queuedAttachments.uiState.value.message)

        viewModel.queuedAttachments.add(listOf("content://big"))
        advanceUntilIdle()
        assertEquals(AttachmentMessage.Rejected("big.pdf", PickProblem.SIZE), viewModel.queuedAttachments.uiState.value.message)

        // The count includes files already kept: the third of three is refused, and the picking stops.
        viewModel.queuedAttachments.add(listOf("content://receipt", "content://photo", "content://receipt"))
        advanceUntilIdle()
        val state = viewModel.queuedAttachments.uiState.value
        assertEquals(2, state.count)
        assertFalse(state.canAdd)
        assertEquals(AttachmentMessage.Rejected("receipt.pdf", PickProblem.COUNT), state.message)
        assertEquals(2, queue.drafts.size)
    }

    @Test
    fun aFullDeviceIsSaid() = runTest {
        queue.notKept = true
        val viewModel = editor()
        advanceUntilIdle()

        viewModel.queuedAttachments.add(listOf("content://receipt"))
        advanceUntilIdle()

        assertEquals(AttachmentMessage.SaveFailed(FileProblem.NO_SPACE), viewModel.queuedAttachments.uiState.value.message)
        assertTrue(viewModel.queuedAttachments.uiState.value.files.isEmpty())
    }

    @Test
    fun aTransactionNotSyncedYetQueuesFilesDirectlyAndShowsRefusalsOnce() = runTest {
        repository.transactions.value = listOf(transaction(id = "local-9", accountId = "wallet", syncState = SyncState.PENDING_CREATE))
        queue.refusals["local-9"] = listOf(RefusedAttachment("old.pdf", AttachmentRefusal.REFUSED, "File too large"))
        val viewModel = editor(id = "local-9")
        advanceUntilIdle()

        viewModel.queuedAttachments.add(listOf("content://receipt"))
        advanceUntilIdle()

        val state = viewModel.queuedAttachments.uiState.value
        assertFalse(state.isDraft)
        assertEquals(listOf("receipt.pdf"), queue.queued.value.getValue("local-9").map { it.filename })
        assertEquals(listOf("receipt.pdf"), state.files.map { it.filename })
        assertEquals("File too large", state.refusals.single().detail)
        assertTrue(queue.refusals.isEmpty())

        viewModel.queuedAttachments.remove(state.files.single())
        advanceUntilIdle()
        assertTrue(queue.queued.value.getValue("local-9").isEmpty())
        // Not a draft: removing it is no discard.
        assertTrue(queue.discarded.isEmpty())
    }

    private class SingleFactory(private val viewModel: ViewModel) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = viewModel as T
    }
}
