# Securo for Android

**Finance apps want your data. This one doesn't.**

A native Android client for [Securo](https://github.com/securo-finance/securo) — the
open-source, self-hosted personal finance manager. Your money data stays on **your**
server; this app is just a fast, private, offline-first window onto it.

Built with Kotlin and Jetpack Compose, following Material 3.

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=com.usesecuro.securoapp"><img src="docs/badges/google-play.png" height="48" alt="Get it on Google Play" /></a>
  &nbsp;
  <img src="docs/badges/app-store-coming-soon.svg" height="48" alt="Coming soon on the App Store" />
</p>

---

## Screenshots

### Phone

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/phone/light-home.png" width="150" alt="Home: summary, what needs attention and spending by category (light theme)"><br><sub><b>Home</b></sub></td>
    <td align="center"><img src="docs/screenshots/phone/light-transactions.png" width="150" alt="Transactions: the month's transactions grouped by day, with filters (light theme)"><br><sub><b>Transactions</b></sub></td>
    <td align="center"><img src="docs/screenshots/phone/light-plan.png" width="150" alt="Plan: budgets, recurring bills and goals as tabs (light theme)"><br><sub><b>Plan</b></sub></td>
    <td align="center"><img src="docs/screenshots/phone/light-wealth.png" width="150" alt="Wealth: net balance, assets, reports, groups and accounts (light theme)"><br><sub><b>Wealth</b></sub></td>
    <td align="center"><img src="docs/screenshots/phone/light-reports.png" width="150" alt="Reports: net worth over time (light theme)"><br><sub><b>Reports</b></sub></td>
  </tr>
</table>

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/phone/dark-home.png" width="150" alt="Home: summary, what needs attention and spending by category (dark theme)"><br><sub><b>Home</b></sub></td>
    <td align="center"><img src="docs/screenshots/phone/dark-transactions.png" width="150" alt="Transactions: the month's transactions grouped by day, with filters (dark theme)"><br><sub><b>Transactions</b></sub></td>
    <td align="center"><img src="docs/screenshots/phone/dark-plan.png" width="150" alt="Plan: budgets, recurring bills and goals as tabs (dark theme)"><br><sub><b>Plan</b></sub></td>
    <td align="center"><img src="docs/screenshots/phone/dark-wealth.png" width="150" alt="Wealth: net balance, assets, reports, groups and accounts (dark theme)"><br><sub><b>Wealth</b></sub></td>
    <td align="center"><img src="docs/screenshots/phone/dark-reports.png" width="150" alt="Reports: net worth over time (dark theme)"><br><sub><b>Reports</b></sub></td>
  </tr>
</table>

### Tablet

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/tablet/light-home.png" width="400" alt="Home on a tablet in landscape (light theme)"><br><sub><b>Home</b></sub></td>
    <td align="center"><img src="docs/screenshots/tablet/light-transactions.png" width="400" alt="Transactions on a tablet in landscape (light theme)"><br><sub><b>Transactions</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/tablet/light-plan.png" width="400" alt="Plan on a tablet in landscape (light theme)"><br><sub><b>Plan</b></sub></td>
    <td align="center"><img src="docs/screenshots/tablet/light-wealth.png" width="400" alt="Wealth on a tablet in landscape (light theme)"><br><sub><b>Wealth</b></sub></td>
  </tr>
</table>

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/tablet/dark-home.png" width="400" alt="Home on a tablet in landscape (dark theme)"><br><sub><b>Home</b></sub></td>
    <td align="center"><img src="docs/screenshots/tablet/dark-transactions.png" width="400" alt="Transactions on a tablet in landscape (dark theme)"><br><sub><b>Transactions</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/tablet/dark-plan.png" width="400" alt="Plan on a tablet in landscape (dark theme)"><br><sub><b>Plan</b></sub></td>
    <td align="center"><img src="docs/screenshots/tablet/dark-wealth.png" width="400" alt="Wealth on a tablet in landscape (dark theme)"><br><sub><b>Wealth</b></sub></td>
  </tr>
</table>

<sub>Sample data. The app follows the system theme, or a theme picked in Preferences › Appearance.</sub>

## What it does

Four sections, each named after a task and keeping its own place while you move between them:
**Home**, **Transactions**, **Plan** and **Wealth**. They sit in a floating bar on phones and in a
side rail on tablets. Preferences open from the profile avatar.

- **Home** — a collapsible summary (total balance, savings rate, income and expenses), what needs your attention (uncategorized transactions, broken bank connections), recent transactions, spending by category, budgets and credit cards, and a month calendar. Shortcuts for a new expense, income, transfer or search.
- **Transactions** — search, filters, split and shared transactions, transfers, attachments (receipts and PDFs, with receipt reading), bulk actions and CSV export. Swipe a row to delete it, with Undo.
- **Plan** — budgets with progress, daily pace and suggestions; recurring bills and income; savings goals; and invoices in business workspaces, as tabs in the order of a weekly review.
- **Wealth** — accounts and their balances, bank connections, assets and portfolio (market-priced holdings, performance, CSV import), reports (net worth, income vs. expenses, cash flow, money map) and groups for shared expenses.
- **Agent** — chat with your Securo server's AI agent about your money, with photos, PDFs, charts and actions it proposes for you to approve (Securo 0.25 or newer).
- **Notifications** — the server's notifications on the phone: bank syncs, bills, budgets and groups.
- **Quick entry** — launcher shortcuts (long-press the app icon) and a Quick Settings tile for a new expense; a calculator in amount fields.
- **Organize** — categories, payees, auto-categorization rules and statement import (CSV/OFX/QFX/QIF/CAMT).
- **Multi-currency** and **multi-workspace** with roles; each workspace stays on the phone, so you can switch offline.
- **Offline-first** — browse and edit offline; changes sync when you reconnect.
- **18 languages** plus English, with full right-to-left (Hebrew) support.
- **Adaptive** — phone, foldable, tablet and desktop window sizes, in light and dark themes.

### Privacy & security

- Talks only to **your** Securo server over **HTTPS** (TLS trust mirrors [Immich](https://immich.app): system + user CAs, optional client certificate, no pinning).
- **Works behind an authenticating proxy** such as Cloudflare Access — add custom HTTP headers when connecting; they're stored encrypted and sent only to your server.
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

The full guide, with Android Studio or the terminal and `adb`, signing, and troubleshooting, is in
**[`BUILDING.md`](BUILDING.md)**. In short, with JDK 17+ and the Android SDK (platform 37) installed:

```bash
git clone https://github.com/securo-finance/securo-android-app.git
cd securo-android-app
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties   # macOS; adjust for your OS

./gradlew :app:assembleDebug      # → app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:installDebug       # build and install on a connected device
./gradlew :app:assembleRelease    # signed APK (signing settings in local.properties, see BUILDING.md)
```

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
page, each with a `.sha256` checksum file. Versions `0.x` are the beta, published as pre-releases;
`1.0.0` will be the first release out of beta. Check the download first:

```bash
sha256sum -c securo-v0.1.0.apk.sha256
```

Release builds are signed with a key whose certificate SHA-256 fingerprint is:

```
79:E7:4C:47:E3:61:34:C5:5E:3A:7F:5F:35:99:E9:EB:68:2B:61:C6:B8:4C:F0:F8:55:ED:68:0E:69:36:C3:3D
```

Check an APK with:

```bash
apksigner verify --print-certs securo-v0.1.0.apk | grep -i sha-256
```

## Security

Found a vulnerability? Please **do not** open a public issue — see [`SECURITY.md`](SECURITY.md).
