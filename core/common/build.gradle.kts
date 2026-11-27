plugins {
    alias(libs.plugins.securo.jvm.library)
    alias(libs.plugins.securo.hilt)
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    api(libs.kotlinx.datetime)
}
