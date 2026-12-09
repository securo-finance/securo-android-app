package com.usesecuro.core.datastore

import com.usesecuro.core.model.ATTACHMENT_SIZE_CHOICES_MB
import com.usesecuro.core.model.DEFAULT_ATTACHMENT_SIZE_MB
import com.usesecuro.core.model.BudgetAlertsSent
import com.usesecuro.core.model.DEFAULT_RETENTION_MONTHS
import com.usesecuro.core.model.RETENTION_CHOICES_MONTHS
import androidx.datastore.core.DataStore
import com.usesecuro.core.model.SavedReportCollection
import com.usesecuro.core.model.SavedReportSelection
import com.usesecuro.core.model.ThemeMode
import com.usesecuro.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import javax.inject.Inject
import javax.inject.Singleton

interface UserPreferencesDataSource {
    val preferences: Flow<UserPreferences>

    suspend fun update(transform: (UserPreferences) -> UserPreferences)
}

@Serializable
internal data class StoredUserPreferences(
    val theme: String = ThemeMode.SYSTEM.name,
    val dynamicColor: Boolean = false,
    val hideAmounts: Boolean = false,
    val allowScreenshots: Boolean = false,
    val attachmentsEnabled: Boolean = true,
    val attachmentMaxSizeMb: Int = DEFAULT_ATTACHMENT_SIZE_MB,
    val showTickerLogos: Boolean = true,
    val maskServer: Boolean = false,
    val workspaceAccent: Boolean = true,
    val lockFeeCategory: Boolean = true,
    val fingerprintOfferSkips: Int = 0,
    val lastAccent: String? = null,
    val reportSelection: StoredReportSelection = StoredReportSelection(),
    val cacheRetentionMonths: Int = DEFAULT_RETENTION_MONTHS,
    val budgetNotifications: Boolean = false,
    val budgetAlertsMonth: String? = null,
    val budgetAlertKeys: List<String> = emptyList(),
    val swipeHintShown: Boolean = false,
    val appliedAgentProposals: List<String> = emptyList(),
    val hiddenHomeCards: List<String> = emptyList(),
)

@Serializable
internal data class StoredReportSelection(
    val presets: Map<String, String> = emptyMap(),
    val intervals: Map<String, String> = emptyMap(),
    val customFrom: String? = null,
    val customTo: String? = null,
    val includeEstimate: Boolean = false,
    val accountIds: List<String> = emptyList(),
    val collection: StoredReportCollection? = null,
)

@Serializable
internal data class StoredReportCollection(
    val id: String,
    val name: String,
    val color: String,
    val accountIds: List<String> = emptyList(),
    val walletIds: List<String> = emptyList(),
)

/** Stored encrypted like the server config, outside of backups. */
@Singleton
internal class EncryptedUserPreferencesDataSource @Inject constructor(
    private val dataStore: DataStore<StoredUserPreferences>,
) : UserPreferencesDataSource {
    override val preferences: Flow<UserPreferences> = dataStore.data.map { it.toModel() }

    override suspend fun update(transform: (UserPreferences) -> UserPreferences) {
        dataStore.updateData { stored -> transform(stored.toModel()).toStored() }
    }

    private fun StoredUserPreferences.toModel() = UserPreferences(
        theme = ThemeMode.entries.firstOrNull { it.name == theme } ?: ThemeMode.SYSTEM,
        dynamicColor = dynamicColor,
        hideAmounts = hideAmounts,
        allowScreenshots = allowScreenshots,
        attachmentsEnabled = attachmentsEnabled,
        // Only the sizes offered; anything else (an older or edited value) is the default.
        attachmentMaxSizeMb = attachmentMaxSizeMb.takeIf { it in ATTACHMENT_SIZE_CHOICES_MB }
            ?: DEFAULT_ATTACHMENT_SIZE_MB,
        showTickerLogos = showTickerLogos,
        maskServer = maskServer,
        workspaceAccent = workspaceAccent,
        lockFeeCategory = lockFeeCategory,
        fingerprintOfferSkips = fingerprintOfferSkips.coerceAtLeast(0),
        lastAccent = lastAccent,
        reportSelection = reportSelection.let {
            SavedReportSelection(
                it.presets,
                it.intervals,
                it.customFrom,
                it.customTo,
                it.includeEstimate,
                it.accountIds,
                it.collection?.let { c ->
                    SavedReportCollection(
                        c.id,
                        c.name,
                        c.color,
                        c.accountIds,
                        c.walletIds
                    )
                },
            )
        },
        // Only the choices offered; anything else is the default.
        cacheRetentionMonths = cacheRetentionMonths.takeIf { it in RETENTION_CHOICES_MONTHS }
            ?: DEFAULT_RETENTION_MONTHS,
        budgetNotifications = budgetNotifications,
        budgetAlertsSent = BudgetAlertsSent(budgetAlertsMonth, budgetAlertKeys.toSet()),
        swipeHintShown = swipeHintShown,
        appliedAgentProposals = appliedAgentProposals,
        hiddenHomeCards = hiddenHomeCards.toSet(),
    )

    private fun UserPreferences.toStored() = StoredUserPreferences(
        theme = theme.name,
        dynamicColor = dynamicColor,
        hideAmounts = hideAmounts,
        allowScreenshots = allowScreenshots,
        attachmentsEnabled = attachmentsEnabled,
        attachmentMaxSizeMb = attachmentMaxSizeMb,
        showTickerLogos = showTickerLogos,
        maskServer = maskServer,
        workspaceAccent = workspaceAccent,
        lockFeeCategory = lockFeeCategory,
        fingerprintOfferSkips = fingerprintOfferSkips,
        lastAccent = lastAccent,
        reportSelection = reportSelection.let {
            StoredReportSelection(
                it.presets,
                it.intervals,
                it.customFrom,
                it.customTo,
                it.includeEstimate,
                it.accountIds,
                it.collection?.let { c ->
                    StoredReportCollection(
                        c.id,
                        c.name,
                        c.color,
                        c.accountIds,
                        c.walletIds
                    )
                },
            )
        },
        cacheRetentionMonths = cacheRetentionMonths,
        budgetNotifications = budgetNotifications,
        budgetAlertsMonth = budgetAlertsSent.month,
        budgetAlertKeys = budgetAlertsSent.keys.sorted(),
        swipeHintShown = swipeHintShown,
        appliedAgentProposals = appliedAgentProposals,
        hiddenHomeCards = hiddenHomeCards.sorted(),
    )
}
