plugins {
    alias(libs.plugins.securo.feature.ui)
    alias(libs.plugins.screenshot)
}

android {
    // Screens rendered at phone, foldable, tablet and desktop sizes (src/screenshotTest).
    experimentalProperties["android.experimental.enableScreenshotTest"] = true
}

dependencies {
    // The account filter's checklist.
    implementation(projects.feature.accounts.repositoryApi)

    testImplementation(projects.feature.accounts.testing)

    screenshotTestImplementation(libs.screenshot.validation.api)
    screenshotTestImplementation(libs.androidx.compose.ui.tooling)
}
