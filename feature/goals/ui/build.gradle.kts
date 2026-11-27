plugins {
    alias(libs.plugins.securo.feature.ui)
}

dependencies {
    // Accounts to track, the primary currency, and the server's currencies.
    implementation(projects.feature.accounts.repositoryApi)
    implementation(projects.feature.auth.repositoryApi)
    // Assets and wallets a goal can follow.
    implementation(projects.feature.assets.repositoryApi)

    testImplementation(projects.feature.accounts.testing)
    testImplementation(projects.feature.auth.testing)
    testImplementation(projects.feature.assets.testing)
}
