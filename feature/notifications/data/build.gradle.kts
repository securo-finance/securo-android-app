plugins {
    alias(libs.plugins.securo.feature.data)
}

dependencies {
    implementation(projects.core.datastore)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(projects.core.testing)
}
