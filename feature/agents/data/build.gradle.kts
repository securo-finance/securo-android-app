plugins {
    alias(libs.plugins.securo.feature.data)
}

dependencies {
    // The active server's base URL and session token.
    implementation(projects.core.datastore)
    implementation(libs.okhttp)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(projects.core.testing)
}
