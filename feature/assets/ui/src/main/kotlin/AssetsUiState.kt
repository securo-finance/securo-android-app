package com.usesecuro.feature.assets.ui

import com.usesecuro.feature.assets.repositoryapi.ArchivedHoldings
import com.usesecuro.feature.assets.repositoryapi.InvestedPoint
import com.usesecuro.core.common.unit.PERCENT_WHOLE
import com.usesecuro.core.common.unit.RATIO_SCALE
import androidx.compose.runtime.Immutable
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.assets.repositoryapi.Asset
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.GrowthFrequency
import com.usesecuro.feature.assets.repositoryapi.GrowthRule
import com.usesecuro.feature.assets.repositoryapi.GrowthType
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

internal data class AssetsUiState(
    val holdings: Holdings? = null,
    /** The portfolio chart's data, once downloaded (online). */
    val portfolio: com.usesecuro.feature.assets.repositoryapi.PortfolioTrend? = null,
    /**
     * The chart's first download has been tried. Until then its place is held (a shimmer), so the
     * holdings below don't jump down when it arrives.
     */
    val portfolioTried: Boolean = false,
    val groups: List<AssetGroup> = emptyList(),
    val showArchived: Boolean = false,
    val isRefreshing: Boolean = false,
    /** "Refresh all prices" is running (its own spinner, not the pull-to-refresh one). */
    val refreshingAllPrices: Boolean = false,
    /** The last bulk re-quote's result, shown once as a message. */
    val priceRefresh: com.usesecuro.feature.assets.repositoryapi.PriceRefreshResult? = null,
    val error: AssetsError? = null,
    /** Today, for flagging a synced holding whose provider stopped updating (Securo 0.22). */
    val today: LocalDate? = null,
    /** Net money put in over time, for the chart's dashed line (Securo 0.24); `null` from an older server. */
    val invested: List<InvestedPoint>? = null,
    /** Archived holdings (Securo 0.24); `null` from an older server, which can't count or reorder holdings. */
    val archived: ArchivedHoldings? = null,
    /** A holding that just left the list for Archived, said once with an Undo. */
    val archivedMove: ArchivedMove? = null,
    /** The server answered that it can't order wallets (before Securo 0.23): stop offering it. */
    val walletOrderUnsupported: Boolean = false,
) {
    /**
     * "Show archived" only when there is something archived, as on Securo 0.24 (always on older servers).
     * A holding archived here counts at once, before the server's count catches up.
     */
    val offersArchived: Boolean
        get() = showArchived || archived == null || archived.count > 0 || holdings?.hasArchived == true

    /** Holdings can be put in order within their wallet (Securo 0.24). */
    val canReorderHoldings: Boolean get() = archived != null
}

/** The web's holdings layout: wallets (with totals), then ungrouped, sold and archived holdings. */
@Immutable
internal data class Holdings(
    /** Active holdings (not sold or archived), in the primary currency. */
    val total: Money,
    val activeCount: Int,
    val wallets: List<WalletSection>,
    val ungrouped: List<Asset>,
    val sold: List<Asset>,
    /** Empty unless archived holdings are shown. */
    val archived: List<Asset>,
    /** Each active holding's share of [total] (0 to 1), like the web's "Portfolio %". */
    val shares: Map<String, Double> = emptyMap(),
    /** What the sold holdings gained or lost, one total per currency, the primary one first. */
    val soldRealized: List<Money> = emptyList(),
    /** Something is archived, whether shown or not. */
    val hasArchived: Boolean = false,
) {
    /** Every holding listed, wherever it shows. */
    val all: List<Asset> get() = wallets.flatMap { it.assets } + ungrouped + sold + archived

    /** The active holdings listed with [asset] (its wallet's, or the ungrouped ones), in their order; empty for sold or archived ones. */
    fun siblingsOf(asset: Asset): List<Asset> =
        wallets.firstOrNull { section -> section.assets.any { it.id == asset.id } }?.assets
            ?: ungrouped.takeIf { list -> list.any { it.id == asset.id } }
            ?: emptyList()

    val isEmpty: Boolean get() = wallets.isEmpty() && ungrouped.isEmpty() && sold.isEmpty() && archived.isEmpty()
}

/** [assetId] was archived while the list was open or behind its editor; [serial] tells repeats apart. */
internal data class ArchivedMove(val assetId: String, val serial: Long)

