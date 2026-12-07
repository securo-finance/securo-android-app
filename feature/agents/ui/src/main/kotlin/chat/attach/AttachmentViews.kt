package com.usesecuro.feature.agents.ui.chat.attach

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.component.loadingSemantics
import com.usesecuro.core.designsystem.component.shimmer
import com.usesecuro.core.designsystem.component.shimmerTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.files.formatFileSize
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.core.ui.sheet.SheetAction
import com.usesecuro.core.ui.sheet.SheetItems
import com.usesecuro.core.ui.sheet.SheetTitle
import com.usesecuro.feature.agents.repositoryapi.AttachmentKind
import com.usesecuro.feature.agents.repositoryapi.ChatAttachment
import com.usesecuro.feature.agents.ui.R

/** Where a file for the agent comes from: a photo taken now (a receipt on the table), the gallery, or a PDF. */
internal enum class AttachSource { CAMERA, GALLERY, PDF }

/** The three ways to attach, in the order they are used most: a receipt is usually photographed on the spot. */
@Composable
internal fun AttachSheet(onPick: (AttachSource) -> Unit, onDismiss: () -> Unit) {
    SecuroBottomSheet(onDismiss = onDismiss) {
        SheetTitle(stringResource(R.string.feature_agents_ui_attach))
        SheetItems {
            SheetAction(Icons.Rounded.PhotoCamera, stringResource(R.string.feature_agents_ui_attach_camera), onClick = { onPick(AttachSource.CAMERA) })
            SheetAction(Icons.Rounded.PhotoLibrary, stringResource(R.string.feature_agents_ui_attach_gallery), onClick = { onPick(AttachSource.GALLERY) })
            SheetAction(Icons.Rounded.PictureAsPdf, stringResource(R.string.feature_agents_ui_attach_pdf), onClick = { onPick(AttachSource.PDF) })
        }
    }
}

/**
 * The files waiting to go with the next message, above the field: a photo as its own picture (what
 * the agent will see), a PDF as its name and size, each with its own remove button. While one is
 * being read a shimmer holds its place, so the row doesn't jump when it arrives.
 */
@Composable
internal fun PendingFiles(
    files: List<ChatAttachment>,
    preparing: Int,
    thumbnails: Map<String, ImageBitmap>,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val listLabel = stringResource(R.string.feature_agents_ui_attach_list)
    Row(
        modifier
            .horizontalScroll(rememberScrollState())
            .animateContentSize()
            .semantics { contentDescription = listLabel },
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        files.forEach { file ->
            val thumbnail = file.id?.let(thumbnails::get)
            // The x sits on the file's corner, half over it, so it reads as "take this one off" and
            // never hides what the photo shows; the room it hangs into is kept around the file.
            Box {
                Box(Modifier.padding(top = dims.spacing.s, end = dims.spacing.s)) {
                    if (thumbnail != null) PhotoTile(thumbnail, file.name) else FileChip(file)
                }
                RemoveBadge(
                    file.name,
                    onClick = { file.id?.let(onRemove) },
                    modifier = Modifier.align(Alignment.TopEnd).offset(x = dims.spacing.m, y = -dims.spacing.m),
                )
            }
        }
        repeat(preparing) {
            Box(
                Modifier
                    .padding(top = dims.spacing.s, end = dims.spacing.s)
                    .size(dims.component.chatPhoto)
                    .shimmer(shimmerTheme(), MaterialTheme.shapes.medium)
                    .loadingSemantics(),
            )
        }
    }
}

/** The files a sent question carried, inside its bubble: its photos, then its PDFs by name. */
@Composable
internal fun SentFiles(files: List<ChatAttachment>, thumbnails: Map<String, ImageBitmap>, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Column(modifier, verticalArrangement = Arrangement.spacedBy(dims.spacing.xs), horizontalAlignment = Alignment.End) {
        files.forEach { file ->
            val thumbnail = file.id?.let(thumbnails::get)
            if (thumbnail != null) PhotoTile(thumbnail, file.name) else FileChip(file, onPrimary = true)
        }
    }
}

@Composable
private fun PhotoTile(thumbnail: ImageBitmap, name: String) {
    val dims = MaterialTheme.dims
    Image(
        bitmap = thumbnail,
        contentDescription = name,
        contentScale = ContentScale.Crop,
        modifier = Modifier.size(dims.component.chatPhoto).clip(MaterialTheme.shapes.medium),
    )
}

/** A file without a picture here (a PDF, or a photo sent from another device): its icon, name and size. */
@Composable
private fun FileChip(file: ChatAttachment, onPrimary: Boolean = false) {
    val dims = MaterialTheme.dims
    val colors = MaterialTheme.colorScheme
    Surface(
        color = if (onPrimary) colors.primary.copy(alpha = CHIP_ON_PRIMARY_ALPHA) else colors.surfaceContainerHigh,
        contentColor = if (onPrimary) colors.onPrimaryContainer else colors.onSurface,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            Modifier.padding(start = dims.spacing.m, end = dims.spacing.l, top = dims.spacing.s, bottom = dims.spacing.s),
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (file.kind == AttachmentKind.PDF) Icons.Rounded.PictureAsPdf else Icons.Rounded.Image,
                contentDescription = null,
                tint = if (file.kind == AttachmentKind.PDF) colors.error else colors.primary,
                modifier = Modifier.size(dims.icon.regular),
            )
            Column {
                Text(
                    file.name,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                    modifier = Modifier.widthIn(max = dims.component.chatFileNameWidth),
                )
                if (file.sizeBytes > 0) {
                    Text(
                        formatFileSize(file.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** A small round x on the file's corner; its touch target is the full 48 dp, around the badge. */
@Composable
private fun RemoveBadge(name: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    IconButton(onClick = onClick, modifier = modifier.padding(dims.spacing.none)) {
        Box(
            Modifier
                .size(dims.icon.regular)
                .background(MaterialTheme.colorScheme.inverseSurface, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = stringResource(R.string.feature_agents_ui_attach_remove, name),
                tint = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier.size(dims.icon.extraSmall),
            )
        }
    }
}

/** What the snackbar says for a refused file: the web's own sentences. */
internal val AttachProblem.messageRes: Int
    get() = when (this) {
        AttachProblem.TYPE -> R.string.feature_agents_ui_attach_error_type
        AttachProblem.COUNT -> R.string.feature_agents_ui_attach_error_count
        AttachProblem.SIZE -> R.string.feature_agents_ui_attach_error_size
        AttachProblem.UNREADABLE -> R.string.feature_agents_ui_attach_error_unreadable
        AttachProblem.NO_CAMERA -> R.string.feature_agents_ui_attach_error_no_camera
    }

private const val CHIP_ON_PRIMARY_ALPHA = 0.12f
