// The plugins build-logic itself uses (kotlin-dsl): the mirror first, then the Plugin Portal, which
// serves most of its files from Maven Central and failed with the same 429.
pluginManagement {
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "MavenCentralMirror"
        }
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        // Google's copy of Maven Central, tried first. Maven Central rate-limits GitHub's shared
        // runners ("429 Too Many Requests"), and one refusal disables the repository for the whole
        // build. Same files (dependency verification checks each one's checksum); Maven Central
        // stays as the fallback.
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "MavenCentralMirror"
        }
        mavenCentral()
        gradlePluginPortal()
    }
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "build-logic"
include(":convention")
