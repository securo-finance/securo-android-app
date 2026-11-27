plugins {
    alias(libs.plugins.securo.feature.ui)
}

dependencies {
    // "Lock the Taxes & Fees category" (Preferences).
    implementation(projects.feature.settings.repositoryApi)
    testImplementation(projects.feature.settings.testing)
}
