plugins {
    alias(libs.plugins.securo.feature.ui)
}

dependencies {
    // Rules and matching exports and imports.
    implementation(projects.core.files)
    // Rules pick categories, payees and accounts, and name them in summaries.
    implementation(projects.feature.categories.repositoryApi)
    implementation(projects.feature.payees.repositoryApi)
    implementation(projects.feature.accounts.repositoryApi)

    testImplementation(projects.feature.categories.testing)
    testImplementation(projects.feature.payees.testing)
    testImplementation(projects.feature.accounts.testing)
    // The editor key, with the transaction it starts from, survives being saved.
    testImplementation(libs.kotlinx.serialization.json)
}
