package com.usesecuro.feature.assets.ui

import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.designsystem.theme.AVATAR_ICON_RATIO
import com.usesecuro.core.designsystem.theme.BadgeSky
import com.usesecuro.core.ui.money.LocalShowTickerLogos
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.CurrencyBitcoin
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import com.usesecuro.feature.assets.repositoryapi.AssetType
import com.usesecuro.feature.assets.repositoryapi.GrowthFrequency
import com.usesecuro.feature.assets.repositoryapi.GrowthType
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod

/** The web's icon and color per type (its logos are not loaded). */
internal val AssetType.icon: ImageVector
    get() = when (this) {
        AssetType.REAL_ESTATE -> Icons.Rounded.Home
        AssetType.VEHICLE -> Icons.Rounded.DirectionsCar
        AssetType.VALUABLE -> Icons.Rounded.Diamond
        AssetType.INVESTMENT -> Icons.AutoMirrored.Rounded.TrendingUp
        AssetType.STOCK -> Icons.AutoMirrored.Rounded.ShowChart
        AssetType.ETF -> Icons.Rounded.Layers
        AssetType.CRYPTO -> Icons.Rounded.CurrencyBitcoin
        AssetType.FUND -> Icons.Rounded.PieChart
        AssetType.OTHER -> Icons.Rounded.Inventory2
    }

internal val AssetType.color: Color
    get() = when (this) {
        AssetType.REAL_ESTATE -> Color(0xFF2563EB)
        AssetType.VEHICLE -> Color(0xFF7C3AED)
        AssetType.VALUABLE -> Color(0xFFD97706)
        AssetType.INVESTMENT -> Color(0xFF059669)
        AssetType.STOCK -> BadgeSky
        AssetType.ETF -> Color(0xFF0D9488)
        AssetType.CRYPTO -> Color(0xFFEA580C)
        AssetType.FUND -> Color(0xFF4F46E5)
        AssetType.OTHER -> Color(0xFF475569)
    }

@Composable
internal fun AssetIcon(type: AssetType, modifier: Modifier = Modifier, size: Dp = MaterialTheme.dims.avatar.large) {
    val dims = MaterialTheme.dims
    Box(
        modifier
            .size(size)
            .background(type.color.copy(alpha = 0.16f), RoundedCornerShape(dims.corner.mediumLarge)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(type.icon, contentDescription = null, tint = type.color, modifier = Modifier.size(size * AVATAR_ICON_RATIO))
    }
}

/**
 * The ticker's logo from the market data provider (as the web shows it), or the type icon while it
 * loads, without one, or when it fails.
 */
@Composable
internal fun AssetLogo(logoUrl: String?, type: AssetType, modifier: Modifier = Modifier, size: Dp = MaterialTheme.dims.avatar.large) {
    val dims = MaterialTheme.dims
    // No logo, or logos turned off in Preferences (loading one tells the provider what you hold).
    // Only https: the URL comes from the server, and the image loader would also open file://,
    // content:// or android.resource:// addresses on the phone.
    if (logoUrl.isNullOrBlank() || !logoUrl.startsWith("https://", ignoreCase = true) || !LocalShowTickerLogos.current) {
        AssetIcon(type, modifier, size)
        return
    }
    var failed by rememberSaveable(logoUrl) { mutableStateOf(false) }
    if (failed) {
        AssetIcon(type, modifier, size)
        return
    }
    Box(modifier.size(size).clip(RoundedCornerShape(dims.corner.mediumLarge)).background(Color.White), contentAlignment = Alignment.Center) {
        AssetIcon(type, size = size)
        coil3.compose.AsyncImage(
            model = logoUrl,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            onError = { failed = true },
            modifier = Modifier.size(size).padding(dims.spacing.xs),
        )
    }
}

internal val AssetType.labelRes: Int
    get() = when (this) {
        AssetType.STOCK -> R.string.feature_assets_ui_type_stock
        AssetType.ETF -> R.string.feature_assets_ui_type_etf
        AssetType.CRYPTO -> R.string.feature_assets_ui_type_crypto
        AssetType.FUND -> R.string.feature_assets_ui_type_fund
        AssetType.REAL_ESTATE -> R.string.feature_assets_ui_type_real_estate
        AssetType.VEHICLE -> R.string.feature_assets_ui_type_vehicle
        AssetType.VALUABLE -> R.string.feature_assets_ui_type_valuable
        AssetType.INVESTMENT -> R.string.feature_assets_ui_type_investment
        AssetType.OTHER -> R.string.feature_assets_ui_type_other
    }

internal val ValuationMethod.labelRes: Int
    get() = when (this) {
        ValuationMethod.MANUAL -> R.string.feature_assets_ui_method_manual
        ValuationMethod.GROWTH_RULE -> R.string.feature_assets_ui_method_growth
        ValuationMethod.MARKET_PRICE -> R.string.feature_assets_ui_method_market
    }

internal val GrowthType.labelRes: Int
    get() = when (this) {
        GrowthType.PERCENTAGE -> R.string.feature_assets_ui_growth_percentage
        GrowthType.ABSOLUTE -> R.string.feature_assets_ui_growth_absolute
    }

internal val GrowthFrequency.labelRes: Int
    get() = when (this) {
        GrowthFrequency.DAILY -> R.string.feature_assets_ui_frequency_daily
        GrowthFrequency.WEEKLY -> R.string.feature_assets_ui_frequency_weekly
        GrowthFrequency.MONTHLY -> R.string.feature_assets_ui_frequency_monthly
        GrowthFrequency.YEARLY -> R.string.feature_assets_ui_frequency_yearly
    }

/** The web's default wallet color, then its goal presets. */
internal val WalletColors = listOf("#0EA5E9", "#3B82F6", "#10B981", "#F59E0B", "#EF4444", "#8B5CF6", "#EC4899", "#F97316")
