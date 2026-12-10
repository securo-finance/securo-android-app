pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
// Incubating in Gradle 9.5 but the standard setup (no stable alternative): silence the IDE warning.
@Suppress("UnstableApiUsage")
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // Only Google's own groups come from Google's Maven: everything else (Coil, OkHttp,
        // Kotlin libraries…) goes straight to Maven Central, so a slow or failing Google server
        // can't break resolving it ("Could not GET resource" on dl.google.com).
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "SecuroApp"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":app")
include(":app-database")

include(":core:charts")
include(":core:common")
include(":core:connectivity")
include(":core:database")
include(":core:datastore")
include(":core:designsystem")
include(":core:files")
include(":core:model")
include(":core:navigation")
include(":core:network")
include(":core:notifications")
include(":core:security")
include(":core:session")
include(":core:sync-api")
include(":core:testing")
include(":core:ui")

include(":sync:work")

/**
 * Every feature is a folder with the same set of modules (spec section 4). Adding a feature is
 * one entry here plus its module build files; `:app` and `:app-database` pick it up from this list.
 */
val securoFeatures = listOf(
    // v1 Securo modules
    "accounts",
    "agents",
    "assets",
    "budgets",
    "categories",
    "connections",
    "dashboard",
    "goals",
    "groups",
    "imports",
    "invoices",
    "notifications",
    "rules",
    "payees",
    "recurring",
    "reports",
    "transactions",
    // v1 shell modules
    "auth",
    "onboarding",
    "settings",
    "workspaces",
)
val featureLayers = listOf("ui", "navigation", "repository-api", "repository", "data", "testing")

securoFeatures.forEach { feature ->
    featureLayers.forEach { layer -> include(":feature:$feature:$layer") }
}
gradle.extra["securo.features"] = securoFeatures

// Document-AI (Securo 0.22) is a shared service feature: reading receipts and statements through the
// workspace's LLM connection. It has no screens of its own (the transactions and imports features
// host its UI), so only these layers exist, and :app wires its bindings explicitly.
listOf("repository-api", "data", "repository", "testing").forEach { layer ->
    include(":feature:documentai:$layer")
}
