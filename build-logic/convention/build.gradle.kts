import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
}

group = "com.usesecuro.buildlogic"

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_21
    }
}

dependencies {
    compileOnly(libs.android.gradleApiPlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.detekt.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.ksp.gradlePlugin)
    compileOnly(libs.room.gradlePlugin)
    compileOnly(libs.spotless.gradlePlugin)
}

tasks {
    validatePlugins {
        enableStricterValidation = true
        failOnWarning = true
    }
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = libs.plugins.securo.android.application.asProvider().get().pluginId
            implementationClass = "com.usesecuro.buildlogic.AndroidApplicationConventionPlugin"
        }
        register("androidApplicationCompose") {
            id = libs.plugins.securo.android.application.compose.get().pluginId
            implementationClass = "com.usesecuro.buildlogic.AndroidApplicationComposeConventionPlugin"
        }
        register("androidCodeQuality") {
            id = libs.plugins.securo.android.code.quality.get().pluginId
            implementationClass = "com.usesecuro.buildlogic.AndroidCodeQualityPlugin"
        }
        register("androidLibrary") {
            id = libs.plugins.securo.android.library.asProvider().get().pluginId
            implementationClass = "com.usesecuro.buildlogic.AndroidLibraryConventionPlugin"
        }
        register("androidLibraryCompose") {
            id = libs.plugins.securo.android.library.compose.get().pluginId
            implementationClass = "com.usesecuro.buildlogic.AndroidLibraryComposeConventionPlugin"
        }
        register("androidRoom") {
            id = libs.plugins.securo.android.room.get().pluginId
            implementationClass = "com.usesecuro.buildlogic.AndroidRoomConventionPlugin"
        }
        register("hilt") {
            id = libs.plugins.securo.hilt.get().pluginId
            implementationClass = "com.usesecuro.buildlogic.HiltConventionPlugin"
        }
        register("jvmLibrary") {
            id = libs.plugins.securo.jvm.library.get().pluginId
            implementationClass = "com.usesecuro.buildlogic.JvmLibraryConventionPlugin"
        }
        register("featureUi") {
            id = libs.plugins.securo.feature.ui.get().pluginId
            implementationClass = "com.usesecuro.buildlogic.FeatureUiConventionPlugin"
        }
        register("featureNavigation") {
            id = libs.plugins.securo.feature.navigation.get().pluginId
            implementationClass = "com.usesecuro.buildlogic.FeatureNavigationConventionPlugin"
        }
        register("featureRepositoryApi") {
            id = libs.plugins.securo.feature.repository.api.get().pluginId
            implementationClass = "com.usesecuro.buildlogic.FeatureRepositoryApiConventionPlugin"
        }
        register("featureRepository") {
            id = libs.plugins.securo.feature.repository.asProvider().get().pluginId
            implementationClass = "com.usesecuro.buildlogic.FeatureRepositoryConventionPlugin"
        }
        register("featureData") {
            id = libs.plugins.securo.feature.data.get().pluginId
            implementationClass = "com.usesecuro.buildlogic.FeatureDataConventionPlugin"
        }
        register("featureTesting") {
            id = libs.plugins.securo.feature.testing.get().pluginId
            implementationClass = "com.usesecuro.buildlogic.FeatureTestingConventionPlugin"
        }
    }
}
