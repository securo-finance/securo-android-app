package com.usesecuro.core.ui.category

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.designsystem.theme.AVATAR_ICON_RATIO
import com.usesecuro.core.designsystem.theme.dims

/**
 * A transfer's avatar in a transaction row, in place of the category's: two arrows on the accent's
 * container, sized like a [CategoryAvatar].
 */
@Composable
fun TransferAvatar(modifier: Modifier = Modifier, size: Dp = MaterialTheme.dims.avatar.medium) {
    Box(
        modifier = modifier
            .size(size)
            .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.SwapHoriz,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(size * AVATAR_ICON_RATIO),
        )
    }
}
