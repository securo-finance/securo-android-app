plugins {
    alias(libs.plugins.securo.android.library)
    alias(libs.plugins.securo.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    buildTypes {
        // The app's local profiling build: like release, but with the debug TLS module (src/debug)
        // so it reaches self-signed test servers. Never shipped (see app/build.gradle.kts).
        create("benchmark") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
        }
    }
    sourceSets {
        getByName("benchmark") {
            kotlin.srcDir("src/debug/kotlin")
        }
    }
}

dependencies {
    api(libs.kotlinx.serialization.json)
    api(libs.okhttp)
    api(libs.retrofit.core)
    implementation(libs.okhttp.logging)
    implementation(libs.retrofit.kotlin.serialization)
    implementation(projects.core.common)
    // bytesAtMost reads through the shared bounded read.
    implementation(projects.core.files)
    api(projects.core.model)
    implementation(projects.core.security)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
}
