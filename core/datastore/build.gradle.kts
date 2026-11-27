plugins {
    alias(libs.plugins.securo.android.library)
    alias(libs.plugins.securo.hilt)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(projects.core.model)
    implementation(libs.androidx.dataStore)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.tink.android)
    implementation(projects.core.common)
}
