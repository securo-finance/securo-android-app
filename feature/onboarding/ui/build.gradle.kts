plugins {
    alias(libs.plugins.securo.feature.ui)
}

dependencies {
    // Reading the picked client certificate file.
    implementation(projects.core.files)
}
