plugins {
    alias(libs.plugins.securo.feature.ui)
    alias(libs.plugins.screenshot)
}

android {
    // The store build's subscribe steps, rendered at phone, foldable, tablet and desktop sizes.
    experimentalProperties["android.experimental.enableScreenshotTest"] = true
    buildFeatures { resValues = true }
    defaultConfig {
        // The hosted Securo the welcome screen signs in to (gradle.properties); empty hides it.
        resValue(
            "string",
            "feature_onboarding_ui_default_server",
            providers.gradleProperty("securo.defaultServer").orElse("").get(),
        )
    }
}

dependencies {
    // Asking for the local network before connecting to a server on it.
    implementation(projects.core.connectivity)
    // Reading the picked client certificate file.
    implementation(projects.core.files)
    // Signing in right after the first password is set, so it isn't typed twice.
    implementation(projects.feature.auth.repositoryApi)
    testImplementation(projects.feature.auth.testing)

    screenshotTestImplementation(libs.screenshot.validation.api)
    screenshotTestImplementation(libs.androidx.compose.ui.tooling)
}
