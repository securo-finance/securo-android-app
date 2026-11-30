// No package and a short class name on purpose: both are part of the reference images' path,
// src/screenshotTestDebug/reference/Screenshots/Reports_<size>_<hash>_0.png.
@file:JvmName("Screenshots")

import androidx.compose.runtime.Composable
import com.android.tools.screenshot.PreviewTest
import com.usesecuro.core.ui.preview.ScreenshotPreviews
import com.usesecuro.feature.reports.ui.ReportsScreenSample

/**
 * Reports at phone, foldable, tablet and desktop sizes, in dark mode. No floating section bar:
 * the app opens Reports from Setup and hides the bar over it. Record with
 * `./gradlew :feature:reports:ui:updateDebugScreenshotTest`, check with `validateDebugScreenshotTest`.
 */
@PreviewTest
@ScreenshotPreviews
@Composable
fun Reports() {
    ReportsScreenSample()
}
