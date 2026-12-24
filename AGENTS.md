# AGENTS.md — working in this repository

Guidance for contributors and AI coding agents working on the Securo Android
client: a native Kotlin + Jetpack Compose app for self-hosted
[Securo](https://github.com/securo-finance/securo) servers. Read the relevant
section before changing a feature.

## Stack

- **AGP 9.3** with built-in Kotlin, **Gradle 9.9**, **KSP**.
- **Hilt** (DI), **Room + SQLCipher** (encrypted cache), **Navigation 3** (type-safe keys).
- **Retrofit 3 / OkHttp 5**, **kotlinx-serialization**, **kotlinx-datetime**.
- **Jetpack Compose** with **Material 3** (expressive components), **WorkManager**, **Tink** (encrypted DataStore), **Coil**.
- **minSdk 29**, target/compile **SDK 37**, **NDK 29**, **Java 21** (the Gradle daemon is pinned to 21).

## Commands

```bash
./gradlew test :app:assembleDebug lintDebug     # full check; run before calling work done
./gradlew :feature:<name>:ui:testDebugUnitTest  # one module's tests
./gradlew preCommit                             # code + design + stability rules in every module
./gradlew spotlessApply                         # format: unused imports, trailing spaces, final newlines (LF)
./gradlew validateDebugScreenshotTest           # compare main screens to reference images
./gradlew updateDebugScreenshotTest             # re-record references locally to review a UI change (commit CI's Linux ones, below)
```

Lint must end with **0 errors**. `testing` modules are JVM modules — use
`compileKotlin`, not `compileDebugKotlin`.

### Enforced rules (fail the build)

`preCommit` runs detekt, Spotless (ktlint), Slack's Compose lint checks, and the
project's design and stability checks:

- **No magic numbers** (detekt `MagicNumber`) — shared constants live in
  `:core:common`, `:core:network`, `:core:designsystem` (`theme/Dims.kt`,
  `theme/Alpha.kt`), etc. Pills use `CircleShape`.
- **No unused imports** (detekt `UnusedImport`, type-resolved) — `spotlessApply`
  removes them.
- **No deprecations** — the compiler treats them as errors; lint's `Deprecated`
  checks are errors.
- **Text** goes in each module's `res/values/strings.xml`, prefixed by module;
  a new/changed English string needs **all 18 translations** (`MissingTranslation`).
- **Sizes** come from `MaterialTheme.dims`, not `.dp` literals.
- **Icons** are Material's Rounded family (`Icons.Rounded`, `Icons.AutoMirrored.Rounded`, `SecuroIcons`);
  `checkIconFamily` fails on Default/Filled/Outlined/Sharp/TwoTone. An outline is the Rounded set's own
  (`NotificationsNone`, `DeleteOutline`). One action, one glyph: a filter is `Tune` and an import is
  `SecuroIcons.Import`; `checkIconFamily` also fails on the retired `FilterList` and `FileUpload`.
- **Screens** split `Route` (stateful, Hilt ViewModel) / `Screen` (stateless);
  `*Screen.kt` files stay ≤ 500 lines; ViewModels ≤ 400 lines.
- **Previews** — every `*Screen` and shared component has a `@PreviewLightDark`.
- **Common components** from `:core:ui` (`SecuroTopAppBar`, `SecuroAlertDialog`,
  `SecuroBottomSheet`, `SecuroPullToRefreshBox`, `SecuroCard`, `SecuroTextField`, …) — Material's raw
  `TopAppBar` / `AlertDialog` / `ModalBottomSheet` / `PullToRefreshBox` fail outside `:core:ui`.
- **Main thread** — UI that touches files, streams, JSON, bitmaps or PDFs switches
  dispatchers; picked/created documents go through `DocumentFiles` (`:core:files`).

After adding or updating a dependency, regenerate the dependency-verification
checksums (`gradle/verification-metadata.xml`):

```bash
./gradlew --write-verification-metadata sha256 test :app:assembleDebug :app:assembleRelease lintDebug preCommit --dry-run
```

## CI and releases (GitHub Actions)

- **`ci.yml`** runs on every pull request and push to `main`: `preCommit`, `lintDebug`,
  `test` + `validateDebugScreenshotTest`, and a secret scan (gitleaks; no `*.jks`, `*.keystore` or `local.properties` tracked).
  A reviewed false positive is excepted in `.gitleaks.toml` by exact value and file (the
  scan covers every commit, so a code comment can't silence it).
  Shared runner setup (JDK 21, SDK 37, NDK, Gradle cache) is `.github/actions/setup-build`;
  keep its SDK/NDK versions in sync with `gradle/libs.versions.toml`.
- **`release.yml`** runs only when a `v*` tag is pushed; ordinary commits never release.
  It runs `.github/scripts/check-release.sh`, then all of `ci.yml`, then builds the signed
  APK and publishes a GitHub Release with `securo-<tag>.apk` and its `.sha256` (GitHub adds
  the source archives). Versions are `MAJOR.MINOR.PATCH`: `0.x` is the beta (MINOR for new
  features, PATCH for fixes only) and is published as a pre-release, like a tag with a hyphen
  (`v1.1.0-rc1`); `v1.0.0` is the first release out of beta.
- **Every release** must, compared with the previous tag (the release check fails otherwise):
  1. set `securo.versionName` (`gradle.properties`) to the tag without its `v` (e.g. `0.1.0` for `v0.1.0`);
  2. raise `securo.versionCode` (`gradle.properties`);
  3. raise the database `version` in `SecuroDatabase.kt` and commit its exported
     `app-database/schemas/.../<version>.json`. Users' local caches are rebuilt on update
     (`fallbackToDestructiveMigration`); changes not synced yet are lost.
  4. set `securo.supportedServer` (`gradle.properties`) to the newest Securo release whose
     changes the app has (e.g. `0.26`), and keep `securo.minimumServer` (`0.14.5`) the oldest one
     the main screens work with. Preferences › About shows the range, since Securo's API doesn't
     report its version yet; the release check fails if either is missing or malformed.
- **Signing** reads `local.properties` first, then `SECURO_SIGNING_STOREFILE`,
  `_STOREPASSWORD`, `_KEYALIAS` and `_KEYPASSWORD`. In CI they come from the `release`
  environment's secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`);
  the variable `RELEASE_CERT_SHA256` pins the certificate the APK must be signed with.
- **Actions are pinned to commit SHAs** (the version in a trailing comment). Update the SHA,
  never switch to a moving tag.
- **`dependency-graph.yml`** sends `main`'s dependencies to GitHub for Dependabot alerts.
- **`pr-labels.yml`** labels each pull request from its title's prefix (`feat` → `enhancement`, `fix` →
  `bug`, `docs` → `documentation`, `chore`/`ci`/`build`/`test`/`refactor` → `maintenance`), so the
  release notes come out grouped into Features, Fixes and Other changes (`.github/release.yml`;
  documentation and maintenance are left out). Start titles with one of those prefixes.
- **Screenshot tests** render in dark mode at the six sizes of `@ScreenshotPreviews` (`:core:ui`
  `preview/`), in UTC and US English on every machine (root `build.gradle.kts`), so times in
  the references match CI. The test files have no package and `@file:JvmName("Screenshots")`,
  an exception to the package rule: both are part of each image's path
  (`reference/Screenshots/Dashboard_phone_<hash>_0.png`).
- **Commit references recorded on Linux only.** macOS renders text differently from CI's Linux
  runner, typically 0.1–0.2% of an image's pixels, far over the 0.001% difference threshold (root
  `build.gradle.kts`): references recorded on a Mac pass locally and fail CI. After an intended
  UI change, record locally only to look at it, then run Actions → "Record screenshots"
  (`screenshots.yml`) on your branch, review the images in its `screenshot-references` artifact,
  and copy in only the modules your change touched. With Linux references, `validateDebugScreenshotTest`
  fails on a Mac for those modules; CI's result is the one that counts. A failed CI run uploads
  the rendered images and their diffs (`test-reports` artifact).

