# Building Securo for Android

How to build the **debug** and **release** APKs and install them on a phone or emulator,
with Android Studio or from the terminal with `adb`.

Official releases don't need any of this: they're built by GitHub Actions and published, signed,
on the [Releases](https://github.com/securo-finance/securo-android-app/releases) page (see
"CI and releases" in [`AGENTS.md`](AGENTS.md)).

| | Debug | Release |
|---|---|---|
| For | Development and testing | Using the app day to day, sharing it |
| Signed with | Android's automatic debug key | Your release key (`local.properties`) |
| Optimized (R8) | No: bigger, slower, easy to debug | Yes: shrunk and obfuscated |
| Self-signed HTTPS test servers | Accepted (`core/network/src/debug`) | Rejected: a trusted certificate is required |
| Output | `app/build/outputs/apk/debug/app-debug.apk` | `app/build/outputs/apk/release/app-release.apk` |

> **Debug and release can't be installed side by side.** Both use the application id
> `com.usesecuro.securoapp` but are signed with different keys, so Android refuses to install one
> over the other (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`). Uninstall the other one first (see
> [Switching between debug and release](#switching-between-debug-and-release)).

---

## 1. Prerequisites

- **Android SDK** with **SDK Platform 37** (`platforms;android-37.0`), **Build-Tools** and
  **Platform-Tools** (which contains `adb`). Android Studio installs them from **Settings →
  Languages & Frameworks → Android SDK** (*SDK Platforms* and *SDK Tools* tabs).
- **NDK 29** (`ndk;29.0.14206865`, *SDK Tools* tab, "Show Package Details") is recommended, as
  CI uses it; the app has no native code of its own, and debug and release builds also succeed
  without it.
- **A JDK 17 or newer** to start Gradle. Android Studio's bundled JDK works. Gradle then
  downloads and uses **JDK 21** for the build itself (`gradle/gradle-daemon-jvm.properties`).
- **Git**, and access to the repository.
- **A device or emulator** running Android 10 (API 29) or newer.

## 2. Get the code and point Gradle at the SDK

```bash
git clone https://github.com/securo-finance/securo-android-app.git
cd securo-android-app
```

Create `local.properties` in the project folder with your SDK's location (Android Studio writes it
for you on the first sync):

```bash
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties      # macOS
echo "sdk.dir=$HOME/Android/Sdk" > local.properties              # Linux
# Windows:  sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk
```

`local.properties` is git-ignored: it holds paths and, for release builds, passwords. Never
commit it.

---

## 3. Debug build

### With Android Studio

1. **File → Open**, select the project folder, and wait for the Gradle sync to finish (the first
   one downloads dependencies and takes a few minutes).
2. **View → Tool Windows → Build Variants**: set the **`:app`** module to **`debug`**.
3. Connect a phone with USB debugging on, or start an emulator (**Device Manager**), and pick it
   in the device list of the toolbar.
4. Press **Run ▶** (`Ctrl+R` on macOS, `Shift+F10` elsewhere). Studio builds, installs and opens
   the app.

To get the APK file without installing it: **Build → Generate App Bundles or APKs → Generate
APKs**, then **locate** in the notification.

### From the terminal

```bash
./gradlew :app:assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk
```

Install it with `adb` (next section), or build and install in one step:

```bash
./gradlew :app:installDebug
```

---

## 4. Installing with adb

`adb` (Android Debug Bridge) talks to a phone or emulator from the terminal. It's in the SDK's
`platform-tools` folder; add that to your `PATH` once:

```bash
export PATH="$PATH:$HOME/Library/Android/sdk/platform-tools"     # macOS (add to ~/.zshrc)
export PATH="$PATH:$HOME/Android/Sdk/platform-tools"             # Linux (add to ~/.bashrc)
```

**Connect a phone:** on the phone, **Settings → About phone**, tap **Build number** seven times
to unlock **Developer options**; then **Settings → System → Developer options → USB debugging**
on. Connect the cable and accept the "Allow USB debugging?" prompt on the phone.

```bash
adb devices                       # lists the phone; "unauthorized" = accept the prompt on it
adb install -r app/build/outputs/apk/debug/app-debug.apk         # -r: keep data, replace the app
adb shell am start -n com.usesecuro.securoapp/.MainActivity      # open it
```

With several devices connected, pick one with `-s <serial>` from `adb devices`
(`adb -s emulator-5554 install -r …`).

Useful while testing:

```bash
adb logcat --pid=$(adb shell pidof com.usesecuro.securoapp)      # the app's log
adb logcat -s StrictMode                                         # debug builds: main-thread disk/network use
adb uninstall com.usesecuro.securoapp                            # remove the app and its data
```

---

## 5. Release build

A release build must be **signed**. Android only installs signed APKs, and every update must be
signed with **the same key**, so the key is created once and kept safe.

### Signing key

Maintainers already have the project's release keystore. Without it (a fork, or your own builds),
create one. It asks for a password and your name; keep both the file and the password, **outside
the project folder**, with a backup: losing either means this install can never be updated.

```bash
mkdir -p ~/.android/keystores
keytool -genkeypair -v \
  -keystore ~/.android/keystores/securo-release.jks \
  -storetype PKCS12 -keyalg RSA -keysize 4096 -validity 10000 \
  -alias securo
```

Add the signing settings to `local.properties`. PKCS12 keystores use one password for the store
and the key, so both lines get the same password:

```properties
securo.signing.storeFile=/Users/<you>/.android/keystores/securo-release.jks
securo.signing.storePassword=<password>
securo.signing.keyAlias=securo
securo.signing.keyPassword=<same password>
```

Without all four lines the release APK builds **unsigned** (`app-release-unsigned.apk`), which
can't be installed.

### With Android Studio

1. **Build Variants**: set **`:app`** to **`release`**.
2. **Run ▶** to build, install and open it, or **Build → Generate App Bundles or APKs → Generate
   APKs** for the file. Studio signs it with the key from `local.properties`; the **Generate
   Signed App Bundle or APK** wizard isn't needed.
3. Switch the variant back to **`debug`** for everyday development.

### From the terminal

```bash
./gradlew :app:assembleRelease
# → app/build/outputs/apk/release/app-release.apk

./gradlew :app:bundleRelease       # Android App Bundle (.aab) for Google Play
```

Check the signature (`apksigner` is in the SDK's `build-tools/<version>/`):

```bash
~/Library/Android/sdk/build-tools/37.0.0/apksigner verify --print-certs \
  app/build/outputs/apk/release/app-release.apk
```

Official releases print the certificate SHA-256 shown in [`README.md`](README.md#verify-a-release).

Install it like the debug build:

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell am start -n com.usesecuro.securoapp/.MainActivity
```

### Switching between debug and release

The two builds are signed with different keys, so going from one to the other needs an
uninstall, which **deletes the app's data on the phone**: the local cache (refilled by the next
sync), changes not synced yet, and the sign-in.

