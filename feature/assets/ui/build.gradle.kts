plugins {
    alias(libs.plugins.securo.feature.ui)
}

dependencies {
    // CSV import: reading the picked file and saving the template.
    implementation(projects.core.files)
    // The primary currency for totals, and the server's currencies.
    implementation(projects.feature.accounts.repositoryApi)
    implementation(projects.feature.auth.repositoryApi)
    // Ticker logos from the market data provider, like the web.
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    testImplementation(projects.feature.accounts.testing)
    testImplementation(projects.feature.auth.testing)
}
