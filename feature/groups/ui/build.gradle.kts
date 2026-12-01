plugins {
    alias(libs.plugins.securo.feature.ui)
}

dependencies {
    // Accounts to record a settlement from, category names and icons, and the server's currencies.
    implementation(projects.feature.accounts.repositoryApi)
    implementation(projects.feature.categories.repositoryApi)
    implementation(projects.feature.auth.repositoryApi)
    // Settling up can link a transaction already on your account.
    implementation(projects.feature.transactions.repositoryApi)

    testImplementation(projects.feature.accounts.testing)
    testImplementation(projects.feature.categories.testing)
    testImplementation(projects.feature.auth.testing)
    testImplementation(projects.feature.transactions.testing)
}
