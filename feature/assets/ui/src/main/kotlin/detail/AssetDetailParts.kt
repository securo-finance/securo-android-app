package com.usesecuro.feature.assets.ui.detail

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.BoxWithConstraints
import com.usesecuro.core.designsystem.component.ShimmerCards
import com.usesecuro.core.designsystem.component.ShimmerColumns
import com.usesecuro.feature.assets.ui.shared.visibleTicker

import androidx.compose.ui.semantics.heading
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.money.hiddenOr
import com.usesecuro.core.ui.sheet.SheetChoice
import com.usesecuro.core.ui.form.AmountInput
import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import com.usesecuro.feature.assets.repositoryapi.TradeKind
import com.usesecuro.feature.assets.repositoryapi.AssetTrade
import com.usesecuro.core.charts.common.component.ShapeComponent
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.core.ui.sheet.SheetItems
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import com.usesecuro.core.common.unit.RATIO_SCALE
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.charts.cartesian.CartesianChartHost
import com.usesecuro.core.charts.cartesian.axis.HorizontalAxis
import com.usesecuro.core.charts.cartesian.axis.VerticalAxis
import com.usesecuro.core.charts.cartesian.axis.rememberBottom
import com.usesecuro.core.charts.cartesian.axis.rememberStart
import com.usesecuro.core.charts.cartesian.data.CartesianChartModel
import com.usesecuro.core.charts.cartesian.data.CartesianLayerRangeProvider
import com.usesecuro.core.charts.cartesian.data.CartesianValueFormatter
import com.usesecuro.core.charts.cartesian.data.LineCartesianLayerModel
import com.usesecuro.core.charts.cartesian.layer.LineCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.rememberLineCartesianLayer
import com.usesecuro.core.charts.cartesian.marker.DefaultCartesianMarker
import com.usesecuro.core.charts.cartesian.marker.rememberDefaultCartesianMarker
import com.usesecuro.core.charts.cartesian.rememberCartesianChart
import com.usesecuro.core.charts.common.Fill
import com.usesecuro.core.charts.common.component.rememberAxisLabelComponent
import com.usesecuro.core.charts.common.data.ExtraStore
import com.usesecuro.core.charts.common.data.MutableExtraStore
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.calculator.CalculatorButton
import com.usesecuro.core.ui.calculator.CalculatorSheet
import com.usesecuro.core.ui.calculator.toFieldText
import com.usesecuro.core.ui.form.DatePickerField
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.format.compactAmountFormat
import com.usesecuro.core.ui.format.formatChange
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.money.format
import com.usesecuro.core.ui.money.formatUnitPrice
import com.usesecuro.feature.assets.repositoryapi.Asset
import com.usesecuro.feature.assets.repositoryapi.AssetValue
import com.usesecuro.feature.assets.repositoryapi.GrowthType
import com.usesecuro.feature.assets.repositoryapi.UnitPrice
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod
import com.usesecuro.feature.assets.ui.AssetLogo
import com.usesecuro.feature.assets.ui.Badges
import com.usesecuro.feature.assets.ui.R
import com.usesecuro.feature.assets.ui.labelRes
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import com.usesecuro.core.ui.sheet.SheetTitle

