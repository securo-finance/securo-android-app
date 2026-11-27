plugins {
    alias(libs.plugins.securo.feature.repository.api)
}

dependencies {
    // BYTES_PER_MB for the attachment size limit.
    implementation(projects.core.common)
}
