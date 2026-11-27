plugins {
    alias(libs.plugins.securo.feature.repository)
}

dependencies {
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(projects.core.datastore)
    testImplementation(projects.core.network)
    testImplementation(projects.core.testing)
}
