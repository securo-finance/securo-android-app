package com.usesecuro.feature.accounts.ui.detail

import com.usesecuro.core.designsystem.component.SecuroCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.accounts.repositoryapi.LoanSchedule
import com.usesecuro.feature.accounts.ui.R
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Securo 0.17's loan schedule: the payment, the next one split into interest and principal, what's
 * left, and when it's paid off by the contract and at the pace it's being paid.
 */
@Composable
internal fun LoanScheduleCard(schedule: LoanSchedule, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }

    fun date(value: LocalDate) = value.toJavaLocalDate().format(formatter)
    SecuroCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                stringResource(R.string.feature_accounts_ui_loan_schedule),
                style = MaterialTheme.typography.titleMedium
            )
            when {
                schedule.isPaidOff -> Note(stringResource(R.string.feature_accounts_ui_loan_paid_off))
                !schedule.isConfigured -> Note(stringResource(R.string.feature_accounts_ui_loan_missing))
                else -> {
                    schedule.monthlyPayment?.let {
                        Line(
                            stringResource(R.string.feature_accounts_ui_loan_payment),
                            it
                        )
                    }
                    schedule.nextPayment?.let { next ->
                        Line(
                            stringResource(
                                R.string.feature_accounts_ui_loan_next,
                                date(next.dueDate)
                            ), next.payment
                        )
                        Line(
                            stringResource(R.string.feature_accounts_ui_loan_interest),
                            next.interest
                        )
                        Line(
                            stringResource(R.string.feature_accounts_ui_loan_principal),
                            next.principal
                        )
                    }
                    schedule.remainingPayments?.let {
                        Note(
                            pluralStringResource(
                                R.plurals.feature_accounts_ui_loan_remaining,
                                it,
                                it
                            )
                        )
                    }
                    schedule.payoffDate?.let {
                        Note(
                            stringResource(
                                R.string.feature_accounts_ui_loan_payoff,
                                date(it)
                            )
                        )
                    }
                    schedule.projectedPayoffDate?.takeIf { it != schedule.payoffDate }?.let {
                        Note(stringResource(R.string.feature_accounts_ui_loan_projected, date(it)))
                    }
                    schedule.aheadBy?.takeIf { it.amount.signum() != 0 }?.let { ahead ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs)
                        ) {
                            MoneyText(
                                Money(ahead.amount.abs(), ahead.currency),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (ahead.amount.signum() > 0) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense,
                            )
                            Note(stringResource(if (ahead.amount.signum() > 0) R.string.feature_accounts_ui_loan_ahead else R.string.feature_accounts_ui_loan_behind))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Line(label: String, amount: Money) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        MoneyText(amount, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
