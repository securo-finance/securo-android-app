plugins {
    alias(libs.plugins.securo.android.library)
    alias(libs.plugins.securo.hilt)
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(projects.core.common)

    testImplementation(libs.turbine)
}
