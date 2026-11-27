plugins {
    alias(libs.plugins.securo.feature.ui)
}

dependencies {
    // Document-reading settings: the owner picks the LLM connection (Securo 0.22).
    implementation(projects.feature.documentai.repositoryApi)

    testImplementation(projects.feature.documentai.testing)
}
