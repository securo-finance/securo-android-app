package com.usesecuro.core.ui.profile

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.R

/** The section top bars' bell: how many open notifications aren't read yet, and what tapping it does. */
@Immutable
data class NotificationBellState(
    val unreadCount: Int,
    val onClick: () -> Unit,
)

/**
 * Top bar action beside the profile avatar: a bell with the unread count, opening the notifications.
 * Nothing when the app shell provides no bell (outside the main sections, or a server before 0.23).
 * Like the avatar, it moves to the navigation rail on wide windows, under the avatar ([inRail] for
 * the rail's own), and the top bars leave it out there.
 */
@Composable
fun NotificationBellButton(modifier: Modifier = Modifier, inRail: Boolean = false) {
    val avatar = LocalProfileAvatar.current ?: return
    if (avatar.shownInRail != inRail) return
    val state = avatar.notificationBell ?: return
    val count = state.unreadCount
    val description = if (count > 0) {
        stringResource(R.string.core_ui_notifications_unread, count)
    } else {
        stringResource(R.string.core_ui_notifications)
    }
    IconButton(onClick = state.onClick, modifier = modifier.semantics { contentDescription = description }) {
        BadgedBox(
            badge = {
                if (count > 0) Badge { Text(if (count > MAX_BADGE_COUNT) "$MAX_BADGE_COUNT+" else count.toString()) }
            },
        ) {
            Icon(Icons.Rounded.NotificationsNone, contentDescription = null)
        }
    }
}

@Preview
@Composable
private fun NotificationBellButtonPreview() {
    SecuroTheme {
        CompositionLocalProvider(
            LocalProfileAvatar provides ProfileAvatarState(
                initials = "AS",
                notificationBell = NotificationBellState(unreadCount = PREVIEW_UNREAD) {},
            ) {},
        ) {
            NotificationBellButton()
        }
    }
}

/** Larger counts show as "99+", as the navigation bar's badges do. */
private const val MAX_BADGE_COUNT = 99

private const val PREVIEW_UNREAD = 3
