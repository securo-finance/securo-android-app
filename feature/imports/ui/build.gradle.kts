plugins {
    alias(libs.plugins.securo.feature.ui)
}

dependencies {
    // Reading the picked statement and saving the template.
    implementation(projects.core.files)
    // The account to import into, and the categories rows can take.
    implementation(projects.feature.accounts.repositoryApi)
    implementation(projects.feature.categories.repositoryApi)

    testImplementation(projects.feature.accounts.testing)
    testImplementation(projects.feature.categories.testing)
}
