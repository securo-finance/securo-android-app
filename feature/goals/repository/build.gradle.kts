plugins {
    alias(libs.plugins.securo.feature.repository)
}

dependencies {
    // Names of linked accounts for goals changed on the device.
    implementation(projects.feature.accounts.repositoryApi)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(projects.core.datastore)
    testImplementation(projects.core.network)
    testImplementation(projects.core.testing)
    testImplementation(projects.feature.accounts.testing)
}
