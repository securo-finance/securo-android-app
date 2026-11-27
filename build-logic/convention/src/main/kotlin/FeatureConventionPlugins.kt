package com.usesecuro.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/** `:feature:<name>` of the module the plugin is applied to. */
private val Project.featurePath: String
    get() = checkNotNull(parent).path

/**
 * `:feature:<name>:repository-api` is the bridge: pure Kotlin, holding the public repository and
 * use-case interfaces plus the feature's models.
 */
class FeatureRepositoryApiConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply(libs.pluginId("securo-jvm-library"))
            enforceFeatureDependencyRules(FeatureLayer.REPOSITORY_API)
            dependencies {
                add("api", project(":core:model"))
                add("api", libs.library("kotlinx-coroutines-core"))
            }
        }
    }
}

/** `:feature:<name>:navigation` holds the Navigation 3 keys other features use to open this one. */
class FeatureNavigationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply(libs.pluginId("securo-jvm-library"))
            pluginManager.apply(libs.pluginId("kotlin-serialization"))
            enforceFeatureDependencyRules(FeatureLayer.NAVIGATION)
            dependencies {
                // NavKey: the keys are Navigation 3 keys other modules navigate with.
                add("api", libs.library("androidx-navigation3-runtime"))
                add("implementation", libs.library("kotlinx-serialization-json"))
            }
        }
    }
}

/** `:feature:<name>:data` holds Room entities/DAOs, the Retrofit service, DTOs and mappers. */
class FeatureDataConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply(libs.pluginId("securo-android-library"))
            pluginManager.apply(libs.pluginId("securo-hilt"))
            pluginManager.apply(libs.pluginId("kotlin-serialization"))
            enforceFeatureDependencyRules(FeatureLayer.DATA)
            dependencies {
                add("implementation", project("$featurePath:repository-api"))
                add("implementation", project(":core:common"))
                add("implementation", project(":core:database"))
                add("implementation", project(":core:model"))
                add("implementation", project(":core:network"))
                add("implementation", libs.library("androidx-room-runtime"))
                add("implementation", libs.library("kotlinx-serialization-json"))
                add("implementation", libs.library("retrofit-core"))
            }
        }
    }
}

/** `:feature:<name>:repository` holds the offline-first implementations of the bridge. */
class FeatureRepositoryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply(libs.pluginId("securo-android-library"))
            pluginManager.apply(libs.pluginId("securo-hilt"))
            enforceFeatureDependencyRules(FeatureLayer.REPOSITORY)
            dependencies {
                add("api", project("$featurePath:repository-api"))
                add("implementation", project("$featurePath:data"))
                add("implementation", project(":core:common"))
                add("implementation", project(":core:connectivity"))
                add("implementation", project(":core:session"))
                add("implementation", project(":core:sync-api"))
                add("testImplementation", project("$featurePath:testing"))
                add("testImplementation", libs.library("turbine"))
            }
        }
    }
}

/** `:feature:<name>:ui` holds Compose screens, ViewModels and the feature's navigation entries. */
class FeatureUiConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply(libs.pluginId("securo-android-library-compose"))
            pluginManager.apply(libs.pluginId("securo-hilt"))
            enforceFeatureDependencyRules(FeatureLayer.UI)
            dependencies {
                add("implementation", project("$featurePath:repository-api"))
                add("implementation", project("$featurePath:navigation"))
                add("implementation", project(":core:charts"))
                add("implementation", project(":core:common"))
                add("implementation", project(":core:connectivity"))
                add("implementation", project(":core:designsystem"))
                add("implementation", project(":core:navigation"))
                add("implementation", project(":core:ui"))
                add("implementation", libs.library("androidx-navigation3-runtime"))
                add("implementation", libs.library("androidx-activity-compose"))
                add("implementation", libs.library("androidx-compose-material3"))
                add("implementation", libs.library("androidx-hilt-lifecycle-viewmodel-compose"))
                add("implementation", libs.library("androidx-lifecycle-runtime-compose"))
                add("implementation", libs.library("androidx-lifecycle-viewmodel-compose"))
                add("testImplementation", project("$featurePath:testing"))
                add("testImplementation", project(":core:testing"))
                add("testImplementation", libs.library("turbine"))
                add("androidTestImplementation", libs.library("androidx-compose-ui-test-junit4"))
                add("debugImplementation", libs.library("androidx-compose-ui-test-manifest"))
            }
        }
    }
}

/** `:feature:<name>:testing` holds fakes of the bridge for other modules' tests. */
class FeatureTestingConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply(libs.pluginId("securo-jvm-library"))
            enforceFeatureDependencyRules(FeatureLayer.TESTING)
            dependencies {
                add("api", project("$featurePath:repository-api"))
                add("api", libs.library("kotlinx-coroutines-test"))
            }
        }
    }
}
