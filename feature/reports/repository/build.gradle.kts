plugins {
    alias(libs.plugins.securo.feature.repository)
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    // The report ranges are kept in the encrypted user preferences.
    implementation(projects.core.datastore)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(projects.core.network)
    testImplementation(projects.core.testing)
}
