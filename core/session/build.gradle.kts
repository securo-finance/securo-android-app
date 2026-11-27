plugins {
    alias(libs.plugins.securo.android.library)
    alias(libs.plugins.securo.hilt)
}

dependencies {
    api(projects.core.model)
    api(projects.core.security)
    implementation(libs.androidx.lifecycle.process)
    api(projects.core.common)
    implementation(projects.core.datastore)
    // SessionManager implements core:network's SessionTokenProvider, so callers need it too.
    api(projects.core.network)

    testImplementation(libs.turbine)
    testImplementation(projects.core.testing)
}
