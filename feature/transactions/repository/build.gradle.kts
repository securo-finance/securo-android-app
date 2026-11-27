plugins {
    alias(libs.plugins.securo.feature.repository)
}

dependencies {
    // Account names and currencies, category names and colors.
    implementation(projects.feature.accounts.repositoryApi)
    implementation(projects.feature.categories.repositoryApi)
    // Attachments queued for transactions not on Securo yet, kept encrypted.
    implementation(projects.core.files)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(projects.core.datastore)
    testImplementation(projects.core.network)
    testImplementation(projects.core.testing)
    testImplementation(projects.feature.accounts.testing)
    testImplementation(projects.feature.categories.testing)
}
