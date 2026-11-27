plugins {
    alias(libs.plugins.securo.android.library)
    alias(libs.plugins.securo.hilt)
}

dependencies {
    api(libs.androidx.biometric)
    api(libs.androidx.fragment.ktx)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.tink.android)
    api(projects.core.model)
    implementation(projects.core.common)

    testImplementation(projects.core.testing)
}
