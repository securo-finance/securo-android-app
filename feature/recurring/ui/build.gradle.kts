plugins {
    alias(libs.plugins.securo.feature.ui)
}

dependencies {
    // Account and category choices, and the primary currency for monthly totals.
    implementation(projects.feature.accounts.repositoryApi)
    implementation(projects.feature.categories.repositoryApi)
    // The currencies the server accepts, for the currency picker.
    implementation(projects.feature.auth.repositoryApi)

    testImplementation(projects.feature.accounts.testing)
    testImplementation(projects.feature.categories.testing)
    testImplementation(projects.feature.auth.testing)
}
