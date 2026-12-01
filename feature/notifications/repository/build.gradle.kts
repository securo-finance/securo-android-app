plugins {
    alias(libs.plugins.securo.feature.repository)
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    // Posting on the phone: Budget alerts and Hide amounts.
    implementation(projects.core.datastore)
}
