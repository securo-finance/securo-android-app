package com.usesecuro.feature.settings.data.remote

import com.usesecuro.feature.settings.repositoryapi.BackupContent
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupDtosTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun readsTheScheduleAndSendsOnlyWhatMayChange() {
        val schedule = json.decodeFromString(
            BackupConfigDto.serializer(),
            """{"scheduled_enabled":true,"storage_shared":true,"schedule":"weekly","content":"data","retention_count":5,"retention_days":null,
               "last_run_at":"2026-11-29T03:00:00Z","last_failure_at":null,"next_run_at":"2026-12-06T03:00:00+00:00"}""",
        ).toModel()

        assertTrue(schedule.enabled && schedule.weekly)
        assertEquals(BackupContent.DATA, schedule.content)
        assertNull(schedule.maxAgeDays)
        assertEquals(1_795_921_200_000L, schedule.lastRunEpochMillis)

        val update = json.encodeToString(BackupConfigUpdateDto.serializer(), schedule.copy(enabled = false).toUpdate())
        assertEquals("""{"scheduled_enabled":false,"schedule":"weekly","content":"data","retention_count":5,"retention_days":null}""", update)
    }

    @Test
    fun readsAStoredBackupAndAnInvalidPreview() {
        val backup = json.decodeFromString(
            BackupItemDto.serializer(),
            """{"id":"x","filename":"b.zip","size_bytes":2048,"created_at":"2026-11-30T10:00:00Z","workspace_id":null,"workspace_name":"Home","content":"configuration","entity_counts":{"rules":4}}""",
        ).toModel()
        assertEquals(BackupContent.CONFIGURATION, backup.content)
        assertEquals(mapOf("rules" to 4), backup.counts)

        val preview = json.decodeFromString(BackupPreviewDto.serializer(), """{"valid":false,"warnings":["Not a Securo backup"]}""").toModel()
        assertFalse(preview.valid)
        assertEquals(listOf("Not a Securo backup"), preview.warnings)
    }
}
