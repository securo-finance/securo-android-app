plugins {
    alias(libs.plugins.securo.feature.ui)
}

dependencies {
    // The backup export streams into the file the user picked.
    implementation(projects.core.files)
    implementation(projects.core.security)
    // Sign out, change server and app lock belong to the auth feature.
    implementation(projects.feature.auth.repositoryApi)
    // Preferences opens the notification settings, when the server has notifications.
    implementation(projects.feature.notifications.navigation)
    implementation(projects.feature.notifications.repositoryApi)
    // Preferences opens the workspace switcher.
    implementation(projects.feature.workspaces.navigation)
    implementation(projects.feature.workspaces.repositoryApi)
    // The Organize section opens the screens that set the workspace up.
    implementation(projects.feature.categories.navigation)
    implementation(projects.feature.payees.navigation)
    implementation(projects.feature.rules.navigation)
    implementation(projects.feature.imports.navigation)
    implementation(projects.feature.connections.navigation)
    // The QR code for setting up two-step verification.
    implementation(libs.zxing.core)

    testImplementation(projects.feature.workspaces.testing)
    testImplementation(projects.feature.notifications.testing)

    testImplementation(projects.feature.auth.testing)
}
