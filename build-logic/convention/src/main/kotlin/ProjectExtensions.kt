package com.usesecuro.buildlogic

import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.intVersion(alias: String): Int =
    findVersion(alias).get().requiredVersion.toInt()

internal fun VersionCatalog.stringVersion(alias: String): String = findVersion(alias).get().requiredVersion

internal fun VersionCatalog.library(alias: String) = findLibrary(alias).get()

internal fun VersionCatalog.pluginId(alias: String): String = findPlugin(alias).get().get().pluginId

/**
 * Derives the Android namespace from the Gradle path, so every module gets a unique,
 * predictable package: `:feature:accounts:repository-api` → `com.usesecuro.feature.accounts.repositoryapi`.
 */
internal fun Project.securoNamespace(): String =
    "com.usesecuro." + path.removePrefix(":").split(":").joinToString(".") { it.replace("-", "") }
