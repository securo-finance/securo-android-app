package com.usesecuro.buildlogic

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply(libs.pluginId("android-library"))
            pluginManager.apply(libs.pluginId("securo-android-code-quality"))

            extensions.configure<LibraryExtension> {
                configureKotlinAndroid(this)
                namespace = securoNamespace()
                testOptions.targetSdk = libs.intVersion("targetSdk")
                testOptions.animationsDisabled = true
                lint.targetSdk = libs.intVersion("targetSdk")
            }
            enforceSharedModuleDependencyRules()

            dependencies {
                add("testImplementation", libs.library("junit"))
                add("testImplementation", libs.library("kotlinx-coroutines-test"))
            }
        }
    }
}
