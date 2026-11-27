plugins {
    alias(libs.plugins.securo.feature.ui)
    alias(libs.plugins.screenshot)
}

android {
    // Screens rendered at phone, foldable, tablet and desktop sizes (src/screenshotTest).
    experimentalProperties["android.experimental.enableScreenshotTest"] = true
}

dependencies {
    // Category picker options.
    implementation(projects.feature.categories.repositoryApi)
    // A budget's transactions open the transactions list filtered to its category.
    implementation(projects.feature.transactions.navigation)

    testImplementation(projects.feature.categories.testing)

    screenshotTestImplementation(libs.screenshot.validation.api)
    screenshotTestImplementation(libs.androidx.compose.ui.tooling)
}