## Architecture

Feature-first, multi-module:

```
:feature:<name>:{ui, navigation, repository-api, repository, data, testing}
:core:{charts, common, connectivity, database, datastore, designsystem, files, model,
       navigation, network, notifications, security, session, sync-api, testing, ui}
:app  :app-database  :sync:work
```

- **repository-api** is the public bridge: models + the repository interface.
  Other features may depend only on a feature's `repository-api` (plus
  `navigation` and `testing`). Dependency rules are enforced at configuration
  time by the convention plugins in `build-logic`.
- **Source layout** is flat (`src/main/kotlin/<subfolders>`); files declare full
  packages, e.g. `com.usesecuro.feature.dashboard.ui`.
- **Navigation** — each feature contributes an `EntryProviderInstaller` to a Hilt
  set; `:app` builds the back stacks. A new feature needs its module, its
  installer, and its installer test.
- **Sections** — Home · Transactions · Plan · Wealth (`TopLevelDestination`), in a
  floating pill bar on phones and a navigation rail on wide screens. Plan's first
  screen is tabs over feature panes (Budgets, Recurring, Goals, Invoices); Wealth's
  opens Accounts, Assets, Reports and Groups. A section (and a Plan tab) shows while
  the workspace has any of its modules. Preferences opens from the profile avatar,
  notifications from the bell, the agent from each section's **+** menu. Each
  section keeps its own back stack and survives switching.
