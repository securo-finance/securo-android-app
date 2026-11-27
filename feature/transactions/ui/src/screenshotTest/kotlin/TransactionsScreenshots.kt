// No package and a short class name on purpose: both are part of the reference images' path,
// src/screenshotTestDebug/reference/Screenshots/Transactions_<size>_<hash>_0.png.
@file:JvmName("Screenshots")

import androidx.compose.runtime.Composable
import com.android.tools.screenshot.PreviewTest
import com.usesecuro.core.ui.preview.ScreenshotPreviews
import com.usesecuro.feature.transactions.ui.TransactionsScreenSample

/**
 * Transactions at phone, foldable, tablet and desktop sizes, in dark mode. Record with
 * `./gradlew :feature:transactions:ui:updateDebugScreenshotTest`, check with `validateDebugScreenshotTest`.
 */
@PreviewTest
@ScreenshotPreviews
@Composable
fun Transactions() {
    TransactionsScreenSample()
}
