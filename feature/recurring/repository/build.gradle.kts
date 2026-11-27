plugins {
    alias(libs.plugins.securo.feature.repository)
}

dependencies {
    // Account and category names, the account's currency for new rules.
    implementation(projects.feature.accounts.repositoryApi)
    implementation(projects.feature.categories.repositoryApi)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(projects.core.datastore)
    testImplementation(projects.core.network)
    testImplementation(projects.core.testing)
    testImplementation(projects.feature.accounts.testing)
    testImplementation(projects.feature.categories.testing)
}