```bash
adb uninstall com.usesecuro.securoapp
adb install app/build/outputs/apk/release/app-release.apk
```

---

## Troubleshooting

| Message | Fix |
|---|---|
| `SDK location not found` | Create `local.properties` with `sdk.dir` ([step 2](#2-get-the-code-and-point-gradle-at-the-sdk)). |
| `Unable to locate a Java Runtime` (terminal) | No JDK on the `PATH`. Use Android Studio's: `export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"` (macOS). |
| `failed to find target android-37` | Install SDK Platform 37 ([prerequisites](#1-prerequisites)). |
| `adb: command not found` | Add `platform-tools` to your `PATH` ([section 4](#4-installing-with-adb)). |
| `adb devices` shows `unauthorized` | Unlock the phone and accept the USB debugging prompt; reconnect the cable if it doesn't appear. |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | The installed app was signed with another key (debug vs release): `adb uninstall com.usesecuro.securoapp` first. |
| `INSTALL_FAILED_VERSION_DOWNGRADE` | The phone has a newer `versionCode`. Uninstall it first, or install a newer build. |
| `Failed to read key securo from store` | Wrong `keyPassword` or `keyAlias` in `local.properties` (PKCS12: same as `storePassword`). |
| Only `app-release-unsigned.apk` is built | One of the four `securo.signing.*` lines is missing or empty. |
| `Timeout waiting to lock Configuration Cache` | Android Studio is building at the same time: wait, or add `--no-configuration-cache`. |
| The release build can't reach a test server | Release builds reject self-signed certificates: give the server a trusted certificate, or use the debug build. |

Before opening a pull request, run the full check described in
[`CONTRIBUTING.md`](CONTRIBUTING.md).
