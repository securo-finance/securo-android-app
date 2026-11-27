package com.usesecuro.securoapp.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.mikepenz.aboutlibraries.ui.compose.LibraryDefaults
import com.mikepenz.aboutlibraries.ui.compose.android.produceLibraries
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer
import com.mikepenz.aboutlibraries.ui.compose.m3.style.m3VariantColors
import com.usesecuro.securoapp.R

/**
 * Libraries and licenses collected at build time by the AboutLibraries plugin, in the app's colors:
 * rows on the page background (the library's default is the raised surface) and license badges in
 * the secondary container, like the app's other badges (its default tints each license its own hue).
 */
@Composable
internal fun OpenSourceLicenses(modifier: Modifier = Modifier) {
    val libraries by produceLibraries(R.raw.aboutlibraries)
    val colors = MaterialTheme.colorScheme
    LibrariesContainer(
        libraries,
        modifier,
        variantColors = LibraryDefaults.m3VariantColors(
            rowBackground = colors.background,
            licenseBadgeContainer = colors.secondaryContainer,
            licenseBadgeContent = colors.onSecondaryContainer,
        ),
    )
}
