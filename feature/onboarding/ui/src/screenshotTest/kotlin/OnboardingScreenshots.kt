// No package and a short class name on purpose: both are part of the reference images' path,
// src/screenshotTestDebug/reference/Screenshots/Onboarding<Step>_<size>_<hash>_0.png.
@file:JvmName("Screenshots")

import androidx.compose.runtime.Composable
import com.android.tools.screenshot.PreviewTest
import com.usesecuro.core.ui.preview.ScreenshotPreviews
import com.usesecuro.feature.onboarding.ui.OnboardingAccountReadySample
import com.usesecuro.feature.onboarding.ui.OnboardingEmailSample
import com.usesecuro.feature.onboarding.ui.OnboardingPasswordLinkLostSample
import com.usesecuro.feature.onboarding.ui.OnboardingPlansSample
import com.usesecuro.feature.onboarding.ui.OnboardingWelcomeSellingSample

/**
 * The store build's way in, from "Try it free" to an open account, in dark mode at every size.
 * Record with `./gradlew :feature:onboarding:ui:updateDebugScreenshotTest`.
 */
@PreviewTest
@ScreenshotPreviews
@Composable
fun OnboardingWelcome() {
    OnboardingWelcomeSellingSample()
}

@PreviewTest
@ScreenshotPreviews
@Composable
fun OnboardingPlans() {
    OnboardingPlansSample()
}

@PreviewTest
@ScreenshotPreviews
@Composable
fun OnboardingEmail() {
    OnboardingEmailSample()
}

@PreviewTest
@ScreenshotPreviews
@Composable
fun OnboardingAccountReady() {
    OnboardingAccountReadySample()
}

@PreviewTest
@ScreenshotPreviews
@Composable
fun OnboardingPasswordLinkLost() {
    OnboardingPasswordLinkLostSample()
}
