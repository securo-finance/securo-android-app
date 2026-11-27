// Top-level build file. Plugins are declared here (not applied) so build-logic can apply them by id.
plugins {
    alias(libs.plugins.aboutlibraries) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.spotless) apply false
    alias(libs.plugins.kover) apply false
    alias(libs.plugins.screenshot) apply false
    alias(libs.plugins.sonarqube)
}

/*
 * SonarQube: `./gradlew sonarScan -Dsonar.host.url=<server> -Dsonar.token=<token>` runs the unit
 * tests with coverage (Kover, every module) and sends the analysis. Each module's main code is
 * analyzed as code and its tests as tests; the fakes in the `testing` modules are test code too,
 * so test-only data (a NullCipher, example keys) is judged by the test rules.
 */
sonar {
    properties {
        property("sonar.projectKey", "securoapp")
        property("sonar.projectName", "SecuroApp")
        // "New code" (the gate's 80% coverage) is what changed since the last analysis of another version.
        property("sonar.projectVersion", providers.gradleProperty("securo.versionName").get())
        property("sonar.exclusions", "**/build/**")
        // Previews draw sample data and run only in the IDE.
        property("sonar.coverage.exclusions", "**/*Previews.kt")
        // R8 is on in the release build through AGP 9's `optimization { enable = true }`, which the
        // rule doesn't recognise yet, and NOSONAR isn't read in build scripts.
        property("sonar.issue.ignore.multicriteria", "r8")
        property("sonar.issue.ignore.multicriteria.r8.ruleKey", "kotlin:S7204")
        property("sonar.issue.ignore.multicriteria.r8.resourceKey", "app/build.gradle.kts")
    }
}

subprojects {
    sonar {
        // What ships: the release variant's sources (src/release), not the debug-only TLS bypass.
        setAndroidVariant("release")
        properties {
            // Kover's JaCoCo XML: Android modules report the debug variant, JVM modules their only one.
            property(
                "sonar.coverage.jacoco.xmlReportPaths",
                listOf("build/reports/kover/reportDebug.xml", "build/reports/kover/report.xml")
            )
            // Compose UI needs instrumented or screenshot tests, which the project doesn't have, so
            // files with composables are left out of unit-test coverage (found here, not listed).
            val composeFiles = fileTree("src/main/kotlin") { include("**/*.kt") }
                .filter { it.readText().contains("@Composable") }
                .map { it.relativeTo(projectDir).invariantSeparatorsPath }
            property("sonar.coverage.exclusions", (listOf("**/*Previews.kt") + composeFiles).joinToString(","))
            if (path.endsWith(":testing")) {
                // Android modules keep their detected sources, so leave them all out as main code.
                property("sonar.exclusions", "**/*")
                property("sonar.tests", "src/main/kotlin")
            }
        }
    }
}

// Screenshot tests render the same on every machine: times in UTC and formats in US English, as on
// the CI runner. Without this a developer's time zone changes lines like "Updated 9/21/26, 10:13 AM"
// in the recorded references, and CI fails on them.
//
// The images may still differ by a pixel: macOS and Linux round text antialiasing differently
// (measured November 2026: at most 1 pixel per image, off by 1 of 255 in one channel). The
// threshold, a fraction of the image, allows 0.001% (about 20 pixels on the smallest size): 20
// times that noise, far below one changed character. Raise it only after measuring a new case.
val screenshotDifferenceThreshold = 0.00001f

subprojects {
    plugins.withId("com.android.compose.screenshot") {
        tasks.withType<Test>().configureEach {
            if (name.endsWith("ScreenshotTest")) {
                systemProperty("user.timezone", "UTC")
                systemProperty("user.language", "en")
                systemProperty("user.country", "US")
            }
        }
        tasks.withType<com.android.compose.screenshot.tasks.PreviewScreenshotValidationTask>().configureEach {
            testEngineInput.threshold.set(screenshotDifferenceThreshold)
        }
    }
}

// Each module's coverage report: the debug variant's in Android modules (not Kover's total, which
// would run the release unit tests too), the only one in JVM modules.
val coverageReports = subprojects.map { module ->
    // By name only: matching on the task itself would create every task in the module.
    module.tasks.named { name ->
        val android = module.plugins.hasPlugin("com.android.base")
        name == if (android) "koverXmlReportDebug" else "koverXmlReport"
    }
}

tasks.named("sonar") { mustRunAfter(coverageReports) }

tasks.register("sonarScan") {
    group = "verification"
    description = "Runs the unit tests with coverage, then the SonarQube analysis."
    dependsOn(coverageReports, "sonar")
}
