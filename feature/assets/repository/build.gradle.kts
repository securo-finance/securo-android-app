plugins {
    alias(libs.plugins.securo.feature.repository)
}

dependencies {
    // The primary currency, for converted values.
    implementation(projects.feature.accounts.repositoryApi)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(projects.core.datastore)
    testImplementation(projects.core.network)
    testImplementation(projects.core.testing)
    testImplementation(projects.feature.accounts.testing)
}