@Composable
internal fun HeroCard(asset: Asset, walletName: String?) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    SecuroCard(
        Modifier.contentWidth()
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s)
    ) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
            ) {
                // The detail-header size, like a payee's or a group's.
                AssetLogo(asset.logoUrl, asset.type, size = MaterialTheme.dims.avatar.huge)
                Column(Modifier.weight(1f)) {
                    Text(
                        listOfNotNull(stringResource(asset.type.labelRes), walletName).joinToString(
                            " · "
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    asset.currentValue?.let {
                        MoneyText(
                            it,
                            style = MaterialTheme.typography.headlineSmall
                        )
                    }
                }
            }
            asset.gainLoss?.let { gain ->
                val up = gain.amount.signum() >= 0
                val color =
                    if (up) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense
                Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)) {
                    Text(
                        (if (up) "+" else "−") + hiddenOr(gain.copy(amount = gain.amount.abs())),
                        style = MaterialTheme.typography.titleSmall,
                        color = color
                    )
                    asset.gainFraction?.let {
                        Text(
                            stringResource(
                                R.string.feature_assets_ui_gain_in_parentheses,
                                formatChange(it, locale)
                            ), style = MaterialTheme.typography.titleSmall, color = color
                        )
                    }
                    Text(
                        stringResource(R.string.feature_assets_ui_since_purchase),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Badges(asset)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Detail(
                R.string.feature_assets_ui_valuation,
                stringResource(asset.valuationMethod.labelRes)
            )
            if (asset.valuationMethod == ValuationMethod.MARKET_PRICE) {
                visibleTicker(asset.ticker)?.let { Detail(R.string.feature_assets_ui_ticker, it) }
                asset.units?.let {
                    Detail(
                        R.string.feature_assets_ui_quantity,
                        if (LocalHideAmounts.current) MASKED_AMOUNT else it.stripTrailingZeros()
                            .toPlainString()
                    )
                }
                asset.averagePrice?.let {
                    Detail(
                        R.string.feature_assets_ui_average_price,
                        hiddenPrice(it)
                    )
                }
                asset.lastPrice?.let { price ->
                    val updated = asset.lastPriceAtMillis?.let { relativeTime(it) }
                    Detail(
                        R.string.feature_assets_ui_last_price,
                        hiddenPrice(price) + (updated?.let { " · $it" } ?: ""))
                }
                asset.totalInvested?.let {
                    Detail(
                        R.string.feature_assets_ui_invested,
                        hiddenOr(it)
                    )
                }
                asset.realizedGain?.takeIf { it.amount.signum() != 0 }
                    ?.let { Detail(R.string.feature_assets_ui_realized_gain, hiddenOr(it)) }
            }
            asset.growth?.let { rule ->
                val rate = if (rule.type == GrowthType.PERCENTAGE) rule.rate.stripTrailingZeros()
                    .toPlainString() + "%" else hiddenOr(Money(rule.rate, asset.currency))
                Detail(
                    R.string.feature_assets_ui_growth,
                    stringResource(
                        R.string.feature_assets_ui_growth_summary,
                        rate,
                        stringResource(rule.frequency.labelRes)
                    )
                )
            }
            asset.purchaseDate?.let {
                Detail(
                    R.string.feature_assets_ui_purchase_date,
                    formatDate(it)
                )
            }
            asset.purchasePrice?.let {
                Detail(
                    R.string.feature_assets_ui_purchase_price,
                    hiddenOr(it)
                )
            }
            asset.sellDate?.let { Detail(R.string.feature_assets_ui_sell_date, formatDate(it)) }
            asset.sellPrice?.let { Detail(R.string.feature_assets_ui_sell_price, hiddenOr(it)) }
            if (asset.syncState != SyncState.SYNCED) {
                Text(
                    stringResource(R.string.feature_assets_ui_values_after_sync),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
internal fun Detail(label: Int, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

internal val DatesKey = ExtraStore.Key<List<String>>()

internal val AmountsKey = ExtraStore.Key<List<Money>>()

/** Per chart point, the buy or sell drawn on it (see [tradeMarkers]). */
internal val TradeMarkersKey = ExtraStore.Key<List<TradeKind?>>()

/**
 * The value over time, oldest first; the purchase price starts the line, like the web. A market-priced
 * holding's buys and sells from its ledger ([trades]) are dots on the line, in the income and expense colors.
 */
@Composable
internal fun ValueChartCard(
    asset: Asset,
    values: List<AssetValue>,
    trend: List<Pair<LocalDate, BigDecimal>>?,
    trades: List<AssetTrade>?,
    loading: Boolean = false,
) {
    val dims = MaterialTheme.dims
    val points = remember(asset.purchaseDate, asset.purchasePrice, values, trend) {
        // Securo's trend when there is one (market-priced holdings rebuild it from their ledger).
        val history = trend?.takeIf { it.size >= 2 }?.map {
            it.first to Money(
                it.second.setScale(Money.SCALE, java.math.RoundingMode.HALF_EVEN),
                asset.currency
            )
        }
            ?: values.sortedBy { it.date }.map { it.date to it.amount }
        val purchase = asset.purchaseDate?.let { date -> asset.purchasePrice?.let { date to it } }
        (listOfNotNull(purchase?.takeIf { p -> history.none { it.first <= p.first } }) + history)
    }
    // A market-priced holding's line is rebuilt from its ledger: until that answers, the card holds its
    // place with a skeleton instead of drawing a stand-in line that would then change shape and grow.
    if (loading && asset.valuationMethod == ValuationMethod.MARKET_PRICE) {
        SecuroCard(Modifier.contentWidth().padding(horizontal = dims.spacing.l)) { ChartSkeleton() }
        return
    }
    if (points.size < 2) return
    val locale = LocalLocale.current.platformLocale
    val hideAmounts = LocalHideAmounts.current
    val primary = MaterialTheme.colorScheme.primary
    val buyColor = SecuroTheme.extendedColors.income
    val sellColor = SecuroTheme.extendedColors.expense
    val ring = MaterialTheme.colorScheme.surface
    val buyLabel = stringResource(R.string.feature_assets_ui_buy)
    val sellLabel = stringResource(R.string.feature_assets_ui_sell)
    val markers =
        remember(points, trades) { tradeMarkers(points.map { it.first }, trades.orEmpty()) }
    // Month and year over long histories; over a few months, day and month, so the axis
    // doesn't repeat "Nov 26" for every point of the same month.
    val shortDates = remember(locale, points) {
        val first = points.firstOrNull()?.first
        val last = points.lastOrNull()?.first
        val shortSpan = first != null && last != null &&
                first.toJavaLocalDate().plusMonths(DAY_LABEL_MONTHS).isAfter(last.toJavaLocalDate())
        DateTimeFormatter.ofPattern(if (shortSpan) "d MMM" else "MMM yy", locale)
    }
    SecuroCard(Modifier.contentWidth().padding(horizontal = dims.spacing.l)) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m)
        ) {
            Text(
                stringResource(R.string.feature_assets_ui_value_over_time),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            val axisLabel = rememberAxisLabelComponent()
            val chart = rememberCartesianChart(
                rememberLineCartesianLayer(
                    remember(primary, buyColor, sellColor, ring, dims) {
                        LineCartesianLayer.LineProvider.series(
                            LineCartesianLayer.Line(
                                fill = LineCartesianLayer.LineFill.single(Fill(primary)),
                                stroke = LineCartesianLayer.LineStroke.Continuous(dims.chart.lineThick),
                                areaFill = LineCartesianLayer.AreaFill.single(
                                    Fill.verticalGradient(
                                        primary.copy(alpha = 0.3f),
                                        primary.copy(alpha = 0f)
                                    )
                                ),
                                pointProvider = tradePointProvider(
                                    buyColor,
                                    sellColor,
                                    ring,
                                    dims.chart.legendDot,
                                    dims.chart.lineThin
                                ),
                                interpolator = LineCartesianLayer.Interpolator.cubic(),
                            ),
                        )
                    },
                    CartesianLayerRangeProvider.fitted(),
                ),
                startAxis = VerticalAxis.rememberStart(
                    label = axisLabel.takeUnless { hideAmounts },
                    valueFormatter = remember(asset.currency, locale) {
                        val format = compactAmountFormat(asset.currency, locale)
                        CartesianValueFormatter { _, value -> format(value) }
                    },
                    itemPlacer = remember { VerticalAxis.ItemPlacer.count(VALUE_AXIS_TICKS) },
                ),
                bottomAxis = HorizontalAxis.rememberBottom(
                    valueFormatter = remember {
                        CartesianValueFormatter { context, value ->
                            context.extraStore[DatesKey].getOrElse(
                                value.toInt()
                            ) { "" }
                        }
                    },
                ),
                marker = rememberDefaultCartesianMarker(
                    valueFormatter = remember(hideAmounts, locale, buyLabel, sellLabel) {
                        DefaultCartesianMarker.ValueFormatter { context, target ->
                            val amount = context.extraStore[AmountsKey].getOrNull(target.index)
                            val trade = when (context.extraStore.getOrNull(TradeMarkersKey)
                                ?.getOrNull(target.index)) {
                                TradeKind.BUY -> " · $buyLabel"
                                TradeKind.SELL -> " · $sellLabel"
                                TradeKind.SPLIT, null -> ""
                            }
                            context.extraStore[DatesKey].getOrElse(target.index) { "" } + "  " + (if (hideAmounts || amount == null) MASKED_AMOUNT else amount.format(
                                locale
                            )) + trade
                        }
                    },
                ),
            )
            val model = remember(points, markers, shortDates) {
                CartesianChartModel(
                    listOf(LineCartesianLayerModel.build { series(FloatArray(points.size) { points[it].second.amount.toFloat() }) }),
                    MutableExtraStore().apply {
                        this[DatesKey] =
                            points.map { it.first.toJavaLocalDate().format(shortDates) }
                        this[AmountsKey] = points.map { it.second }
                        this[TradeMarkersKey] = markers
                    },
                )
            }
            val description =
                stringResource(R.string.feature_assets_ui_chart_description, asset.name)
            CartesianChartHost(
                chart = chart,
                model = model,
                modifier = Modifier.fillMaxWidth().height(dims.chart.heightMedium)
                    .semantics { contentDescription = description })
            if (markers.any { it != null }) TradeLegend(buyColor, sellColor)
        }
    }
}

/** Dots for the trades in [TradeMarkersKey], with a ring in the surface color so they stand out over the line. */
private fun tradePointProvider(
    buyColor: Color,
    sellColor: Color,
    ring: Color,
    size: Dp,
    ringWidth: Dp
): LineCartesianLayer.PointProvider {
    val buy = LineCartesianLayer.Point(
        ShapeComponent(Fill(buyColor), CircleShape, Fill(ring), ringWidth),
        size
    )
    val sell = LineCartesianLayer.Point(
        ShapeComponent(
            Fill(sellColor),
            CircleShape,
            Fill(ring),
            ringWidth
        ), size
    )
    return LineCartesianLayer.PointProvider { index, extras ->
        when (extras.getOrNull(TradeMarkersKey)?.getOrNull(index)) {
            TradeKind.BUY -> buy
            TradeKind.SELL -> sell
            TradeKind.SPLIT, null -> null
        }
    }
}

@Composable
private fun TradeLegend(buyColor: Color, sellColor: Color) {
    val dims = MaterialTheme.dims
    Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.l)) {
        listOf(
            buyColor to R.string.feature_assets_ui_buy,
            sellColor to R.string.feature_assets_ui_sell
        ).forEach { (color, label) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)
            ) {
                Spacer(Modifier.size(dims.chart.legendDot).background(color, CircleShape))
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun ValueRow(
    value: AssetValue,
    previous: AssetValue?,
    canDelete: Boolean,
    onDelete: () -> Unit
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    Row(
        Modifier.contentWidth().padding(start = dims.spacing.l, end = dims.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        Column(Modifier.weight(1f)) {
            Text(formatDate(value.date), style = MaterialTheme.typography.bodyLarge)
            val notes = listOfNotNull(
                stringResource(R.string.feature_assets_ui_from_rule).takeIf { value.isFromRule },
                stringResource(R.string.feature_assets_ui_waiting_sync).takeIf { value.syncState != SyncState.SYNCED },
            )
            if (notes.isNotEmpty()) Text(
                notes.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            MoneyText(
                value.amount,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium)
            )
            previous?.amount?.amount?.takeIf { it.signum() != 0 }?.let { before ->
                val change = (value.amount.amount - before).divide(
                    before,
                    RATIO_SCALE,
                    java.math.RoundingMode.HALF_EVEN
                ).toDouble()
                Text(
                    formatChange(change, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (change >= 0) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense,
                )
            }
        }
        if (canDelete) {
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.Delete,
                    // Quieter than the amounts, like every row action.
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    contentDescription = stringResource(
                        R.string.feature_assets_ui_delete_value,
                        formatDate(value.date)
                    )
                )
            }
        }
    }
}

/** A dialog: amount (with the calculator) and date, then "Add value". */
@Composable
internal fun AddValueDialog(
    currency: String,
    onAdd: (BigDecimal, LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    val dims = MaterialTheme.dims
    var text by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable {
        mutableStateOf(
            java.time.LocalDate.now().toKotlinLocalDate().toString()
        )
    }
    var showCalculator by rememberSaveable { mutableStateOf(false) }
    val amount = parseAmount(text)?.takeIf { it.signum() >= 0 }
    SecuroAlertDialog(
        title = stringResource(R.string.feature_assets_ui_add_value),
        confirmText = stringResource(R.string.feature_assets_ui_add_value),
        onConfirm = { amount?.let { onAdd(it, LocalDate.parse(date)) } },
        onDismiss = onDismiss,
        // Tappable; a tap with something missing says what (the shared dialog's "Still needed").
        missing = listOfNotNull(stringResource(R.string.feature_assets_ui_value).takeIf { amount == null }),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
            val autoFocus = rememberAutoFocus()
            SecuroTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.feature_assets_ui_value)) },
                suffix = { Text(currency) },
                trailingIcon = { CalculatorButton(onClick = { showCalculator = true }) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier.focusRequester(autoFocus).fillMaxWidth(),
                inputTransformation = AmountInput,
            )
            DatePickerField(
                label = stringResource(R.string.feature_assets_ui_date),
                value = LocalDate.parse(date),
                onChange = { date = it.toString() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    if (showCalculator) {
        CalculatorSheet(
            initial = parseAmount(text),
            onResult = { result ->
                showCalculator = false
                text = result.abs().toFieldText()
            },
            onDismiss = { showCalculator = false },
        )
    }
}


@Composable
@ReadOnlyComposable
internal fun hiddenPrice(price: UnitPrice): String {
    val locale = LocalLocale.current.platformLocale
    return if (LocalHideAmounts.current) MASKED_AMOUNT else formatUnitPrice(
        price.amount,
        price.currency,
        locale
    )
}

@Composable
internal fun formatDate(date: LocalDate): String {
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    return date.toJavaLocalDate().format(formatter)
}


/** "Updated 5 min ago", in the device's words. */
internal fun relativeTime(millis: Long): String =
    android.text.format.DateUtils.getRelativeTimeSpanString(
        millis,
        System.currentTimeMillis(),
        android.text.format.DateUtils.MINUTE_IN_MILLIS
    ).toString()

/** The web's "Move to wallet": pick a wallet, or none. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MoveSheet(
    selected: String?,
    wallets: List<Pair<String, String>>,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val dims = MaterialTheme.dims
    // A list of wallets: full height only (see SecuroBottomSheet).
    SecuroBottomSheet(onDismiss = onDismiss, expandedOnly = true) {
        SheetTitle(stringResource(R.string.feature_assets_ui_move))
        SheetItems(Modifier.selectableGroup()) {
            (listOf<Pair<String?, String>>(null to stringResource(R.string.feature_assets_ui_no_wallet)) + wallets).forEach { (id, name) ->
                SheetChoice(name, selected = id == selected, onClick = { onPick(id) })
            }
        }
    }
}

private const val VALUE_AXIS_TICKS = 4

/** A value chart spanning less than this shows days on its axis instead of months. */
private const val DAY_LABEL_MONTHS = 3L

/** The cards and the history while the holding loads: stacked on phones, side by side on wide windows. */
@Composable
internal fun AssetDetailLoading() {
    val dims = MaterialTheme.dims
    val skeleton = dims.skeleton
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= dims.layout.twoColumnMinWidth) {
            ShimmerColumns(
                listOf(listOf(skeleton.summary, skeleton.chart), listOf(skeleton.row, skeleton.row, skeleton.row, skeleton.row)),
                Modifier.padding(dims.spacing.l),
            )
        } else {
            ShimmerCards(Modifier.padding(dims.spacing.l), heights = listOf(skeleton.summary, skeleton.chart, skeleton.row))
        }
    }
}
