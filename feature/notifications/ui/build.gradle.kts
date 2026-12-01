plugins {
    alias(libs.plugins.securo.feature.ui)
}

dependencies {
    // The phone's notifications: the poster's channel, icon and the token on the intent it opens.
    implementation(projects.core.notifications)
    implementation(libs.androidx.core.ktx)
    // Where each notification is fixed: the screens it opens.
    implementation(projects.feature.budgets.navigation)
    implementation(projects.feature.connections.navigation)
    implementation(projects.feature.groups.navigation)
    implementation(projects.feature.invoices.navigation)
    implementation(projects.feature.recurring.navigation)
    implementation(projects.feature.rules.navigation)
    implementation(projects.feature.transactions.navigation)
}
