package com.usesecuro.buildlogic

import org.gradle.api.GradleException
import org.gradle.api.Project
import java.io.File

/**
 * ANDROID_CLEAN_CODE_RULES.md, section "Design and visuals": the checks `preCommit` runs in every
 * module. Each reads the module's sources as text, so it needs no compilation. A line can opt
 * out with a trailing comment naming why (`// text-ok: ...`, `// dp-ok: ...`, ...).
 */
internal val DesignRuleTasks = listOf(
    "checkHardcodedText",
    "checkStringKeyPrefix",
    "checkStatelessScreens",
    "checkCommonComponents",
    "checkDpLiterals",
    "checkPreviews",
    "checkIconFamily",
)

internal fun Project.registerDesignRuleChecks() {
    registerHardcodedTextCheck()
    registerStringKeyPrefixCheck()
    registerStatelessScreensCheck()
    registerCommonComponentsCheck()
    registerDpLiteralsCheck()
    registerPreviewsCheck()
    registerIconFamilyCheck()
}

/** Material's glyph families other than Rounded, used directly or through an import. */
private val OtherIconFamily = Regex(
    """Icons\.(?:AutoMirrored\.)?(?:Default|Filled|Outlined|Sharp|TwoTone)\.\w+|""" +
        """material\.icons\.(?:automirrored\.)?(?:filled|outlined|sharp|twotone)\.\w+""",
)

/**
 * Rounded glyphs retired because the action already has the app's one glyph (one action, one
 * glyph): a filter opens on `Tune`, never `FilterList`; bringing a file in is `SecuroIcons.Import`,
 * never `FileUpload`.
 */
private val RetiredGlyph = Regex(
    """Icons\.(?:AutoMirrored\.)?Rounded\.(?:FilterList|FileUpload)\b|""" +
        """material\.icons\.(?:automirrored\.)?rounded\.(?:FilterList|FileUpload)\b""",
)

/**
 * Design rule 7: one glyph family. Every Material icon is from the Rounded set (`Icons.Rounded`,
 * `Icons.AutoMirrored.Rounded`), like the drawables in `SecuroIcons`; an outline is the Rounded
 * set's own outline glyph (`NotificationsNone`, `DeleteOutline`). Fails on Default, Filled,
 * Outlined, Sharp or TwoTone, and on a [RetiredGlyph]; `// icon-ok: why` allows one.
 */
private fun Project.registerIconFamilyCheck() {
    tasks.register("checkIconFamily") {
        group = "verification"
        description = "Fails when a Material icon isn't from the Rounded family."
        val sources = fileTree("src/main/kotlin") { include("**/*.kt") }
        inputs.files(sources)
        val root = rootDir
        doLast {
            val findings = sources.files.sorted().flatMap { file ->
                file.readLines().withIndex()
                    .filter { (_, line) -> "// icon-ok" !in line }
                    .flatMap { (index, line) ->
                        (OtherIconFamily.findAll(line) + RetiredGlyph.findAll(line))
                            .map { "${file.relativeTo(root)}:${index + 1}  ${it.value}" }.toList()
                    }
            }
            failWith(
                "Use the Rounded icon family (Icons.Rounded / Icons.AutoMirrored.Rounded) and the action's one glyph " +
                    "(filter: Tune; import: SecuroIcons.Import):",
                findings,
            )
        }
    }
}

/** The prefix every string key of this module starts with: `:feature:accounts:ui` → `feature_accounts_ui_`. */
internal fun Project.stringKeyPrefix(): String = path.removePrefix(":").replace(':', '_').replace('-', '_') + "_"

/** One finding per line, relative to the root, ready for an exception message. */
private fun failWith(title: String, findings: List<String>) {
    if (findings.isNotEmpty()) {
        throw GradleException(title + System.lineSeparator() + findings.joinToString(System.lineSeparator()) { "  $it" })
    }
}

