package com.usesecuro.core.ui.file

import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.files.formatFileSize
import com.usesecuro.core.ui.R

/** What to tell the user about a [problem] with a file; [limitBytes] names the size limit when known. */
@Composable
@ReadOnlyComposable
fun fileProblemText(problem: FileProblem, limitBytes: Long? = null): String = when (problem) {
    FileProblem.UNREADABLE -> stringResource(R.string.core_ui_file_unreadable)
    FileProblem.EMPTY -> stringResource(R.string.core_ui_file_empty)
    FileProblem.TOO_LARGE -> limitBytes?.let {
        stringResource(
            R.string.core_ui_file_too_large_limit,
            formatFileSize(it)
        )
    }
        ?: stringResource(R.string.core_ui_file_too_large)

    FileProblem.NOT_ALLOWED -> stringResource(R.string.core_ui_file_not_allowed)
    FileProblem.WRONG_CONTENT -> stringResource(R.string.core_ui_file_wrong_content)
    FileProblem.WRITE_FAILED -> stringResource(R.string.core_ui_file_write_failed)
    FileProblem.NO_SPACE -> stringResource(R.string.core_ui_file_no_space)
    FileProblem.LOST -> stringResource(R.string.core_ui_file_lost)
}
