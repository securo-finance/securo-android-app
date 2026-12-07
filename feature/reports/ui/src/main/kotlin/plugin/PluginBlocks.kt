package com.usesecuro.feature.reports.ui.plugin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.color.parseHexColor
import com.usesecuro.core.ui.format.formatChange
import com.usesecuro.core.ui.format.inLayoutDirection
import com.usesecuro.core.ui.format.isolate
import com.usesecuro.core.ui.format.readAs
import com.usesecuro.core.ui.format.spokenArrows
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.progress.ProgressBar
import com.usesecuro.feature.reports.repositoryapi.Part
import com.usesecuro.feature.reports.repositoryapi.PluginReport
import com.usesecuro.feature.reports.repositoryapi.ReportBlock
import com.usesecuro.feature.reports.repositoryapi.ValueFormat
import com.usesecuro.feature.reports.ui.Dot
import com.usesecuro.feature.reports.ui.R

/** One block of a code report in a card, drawn with the app's own components. */
@Composable
internal fun PluginBlockCard(block: ReportBlock, currency: String, modifier: Modifier = Modifier) {
    CardColumn(modifier) {
        block.title?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        when (block) {
            is ReportBlock.Kpi -> KpiBlock(block, currency)
            is ReportBlock.Chart -> ChartBlock(block, currency)
            is ReportBlock.Progress -> ProgressBlock(block, currency)
            is ReportBlock.Table -> TableBlock(block, currency)
            is ReportBlock.Waterfall -> block.steps.forEach { step ->
                ValueLine(step.label, step.value, block.format, currency, bold = step.isTotal)
            }
            is ReportBlock.Parts -> PartLines(block.items, block.format, currency, indented = false)
            is ReportBlock.Flows -> block.flows.forEach { flow ->
                ValueLine(
                    inLayoutDirection(stringResource(R.string.feature_reports_ui_plugin_flow, isolate(flow.from), isolate(flow.to))),
                    flow.value,
                    block.format,
                    currency,
                )
            }
            is ReportBlock.Text -> Text(block.text, style = MaterialTheme.typography.bodyMedium)
            is ReportBlock.Unsupported -> Text(
                stringResource(R.string.feature_reports_ui_plugin_block_web),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A query report: its rows (largest first, as Securo sends them) with share bars, then the total. */
@Composable
internal fun PluginRowsCard(report: PluginReport, modifier: Modifier = Modifier) {
    val other = stringResource(R.string.feature_reports_ui_other)
    val none = stringResource(R.string.feature_reports_ui_uncategorized)
    CardColumn(modifier) {
        val shares = sharesOf(report.rows.map { it.value })
        report.rows.forEachIndexed { index, row ->
            val label = row.label ?: if (row.key == "other") other else none
            ShareLine(label, row.value, shares[index], parseHexColor(row.color), ValueFormat.CURRENCY, report.currency)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ValueLine(stringResource(R.string.feature_reports_ui_total), report.total, ValueFormat.CURRENCY, report.currency, bold = true)
    }
}

@Composable
private fun ColumnScope.KpiBlock(block: ReportBlock.Kpi, currency: String) {
    val colors = SecuroTheme.extendedColors
    val locale = LocalLocale.current.platformLocale
    Text(block.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    block.value?.let { PluginValue(it, block.format, currency, MaterialTheme.typography.headlineSmall) }
    block.delta?.takeIf { it != 0.0 }?.let { delta ->
        val good = (delta > 0) == block.riseIsGood
        val text = if (block.deltaFormat == ValueFormat.PERCENT) {
            formatChange(delta / PERCENT, locale)
        } else {
            (if (delta > 0) "+" else "") + formatPluginValue(delta, block.deltaFormat, currency, locale)
        }
        val hidden = LocalHideAmounts.current && block.deltaFormat.isPrivate
        if (!hidden) Text(text, style = MaterialTheme.typography.labelLarge, color = if (good) colors.income else colors.expense)
    }
    block.hint?.let { Hint(it) }
}

/** A pie as its parts with share bars; other charts as their points, one line per x and series. */
@Composable
private fun ColumnScope.ChartBlock(block: ReportBlock.Chart, currency: String) {
    if (block.isPie) {
        val values = block.series.firstOrNull()?.values.orEmpty().map { it ?: 0.0 }
        val shares = sharesOf(values)
        values.forEachIndexed { index, value ->
            ShareLine(
                block.x.getOrElse(index) { "" },
                value,
                shares[index],
                parseHexColor(block.colors.getOrNull(index)),
                block.format,
                currency,
            )
        }
        return
    }
    val single = block.series.size == 1
    val locale = LocalLocale.current.platformLocale
    block.x.map { formatAxisLabel(it, block.xFormat, locale) }.forEachIndexed { index, x ->
        if (single) {
            ValueLine(x, block.series[0].values.getOrNull(index), block.format, currency)
        } else {
            Text(x, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = MaterialTheme.dims.spacing.xs))
            block.series.forEach { series ->
                ValueLine(series.name, series.values.getOrNull(index), block.format, currency, color = parseHexColor(series.color))
            }
        }
    }
}

@Composable
private fun ColumnScope.ProgressBlock(block: ReportBlock.Progress, currency: String) {
    val dims = MaterialTheme.dims
    val colors = SecuroTheme.extendedColors
    block.items.forEach { item ->
        val fraction = if (item.target == 0.0) 0f else (item.value / item.target).toFloat()
        val over = fraction > 1f
        val barColor = when {
            over && block.overIsBad -> colors.expense
            over -> colors.income
            else -> parseHexColor(item.color) ?: MaterialTheme.colorScheme.primary
        }
        Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
            Text(item.label, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                PluginValue(item.value, block.format, currency, MaterialTheme.typography.labelLarge)
                Text("/", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                PluginValue(item.target, block.format, currency, MaterialTheme.typography.labelLarge, MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ProgressBar(
                fraction = fraction.coerceIn(0f, 1f),
                color = barColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth().height(dims.bar.regular),
            )
            item.hint?.let { Hint(it) }
        }
    }
}

/** A table on a phone: each row as its first column, then the others stacked under it; totals last. */
@Composable
private fun ColumnScope.TableBlock(block: ReportBlock.Table, currency: String) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val first = block.columns.firstOrNull() ?: return
    val rest = block.columns.drop(1)
    block.rows.forEachIndexed { index, row ->
        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)) {
            Text(formatPluginCell(row[first.key], first.format, currency, locale), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            // An empty cell (a column the plugin fills only sometimes) isn't a line.
            rest.filter { !row[it.key].isNullOrBlank() }.forEach { column ->
                CellLine(column.label, row[column.key], column.format, currency)
            }
        }
    }
    val totals = block.columns.filter { it.total }
    if (totals.isNotEmpty()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        totals.forEach { column ->
            val sum = block.rows.sumOf { it[column.key]?.toDoubleOrNull() ?: 0.0 }
            ValueLine(column.label, sum, column.format, currency, bold = true)
        }
    }
}

@Composable
private fun ColumnScope.PartLines(parts: List<Part>, format: ValueFormat, currency: String, indented: Boolean) {
    parts.forEach { part ->
        ValueLine(part.name, part.value, format, currency, color = parseHexColor(part.color), indented = indented, bold = part.children.isNotEmpty())
        if (part.children.isNotEmpty()) PartLines(part.children, format, currency, indented = true)
    }
}

/** A label, then its value at the end. */
@Composable
private fun ValueLine(
    label: String,
    value: Double?,
    format: ValueFormat,
    currency: String,
    bold: Boolean = false,
    color: Color? = null,
    indented: Boolean = false,
) {
    val dims = MaterialTheme.dims
    val style = MaterialTheme.typography.bodyMedium.let { if (bold) it.copy(fontWeight = FontWeight.Bold) else it }
    Row(
        Modifier.fillMaxWidth().padding(start = if (indented) dims.spacing.l else dims.spacing.none),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        color?.let { Dot(it) }
        // A flow's "Salary → Savings" is heard "Salary to Savings", not "right arrow".
        Text(label, style = style, modifier = Modifier.weight(1f).readAs(spokenArrows(label)))
        if (value != null) PluginValue(value, format, currency, style) else Text("—", style = style)
    }
}

@Composable
private fun CellLine(label: String, raw: String?, format: ValueFormat, currency: String) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val style = MaterialTheme.typography.bodySmall
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        Text(label, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        val number = raw?.toDoubleOrNull()
        if (number != null && format != ValueFormat.TEXT && format != ValueFormat.DATE) {
            PluginValue(number, format, currency, style)
        } else {
            Text(formatPluginCell(raw, format, currency, locale), style = style, textAlign = TextAlign.End)
        }
    }
}

/** A part of a whole: its name and value, and a bar for its share. */
@Composable
private fun ShareLine(label: String, value: Double, share: Float, color: Color?, format: ValueFormat, currency: String) {
    val dims = MaterialTheme.dims
    Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
        ValueLine(label, value, format, currency, color = color)
        ProgressBar(
            fraction = share,
            color = color ?: MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.fillMaxWidth().height(dims.bar.regular),
        )
    }
}

/** A value in its format; amounts and numbers respect privacy mode. */
@Composable
private fun PluginValue(value: Double, format: ValueFormat, currency: String, style: TextStyle, color: Color = Color.Unspecified) {
    val money = if (format == ValueFormat.CURRENCY) moneyOf(value, currency) else null
    when {
        money != null -> MoneyText(money, style = style, color = color)
        LocalHideAmounts.current && format.isPrivate -> Text(HIDDEN, style = style, color = color)
        else -> Text(formatPluginValue(value, format, currency, LocalLocale.current.platformLocale), style = style, color = color)
    }
}

/** A card with its content stacked, padded like the reports' cards. */
@Composable
private fun CardColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val dims = MaterialTheme.dims
    SecuroCard(modifier) {
        Column(Modifier.fillMaxWidth().padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.s), content = content)
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private const val HIDDEN = "••••••"
private const val PERCENT = 100.0
