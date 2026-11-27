plugins {
    alias(libs.plugins.securo.feature.repository)
}

dependencies {
    implementation(projects.core.datastore)
    implementation(projects.core.security)
}
