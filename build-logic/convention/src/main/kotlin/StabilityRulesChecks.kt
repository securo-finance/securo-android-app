package com.usesecuro.buildlogic

import org.gradle.api.GradleException
import org.gradle.api.Project

/**
 * ANDROID_CLEAN_CODE_RULES.md, section "Stability": the checks `preCommit` runs in every module.
 * Like the design checks, they read sources as text.
 */
internal val StabilityRuleTasks = listOf(
    "checkViewModelSize",
    "checkMainThreadWork",
)

internal fun Project.registerStabilityRuleChecks() {
    registerViewModelSizeCheck()
    registerMainThreadWorkCheck()
}

/** Above this, a ViewModel's logic moves into processors (helper classes it holds). */
private const val MAX_VIEWMODEL_LINES = 400

/** Stability rule 1: large ViewModels are split into processors. */
private fun Project.registerViewModelSizeCheck() {
    tasks.register("checkViewModelSize") {
        group = "verification"
        description = "Fails when a *ViewModel.kt file is longer than $MAX_VIEWMODEL_LINES lines."
        val viewModels = fileTree("src/main/kotlin") { include("**/*ViewModel.kt") }
        inputs.files(viewModels)
        val root = rootDir
        doLast {
            val tooLong = viewModels.files.sorted()
                .map { it to it.readLines().size }
                .filter { (_, lines) -> lines > MAX_VIEWMODEL_LINES }
            if (tooLong.isNotEmpty()) {
                throw GradleException(
                    "ViewModels over $MAX_VIEWMODEL_LINES lines (move logic into processors the ViewModel holds):" +
                        System.lineSeparator() + tooLong.joinToString(System.lineSeparator()) { (file, lines) -> "  ${file.relativeTo(root)}: $lines lines" },
                )
            }
        }
    }
}

/** Calls that block: files, streams, JSON, bitmap and PDF decoding. */
private val BlockingWork = Regex(
    """contentResolver|openInputStream|openOutputStream|openFileDescriptor|\.readBytes\(|\.readText\(|\bFile\(|""" +
        """\bJson\.|decodeFromString|encodeToString|BitmapFactory|PdfRenderer|ImageDecoder""",
)

/** Switching to a background dispatcher. */
private val DispatcherSwitch = Regex("""withContext\(|\.flowOn\(|@Dispatcher\(""")

/** Modules of the UI layer, where code runs on the main thread unless it switches. */
private fun isUiModule(path: String) = path == ":app" || path == ":core:ui" || (path.startsWith(":feature:") && path.endsWith(":ui"))

/**
 * Stability rule 2: heavy work runs off the main thread. In the UI layer, a file that does blocking
 * work must also switch to a background dispatcher (data sources and repositories already do).
 * A helper only ever called inside its caller's `withContext` says so with `// off-main: why`.
 */
private fun Project.registerMainThreadWorkCheck() {
    val ui = isUiModule(path)
    tasks.register("checkMainThreadWork") {
        group = "verification"
        description = "Fails when UI code does blocking work (files, streams, JSON, bitmaps) without switching dispatchers."
        val sources = fileTree("src/main/kotlin") { include("**/*.kt") }
        inputs.files(sources)
        val root = rootDir
        doLast {
            if (!ui) return@doLast
            val findings = sources.files.sorted().mapNotNull { file ->
                val text = file.readText()
                val first = file.readLines().indexOfFirst { BlockingWork.containsMatchIn(it) && !it.trimStart().startsWith("import ") && !it.trimStart().startsWith("*") }
                if (first < 0 || DispatcherSwitch.containsMatchIn(text) || "// off-main:" in text) null
                else "${file.relativeTo(root)}:${first + 1}  ${file.readLines()[first].trim()}"
            }
            if (findings.isNotEmpty()) {
                throw GradleException(
                    "Blocking work on the main thread (wrap it in withContext(@Dispatcher(IO or Default)), or mark a helper `// off-main: why`):" +
                        System.lineSeparator() + findings.joinToString(System.lineSeparator()) { "  $it" },
                )
            }
        }
    }
}
