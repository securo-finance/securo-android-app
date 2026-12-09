package com.usesecuro.feature.imports.ui

import com.usesecuro.core.ui.progress.WorkingBar
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Box
import com.usesecuro.core.designsystem.component.SecuroCard
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.INACTIVE_ALPHA
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.feature.imports.repositoryapi.FailedRow
import com.usesecuro.feature.imports.repositoryapi.ImportOutcome
import com.usesecuro.feature.imports.repositoryapi.RowDirection
import com.usesecuro.feature.imports.repositoryapi.StatementFormat
import com.usesecuro.feature.imports.repositoryapi.StatementOptions
import com.usesecuro.feature.imports.repositoryapi.StatementPreview
import com.usesecuro.feature.imports.repositoryapi.StatementRow
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.datetime.toJavaLocalDate
import com.usesecuro.core.ui.sheet.SheetTitle

/** The file's name and what Securo found in it. */
@Composable
internal fun SummaryCard(
    file: PickedStatement,
    preview: StatementPreview?,
    isReading: Boolean,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    SecuroCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
        ) {
            Text(
                file.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (preview != null && preview.rows.isNotEmpty()) {
                val format = preview.format?.serverName?.uppercase() ?: "?"
                Text(
                    pluralStringResource(
                        R.plurals.feature_imports_ui_summary,
                        preview.rows.size,
                        preview.rows.size,
                        format
                    ), style = MaterialTheme.typography.bodyMedium
                )
                val (moneyIn, moneyOut) = preview.rows.directionCounts()
                Text(
                    stringResource(R.string.feature_imports_ui_directions, moneyIn, moneyOut),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isReading) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = dims.spacing.xs))
                Text(
                    stringResource(R.string.feature_imports_ui_reading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** A warning about the file, with an optional action (see the rows left out). */
@Composable
internal fun NoticeCard(
    text: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    actionText: String? = null,
    onAction: () -> Unit = {}
) {
    val dims = MaterialTheme.dims
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
    ) {
        Column(
            Modifier.padding(dims.spacing.m),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
        ) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
            detail?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
            actionText?.let { TextButton(onClick = onAction) { Text(it) } }
        }
    }
}

/** How Securo reads a CSV or QIF: date format; for CSV also signs, split columns, duplicates and the column mapping. */
@Composable
internal fun OptionsCard(
    uiState: StatementImportUiState,
    actions: StatementImportActions,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val options = uiState.options
    val csv = uiState.format == StatementFormat.CSV
    val columns = uiState.preview?.csvColumns.orEmpty()
    SecuroCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                stringResource(R.string.feature_imports_ui_options),
                style = MaterialTheme.typography.titleSmall
            )
            val auto = stringResource(R.string.feature_imports_ui_auto_detect)
            DropdownField(
                label = stringResource(R.string.feature_imports_ui_date_format),
                selectedId = options.dateFormat ?: AUTO,
                options = listOf(
                    DropdownOption(
                        AUTO,
                        auto
                    )
                ) + StatementOptions.DateFormats.map { DropdownOption(it, it) },
                onSelect = { actions.onSelectDateFormat(it.takeUnless { id -> id == AUTO }) },
                enabled = uiState.canWrite,
                modifier = Modifier.fillMaxWidth(),
            )
            if (csv) {
                SwitchRow(
                    stringResource(R.string.feature_imports_ui_flip),
                    stringResource(R.string.feature_imports_ui_flip_body),
                    options.flipAmount,
                    uiState.canWrite,
                    actions.onFlipAmount
                )
                SwitchRow(
                    stringResource(R.string.feature_imports_ui_split),
                    stringResource(R.string.feature_imports_ui_split_body),
                    uiState.splitColumns,
                    uiState.canWrite,
                    actions.onSplitColumns
                )
                if (uiState.splitColumns) {
                    ColumnField(
                        stringResource(R.string.feature_imports_ui_inflow),
                        options.inflowColumn,
                        columns,
                        stringResource(R.string.feature_imports_ui_choose_column),
                        uiState.canWrite,
                        actions.onInflowColumn
                    )
                    ColumnField(
                        stringResource(R.string.feature_imports_ui_outflow),
                        options.outflowColumn,
                        columns,
                        stringResource(R.string.feature_imports_ui_choose_column),
                        uiState.canWrite,
                        actions.onOutflowColumn
                    )
                }
                SwitchRow(
                    stringResource(R.string.feature_imports_ui_duplicates),
                    stringResource(R.string.feature_imports_ui_duplicates_body),
                    uiState.detectDuplicates,
                    uiState.canWrite,
                    actions.onDetectDuplicates
                )
                if (columns.isNotEmpty()) MappingSection(
                    uiState,
                    columns,
                    auto,
                    actions.onMapColumn
                )
            }
        }
    }
}

