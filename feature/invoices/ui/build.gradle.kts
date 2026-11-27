plugins {
    alias(libs.plugins.securo.feature.ui)
}

dependencies {
    // Checking, saving and previewing PDFs.
    implementation(projects.core.files)
    // The primary currency an invoice starts in.
    implementation(projects.feature.accounts.repositoryApi)
    // The currencies the server accepts, for the currency picker.
    implementation(projects.feature.auth.repositoryApi)
    // Clients and suppliers are payees; the form can create one from its search.
    implementation(projects.feature.payees.repositoryApi)
    // The server's attachment rules (types, size, documents per invoice), shared with transactions.
    implementation(projects.feature.transactions.repositoryApi)

    testImplementation(projects.feature.accounts.testing)
    testImplementation(projects.feature.auth.testing)
    testImplementation(projects.feature.payees.testing)
    testImplementation(projects.feature.transactions.testing)
}
