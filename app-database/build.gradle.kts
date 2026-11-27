plugins {
    alias(libs.plugins.securo.android.library)
    alias(libs.plugins.securo.android.room)
    alias(libs.plugins.securo.hilt)
}

@Suppress("UNCHECKED_CAST")
val securoFeatures = gradle.extra["securo.features"] as List<String>

dependencies {
    implementation(libs.androidx.sqlite)
    implementation(libs.sqlcipher.android)
    implementation(projects.core.common)
    implementation(projects.core.database)
    // A forgotten workspace's kept files go with its database.
    implementation(projects.core.files)
    implementation(projects.core.model)
    // The active workspace picks which database the DAOs use.
    implementation(projects.core.session)
    // Assembles SecuroDatabase from every feature's entities and DAOs.
    securoFeatures.forEach { feature -> implementation(project(":feature:$feature:data")) }
}
