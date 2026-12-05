package com.usesecuro.core.ui.category

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.designsystem.theme.AVATAR_ICON_RATIO
import com.usesecuro.core.designsystem.theme.dims

/**
 * A transfer's avatar in a transaction row, in place of the category's: two arrows on a tile of the
 * accent, the same tile a [CategoryAvatar] uses so transfer rows line up with the rest.
 */
@Composable
fun TransferAvatar(modifier: Modifier = Modifier, size: Dp = MaterialTheme.dims.avatar.medium) {
    CategoryTile(MaterialTheme.colorScheme.primary, size, modifier) { glyph ->
        Icon(
            Icons.Rounded.SwapHoriz,
            contentDescription = null,
            tint = glyph,
            modifier = Modifier.size(size * AVATAR_ICON_RATIO),
        )
    }
}
