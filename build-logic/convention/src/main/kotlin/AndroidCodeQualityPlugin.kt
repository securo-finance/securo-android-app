package com.usesecuro.buildlogic

import com.diffplug.gradle.spotless.SpotlessExtension
import com.diffplug.spotless.FormatterFunc
import com.diffplug.spotless.LineEnding
import dev.detekt.gradle.extensions.DetektExtension
import java.io.Serializable
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * ANDROID_CLEAN_CODE_RULES.md, section "Code", for every module (applied by the Android
 * application and library and the JVM library convention plugins):
 * - detekt with type resolution (`detektMain`): no raw numbers, no unused imports;
 * - Spotless (`spotlessApply` / `spotlessCheck`): ktlint with the root `.editorconfig`, plus
 *   removal of Compose's unused `getValue` / `setValue` imports;
 * - `checkScreenFileLength`: a `*Screen.kt` file has at most 500 lines;
 * - `checkDangerousPermissions`: a dangerous permission in the manifest is asked for through
 *   `rememberPermissionState` (`:core:ui`), which also handles refusals;
 * - Slack's Compose lint checks (Android modules);
 * - Kover: unit-test coverage as JaCoCo XML, read by the SonarQube scan (root `build.gradle.kts`).
 *
 * `./gradlew preCommit` runs every check, locally and in CI.
 */
class AndroidCodeQualityPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            // Module names to skip.
            val modulesToExclude = emptyList<String>()
            if (name in modulesToExclude) {
                logger.lifecycle("Skipping code quality plugin for module: $name")
                return
            }

            pluginManager.apply(libs.pluginId("detekt"))
            pluginManager.apply(libs.pluginId("spotless"))
            // Unit-test coverage for SonarQube (`koverXmlReport` / `koverXmlReportDebug`).
            pluginManager.apply(libs.pluginId("kover"))

            configureDetekt()
            configureSpotless()
            registerScreenFileLengthCheck()
            registerDangerousPermissionsCheck()
            registerDesignRuleChecks()
            registerStabilityRuleChecks()

            tasks.register("preCommit") {
                group = "verification"
                description = "Runs all pre-commit checks for local and CI."
                dependsOn(
                    listOf(
                        "detektMain",
                        "spotlessCheck",
                        "checkScreenFileLength",
                        "checkDangerousPermissions"
                    ) + DesignRuleTasks + StabilityRuleTasks
                )
            }

            dependencies {
                add("detektPlugins", libs.library("detekt-rules-ktlint-wrapper"))
            }
            // Android lint only exists in Android modules.
            pluginManager.withPlugin("com.android.base") {
                dependencies { add("lintChecks", libs.library("compose-lint-checks")) }
            }
        }
    }
}

private fun Project.configureDetekt() {
    extensions.configure<DetektExtension> {
        // Only the rules in detekt.yml: the rules of ANDROID_CLEAN_CODE_RULES.md.
        buildUponDefaultConfig.set(false)
        parallel.set(true)
        val baselineFile = file("$projectDir/detekt-baseline.xml")
        if (baselineFile.exists()) {
            baseline.set(baselineFile)
        }
        // Fakes in the testing modules are test data, exempt from the raw-value rule.
        val isTestingModule = path == ":core:testing" || path.endsWith(":testing")
        config.setFrom(
            listOfNotNull(
                rootProject.file("config/detekt/detekt.yml"),
                rootProject.file("config/detekt/detekt-testing.yml").takeIf { isTestingModule },
            ),
        )
    }
    // Release compiles the same main sources as debug: analyzing it again only doubles the time.
    tasks.matching { it.name == "detektRelease" }.configureEach { enabled = false }
}

private fun Project.configureSpotless() {
    extensions.configure<SpotlessExtension> {
        val ktLintVersion = libs.stringVersion("ktlint")
        val editorConfig = "$rootDir/.editorconfig"
        // LF, as .editorconfig and the repository have them.
        lineEndings = LineEnding.UNIX
        kotlin {
            target("src/**/*.kt")
            targetExclude("**/build/**")
            ktlint(ktLintVersion).setEditorConfigPath(editorConfig)
            // ktlint and detekt both keep these imports (they serve `by` delegates, which a name
            // check can't see), so they're removed here when the file has no delegate.
            // .editorconfig's trim_trailing_whitespace and insert_final_newline.
            trimTrailingWhitespace()
            endWithNewline()
        }
        kotlinGradle {
            ktlint(ktLintVersion).setEditorConfigPath(editorConfig)
            trimTrailingWhitespace()
            endWithNewline()
        }
    }
}

/** Removes Compose's `getValue` (no `val`/`var … by`) and `setValue` (no `var … by`) imports. */
private object UnusedDelegateImports : FormatterFunc, Serializable {
    private fun readResolve(): Any = UnusedDelegateImports

