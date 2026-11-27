plugins {
    alias(libs.plugins.securo.android.library.compose)
}

dependencies {
    api(projects.core.designsystem)

    testImplementation(libs.junit)
}