/**
 * The lines of [file] that aren't inside a `@Preview` function (preview data is sample text).
 * Previews are top-level functions, so a preview runs from its annotation to the next top-level
 * declaration.
 */
internal fun linesOutsidePreviews(file: File): List<Pair<Int, String>> {
    val result = mutableListOf<Pair<Int, String>>()
    var annotated = false // a @Preview annotation was seen; its function hasn't started yet
    var inFunction = false
    var depth = 0
    var sawBrace = false
    file.readLines().forEachIndexed { index, line ->
        if (!annotated && !inFunction && line.startsWith("@") && "Preview" in line) annotated = true
        if (annotated && !inFunction && Regex("""^(\w+\s+)*fun\s""").containsMatchIn(line)) {
            annotated = false
            inFunction = true
            depth = 0
            sawBrace = false
        }
        if (!annotated && !inFunction) {
            result += (index + 1) to line
            return@forEachIndexed
        }
        if (inFunction) {
            depth += line.count { it == '{' || it == '(' } - line.count { it == '}' || it == ')' }
            sawBrace = sawBrace || '{' in line
            val trimmed = line.trimEnd()
            if (depth <= 0 && !trimmed.endsWith("=") && (sawBrace || trimmed.isNotEmpty())) inFunction = false
        }
    }
    return result
}

