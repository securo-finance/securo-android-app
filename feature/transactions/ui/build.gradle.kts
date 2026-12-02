plugins {
    alias(libs.plugins.securo.feature.ui)
    alias(libs.plugins.screenshot)
}

android {
    // Screens rendered at phone, foldable, tablet and desktop sizes (src/screenshotTest).
    experimentalProperties["android.experimental.enableScreenshotTest"] = true
}

dependencies {
    // Picking, reading and saving attachments; the PDF preview's temporary file.
    implementation(projects.core.files)
    testImplementation(projects.feature.auth.testing)
    // The search screen waits for its enter transition (LocalNavAnimatedContentScope).
    implementation(libs.androidx.navigation3.ui)
    // Account and category names for rows, filters and the form.
    implementation(projects.feature.accounts.repositoryApi)
    // Securo collections, to show which ones a transaction's account is in (0.24).
    implementation(projects.feature.reports.repositoryApi)
    implementation(projects.feature.categories.repositoryApi)
    // "Make recurring" and the linked-rule notice.
    implementation(projects.feature.recurring.repositoryApi)
    // The server's currencies for the currency field.
    implementation(projects.feature.auth.repositoryApi)
    // The payee field (Setup › Payees).
    implementation(projects.feature.payees.repositoryApi)
    // Splitting with a group's members, and "+ Add group".
    implementation(projects.feature.groups.repositoryApi)
    implementation(projects.feature.groups.navigation)
    // Attachments on or off, and their size limit (Preferences).
    implementation(projects.feature.settings.repositoryApi)
    // "Create rule" and "Add to existing rule" open the rule editor; the second picks a cached rule.
    implementation(projects.feature.rules.navigation)
    implementation(projects.feature.rules.repositoryApi)
    // "Read receipt" reads a photo or PDF into a transaction (Securo 0.22 document-AI).
    implementation(projects.feature.documentai.repositoryApi)

    testImplementation(projects.feature.documentai.testing)
    testImplementation(projects.feature.accounts.testing)
    testImplementation(projects.feature.categories.testing)
    testImplementation(projects.feature.recurring.testing)
    testImplementation(projects.feature.payees.testing)
    testImplementation(projects.feature.groups.testing)
    testImplementation(projects.feature.settings.testing)
    testImplementation(projects.feature.rules.testing)
    testImplementation(projects.feature.reports.testing)

    screenshotTestImplementation(libs.screenshot.validation.api)
    screenshotTestImplementation(libs.androidx.compose.ui.tooling)
}
