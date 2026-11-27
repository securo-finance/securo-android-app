plugins {
    alias(libs.plugins.securo.feature.repository)
}

dependencies {
    // The last workspace list, kept encrypted so the switcher works offline.
    implementation(projects.core.datastore)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(projects.core.network)
    testImplementation(projects.core.testing)
}
