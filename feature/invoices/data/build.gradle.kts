plugins {
    alias(libs.plugins.securo.feature.data)
}

dependencies {
    // The server's address, for share links.
    implementation(projects.core.datastore)
}
