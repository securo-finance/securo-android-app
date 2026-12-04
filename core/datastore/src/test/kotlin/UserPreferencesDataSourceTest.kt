package com.usesecuro.core.datastore

import androidx.datastore.core.DataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import com.usesecuro.core.model.BudgetAlertsSent
import com.usesecuro.core.model.KEEP_FOREVER
import com.usesecuro.core.model.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The user preferences survive being written as JSON and read back. */
class UserPreferencesDataSourceTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun aFileWithTheRemovedAvailableBalanceChoiceStillLoads() = runTest {
        val store = JsonDataStore(initial = """{"theme":"DARK","hideAmounts":true,"availableBalanceAccountIds":["a","b"]}""")

        val read = EncryptedUserPreferencesDataSource(store).preferences.first()

        assertTrue(read.hideAmounts)
    }

    @Test
    fun retentionAndBudgetAlertsRoundTrip() = runTest {
        val preferences = EncryptedUserPreferencesDataSource(JsonDataStore())

        preferences.update {
            it.copy(cacheRetentionMonths = KEEP_FOREVER, budgetNotifications = true, budgetAlertsSent = BudgetAlertsSent("2026-10-01", setOf("food:OVER")))
        }

        val read = preferences.preferences.first()
        assertEquals(KEEP_FOREVER, read.cacheRetentionMonths)
        assertTrue(read.budgetNotifications)
        assertEquals(BudgetAlertsSent("2026-10-01", setOf("food:OVER")), read.budgetAlertsSent)
        assertNull(PreferencesCacheRetention(preferences).keepMonths())
    }

    @Test
    fun screenCaptureIsBlockedUntilTheUserAllowsIt() = runTest {
        val unset = EncryptedUserPreferencesDataSource(JsonDataStore()).preferences.first()
        val allowed = EncryptedUserPreferencesDataSource(JsonDataStore("""{"allowScreenshots":true}""")).preferences.first()

        assertFalse(unset.allowScreenshots)
        assertFalse(UserPreferences().allowScreenshots)
        assertTrue(allowed.allowScreenshots)
    }

    @Test
    fun retentionDefaultsToTwoYearsAndRefusesOtherValues() = runTest {
        val unset = EncryptedUserPreferencesDataSource(JsonDataStore()).preferences.first()
        val edited = EncryptedUserPreferencesDataSource(JsonDataStore("""{"cacheRetentionMonths":7}""")).preferences.first()

        assertEquals(24, unset.cacheRetentionMonths)
        assertFalse(unset.budgetNotifications)
        assertEquals(24, edited.cacheRetentionMonths)
        assertEquals(24, PreferencesCacheRetention(EncryptedUserPreferencesDataSource(JsonDataStore())).keepMonths())
    }

    /** A DataStore over one JSON string, as the encrypted file holds it once decrypted. */
    private inner class JsonDataStore(initial: String = "{}") : DataStore<StoredUserPreferences> {
        val file = MutableStateFlow(initial)

        override val data: Flow<StoredUserPreferences> = file.map { json.decodeFromString(StoredUserPreferences.serializer(), it) }

        override suspend fun updateData(transform: suspend (t: StoredUserPreferences) -> StoredUserPreferences): StoredUserPreferences {
            val updated = transform(data.first())
            file.value = json.encodeToString(StoredUserPreferences.serializer(), updated)
            return updated
        }
    }
}