    private val readDelegate = Regex("""\b(val|var)\s[^=\n]*\bby\b""")
    private val writeDelegate = Regex("""\bvar\s[^=\n]*\bby\b""")
    private val getValueImport = Regex("""(?m)^import androidx\.compose\.runtime\.getValue\r?\n""")
    private val setValueImport = Regex("""(?m)^import androidx\.compose\.runtime\.setValue\r?\n""")

    override fun apply(input: String): String {
        var result = input
        if (!readDelegate.containsMatchIn(input)) result = result.replace(getValueImport, "")
        if (!writeDelegate.containsMatchIn(input)) result = result.replace(setValueImport, "")
        return result
    }
}

private const val MAX_SCREEN_FILE_LINES = 500

private fun Project.registerScreenFileLengthCheck() {
    tasks.register("checkScreenFileLength") {
        group = "verification"
        description = "Fails when a *Screen.kt file is longer than $MAX_SCREEN_FILE_LINES lines."
        val screens = fileTree("src/main/kotlin") { include("**/*Screen.kt") }
        inputs.files(screens)
        val root = rootDir
        doLast {
            val tooLong = screens.files
                .map { it to it.readLines().size }
                .filter { (_, lines) -> lines > MAX_SCREEN_FILE_LINES }
                .sortedByDescending { (_, lines) -> lines }
            if (tooLong.isNotEmpty()) {
                val list = tooLong.joinToString(System.lineSeparator()) { (file, lines) ->
                    "  ${
                        file.relativeTo(root)
                    }: $lines lines"
                }
                throw GradleException(
                    "Screen files over $MAX_SCREEN_FILE_LINES lines (move sections to their own files):${System.lineSeparator()}$list",
                )
            }
        }
    }
}

/** Runtime permissions: declaring one needs code that asks for it and handles refusals. */
private val DangerousPermissions = setOf(
    "ACCEPT_HANDOVER",
    "ACCESS_BACKGROUND_LOCATION",
    "ACCESS_COARSE_LOCATION",
    "ACCESS_FINE_LOCATION",
    "ACCESS_LOCAL_NETWORK",
    "ACCESS_MEDIA_LOCATION",
    "ACTIVITY_RECOGNITION",
    "ADD_VOICEMAIL",
    "ANSWER_PHONE_CALLS",
    "BLUETOOTH_ADVERTISE",
    "BLUETOOTH_CONNECT",
    "BLUETOOTH_SCAN",
    "BODY_SENSORS",
    "BODY_SENSORS_BACKGROUND",
    "CALL_PHONE",
    "CAMERA",
    "GET_ACCOUNTS",
    "NEARBY_WIFI_DEVICES",
    "POST_NOTIFICATIONS",
    "PROCESS_OUTGOING_CALLS",
    "READ_CALENDAR",
    "READ_CALL_LOG",
    "READ_CONTACTS",
    "READ_EXTERNAL_STORAGE",
    "READ_MEDIA_AUDIO",
    "READ_MEDIA_IMAGES",
    "READ_MEDIA_VIDEO",
    "READ_MEDIA_VISUAL_USER_SELECTED",
    "READ_PHONE_NUMBERS",
    "READ_PHONE_STATE",
    "READ_SMS",
    "RECEIVE_MMS",
    "RECEIVE_SMS",
    "RECEIVE_WAP_PUSH",
    "RECORD_AUDIO",
    "SEND_SMS",
    "USE_SIP",
    "UWB_RANGING",
    "WRITE_CALENDAR",
    "WRITE_CALL_LOG",
    "WRITE_CONTACTS",
    "WRITE_EXTERNAL_STORAGE",
)

private fun Project.registerDangerousPermissionsCheck() {
    tasks.register("checkDangerousPermissions") {
        group = "verification"
        description =
            "Fails when a dangerous permission isn't asked for through rememberPermissionState."
        val manifest = file("src/main/AndroidManifest.xml")
        // The code that asks may live in another module (a feature asking for the app's permission).
        val sources = rootProject.fileTree(rootDir) {
            include("**/src/main/kotlin/**/*.kt")
            exclude("**/build/**")
        }
        inputs.files(sources)
        if (manifest.exists()) inputs.file(manifest)
        val root = rootDir
        doLast {
            if (!manifest.exists()) return@doLast
            val declared =
                Regex("""uses-permission[^>]*android:name="android\.permission\.([A-Z_]+)"""")
                    .findAll(manifest.readText())
                    .map { it.groupValues[1] }
                    .filter { it in DangerousPermissions }
                    .toList()
            if (declared.isEmpty()) return@doLast
            val askers =
                sources.files.map { it.readText() }.filter { "rememberPermissionState" in it }
            val unhandled = declared.filter { name -> askers.none { "permission.$name" in it } }
            if (unhandled.isNotEmpty()) {
                val list = unhandled.joinToString(System.lineSeparator()) {
                    "  $it in ${
                        manifest.relativeTo(root)
                    }"
                }
                throw GradleException("Ask for these with rememberPermissionState (and handle refusals):${System.lineSeparator()}$list")
            }
        }
    }
}
