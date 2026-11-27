plugins {
    alias(libs.plugins.securo.feature.ui)
}

dependencies {
    // Category names and icons for recent transactions, and the primary currency for totals.
    implementation(projects.feature.categories.repositoryApi)
    implementation(projects.feature.accounts.repositoryApi)

    testImplementation(projects.feature.categories.testing)
    testImplementation(projects.feature.accounts.testing)
}
