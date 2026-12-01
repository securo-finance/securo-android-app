package com.usesecuro.feature.notifications.repository

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.notifications.data.local.NotificationEntity
import com.usesecuro.feature.notifications.data.remote.NotificationDto
import com.usesecuro.feature.notifications.data.remote.NotificationPreferenceDto
import com.usesecuro.feature.notifications.repositoryapi.NotificationDetails
import com.usesecuro.feature.notifications.repositoryapi.NotificationKind
import com.usesecuro.feature.notifications.repositoryapi.NotificationPreference
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/** The facts of each kind become typed details; what can't be read is [NotificationDetails.Unknown]. */
class NotificationMappersTest {

    private val json = Json
    private val usd = CurrencyCode("USD")

    private fun details(kind: String, data: String) = json.decodeFromString(JsonObject.serializer(), data).toDetails(kind)

    private fun money(amount: String) = Money(BigDecimal(amount), usd)

    @Test
    fun budgetThresholdFromARealServer() {
        assertEquals(
            NotificationDetails.BudgetThreshold("Groceries", 80, money("90.00"), money("100.00")),
            details(
                "budget_threshold",
                """{"category_id":"7dee","name":"Groceries","month":"2026-11-01","threshold":80,"actual":"90.00","budget":"100.00","currency":"USD"}""",
            ),
        )
    }

    @Test
    fun everyKind() {
        assertEquals(
            NotificationDetails.ConnectionError("Nubank", rateLimited = true),
            details("connection_error", """{"name":"Nubank","connection_id":"c1","code":"rate_limited"}"""),
        )
        assertEquals(
            NotificationDetails.RecurringFailed("Rent", LocalDate(2026, 11, 1)),
            details("recurring_failed", """{"recurring_id":"r1","name":"Rent","date":"2026-11-01"}"""),
        )
        assertEquals(NotificationDetails.FlagsOverdue(3), details("flag_overdue", """{"count":3}"""))
        assertEquals(NotificationDetails.ReconciliationPending(2), details("reconciliation_pending", """{"count":2}"""))
        assertEquals(
            NotificationDetails.InvoiceOverdue("i1", "INV-7", money("120.50"), LocalDate(2026, 10, 15)),
            details("invoice_overdue", """{"invoice_id":"i1","name":"INV-7","date":"2026-10-15","amount":"120.5","currency":"USD"}"""),
        )
        assertEquals(
            NotificationDetails.GroupSettlement("g1", "Trip", "Ana", "Ana", "Bo", money("20.00")),
            details(
                "group_settlement",
                """{"settlement_id":"s1","group_id":"g1","group":"Trip","actor":"Ana","payer":"Ana","receiver":"Bo","amount":"20.00","currency":"USD"}""",
            ),
        )
        val backup = details("backup_failed", """{"failed_at":"2026-11-28T03:00:00+00:00"}""") as NotificationDetails.BackupFailed
        assertEquals(1_795_834_800_000L, backup.failedAtEpochMillis)
    }

    @Test
    fun oneSharedExpenseOrSeveralAtOnce() {
        assertEquals(
            NotificationDetails.GroupExpense(
                "g1", "Trip", "Ana",
                expense = NotificationDetails.SharedExpense("Dinner", money("34.50"), changed = true),
                count = null,
            ),
            details(
                "group_expense",
                """{"group_id":"g1","group":"Trip","actor":"Ana","transaction_id":"t1","name":"Dinner","share":"34.5","currency":"USD","changed":true}""",
            ),
        )
        assertEquals(
            NotificationDetails.GroupExpense("g1", "Trip", "Ana", expense = null, count = 4),
            details("group_expense", """{"group_id":"g1","group":"Trip","actor":"Ana","currency":"USD","count":4}"""),
        )
    }

