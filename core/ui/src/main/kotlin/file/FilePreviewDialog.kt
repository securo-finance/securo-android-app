package com.usesecuro.core.ui.file

import com.usesecuro.core.designsystem.theme.CappedFontScale
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.R
import com.usesecuro.core.ui.topbar.SecuroTopAppBar

/**
 * A file full screen, over everything: an image, or a PDF's pages one under the other, rendered
 * by the caller (`DocumentRenderer`). A spinner while [isLoading]; [failedText] when nothing could
 * be rendered. [actions] go in the top bar (e.g. "Save").
 */
@Composable
fun FilePreviewDialog(
    title: String,
    pages: List<ImageBitmap>,
    isLoading: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    failedText: String = stringResource(R.string.core_ui_file_preview_failed),
    actions: @Composable RowScope.() -> Unit = {},
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        // A window of its own: cap the text like the main window (MainActivity's CappedFontScale).
        CappedFontScale {
            FilePreviewContent(title, pages, isLoading, onClose, modifier, failedText, actions)
        }
    }
}

/** What [FilePreviewDialog] shows, without the dialog window (for previews). */
@Composable
internal fun FilePreviewContent(
    title: String,
    pages: List<ImageBitmap>,
    isLoading: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    failedText: String = stringResource(R.string.core_ui_file_preview_failed),
    actions: @Composable RowScope.() -> Unit = {},
) {
    val dims = MaterialTheme.dims
    Scaffold(
        modifier = modifier,
        topBar = { SecuroTopAppBar(title = title, onBack = onClose, actions = actions) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            when {
                isLoading -> CircularProgressIndicator()
                pages.isEmpty() -> Text(
                    failedText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(dims.spacing.xl),
                )

                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(dims.spacing.s),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.s),
                ) {
                    itemsIndexed(pages) { index, page ->
                        Image(
                            page,
                            // "Page 1 of 1" made no sense for a photo: one page is read by its name.
                            contentDescription = if (pages.size == 1) {
                                title
                            } else {
                                stringResource(
                                    R.string.core_ui_file_preview_page,
                                    index + 1,
                                    pages.size
                                )
                            },
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
