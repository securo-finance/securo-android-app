package com.usesecuro.buildlogic

import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency

/** The modules a feature is split into; see section 4 of the spec. */
internal enum class FeatureLayer(
    val moduleName: String,
    /** Layers of the same feature this layer may depend on. */
    val allowedOwn: Set<String>,
    /** Layers of other features this layer may depend on. */
    val allowedOther: Set<String>,
) {
    UI(
        moduleName = "ui",
        allowedOwn = setOf("repository-api", "navigation", "testing"),
        allowedOther = setOf("repository-api", "navigation", "testing"),
    ),
    NAVIGATION(
        moduleName = "navigation",
        allowedOwn = emptySet(),
        allowedOther = setOf("navigation"),
    ),
    REPOSITORY_API(
        moduleName = "repository-api",
        allowedOwn = emptySet(),
        allowedOther = setOf("repository-api"),
    ),
    REPOSITORY(
        moduleName = "repository",
        allowedOwn = setOf("repository-api", "data", "testing"),
        allowedOther = setOf("repository-api", "testing"),
    ),
    DATA(
        moduleName = "data",
        allowedOwn = setOf("repository-api"),
        allowedOther = emptySet(),
    ),
    TESTING(
        moduleName = "testing",
        allowedOwn = setOf("repository-api"),
        allowedOther = setOf("repository-api", "testing"),
    ),
}

/**
 * Fails the build as soon as a forbidden project dependency is declared, so the feature
 * boundaries from the spec cannot erode silently.
 */
internal fun Project.enforceFeatureDependencyRules(layer: FeatureLayer) {
    val self = path
    val ownFeature = checkNotNull(parent) { "$self must live under :feature:<name>" }.path
    check(ownFeature.startsWith(":feature:") && name == layer.moduleName) {
        "$self applies the ${layer.moduleName} feature plugin but is not :feature:<name>:${layer.moduleName}"
    }
    onProjectDependency { target ->
        if (!target.startsWith(":feature:")) return@onProjectDependency
        val targetFeature = target.substringBeforeLast(":")
        val targetLayer = target.substringAfterLast(":")
        val allowed = if (targetFeature == ownFeature) layer.allowedOwn else layer.allowedOther
        if (targetLayer !in allowed) {
            throw GradleException(
                "Forbidden dependency $self -> $target. A feature '${layer.moduleName}' module may " +
                    "depend on its own ${layer.allowedOwn.ifEmpty { setOf("<nothing>") }} and on other " +
                    "features' ${layer.allowedOther.ifEmpty { setOf("<nothing>") }} modules.",
            )
        }
    }
}

/** Shared (`:core:*`, `:sync:*`) modules must never depend on a feature. */
internal fun Project.enforceSharedModuleDependencyRules() {
    if (path.startsWith(":feature:")) return
    if (path == ":app" || path == ":app-database") return
    val self = path
    onProjectDependency { target ->
        if (target.startsWith(":feature:")) {
            throw GradleException("Forbidden dependency $self -> $target. Shared modules cannot depend on features.")
        }
    }
}

private fun Project.onProjectDependency(onDependency: (targetPath: String) -> Unit) {
    val self = path
    configurations.configureEach {
        dependencies.withType(ProjectDependency::class.java).configureEach {
            // Plugins add self-dependencies (e.g. test source sets on main); those are always fine.
            if (path != self) onDependency(path)
        }
    }
}
