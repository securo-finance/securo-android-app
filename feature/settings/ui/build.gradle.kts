plugins {
    alias(libs.plugins.securo.feature.ui)
}

dependencies {
    // The backup export streams into the file the user picked.
    implementation(projects.core.files)
    implementation(projects.core.security)
    // Sign out, change server and app lock belong to the auth feature.
    implementation(projects.feature.auth.repositoryApi)
    // Preferences opens the workspace switcher.
    implementation(projects.feature.workspaces.navigation)
    implementation(projects.feature.workspaces.repositoryApi)
    // The QR code for setting up two-step verification.
    implementation(libs.zxing.core)

    testImplementation(projects.feature.workspaces.testing)

    testImplementation(projects.feature.auth.testing)
}
