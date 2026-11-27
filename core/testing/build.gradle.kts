plugins {
    alias(libs.plugins.securo.android.library)
}

dependencies {
    api(libs.junit)
    api(libs.kotlinx.coroutines.test)
    api(libs.turbine)
    api(projects.core.connectivity)
    api(projects.core.datastore)
    api(projects.core.files)
    api(projects.core.security)
    api(projects.core.syncApi)
}
