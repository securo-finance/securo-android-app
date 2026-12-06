plugins {
    alias(libs.plugins.securo.feature.ui)
    alias(libs.plugins.screenshot)
}

android {
    // Screens rendered at phone, foldable, tablet and desktop sizes (src/screenshotTest).
    experimentalProperties["android.experimental.enableScreenshotTest"] = true
}

dependencies {
    // "Spent in budgeted categories".
    implementation(projects.feature.budgets.repositoryApi)
    // The quick "add transaction" button opens the transaction form.
    implementation(projects.feature.transactions.navigation)
    // "View all" under the next bills opens Recurring.
    implementation(projects.feature.recurring.navigation)
    // The calendar: the month's transactions, categories to filter by, accounts, and the main account.
    implementation(projects.feature.transactions.repositoryApi)
    implementation(projects.feature.categories.repositoryApi)
    implementation(projects.feature.accounts.repositoryApi)
    implementation(projects.feature.settings.repositoryApi)
    // "Needs attention" lists bank connections that stopped syncing and opens their list.
    implementation(projects.feature.connections.repositoryApi)
    implementation(projects.feature.connections.navigation)
    // "Credit cards" opens a card, or every account.
    implementation(projects.feature.accounts.navigation)

    testImplementation(projects.feature.budgets.testing)
    testImplementation(projects.feature.connections.testing)
    testImplementation(projects.feature.accounts.testing)
    testImplementation(projects.feature.transactions.testing)
    testImplementation(projects.feature.categories.testing)
    testImplementation(projects.feature.settings.testing)

    screenshotTestImplementation(libs.screenshot.validation.api)
    screenshotTestImplementation(libs.androidx.compose.ui.tooling)
}
