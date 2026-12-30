plugins {
    alias(libs.plugins.securo.feature.ui)
}

android {
    buildFeatures { resValues = true }
    defaultConfig {
        // The hosted Securo (gradle.properties): its sign-in doesn't name a server address.
        resValue(
            "string",
            "feature_auth_ui_hosted_server",
            providers.gradleProperty("securo.defaultServer").orElse("").get(),
        )
    }
}

dependencies {
    implementation(libs.androidx.browser)
    implementation(projects.core.security)
}
