plugins {
    alias(libs.plugins.securo.feature.data)
}

dependencies {
    implementation(projects.core.datastore)
}
