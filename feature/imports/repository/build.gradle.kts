plugins {
    alias(libs.plugins.securo.feature.repository)
}

dependencies {
    // "Read with AI": read a PDF or photo statement through the workspace's LLM connection.
    implementation(projects.feature.documentai.repositoryApi)

    testImplementation(libs.kotlinx.serialization.json)
    testImplementation(projects.feature.documentai.testing)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(projects.core.datastore)
    testImplementation(projects.core.network)
    testImplementation(projects.core.testing)
}
