plugins {
    alias(libs.plugins.securo.feature.ui)
}

dependencies {
    // The agent's charts arrive as JSON inside its answer (`securo-chart` blocks).
    implementation(libs.kotlinx.serialization.json)
    // Photos and PDFs attached to a question are read through the app's document access.
    implementation(projects.core.files)
}
