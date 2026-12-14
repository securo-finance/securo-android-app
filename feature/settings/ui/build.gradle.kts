plugins {
    alias(libs.plugins.securo.feature.ui)
}

android {
    buildFeatures { resValues = true }
    defaultConfig {
        // The Securo servers the app works with (gradle.properties), shown in About.
        resValue(
            "string",
            "feature_settings_ui_minimum_server_version",
            providers.gradleProperty("securo.minimumServer").get(),
        )
        resValue(
            "string",
            "feature_settings_ui_supported_server_version",
            providers.gradleProperty("securo.supportedServer").get(),
        )
        // The hosted Securo (gradle.properties): its accounts are deleted on request by e-mail.
        resValue(
            "string",
            "feature_settings_ui_hosted_server",
            providers.gradleProperty("securo.defaultServer").orElse("").get(),
        )
    }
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
    // Preferences › Account shows the subscription a store charges for, on builds sold in one.
    implementation(projects.feature.onboarding.repositoryApi)
    // The QR code for setting up two-step verification.
    implementation(libs.zxing.core)

    testImplementation(projects.feature.workspaces.testing)
    testImplementation(projects.feature.notifications.testing)

    testImplementation(projects.feature.auth.testing)
    testImplementation(projects.feature.onboarding.testing)
}
