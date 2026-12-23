plugins {
    alias(libs.plugins.securo.feature.repository)
}

dependencies {
    implementation(projects.core.datastore)
    implementation(projects.core.security)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(projects.core.network)
    testImplementation(projects.core.testing)
}
