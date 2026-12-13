plugins {
    alias(libs.plugins.securo.feature.ui)
    alias(libs.plugins.screenshot)
}

android {
    // Screens rendered at phone, foldable, tablet and desktop sizes (src/screenshotTest).
    experimentalProperties["android.experimental.enableScreenshotTest"] = true
}

dependencies {
    // The server's configured currencies (public endpoint owned by the auth feature).
    implementation(projects.feature.auth.repositoryApi)
    // "Add transaction" on an account's detail opens the transaction form on that account.
    // "Import statement" on an account's detail opens the import with that account chosen.
    implementation(projects.feature.imports.navigation)
    // The top card's net worth: the current month's dashboard, saved on the device.
    implementation(projects.feature.dashboard.repositoryApi)
    // A loan's lender balance: the category of a debt that grew.
    implementation(projects.feature.categories.repositoryApi)
    // An account's detail lists its latest transactions (saved on the device); a tap opens one.
    implementation(projects.feature.transactions.repositoryApi)
    implementation(projects.feature.transactions.navigation)
    // With no accounts yet, "Connect a bank" opens the bank connection next to "Add account",
    // offered only when the server has a bank provider to connect with.
    implementation(projects.feature.connections.navigation)
    implementation(projects.feature.connections.repositoryApi)
    // A bank-connected account shows its bank's logo, like the web. Bank providers send SVG.
    // Plugin logos come from the user's server: its address and the app's TLS client (PluginLogos).
    implementation(projects.core.datastore)
    implementation(projects.core.network)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.coil.svg)

    testImplementation(projects.feature.auth.testing)
    testImplementation(projects.feature.connections.testing)
    testImplementation(projects.feature.dashboard.testing)
    testImplementation(projects.feature.categories.testing)

    screenshotTestImplementation(libs.screenshot.validation.api)
    screenshotTestImplementation(libs.androidx.compose.ui.tooling)
}