/** One select per Securo field; opens by itself when Securo couldn't match the columns. */
@Composable
private fun ColumnScope.MappingSection(
    uiState: StatementImportUiState,
    columns: List<String>,
    auto: String,
    onMap: (String, String?) -> Unit
) {
    val dims = MaterialTheme.dims
    var open by rememberSaveable { mutableStateOf(false) }
    val showing =
        open || uiState.preview?.parseError != null || uiState.options.columnMapping.isNotEmpty()
    HorizontalDivider(Modifier.padding(vertical = dims.spacing.xs))
    Text(
        stringResource(R.string.feature_imports_ui_mapping),
        style = MaterialTheme.typography.titleSmall
    )
    Text(
        stringResource(R.string.feature_imports_ui_mapping_body),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (!showing) {
        TextButton(onClick = {
            open = true
        }) { Text(stringResource(R.string.feature_imports_ui_mapping_show)) }
        return
    }
    StatementOptions.MappingFields
        // In split mode the two columns replace the amount.
        .filterNot { uiState.splitColumns && it == AMOUNT_FIELD }
        .forEach { field ->
            ColumnField(
                stringResource(mappingFieldRes(field)),
                uiState.options.columnMapping[field],
                columns,
                auto,
                uiState.canWrite
            ) { onMap(field, it) }
        }
    if (open) TextButton(onClick = {
        open = false
    }) { Text(stringResource(R.string.feature_imports_ui_mapping_hide)) }
}

/** A select of the CSV's columns; [noneLabel] is the empty choice (`null`). */
@Composable
private fun ColumnField(
    label: String,
    selected: String?,
    columns: List<String>,
    noneLabel: String,
    enabled: Boolean,
    onSelect: (String?) -> Unit
) {
    DropdownField(
        label = label,
        selectedId = selected ?: NONE,
        options = listOf(DropdownOption(NONE, noneLabel)) + columns.map {
            DropdownOption(
                COLUMN_PREFIX + it,
                it
            )
        },
        onSelect = { id ->
            onSelect(id.takeIf { it.startsWith(COLUMN_PREFIX) }?.removePrefix(COLUMN_PREFIX))
        },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SwitchRow(
    title: String,
    body: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit
) {
    val dims = MaterialTheme.dims
    Row(
        Modifier.fillMaxWidth().toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onChange
        ).padding(vertical = dims.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SecuroSwitch(
            modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
            checked = checked,
            onCheckedChange = null,
            enabled = enabled
        )
    }
}

/** The list's title, count, search, filters and include / leave out for the rows shown. */
@Composable
internal fun ReviewHeader(
    uiState: StatementImportUiState,
    preview: StatementPreview,
    actions: StatementImportActions,
    onPickFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val review = uiState.review
    Column(modifier, verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        Text(
            stringResource(R.string.feature_imports_ui_review),
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            stringResource(
                R.string.feature_imports_ui_included_count,
                uiState.includedCount,
                preview.rows.size
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SecuroTextField(
            value = review.query,
            onValueChange = actions.onSearch,
            placeholder = { Text(stringResource(R.string.feature_imports_ui_search)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        // Wraps instead of scrolling sideways, so no chip hides past the edge.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        ) {
            InclusionChip(
                InclusionFilter.INCLUDED,
                R.string.feature_imports_ui_filter_included,
                review.inclusion,
                actions.onFilterInclusion
            )
            InclusionChip(
                InclusionFilter.EXCLUDED,
                R.string.feature_imports_ui_filter_excluded,
                review.inclusion,
                actions.onFilterInclusion
            )
            val uncategorized = review.categoryFilter == CategoryFilter.Uncategorized
            FilterChip(
                selected = uncategorized,
                onClick = { actions.onFilterCategory(if (uncategorized) CategoryFilter.All else CategoryFilter.Uncategorized) },
                label = { Text(stringResource(R.string.feature_imports_ui_filter_uncategorized)) },
            )
            val chosen =
                (review.categoryFilter as? CategoryFilter.Of)?.categoryId?.let { id -> uiState.categories.firstOrNull { it.id == id } }
            FilterChip(
                selected = chosen != null,
                onClick = onPickFilter,
                label = {
                    Text(
                        chosen?.name ?: stringResource(R.string.feature_imports_ui_filter_category)
                    )
                })
        }
        if (uiState.canWrite) {
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                TextButton(onClick = { actions.onSetShownIncluded(true) }) { Text(stringResource(R.string.feature_imports_ui_include_shown)) }
                TextButton(onClick = { actions.onSetShownIncluded(false) }) { Text(stringResource(R.string.feature_imports_ui_exclude_shown)) }
            }
        }
    }
}

@Composable
private fun InclusionChip(
    filter: InclusionFilter,
    label: Int,
    current: InclusionFilter,
    onFilter: (InclusionFilter) -> Unit
) {
    val selected = current == filter
    FilterChip(
        selected = selected,
        onClick = { onFilter(if (selected) InclusionFilter.ALL else filter) },
        label = { Text(stringResource(label)) })
}

/** One statement row: include box, description, date and payee, its category, and the amount. */
@Composable
internal fun ReviewRow(
    row: StatementRow,
    included: Boolean,
    categoryId: String?,
    categories: List<CategoryOption>,
    fallbackCurrency: String?,
    enabled: Boolean,
    onToggle: () -> Unit,
    onPickCategory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val alpha = if (included) 1f else INACTIVE_ALPHA
    Column(modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            val label = stringResource(R.string.feature_imports_ui_include_row, row.description)
            Checkbox(
                checked = included,
                onCheckedChange = { onToggle() },
                enabled = enabled,
                modifier = Modifier.semantics { contentDescription = label })
            Column(
                Modifier.weight(1f).padding(top = dims.spacing.s),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)
            ) {
                Text(
                    row.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOfNotNull(
                        formatRowDate(row),
                        row.payeeRaw?.takeIf { it.isNotBlank() }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val option = categories.firstOrNull { it.id == categoryId }
                val name = option?.name
                    ?: row.suggestedCategoryName.takeIf { categoryId != null && categoryId == row.suggestedCategoryId }
                AssistChip(
                    onClick = onPickCategory,
                    enabled = enabled,
                    label = {
                        Text(
                            name ?: stringResource(R.string.feature_imports_ui_no_category),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = option?.let {
                        {
                            CategoryAvatar(
                                it.icon,
                                it.color,
                                size = dims.icon.medium
                            )
                        }
                    },
                )
            }
            RowAmount(row, fallbackCurrency, Modifier.padding(top = dims.spacing.s))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun RowAmount(row: StatementRow, fallbackCurrency: String?, modifier: Modifier = Modifier) {
    val signed = if (row.direction == RowDirection.DEBIT) row.amount.negate() else row.amount
    val color =
        if (row.direction == RowDirection.CREDIT) SecuroTheme.extendedColors.income else MaterialTheme.colorScheme.onSurface
    val money = moneyOrNull(signed, row.currency ?: fallbackCurrency)
    when {
        money != null -> MoneyText(
            money,
            modifier = modifier,
            style = MaterialTheme.typography.bodyMedium,
            color = color
        )

        LocalHideAmounts.current -> Text(
            MASKED_AMOUNT,
            modifier = modifier,
            style = MaterialTheme.typography.bodyMedium
        )

        else -> Text(
            signed.toPlainString(),
            modifier = modifier,
            style = MaterialTheme.typography.bodyMedium,
            color = color
        )
    }
}

/** An amount in cents, or `null` when the currency isn't an ISO code. */
internal fun moneyOrNull(amount: BigDecimal, currency: String?): Money? {
    val code =
        currency?.uppercase()?.takeIf { it.length == CurrencyCode.LENGTH && it.all(Char::isLetter) }
            ?: return null
    return Money(amount.setScale(Money.SCALE, RoundingMode.HALF_EVEN), CurrencyCode(code))
}

@Composable
@ReadOnlyComposable
private fun formatRowDate(row: StatementRow): String {
    val locale = LocalLocale.current.platformLocale
    return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
        .format(row.date.toJavaLocalDate())
}

/** The rows Securo couldn't read, with why. */
@Composable
internal fun FailedRowsSheet(
    rows: List<FailedRow>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    SecuroBottomSheet(onDismiss = onDismiss, modifier = modifier, expandedOnly = true) {
        SheetTitle(stringResource(R.string.feature_imports_ui_failed_title))
        LazyColumn(Modifier.fillMaxWidth()) {
            items(rows) { row ->
                Column(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = dims.spacing.xl, vertical = dims.spacing.s),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)
                ) {
                    Text(
                        stringResource(R.string.feature_imports_ui_failed_line, row.lineNumber),
                        style = MaterialTheme.typography.titleSmall
                    )
                    row.description?.takeIf { it.isNotBlank() }
                        ?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    row.rawValue?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            stringResource(R.string.feature_imports_ui_failed_value, it),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        stringResource(failedReasonRes(row.reason)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

/** What the import did: imported, skipped as duplicates, left out. */
@Composable
internal fun OutcomeDialog(
    outcome: ImportOutcome,
    onDone: () -> Unit,
    onViewHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lines = listOfNotNull(
        pluralStringResource(
            R.plurals.feature_imports_ui_imported,
            outcome.imported,
            outcome.imported
        ),
        outcome.skipped.takeIf { it > 0 }
            ?.let { pluralStringResource(R.plurals.feature_imports_ui_skipped, it, it) },
        outcome.excluded.takeIf { it > 0 }
            ?.let { pluralStringResource(R.plurals.feature_imports_ui_excluded, it, it) },
        stringResource(R.string.feature_imports_ui_done_sync).takeIf { outcome.imported > 0 },
    )
    SecuroAlertDialog(
        title = stringResource(R.string.feature_imports_ui_done_title),
        confirmText = stringResource(R.string.feature_imports_ui_done),
        onConfirm = onDone,
        onDismiss = onDone,
        modifier = modifier,
        text = lines.joinToString("\n"),
        dismissText = stringResource(R.string.feature_imports_ui_view_history),
        onDismissClick = onViewHistory,
        // The end of the longest chore in the app gets the success mark, but only when something
        // came in: a file that was all duplicates stays a plain report.
        success = outcome.imported > 0,
    )
}

private const val AUTO = "auto"
private const val NONE = "none"

/** Column ids are prefixed, so a CSV header named "none" can't be mistaken for the empty choice. */
private const val COLUMN_PREFIX = "column:"

/** "Import N transactions" under the list, with progress while it runs. */
@Composable
internal fun ImportBar(uiState: StatementImportUiState, onImport: () -> Unit) {
    val dims = MaterialTheme.dims
    Surface(tonalElevation = dims.layout.floatingNavBarTonalElevation) {
        Box {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding()
                    .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s)
            ) {
                Button(
                    onClick = onImport,
                    enabled = uiState.canImport,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (uiState.isImporting) {
                            stringResource(R.string.feature_imports_ui_importing)
                        } else {
                            pluralStringResource(
                                R.plurals.feature_imports_ui_import,
                                uiState.includedCount,
                                uiState.includedCount
                            )
                        },
                    )
                }
            }
            // On the bar's top edge: the button stays where the thumb left it while the import runs.
            WorkingBar(uiState.isImporting, Modifier.align(Alignment.TopCenter))
        }
    }
}