- **Entry points from outside** — budget alerts, the server's notifications, the
  Quick Settings tile and launcher shortcuts ask `MainActivity` (exported) for a
  section or screen (`SectionRequests`, `TopLevelDestination.forRequest`). A request
  counts only with the install's `NotificationTokens` token (notifications and the
  tile, in `PendingIntent`s) or through the non-exported `.LauncherShortcutEntry`
  alias (launcher shortcuts, which the launcher can read, so they carry no secret).
  A request is used once: it's kept across a rotation until used, and not repeated
  when the task is reopened from Recents.
- **Database** — all features' Room entities register in `:app-database`
  (`SecuroDatabase`). One database file per workspace. **While in development
  there are no migrations:** `version` goes up only once per production release,
  never for a change in development; after changing an entity, reinstall the debug
  build (or clear its data). On an update with a higher version,
  `fallbackToDestructiveMigration` rebuilds the cache and the next sync refills
  it. Schemas are still exported so migrations can return.
- **Offline-first** — Room entities carry a `syncState`; repositories implement
  `Syncable`; `WorkManager` runs sync passes. A pass syncs the active workspace,
  then others on the device.
- **Money** — `Money(BigDecimal, CurrencyCode)`, scale ≤ 2, `HALF_EVEN`. Never
  use `Double` for amounts. JSON numbers parse exactly via `BigDecimalSerializer`.
- **Dispatchers** — inject with `@Dispatcher(IO | Default)` from `core.common.network`.

## Security (mandatory: OWASP MASVS/MASTG, Mobile Top 10)

- **TLS mirrors Immich** — trust the platform store (system + user CAs), optional
  client certificate, **no pinning**, **HTTPS only**. TLS verification is bypassed
  only in `src/debug`.
- **Database** — SQLCipher with a 32-byte random key wrapped by a Keystore key.
- **Tokens** — Keystore-wrapped vault; `confirmIdentity()` is the step-up check.
- **Preferences** — Tink-encrypted DataStore.
- **Custom headers** — for an authenticating proxy (e.g. Cloudflare Access), part of `ServerConfig` and
  stored encrypted. Values are secrets: masked, kept out of `toString()` and UI state once saved. They go
  only to the configured server's origin, checked on every redirect. Build every client for the server
  with `SecuroHttpClientFactory`: it adds the headers and turns a proxy's page into
  `ProxyBlockedException`, an `IOException`, so pending changes are kept. While `ProxyBlock` names the
  saved server, `MainActivity` draws setup over the app to update the headers;
  after "Continue offline", a banner (`SecuroApp`) or reopening the app brings it back. On screen, the app checks
  every 10 seconds whether the proxy lets it through again (`ProxyProbe`) and carries on by itself.
- **Screen protection** — `FLAG_SECURE` (user-toggleable), tapjacking guard,
  `allowBackup=false`.
- **Bounded** — responses size-capped, downloads bounded, server text sanitized,
  the session token sent only to the configured server's host.

## UI conventions

- `XxxRoute` (Hilt ViewModel) → `XxxScreen` (stateless) → `XxxUiState`; collect
  with `collectAsStateWithLifecycle`.
- Forms: back arrow (no "Cancel"/"Save" in the bar), a full-width save `Button`
  at the end, outlined "Delete" for existing items; `DiscardChangesGuard` for
  unsaved changes; auto-focus the first field in portrait.
- Every amount is `MoneyText`; it respects privacy mode (`LocalHideAmounts`).
- Loading states **shimmer** (`:core:designsystem`), not spinners.
- Right-to-left: use `start`/`end` and `Icons.AutoMirrored`; layouts mirror.
- Read the locale via `LocalLocale.current.platformLocale` (lint forbids
  `Locale.getDefault()` in composables).

## Charts

`:core:charts` is an in-house replication of [Vico](https://github.com/patrykandpatrick/vico)'s
architecture and API (it does not depend on Vico). Heavy work runs once per model
or size change; animation/marker state is read only in the draw phase.

## Testing

- Fakes live in `:feature:<name>:testing` and `:core:testing`.
- Use `MainDispatcherRule`; create ViewModels inside the test.
- Month-based ViewModels take a `MonthClock`; pass a fixed month so tests don't
  depend on today's date.
- Repository tests use a local HTTPS `MockWebServer` and in-memory DAOs.
- JVM unit tests can't use `android.icu` or `android.graphics` — keep logic pure.

## Tooling pitfalls

- A KDoc containing `/*` (e.g. an API path) causes "Unclosed comment".
- A module that declares `@Serializable` NavKeys must apply the
  `kotlin-serialization` plugin, or it crashes at runtime with
  "Serializer for class … is not found".
- APIs above minSdk 29 need version guards.
