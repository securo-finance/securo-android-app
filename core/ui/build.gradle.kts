plugins {
    alias(libs.plugins.securo.android.library.compose)
}

dependencies {
    api(projects.core.designsystem)
    api(projects.core.model)
    // fileProblemText: what to say about a file that couldn't be read or saved.
    api(projects.core.files)
    // normalizedForSearch: pickers search and compare names ignoring case and accents.
    implementation(projects.core.common)
    implementation(libs.androidx.activity.compose)
    // rememberPermissionState rechecks a permission when the user comes back from Settings.
    implementation(libs.androidx.lifecycle.runtime.compose)
    // AccountAvatar: a bank-connected account's logo.
    implementation(libs.coil.compose)
}
