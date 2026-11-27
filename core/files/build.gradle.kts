plugins {
    alias(libs.plugins.securo.android.library)
    alias(libs.plugins.securo.hilt)
}

dependencies {
    // Dispatchers, the application scope, SessionDataCleaner and the byte units.
    implementation(projects.core.common)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    // EncryptedFileStore: streaming AEAD with a Keystore-wrapped keyset (part of its API).
    api(libs.tink.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
