plugins {
    alias(libs.plugins.securo.feature.repository)
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    // The proposals applied from this phone are kept in the encrypted user preferences.
    implementation(projects.core.datastore)
}
