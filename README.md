# Securo for Android

**Finance apps want your data. This one doesn't.**

A native Android client for [Securo](https://github.com/securo-finance/securo) — the
open-source, self-hosted personal finance manager. Your money data stays on **your**
server; this app is just a fast, private, offline-first window onto it.

Built with Kotlin and Jetpack Compose, following Material 3.

---

## What it does

- **Dashboard** — a collapsible summary (total balance, savings rate, income/expenses, cash vs. investments, assets, spending projection), spending-by-category, a budgets card, and a month calendar. Swipe between months.
- **Accounts & transactions** — every account with running balances; transactions with search, filters, split transactions, transfers, attachments (receipts/PDFs), bulk actions, and CSV export.
- **Budgets** — per-category budgets with progress, copy-to-month, and alerts.
- **Assets & portfolio** — holdings, market-priced valuations, portfolio performance, CSV import.
- **Reports** — net worth, income vs. expenses, cash flow, money map.
- **Planning** — savings goals and recurring bills/income with a calendar.
- **Organize** — categories, payees, groups (shared expenses), auto-categorization rules, statement import (CSV/OFX/QFX/QIF/CAMT).
- **Multi-currency** and **multi-workspace** with roles.
- **Offline-first** — browse and edit offline; changes sync when you reconnect.
- **17 languages** plus English, with full right-to-left (Hebrew) support.
- **Adaptive** — phone, foldable, tablet and desktop window sizes.

### Privacy & security

- Talks only to **your** Securo server over **HTTPS** (TLS trust mirrors [Immich](https://immich.app): system + user CAs, optional client certificate, no pinning).
- **Encrypted at rest** — SQLCipher database keyed by the Android Keystore; tokens and preferences in Keystore-wrapped, Tink-encrypted storage.
- **No cloud backup** of app data; `FLAG_SECURE` screen protection; tapjacking guard.
- **Privacy mode** — hide amounts, hide the server domain, disable ticker logos.
- **Biometric step-up** for sensitive actions, and optional fingerprint sign-in.
- No analytics, no trackers, no third-party data sharing.

---

## Requirements

- **Android 10 (API 29) or newer.**
- A running **Securo server** you can reach over HTTPS. See the [Securo project](https://github.com/securo-finance/securo) for self-hosting.

## How to build

### Prerequisites

- **JDK 21** (the Gradle daemon is pinned to Java 21).
- **Android SDK** with platform **37** and **NDK 29** installed.
- No Android Studio required to build from the command line, though it works (use a recent version with AGP 9.3 support).

### Steps

```bash
git clone <this-repo-url>
cd securo-android-post

# Point Gradle at your SDK (create local.properties):
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties   # macOS; adjust for your OS

# Build the debug APK:
./gradlew :app:assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk

# Run the full check (tests, lint, and the code/design/stability rules):
./gradlew test :app:assembleDebug lintDebug
./gradlew preCommit
```

Install on a connected device:

```bash
./gradlew :app:installDebug
```

### Release builds (signing)

Release builds are signed from `local.properties` (git-ignored). Add:

```properties
securo.signing.storeFile=/absolute/path/to/your-release.jks
securo.signing.storePassword=…
securo.signing.keyAlias=…
securo.signing.keyPassword=…
```

Then:

```bash
./gradlew :app:assembleRelease     # signed APK
./gradlew :app:bundleRelease       # signed AAB for Google Play
```

Without all four properties the release APK builds **unsigned**, so other checkouts still build.

---

## Tech stack

Kotlin · Jetpack Compose (Material 3) · Navigation 3 · Hilt · Room + SQLCipher ·
Retrofit 3 / OkHttp 5 · kotlinx-serialization · WorkManager · Coil · Tink ·
multi-module, feature-first architecture · AGP 9.3 / Gradle 9.9 / KSP.

The codebase, build, architecture and contribution rules are documented in
[`AGENTS.md`](AGENTS.md). A feature walkthrough is in [`USER_GUIDE.md`](USER_GUIDE.md).

## License

Licensed under the **GNU Affero General Public License v3.0** — see [`LICENSE`](LICENSE).

Copyright © 2026 Luis Enrique Ramirez.

Securo and the Securo name are the upstream project's; this is an independent client
that communicates with a Securo server over its public API.

## Verify a release

Signed APKs are published on the [Releases](https://github.com/securo-finance/securo-android-app/releases)
page, each with a `.sha256` checksum file. Check the download first:

```bash
sha256sum -c securo-v1.0.apk.sha256
```

Release builds are signed with a key whose certificate SHA-256 fingerprint is:

```
79:E7:4C:47:E3:61:34:C5:5E:3A:7F:5F:35:99:E9:EB:68:2B:61:C6:B8:4C:F0:F8:55:ED:68:0E:69:36:C3:3D
```

Check an APK with:

```bash
apksigner verify --print-certs securo-v1.0.apk | grep -i sha-256
```

## Security

Found a vulnerability? Please **do not** open a public issue — see [`SECURITY.md`](SECURITY.md).
