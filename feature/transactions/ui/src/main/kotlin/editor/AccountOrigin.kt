package com.usesecuro.feature.transactions.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.color.parseHexColor
import com.usesecuro.feature.reports.repositoryapi.ReportsRepository
import com.usesecuro.feature.transactions.ui.R
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** A Securo collection an account is in, as the editor names it. */
@Immutable
internal data class CollectionTag(val name: String, val color: String)

/** The workspace's collections, read online once for the editor (Securo 0.24 shows them there). */
@HiltViewModel
internal class AccountCollectionsViewModel @Inject constructor(reports: ReportsRepository) : ViewModel() {
    /** Each collection's tag by the accounts in it; empty offline. */
    val byAccount: StateFlow<Map<String, List<CollectionTag>>> = flow {
        val collections = reports.collections().orEmpty()
        emit(
            collections.flatMap { collection -> collection.accountIds.map { it to CollectionTag(collection.name, collection.color) } }
                .groupBy({ it.first }, { it.second }),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), emptyMap())
}

/**
 * Where a saved transaction came from, as Securo 0.24's editor shows it above the description: its
 * account (and bank), and the collections that account is in.
 */
@Composable
internal fun AccountOrigin(account: String, institution: String?, collections: List<CollectionTag>, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Column(modifier, verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
        Text(
            stringResource(R.string.feature_transactions_ui_account),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(listOfNotNull(account, institution).joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
        if (collections.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(dims.spacing.m), verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                collections.forEach { tag ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)) {
                        Spacer(
                            Modifier.size(dims.chart.legendDot)
                                .background(parseHexColor(tag.color) ?: MaterialTheme.colorScheme.primary, CircleShape),
                        )
                        Text(tag.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun AccountOriginPreview() {
    SecuroTheme {
        AccountOrigin("Checking", "Nubank", listOf(CollectionTag("Personal", "#6366F1"), CollectionTag("Daily spending", "#10B981")))
    }
}

/** How long the collections stay read after the editor closes (a rotation keeps them). */
private const val STOP_AFTER_MILLIS = 5_000L
