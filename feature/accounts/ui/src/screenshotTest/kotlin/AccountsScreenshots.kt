// No package and a short class name on purpose: both are part of the reference images' path,
// src/screenshotTestDebug/reference/Screenshots/Accounts_<size>_<hash>_0.png.
@file:JvmName("Screenshots")

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import com.android.tools.screenshot.PreviewTest
import com.usesecuro.core.ui.preview.ScreenshotPreviews
import com.usesecuro.core.ui.preview.ScreenshotSection
import com.usesecuro.core.ui.preview.ScreenshotSectionBar
import com.usesecuro.feature.accounts.ui.list.AccountsScreenEmptySample
import com.usesecuro.feature.accounts.ui.list.AccountsScreenSample

/**
 * Accounts at phone, foldable, tablet and desktop sizes, in dark mode. Phone sizes show the floating
 * section bar with Accounts selected, as the app does; wide sizes don't (the app shows a rail there).
 * Record with
 * `./gradlew :feature:accounts:ui:updateDebugScreenshotTest`, check with `validateDebugScreenshotTest`.
 */
@PreviewTest
@ScreenshotPreviews
@Composable
fun Accounts() {
    ScreenshotSectionBar(ScreenshotSection.WEALTH) { contentModifier ->
        Box(contentModifier) { AccountsScreenSample() }
    }
}

/** No accounts yet: "Connect a bank" and "Add account" side by side. */
@PreviewTest
@ScreenshotPreviews
@Composable
fun AccountsEmpty() {
    ScreenshotSectionBar(ScreenshotSection.WEALTH) { contentModifier ->
        Box(contentModifier) { AccountsScreenEmptySample() }
    }
}

/** No accounts yet on a server with no bank provider: "Add account" alone, nothing said about why. */
@PreviewTest
@ScreenshotPreviews
@Composable
fun AccountsEmptyNoBank() {
    ScreenshotSectionBar(ScreenshotSection.WEALTH) { contentModifier ->
        Box(contentModifier) { AccountsScreenEmptySample(canConnectBank = false) }
    }
}
