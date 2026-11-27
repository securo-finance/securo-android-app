plugins {
    alias(libs.plugins.securo.android.library)
    alias(libs.plugins.securo.hilt)
}

dependencies {
    api(libs.androidx.room.runtime)
    implementation(libs.androidx.sqlite)
    implementation(libs.sqlcipher.android)
    api(projects.core.model)
}
