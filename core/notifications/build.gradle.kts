plugins {
    alias(libs.plugins.securo.android.library)
    alias(libs.plugins.securo.hilt)
}

dependencies {
    // Money, in the alerts' text.
    api(projects.core.model)
    implementation(libs.androidx.core.ktx)
    implementation(projects.core.common)
}
