package com.usesecuro.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/** Hilt for Android modules, Hilt core for JVM modules. Both use KSP. */
class HiltConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply(libs.pluginId("ksp"))
            dependencies {
                add("ksp", libs.library("hilt-compiler"))
            }

            pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
                dependencies {
                    add("implementation", libs.library("hilt-core"))
                }
            }

            pluginManager.withPlugin("com.android.base") {
                pluginManager.apply(libs.pluginId("hilt"))
                dependencies {
                    add("implementation", libs.library("hilt-android"))
                }
            }
        }
    }
}
