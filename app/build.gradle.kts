import java.util.Properties

plugins {
    alias(libs.plugins.securo.android.application.compose)
    alias(libs.plugins.securo.hilt)
    // The app's own navigation keys (sections and hubs) are @Serializable NavKeys.
    alias(libs.plugins.kotlin.serialization)
    // Generates the open-source licenses list (res/raw/aboutlibraries.json) at build time.
    alias(libs.plugins.aboutlibraries)
}

/**
 * Release signing settings: `securo.signing.storeFile`, `.storePassword`, `.keyAlias` and
 * `.keyPassword` from local.properties (git-ignored, on a developer's machine), or else the
 * environment variables `SECURO_SIGNING_STOREFILE`, `_STOREPASSWORD`, `_KEYALIAS` and `_KEYPASSWORD`
 * (the release workflow). Without all four the release build is unsigned.
 */
val localProperties: Properties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) file.inputStream().use(::load)
}

fun signingValue(key: String): String? =
    localProperties.getProperty("securo.signing.$key")?.takeIf { it.isNotBlank() }
        ?: providers.environmentVariable("SECURO_SIGNING_${key.uppercase()}").orNull?.takeIf { it.isNotBlank() }

val signingValues = listOf("storeFile", "storePassword", "keyAlias", "keyPassword").associateWith(::signingValue)
val hasReleaseSigning = signingValues.values.all { it != null }

android {
    namespace = "com.usesecuro.securoapp"

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(signingValues.getValue("storeFile")!!)
                storePassword = signingValues.getValue("storePassword")
                keyAlias = signingValues.getValue("keyAlias")
                keyPassword = signingValues.getValue("keyPassword")
            }
        }
    }

    androidResources {
        // Writes the per-app language list (Android 13+ "App languages") from the values-<lang>
        // folders; the default language is in res/resources.properties.
        generateLocaleConfig = true
    }

    defaultConfig {
        applicationId = "com.usesecuro.securoapp"
        versionCode = providers.gradleProperty("securo.versionCode").get().toInt()
        versionName = providers.gradleProperty("securo.versionName").get()
    }

    buildTypes {
        release {
            // R8: shrinks and obfuscates the release build (harder to reverse engineer, smaller and
            // faster). Keep rules for what is found by name at runtime are in proguard-rules.pro.
            optimization {
                enable = true
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Signed with the release key when local.properties has it; otherwise left unsigned.
            signingConfig = signingConfigs.findByName("release")
        }
        // Local profiling only (Perfetto, startup and jank measurements): optimized like release
        // (R8, not debuggable) and profileable (src/benchmark/AndroidManifest.xml), but it keeps
        // the debug TLS bypass from :core:network so it reaches self-signed test servers. Signed
        // with the debug key and installed beside the app (.benchmark); never shipped.
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            applicationIdSuffix = ".benchmark"
            isDebuggable = false
            // Libraries without a benchmark build type use their release variant.
            matchingFallbacks += "release"
            // Real class and method names in CPU samples; R8 still optimizes as for release.
            proguardFile("benchmark-rules.pro")
        }
    }
}

aboutLibraries {
    collect {
        // Software bundled without a Gradle artifact (the Geist font) is listed from here.
        configPath = rootProject.file("config/aboutlibraries")
    }
}

@Suppress("UNCHECKED_CAST")
val securoFeatures = gradle.extra["securo.features"] as List<String>

dependencies {
    // Every feature ships in the app. The ui modules hold the screens and each feature's navigation
    // installer, and the app uses their keys. The repository and data modules only bring Hilt
    // bindings, found on the runtime classpath by Hilt's aggregating task, so the app's code can't
    // import them.
    securoFeatures.forEach { feature ->
        implementation(project(":feature:$feature:ui"))
        implementation(project(":feature:$feature:navigation"))
        runtimeOnly(project(":feature:$feature:repository"))
        runtimeOnly(project(":feature:$feature:data"))
    }
    // The build sold on Google Play also sells the hosted Securo (gradle.properties, securo.store).
    if (providers.gradleProperty("securo.store").orNull == "play") {
        runtimeOnly(projects.feature.onboarding.play)
    }
    // Document-AI is a screenless shared feature (no ui/navigation): its bindings are wired here.
    runtimeOnly(projects.feature.documentai.repository)
    runtimeOnly(projects.feature.documentai.data)
    // The profile avatar (ProfileViewModel) loads the signed-in user.
    implementation(projects.feature.settings.repositoryApi)
    // The bell beside the avatar: its unread count, and whether the server has notifications.
    implementation(projects.feature.notifications.repositoryApi)
    // The agent button beside the bell: whether the agent is answering, and answers not seen yet.
    implementation(projects.feature.agents.repositoryApi)
    implementation(projects.feature.agents.navigation)
    // The active workspace's color on the profile avatar.
    implementation(projects.feature.workspaces.repositoryApi)
    // The store a lapsed subscription is renewed in, for the suspended workspace's banner.
    implementation(projects.feature.onboarding.repositoryApi)

    implementation(projects.appDatabase)
    implementation(projects.core.common)
    implementation(projects.core.connectivity)
    implementation(projects.core.datastore)
    // The banner when the server doesn't answer.
    implementation(projects.core.network)
    implementation(projects.core.security)
    implementation(projects.core.session)
    implementation(projects.core.designsystem)
    // Sweeps scratch files left by a crash at start.
    implementation(projects.core.files)
    implementation(projects.core.ui)
    implementation(projects.sync.work)

    implementation(libs.aboutlibraries.compose.m3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.emoji2)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.hilt.work)
    implementation(projects.core.navigation)
    // A budget alert opens the Budgets section (the extra it carries).
    implementation(projects.core.notifications)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.ui)
    // List-detail panes on wide windows.
    implementation(libs.androidx.compose.material3.adaptive.navigation3)
    implementation(libs.androidx.work.ktx)

    testImplementation(projects.core.testing)
    testImplementation(libs.kotlinx.serialization.json)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
