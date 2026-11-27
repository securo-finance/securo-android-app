package com.usesecuro.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.em

/**
 * Material 3 type scale with the web app's tight headline tracking (-0.035em). The Geist font
 * files are added to `res/font` later; until then the system sans-serif is used.
 */
internal val SecuroTypography: Typography = Typography().run {
    fun TextStyle.tight() = copy(letterSpacing = (-0.035).em)
    copy(
        displayLarge = displayLarge.tight(),
        displayMedium = displayMedium.tight(),
        displaySmall = displaySmall.tight(),
        headlineLarge = headlineLarge.tight(),
        headlineMedium = headlineMedium.tight(),
        headlineSmall = headlineSmall.tight(),
    )
}

/** Tabular figures so amounts line up in lists. Apply to every money text. */
val TextStyle.tabularNumbers: TextStyle
    get() = copy(fontFeatureSettings = "tnum")
