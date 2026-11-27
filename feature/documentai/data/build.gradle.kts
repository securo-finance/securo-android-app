plugins {
    alias(libs.plugins.securo.feature.data)
}

dependencies {
    // The active server's base URL and session token.
    implementation(projects.core.datastore)
}
