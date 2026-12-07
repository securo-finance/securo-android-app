plugins {
    alias(libs.plugins.securo.feature.ui)
}

dependencies {
    // The agent's charts arrive as JSON inside its answer (`securo-chart` blocks).
    implementation(libs.kotlinx.serialization.json)
}
