plugins {
    alias(libs.plugins.securo.android.library)
    alias(libs.plugins.securo.hilt)
}

dependencies {
    api(projects.core.syncApi)
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.work.ktx)
    implementation(projects.core.common)
    implementation(projects.core.connectivity)
    // A pass blocked by a proxy isn't retried (ProxyBlock).
    implementation(projects.core.network)
    // SyncActivity pins its work to the active workspace.
    implementation(projects.core.session)

    ksp(libs.androidx.hilt.compiler)
}
