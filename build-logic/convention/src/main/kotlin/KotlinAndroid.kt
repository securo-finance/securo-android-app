package com.usesecuro.buildlogic

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.kotlin.dsl.assign
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

private val SecuroJavaVersion = JavaVersion.VERSION_21
private val SecuroJvmTarget = JvmTarget.JVM_21

/** Shared Android configuration for application and library modules. */
internal fun Project.configureKotlinAndroid(commonExtension: CommonExtension) {
    commonExtension.apply {
        compileSdk = libs.intVersion("compileSdk")
        ndkVersion = libs.stringVersion("ndk")
        defaultConfig.minSdk = libs.intVersion("minSdk")
        defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // ANDROID_CLEAN_CODE_RULES.md, Code rule 3: deprecated APIs and attributes fail lint.
        lint.error += setOf("Deprecated", "DeprecatedSinceApi", "ObsoleteSdkInt", "ObsoleteLintCustomCheck")
        // AGP stays on 9.3.x: 9.5.1's Compose Preview task (generate*ComposePreviewRunfiles) fails as
        // soon as it's created in :app, which breaks `tasks --all` and the SonarQube scan. Check
        // again on the next AGP release and remove this.
        lint.disable += "AndroidGradlePluginVersion"

        compileOptions.sourceCompatibility = SecuroJavaVersion
        compileOptions.targetCompatibility = SecuroJavaVersion
    }
    configureKotlin()
}

/** Shared configuration for pure Kotlin/JVM modules. */
internal fun Project.configureKotlinJvm() {
    extensions.configure<JavaPluginExtension> {
        sourceCompatibility = SecuroJavaVersion
        targetCompatibility = SecuroJavaVersion
    }
    configureKotlin()
}

private fun Project.configureKotlin() {
    val warningsAsErrors = providers.gradleProperty("warningsAsErrors").map(String::toBoolean).orElse(false)
    tasks.withType<KotlinJvmCompile>().configureEach {
        compilerOptions {
            jvmTarget = SecuroJvmTarget
            allWarningsAsErrors = warningsAsErrors
            freeCompilerArgs.add("-opt-in=kotlin.RequiresOptIn")
            // ANDROID_CLEAN_CODE_RULES.md, Code rule 3: using a deprecated API fails the build.
            freeCompilerArgs.add("-Xwarning-level=DEPRECATION:error")
            // Experimental (not internal) serialization APIs, e.g. @JsonNames and custom serializers.
            optIn.add("kotlinx.serialization.ExperimentalSerializationApi")
        }
    }
}
