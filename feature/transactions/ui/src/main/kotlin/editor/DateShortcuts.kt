package com.usesecuro.feature.transactions.ui.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.feature.transactions.ui.R
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/**
 * The days most purchases are logged on: the same day, or the next morning for last night's.
 * One tap each, instead of opening the calendar, finding the day and confirming.
 */
internal enum class DateShortcut(private val daysBack: Int, @param:StringRes val label: Int) {
    TODAY(0, R.string.feature_transactions_ui_date_today),
    YESTERDAY(1, R.string.feature_transactions_ui_date_yesterday),
    ;

    fun date(today: LocalDate): LocalDate = today.minus(daysBack, DateTimeUnit.DAY)

    companion object {
        /** The shortcut [date] matches, so the chip shows the date the form already has. */
        fun of(date: LocalDate?, today: LocalDate): DateShortcut? = entries.firstOrNull { it.date(today) == date }
    }
}

/** Today and Yesterday under the date field of a new transaction; the chosen one is checked. */
@Composable
internal fun DateShortcutChips(
    date: LocalDate?,
    today: LocalDate,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chosen = DateShortcut.of(date, today)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.s)) {
        DateShortcut.entries.forEach { shortcut ->
            val selected = shortcut == chosen
            FilterChip(
                selected = selected,
                onClick = { onPick(shortcut.date(today)) },
                label = { Text(stringResource(shortcut.label)) },
                // The check is the second cue next to the fill, as Material's filter chips do.
                leadingIcon = if (selected) {
                    { Icon(Icons.Rounded.Done, null, Modifier.size(FilterChipDefaults.IconSize)) }
                } else {
                    null
                },
            )
        }
    }
}