private val TextLiteral = Regex("""(?:\bText\(\s*|contentDescription\s*=\s*)"((?:[^"\\]|\\.)*)"""")
private val Template = Regex("""\$\{[^}]*}|\$\w+""")
private val Letter = Regex("""\p{L}""")

/** Design rule 1: text shown in the UI comes from strings.xml. */
private fun Project.registerHardcodedTextCheck() {
    tasks.register("checkHardcodedText") {
        group = "verification"
        description = "Fails when a Text() or contentDescription is a literal with words (use strings.xml)."
        val sources = fileTree("src/main/kotlin") { include("**/*.kt") }
        inputs.files(sources)
        val root = rootDir
        doLast {
            val findings = sources.files.sorted().flatMap { file ->
                linesOutsidePreviews(file)
                    .filter { (_, line) -> "// text-ok" !in line }
                    .flatMap { (number, line) ->
                        TextLiteral.findAll(line)
                            .filter { Letter.containsMatchIn(Template.replace(it.groupValues[1], "")) }
                            .map { "${file.relativeTo(root)}:$number  \"${it.groupValues[1]}\"" }
                            .toList()
                    }
            }
            failWith("Hard-coded UI text (move it to the module's strings.xml):", findings)
        }
    }
}

private val StringKey = Regex("""<(?:string|plurals|string-array)\s+name="([^"]+)"""")

/** Design rule 2: string keys name their module (and their purpose, which review checks). */
private fun Project.registerStringKeyPrefixCheck() {
    tasks.register("checkStringKeyPrefix") {
        group = "verification"
        description = "Fails when a string key doesn't start with the module's prefix."
        val resources = fileTree("src/main/res") { include("values*/strings.xml", "values*/plurals.xml") }
        inputs.files(resources)
        val prefix = stringKeyPrefix()
        val root = rootDir
        doLast {
            val findings = resources.files.sorted().flatMap { file ->
                StringKey.findAll(file.readText())
                    .map { it.groupValues[1] }
                    // Android's own convention for the launcher label.
                    .filter { !it.startsWith(prefix) && it != "app_name" }
                    .map { "${file.relativeTo(root)}  $it" }
                    .toList()
            }
            failWith("String keys must start with \"$prefix\":", findings)
        }
    }
}

private val ScreenDeclaration = Regex("""^\s*(?:(?:private|internal|public)\s+)?fun\s+(?:\w+\.)?(\w+Screen)\(""")
private val StatefulCall = Regex("""\b(hiltViewModel|viewModel)\s*[<(]|collectAsState(WithLifecycle)?\(|:\s*\w*ViewModel\b""")

/**
 * Design rule 4: a main screen is a stateful `XxxRoute` (ViewModel, collected state) over a
 * stateless `XxxScreen`, which only draws what it's given. Fails when a `*Screen` function takes a
 * ViewModel, creates one or collects a flow.
 */
private fun Project.registerStatelessScreensCheck() {
    tasks.register("checkStatelessScreens") {
        group = "verification"
        description = "Fails when a *Screen composable takes or creates a ViewModel or collects state."
        val sources = fileTree("src/main/kotlin") { include("**/*.kt") }
        inputs.files(sources)
        val root = rootDir
        doLast {
            val findings = sources.files.sorted().flatMap { file ->
                val lines = file.readLines()
                lines.indices.mapNotNull { start ->
                    val name = ScreenDeclaration.find(lines[start])?.groupValues?.get(1) ?: return@mapNotNull null
                    // The function: from its declaration to the line where its braces close.
                    var depth = 0
                    var opened = false
                    var end = start
                    while (end < lines.size) {
                        depth += lines[end].count { it == '{' } - lines[end].count { it == '}' }
                        opened = opened || '{' in lines[end]
                        if (opened && depth <= 0) break
                        end++
                    }
                    val offending = (start..minOf(end, lines.lastIndex))
                        .firstOrNull { StatefulCall.containsMatchIn(lines[it].substringBefore("//")) && "// stateful-ok" !in lines[it] }
                    offending?.let { "${file.relativeTo(root)}:${it + 1}  $name: ${lines[it].trim()}" }
                }
            }
            failWith("Screens must be stateless (move ViewModels and collected state to the Route):", findings)
        }
    }
}

/** Material components that have an app version in :core:ui, and the version to use. */
private val CommonComponents = listOf(
    Regex("""(?<![\w.])(TopAppBar|CenterAlignedTopAppBar|MediumTopAppBar|LargeTopAppBar)\(""") to "SecuroTopAppBar / SecuroSelectionTopAppBar",
    Regex("""(?<![\w.])AlertDialog\(""") to "SecuroAlertDialog",
    Regex("""(?<![\w.])ModalBottomSheet\(""") to "SecuroBottomSheet",
    Regex("""(?<![\w.])PullToRefreshBox\(""") to "SecuroPullToRefreshBox",
    Regex("""(?<![\w.])(SnackbarHost|Snackbar)\(""") to "SecuroSnackbarHost / SnackbarCard",
    Regex("""Toast\.makeText\(""") to "LocalAppMessages (the app's snackbar)",
    Regex("""Surface\(\s*shape\s*=\s*CircleShape""") to "StatusBadge",
)

/** The modules where the common components are written. */
private val ComponentModules = setOf(":core:ui", ":core:designsystem")

/**
 * Design rule 6: a component used across the app is written once, in :core:ui, with its variants.
 * Fails when a module uses the Material component directly instead.
 */
private fun Project.registerCommonComponentsCheck() {
    val exempt = path in ComponentModules
    tasks.register("checkCommonComponents") {
        group = "verification"
        description = "Fails when a screen uses a Material component that has an app version in :core:ui."
        val sources = fileTree("src/main/kotlin") { include("**/*.kt") }
        inputs.files(sources)
        val root = rootDir
        doLast {
            if (exempt) return@doLast
            val findings = sources.files.sorted().flatMap { file ->
                file.readLines().withIndex()
                    .filter { (_, line) -> "// component-ok" !in line && !line.trimStart().startsWith("import ") }
                    .flatMap { (index, line) ->
                        CommonComponents.filter { (pattern, _) -> pattern.containsMatchIn(line) }
                            .map { (_, replacement) -> "${file.relativeTo(root)}:${index + 1}  use $replacement: ${line.trim()}" }
                    }
            }
            failWith("Use the app's common components (:core:ui) instead of Material's:", findings)
        }
    }
}

private val DpLiteral = Regex("""(?<![\w.])(\d+(?:\.\d+)?)\.dp\b""")

/**
 * The charts library (an in-house Vico) keeps its API defaults as dp values, like Vico's own: its
 * classes are plain Kotlin and can't read the theme. Feature code passing sizes to it uses dims.
 */
private val DpExemptModules = setOf(":core:charts")

/**
 * Design rule 3: sizes come from `MaterialTheme.dims`. Fails on an `N.dp` literal outside the theme
 * files (`:core:designsystem` `theme/`), previews and `0.dp`; `// dp-ok: why` allows one.
 */
private fun Project.registerDpLiteralsCheck() {
    val exempt = path in DpExemptModules
    tasks.register("checkDpLiterals") {
        group = "verification"
        description = "Fails when a size is an N.dp literal instead of a MaterialTheme.dims value."
        val sources = fileTree("src/main/kotlin") {
            include("**/*.kt")
            exclude("theme/**")
        }
        inputs.files(sources)
        val root = rootDir
        doLast {
            if (exempt) return@doLast
            val findings = sources.files.sorted().flatMap { file ->
                linesOutsidePreviews(file)
                    .filter { (_, line) -> "// dp-ok" !in line && !line.trimStart().startsWith("//") && !line.trimStart().startsWith("*") }
                    .flatMap { (number, line) ->
                        DpLiteral.findAll(line)
                            .filter { it.groupValues[1].toDouble() != 0.0 }
                            .map { "${file.relativeTo(root)}:$number  ${it.value}  ${line.trim()}" }
                            .toList()
                    }
            }
            failWith("Sizes come from MaterialTheme.dims (core:designsystem theme/Dims.kt):", findings)
        }
    }
}

/** Modules whose public and internal composables are shared components, each needing a preview. */
private val PreviewedComponentModules = setOf(":core:ui", ":core:designsystem", ":core:charts")

private val ComposableDeclaration = Regex("""^(?:(public|internal|private)\s+)?fun\s+(?:[\w.]+\.)?([A-Z]\w*)\s*\(""")

/**
 * Design rule 5: custom components and screens have previews. Fails when a stateless `*Screen` (in
 * any module) or a non-private composable of a shared component module isn't called by any
 * `@Preview` function of its module.
 */
private fun Project.registerPreviewsCheck() {
    val components = path in PreviewedComponentModules
    tasks.register("checkPreviews") {
        group = "verification"
        description = "Fails when a screen or shared component has no @Preview calling it."
        val sources = fileTree("src/main/kotlin") { include("**/*.kt") }
        inputs.files(sources)
        val root = rootDir
        doLast {
            val files = sources.files.sorted()
            // The text of every preview function in the module, and all of each *Previews.kt file
            // (its helpers build the screen for several previews).
            val previews = files.joinToString("\n") { file ->
                if (file.name.endsWith("Previews.kt")) return@joinToString file.readText()
                val outside = linesOutsidePreviews(file).map { it.first }.toSet()
                file.readLines().filterIndexed { index, _ -> index + 1 !in outside }.joinToString("\n")
            }
            val findings = files.flatMap { file ->
                val lines = file.readLines()
                val outside = linesOutsidePreviews(file).map { it.first }.toSet()
                lines.indices.mapNotNull { index ->
                    if (index + 1 !in outside) return@mapNotNull null
                    val match = ComposableDeclaration.find(lines[index]) ?: return@mapNotNull null
                    val annotated = (maxOf(0, index - 3) until index).any { "@Composable" in lines[it] }
                    if (!annotated) return@mapNotNull null
                    val (visibility, name) = match.destructured
                    val needsPreview = (name.endsWith("Screen") && !components) || (components && visibility != "private")
                    val called = Regex("""(?<![\w.])$name\s*[({]""").containsMatchIn(previews)
                    if (needsPreview && !called) "${file.relativeTo(root)}:${index + 1}  $name" else null
                }
            }
            failWith("Add a @PreviewLightDark preview that calls each of these:", findings)
        }
    }
}
