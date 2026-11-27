package com.usesecuro.core.ui.file

import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.common.unit.BYTES_PER_MB
import com.usesecuro.core.files.PickProblem
import com.usesecuro.core.files.PickRules
import com.usesecuro.core.ui.R

/**
 * What to tell the user about a picked [filename] refused for [problem] under [rules];
 * [countText] says the limit on the number of files in the caller's words ("A transaction can
 * have at most 10 attachments").
 */
@Composable
@ReadOnlyComposable
fun pickProblemText(
    problem: PickProblem,
    filename: String,
    rules: PickRules,
    countText: String
): String = when (problem) {
    PickProblem.TYPE -> stringResource(
        R.string.core_ui_pick_problem_type,
        filename,
        rules.extensions.joinToString(", ")
    )

    PickProblem.CONTENT -> stringResource(R.string.core_ui_pick_problem_content, filename)
    PickProblem.SIZE -> stringResource(
        R.string.core_ui_pick_problem_size,
        filename,
        rules.maxFileSizeBytes / BYTES_PER_MB
    )

    PickProblem.COUNT -> countText
    PickProblem.EMPTY -> stringResource(R.string.core_ui_pick_problem_empty, filename)
    PickProblem.UNREADABLE -> stringResource(R.string.core_ui_pick_problem_unreadable, filename)
}
