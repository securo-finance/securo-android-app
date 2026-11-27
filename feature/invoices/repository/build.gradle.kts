plugins {
    alias(libs.plugins.securo.feature.repository)
}

dependencies {
    testImplementation(libs.kotlinx.serialization.json)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(projects.core.datastore)
    testImplementation(projects.core.network)
    testImplementation(projects.core.testing)
}
