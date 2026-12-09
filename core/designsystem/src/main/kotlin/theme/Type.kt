package com.usesecuro.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import com.usesecuro.core.designsystem.R

/** Every weight the app sets; each one is an instance of the bundled variable font. */
private val GeistWeights = listOf(
    FontWeight.Light,
    FontWeight.Normal,
    FontWeight.Medium,
    FontWeight.SemiBold,
    FontWeight.Bold,
    FontWeight.ExtraBold,
)

/**
 * Geist, the web app's typeface (SIL OFL 1.1), from one variable font file. Scripts it lacks
 * (Greek, Hebrew, Devanagari, CJK) fall back to the system font glyph by glyph, as on the web.
 */
val GeistFontFamily: FontFamily = FontFamily(
    GeistWeights.map { weight ->
        Font(
            resId = R.font.geist,
            weight = weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
        )
    },
)

/**
 * Material 3 type scale set in Geist, tracked as on the web: headlines tight (-0.035em), the
 * rest at the font's own spacing (Material's +0.1–0.5sp was tuned for Roboto). Sizes stay in sp,
 * so text follows the phone's font size.
 */
internal val SecuroTypography: Typography = Typography().run {
    fun TextStyle.geist() = copy(fontFamily = GeistFontFamily, letterSpacing = 0.em)
    fun TextStyle.tight() = copy(fontFamily = GeistFontFamily, letterSpacing = (-0.035).em)
    copy(
        displayLarge = displayLarge.tight(),
        displayMedium = displayMedium.tight(),
        displaySmall = displaySmall.tight(),
        headlineLarge = headlineLarge.tight(),
        headlineMedium = headlineMedium.tight(),
        headlineSmall = headlineSmall.tight(),
        titleLarge = titleLarge.geist(),
        titleMedium = titleMedium.geist(),
        titleSmall = titleSmall.geist(),
        bodyLarge = bodyLarge.geist(),
        bodyMedium = bodyMedium.geist(),
        bodySmall = bodySmall.geist(),
        labelLarge = labelLarge.geist(),
        labelMedium = labelMedium.geist(),
        labelSmall = labelSmall.geist(),
    )
}

/** Tabular figures so amounts line up in lists. Apply to every money text. */
val TextStyle.tabularNumbers: TextStyle
    get() = copy(fontFeatureSettings = "tnum")
