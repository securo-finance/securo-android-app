// No package and a short class name on purpose: both are part of the reference images' path,
// src/screenshotTestDebug/reference/Screenshots/Transactions_<size>_<hash>_0.png.
@file:JvmName("Screenshots")

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.usesecuro.core.designsystem.theme.LARGEST_FONT_SCALE
import com.usesecuro.core.ui.preview.ScreenshotPreviews
import com.usesecuro.core.ui.preview.ScreenshotSection
import com.usesecuro.core.ui.preview.ScreenshotSectionBar
import com.usesecuro.feature.transactions.ui.TransactionsScreenSample

/**
 * Transactions at phone, foldable, tablet and desktop sizes, in dark mode. Phone sizes show the floating
 * section bar with Accounts selected, as the app does; wide sizes don't (the app shows a rail there).
 * Record with
 * `./gradlew :feature:transactions:ui:updateDebugScreenshotTest`, check with `validateDebugScreenshotTest`.
 */
@PreviewTest
@ScreenshotPreviews
@Composable
fun Transactions() {
    ScreenshotSectionBar(ScreenshotSection.TRANSACTIONS) { contentModifier ->
        Box(contentModifier) { TransactionsScreenSample() }
    }
}

/**
 * Transactions at Android's largest font size on a phone: rows stack the amount under the
 * description instead of squeezing it, and nothing is cut off.
 */
@PreviewTest
@Preview(name = "phone", fontScale = LARGEST_FONT_SCALE, device = Devices.PHONE, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun TransactionsLargestText() {
    TransactionsScreenSample()
}
