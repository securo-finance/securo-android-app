plugins {
    alias(libs.plugins.securo.feature.data)
}

dependencies {
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
}
