package com.usesecuro.core.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.ui.category.TintedAvatar
import com.usesecuro.core.ui.category.categoryIcon
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.material3.Surface

/**
 * The kinds of account Securo has, with the web's `ACCOUNT_TYPE_CONFIG` look. Features map their
 * own account type to it by name, so Accounts, pickers and forms draw an account the same way.
 */
enum class AccountKind(
    /** The web's icon for the kind, by its lucide name (drawn by [categoryIcon], one family). */
    val iconName: String,
    /**
     * Web colors: indigo, emerald, violet, amber. Loans are slate and wallets teal instead of the
     * web's rose: red marks an expense or something to act on, never a kind of account.
     */
    val color: Color,
) {
    CHECKING("building-2", Color(0xFF4F46E5)),
    SAVINGS("piggy-bank", Color(0xFF059669)),
    CREDIT_CARD("credit-card", Color(0xFF7C3AED)),
    LOAN("landmark", Color(0xFF475569)),
    INVESTMENT("trending-up", Color(0xFFD97706)),
    WALLET("wallet", Color(0xFF0D9488)),
    ;

    companion object {
        /** The kind with this enum name (e.g. `CREDIT_CARD`), or `null`. */
        fun fromName(name: String): AccountKind? = entries.firstOrNull { it.name == name }
    }
}

/** How much of a logo disc's width is left clear on each side, so a square logo isn't cut by the circle. */
private const val LOGO_INSET_RATIO = 0.14f

/** Public plugin logos use the configured server's TLS connection. */
data class PluginLogoSource(val server: ServerConfig, val imageLoader: ImageLoader)

val LocalPluginLogoSource = staticCompositionLocalOf<PluginLogoSource?> { null }

/**
 * An account's mark, like the web's `AccountIcon`: a bank-connected account shows the logo its
 * provider gave, on a white disc so a dark or transparent logo reads in both themes. Without a
 * logo, while it loads or when it fails, the kind's icon on a tile of its color: the name is
 * already beside it, so the mark says what kind of account it is.
 */
@Composable
fun AccountAvatar(
    kind: AccountKind,
    logoUrl: String?,
    modifier: Modifier = Modifier,
    size: Dp = MaterialTheme.dims.avatar.medium,
) {
    val pluginLogoSource = LocalPluginLogoSource.current
    val pluginLogoUrl = remember(logoUrl, pluginLogoSource?.server) {
        if (logoUrl == null || pluginLogoSource == null) null else resolvePluginLogo(logoUrl, pluginLogoSource.server)
    }
    val imageUrl = pluginLogoUrl ?: logoUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
    var failed by rememberSaveable(imageUrl) { mutableStateOf(false) }
    // Only https: the address comes from the server, and the image loader would also open
    // file://, content:// or android.resource:// addresses on the phone.
    if (imageUrl == null || failed) {
        AccountKindTile(kind, size, modifier)
        return
    }
    var loaded by remember(imageUrl) { mutableStateOf(false) }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        // The kind's tile stays until the logo arrives, so a slow network never shows an empty disc.
        if (!loaded) AccountKindTile(kind, size)
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(
                    if (loaded) {
                        Modifier
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(MaterialTheme.dims.border.thin, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    } else {
                        Modifier
                    }
                )
                .padding(size * LOGO_INSET_RATIO),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = imageUrl,
                imageLoader = if (pluginLogoUrl != null) {
                    checkNotNull(pluginLogoSource).imageLoader
                } else {
                    SingletonImageLoader.get(LocalContext.current)
                },
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onSuccess = { loaded = true },
                onError = { failed = true },
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/** The kind's icon on the same two-tone tile as a category, tinted by the kind's color. */
@Composable
private fun AccountKindTile(kind: AccountKind, size: Dp, modifier: Modifier = Modifier) {
    TintedAvatar(categoryIcon(kind.iconName), kind.color, modifier, size)
}

@PreviewLightDark
@Composable
private fun AccountAvatarPreview() {
    SecuroTheme {
        Surface {
            Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.s)) {
                AccountKind.entries.forEach { AccountAvatar(it, logoUrl = null) }
            }
        }
    }
}
