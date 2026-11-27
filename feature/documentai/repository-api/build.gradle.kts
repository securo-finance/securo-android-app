plugins {
    alias(libs.plugins.securo.feature.repository.api)
}

dependencies {
    // BYTES_PER_MB for the file-size limit default.
    implementation(projects.core.common)
}
