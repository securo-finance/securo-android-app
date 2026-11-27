plugins {
    alias(libs.plugins.securo.feature.data)
}

dependencies {
    implementation(projects.core.datastore)
    // safeFileName for the file name sent with a statement.
    implementation(projects.core.files)
}
