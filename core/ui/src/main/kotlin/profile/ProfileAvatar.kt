package com.usesecuro.core.ui.profile

import com.usesecuro.core.designsystem.theme.AtDefaultSize
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.R

/**
 * The signed-in user's avatar for the section top bars. [initials] is `null` until the profile is
 * known (e.g. first start offline); a person icon stands in.
 */
@Immutable
data class ProfileAvatarState(
    val initials: String?,
    /** The active workspace's color, ringed around the avatar; `null` with a single workspace. */
    val ring: Color? = null,
    /** The active workspace's name, under the section's title; `null` with a single workspace or until it's known. */
    val workspaceName: String? = null,
    /** On wide windows the navigation rail shows the avatar and the bell, so the top bars leave them out. */
    val shownInRail: Boolean = false,
    /** The notifications bell beside the avatar; `null` when the server has no notifications (before 0.23). */
    val notificationBell: NotificationBellState? = null,
    /** The agent button beside the bell; `null` when the server runs without agents. */
    val agentButton: AgentButtonState? = null,
    /** Opens transaction search from a section bar's Search button; `null` hides the button. */
    val onSearch: (() -> Unit)? = null,
    val onClick: () -> Unit,
)

/** Provided by the app shell on the main sections; `null` elsewhere, where no avatar is shown. */
@Suppress("ComposeCompositionLocalUsage") // Read across the whole tree, like Material's own locals.
val LocalProfileAvatar = staticCompositionLocalOf<ProfileAvatarState?> { null }

/**
 * Top bar action: the user's initials in a circle, opening Preferences. Nothing outside the main
 * sections, and nothing in a top bar while the rail shows it ([inRail] for the rail's own).
 */
@Composable
fun ProfileAvatarButton(modifier: Modifier = Modifier, inRail: Boolean = false) {
    val dims = MaterialTheme.dims
    val state = LocalProfileAvatar.current ?: return
    if (state.shownInRail != inRail) return
    val description = stringResource(R.string.core_ui_profile)
    // The initials fill a fixed circle: the display and font size settings don't enlarge it.
    AtDefaultSize {
        IconButton(
            onClick = state.onClick,
            modifier = modifier.semantics { contentDescription = description }) {
            Box(
                modifier = Modifier
                    .size(dims.avatar.small)
                    .then(
                        if (state.ring != null) Modifier.border(
                            dims.border.selected,
                            state.ring,
                            CircleShape
                        ) else Modifier
                    )
                    .padding(if (state.ring != null) dims.border.selected else 0.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (state.initials != null) {
                    Text(
                        text = state.initials,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        // The button is announced as "Profile and preferences", not as the letters.
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                } else {
                    Icon(
                        Icons.Rounded.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(dims.icon.regular),
                    )
                }
            }
        }
    }
}

/**
 * Up to two letters for an avatar: "Alex Silva" becomes "AS" and "Alex" becomes "A". Without a
 * name, the email's local part is used ("alex.silva@example.com" becomes "AS"); `null` when
 * neither gives any letter.
 */
fun initialsOf(name: String?, email: String?): String? {
    val words = name?.trim()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }.orEmpty()
    if (words.isNotEmpty()) {
        val letters = if (words.size >= MAX_INITIALS) "${words.first().first()}${
            words.last().first()
        }" else "${words.first().first()}"
        return letters.uppercase()
    }
    val local = email?.substringBefore('@')?.takeIf { it.isNotBlank() } ?: return null
    val parts = local.split('.', '_', '-', '+').filter { it.isNotBlank() }
    return (if (parts.size >= MAX_INITIALS) "${parts[0].first()}${parts[1].first()}" else local.take(
        MAX_INITIALS
    )).uppercase()
}

@Preview
@Composable
private fun ProfileAvatarButtonPreview() {
    SecuroTheme {
        CompositionLocalProvider(
            LocalProfileAvatar provides ProfileAvatarState(
                "AS",
                ring = Color(PREVIEW_RING)
            ) {}) {
            ProfileAvatarButton()
        }
    }
}

private const val PREVIEW_RING = 0xFF6366F1

/** Initials are the first and last name's letters, so at most two. */
private const val MAX_INITIALS = 2
