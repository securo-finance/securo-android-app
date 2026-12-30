package com.usesecuro.core.datastore

import androidx.datastore.core.DataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SingleSignOnDataSourceTest {

    private val attempt = SingleSignOnAttempt("https://securo.lan/", "verifier")

    @Test
    fun anAttemptSurvivesTheAppClosingAndAnswersOnce() = runTest {
        val file = InMemoryStore()
        EncryptedSingleSignOnDataSource(file).start(attempt)

        val reopened = EncryptedSingleSignOnDataSource(file)

        assertEquals(attempt, reopened.take())
        assertNull(reopened.take())
    }

    @Test
    fun theVerifierNeverReachesALog() {
        assertFalse("verifier" in attempt.toString().substringAfter("codeVerifier="))
    }

    private class InMemoryStore : DataStore<StoredSingleSignOn> {
        override val data = MutableStateFlow(StoredSingleSignOn())

        override suspend fun updateData(transform: suspend (t: StoredSingleSignOn) -> StoredSingleSignOn): StoredSingleSignOn =
            transform(data.value).also { data.value = it }
    }
}