    @Test
    fun whatCantBeReadIsShownWithoutItsWords() {
        // A kind newer than the app, a missing name, an invalid currency, a non-number amount.
        assertEquals(NotificationDetails.Unknown, details("subscription_renewal", """{"name":"x"}"""))
        assertEquals(NotificationDetails.Unknown, details("recurring_failed", """{"date":"2026-11-01"}"""))
        assertEquals(
            NotificationDetails.Unknown,
            details("budget_threshold", """{"name":"G","threshold":80,"actual":"1","budget":"2","currency":"usd"}"""),
        )
        assertEquals(
            NotificationDetails.Unknown,
            details("budget_threshold", """{"name":"G","threshold":80,"actual":"lots","budget":"2","currency":"USD"}"""),
        )
    }

    @Test
    fun timestampsAndReadState() {
        val entity = NotificationDto(
            id = "n1",
            kind = "flag_overdue",
            data = json.decodeFromString(JsonObject.serializer(), """{"count":1}"""),
            notifiedAt = "2026-11-29T19:23:02.195404Z",
            readAt = "2026-11-29T20:00:00Z",
            resolvedAt = null,
        ).toEntity()!!

        assertEquals(1_795_980_182_195L, entity.notifiedAtEpochMillis)
        val model = entity.toModel(json)
        assertTrue(model.isRead)
        assertEquals(false, model.isResolved)
        assertEquals(NotificationDetails.FlagsOverdue(1), model.details)
    }

    @Test
    fun anUnreadableTimestampSkipsTheNotification() {
        assertNull(NotificationDto(id = "n1", kind = "flag_overdue", notifiedAt = "yesterday").toEntity())
    }

    @Test
    fun preferencesOfferKnownKindsOnUnlessTurnedOff() {
        val dtos = listOf(
            NotificationPreferenceDto("budget_threshold", mapOf("in_app" to true)),
            NotificationPreferenceDto("backup_failed", mapOf("in_app" to false)),
            // A kind newer than the app isn't offered.
            NotificationPreferenceDto("subscription_renewal", mapOf("in_app" to true)),
            // No in_app entry: on, Securo's default inside the app.
            NotificationPreferenceDto("flag_overdue", emptyMap()),
        )

        assertEquals(
            listOf(
                NotificationPreference(NotificationKind.BUDGET_THRESHOLD, enabled = true),
                NotificationPreference(NotificationKind.BACKUP_FAILED, enabled = false),
                NotificationPreference(NotificationKind.FLAG_OVERDUE, enabled = true),
            ),
            dtos.toPreferences(),
        )
    }

    @Test
    fun corruptCachedFactsAreUnknown() {
        val entity = NotificationEntity("n1", "flag_overdue", "not json", 0, null, null)
        assertEquals(NotificationDetails.Unknown, entity.toModel(json).details)
    }

    private fun row(id: String, at: Long, read: Long? = null, resolved: Long? = null) =
        NotificationEntity(id, "flag_overdue", """{"count":1}""", at, read, resolved)

    @Test
    fun theFirstCheckAnnouncesNothingAndMarksWhatIsThere() {
        val (fresh, mark) = toAnnounce(listOf(row("a", 100), row("b", 300)), announcedUntil = null)

        assertTrue(fresh.isEmpty())
        assertEquals(300L, mark)
    }

    @Test
    fun laterChecksAnnounceOnlyWhatIsNewUnreadAndOpen() {
        val rows = listOf(row("old", 100), row("new2", 400), row("new1", 300), row("read", 350, read = 360), row("fixed", 380, resolved = 390))

        val (fresh, mark) = toAnnounce(rows, announcedUntil = 200)

        assertEquals(listOf("new1", "new2"), fresh.map { it.id })
        assertEquals(400L, mark)
    }

    @Test
    fun nothingNewKeepsTheMark() {
        assertEquals(emptyList<NotificationEntity>() to 500L, toAnnounce(listOf(row("a", 100)), announcedUntil = 500))
        assertEquals(emptyList<NotificationEntity>() to 500L, toAnnounce(emptyList(), announcedUntil = 500))
    }
}
