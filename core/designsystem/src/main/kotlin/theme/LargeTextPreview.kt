package com.usesecuro.core.designsystem.theme

import androidx.compose.ui.tooling.preview.Preview

/** A phone narrowed by a large "Display size" setting (about 410 dp at the default size). */
const val LARGE_DISPLAY_WIDTH_DP = 320

/**
 * The worst case the app follows: the largest text ([MAX_FONT_SCALE]) on a phone narrowed by a
 * large display size. Put it on each screen's preview next to `@PreviewLightDark`, so rows that
 * squeeze or break show in Android Studio.
 */
@Preview(name = "Large text", fontScale = MAX_FONT_SCALE, widthDp = LARGE_DISPLAY_WIDTH_DP)
annotation class LargeTextPreview