/**
 * The holdings that went from listed to archived between [before] and [after] (archived flag by id).
 * A `null` [before] is the first look, which reports nothing: those were archived earlier.
 */
internal fun newlyArchived(before: Map<String, Boolean>?, after: Map<String, Boolean>): List<String> =
    if (before == null) emptyList() else after.filter { (id, archived) -> archived && before[id] == false }.keys.toList()

@Immutable
internal data class WalletSection(val group: AssetGroup, val assets: List<Asset>, val total: Money)

/** The primary-currency value to add up: unrounded when known, so a total rounds once, like Securo's. */
private val Asset.valueToSum: BigDecimal? get() = currentValuePrimaryExact ?: currentValuePrimary?.amount

internal fun buildHoldings(assets: List<Asset>, groups: List<AssetGroup>, primary: CurrencyCode, showArchived: Boolean): Holdings {
    fun total(items: List<Asset>) = Money(
        items.filter { !it.isSold && !it.isArchived }
            .mapNotNull { it.valueToSum }
            .fold(BigDecimal.ZERO, BigDecimal::add)
            .setScale(Money.SCALE, RoundingMode.HALF_EVEN),
        primary,
    )
    val archived = assets.filter { it.isArchived }
    val sold = assets.filter { it.isSold && !it.isArchived }
    val active = assets.filter { !it.isSold && !it.isArchived }
    val groupIds = groups.map { it.id }.toSet()
    return Holdings(
        total = total(active),
        activeCount = active.size,
        wallets = groups.map { group ->
            val inWallet = active.filter { it.groupId == group.id }
            WalletSection(group, inWallet, total(inWallet))
        },
        ungrouped = active.filter { it.groupId == null || it.groupId !in groupIds },
        sold = sold,
        archived = if (showArchived) archived else emptyList(),
        hasArchived = archived.isNotEmpty(),
        soldRealized = realizedTotals(sold, primary),
        shares = total(active).amount.takeIf { it.signum() > 0 }?.let { sum ->
            active.mapNotNull { asset -> asset.valueToSum?.let { asset.id to it.divide(sum, RATIO_SCALE, RoundingMode.HALF_EVEN).toDouble() } }.toMap()
        }.orEmpty(),
    )
}

/** A sold holding's result, like the web: Securo's realized gain, else sell price minus purchase price. */
internal val Asset.realized: Money?
    get() = realizedGain ?: run {
        val sell = sellPrice ?: return@run null
        val bought = purchasePrice ?: return@run null
        (sell - bought).takeIf { sell.currency == bought.currency }
    }

private fun realizedTotals(sold: List<Asset>, primary: CurrencyCode): List<Money> =
    sold.mapNotNull { it.realized }
        .groupBy { it.currency }
        .map { (currency, amounts) -> Money(amounts.fold(BigDecimal.ZERO) { sum, it -> sum + it.amount }, currency) }
        .sortedWith(compareBy<Money> { it.currency != primary }.thenBy { it.currency.value })

/**
 * What a growth rule makes of [base] by [today], for the form's preview: compounded for a percentage,
 * added for an amount, once per whole period since [GrowthRule.startDate] (or [from]).
 */
internal fun projectGrowth(base: BigDecimal, rule: GrowthRule, from: LocalDate, today: LocalDate): BigDecimal {
    val start = rule.startDate ?: from
    var periods = 0
    var next = start.step(rule.frequency)
    while (next <= today && periods < MAX_PERIODS) {
        periods++
        next = next.step(rule.frequency)
    }
    val result = when (rule.type) {
        GrowthType.PERCENTAGE -> base.multiply(
            (BigDecimal.ONE + rule.rate.divide(BigDecimal(PERCENT_WHOLE), MathContext.DECIMAL64)).pow(periods, MathContext.DECIMAL64),
            MathContext.DECIMAL64,
        )
        GrowthType.ABSOLUTE -> base + rule.rate.multiply(BigDecimal(periods))
    }
    return result.setScale(Money.SCALE, RoundingMode.HALF_EVEN)
}

private const val MAX_PERIODS = 20_000

private fun LocalDate.step(frequency: GrowthFrequency): LocalDate = when (frequency) {
    GrowthFrequency.DAILY -> plus(DatePeriod(days = 1))
    GrowthFrequency.WEEKLY -> plus(DatePeriod(days = 7))
    GrowthFrequency.MONTHLY -> plus(DatePeriod(months = 1))
    GrowthFrequency.YEARLY -> plus(DatePeriod(years = 1))
}
