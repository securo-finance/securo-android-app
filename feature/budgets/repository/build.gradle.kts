plugins {
    alias(libs.plugins.securo.feature.repository)
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    // Category names and colors, and the primary currency amounts are shown in.
    implementation(projects.feature.categories.repositoryApi)
    implementation(projects.feature.accounts.repositoryApi)
    // Budget notifications: the switch, what was already said, and the poster.
    implementation(projects.core.datastore)
    implementation(projects.core.notifications)
    // Securo 0.23+ sends budget notifications itself: the app's own alerts then stay quiet.
    implementation(projects.feature.notifications.repositoryApi)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(projects.core.network)
    testImplementation(projects.core.testing)
    testImplementation(projects.feature.categories.testing)
    testImplementation(projects.feature.accounts.testing)
    testImplementation(projects.feature.budgets.testing)
    testImplementation(projects.feature.notifications.testing)
}
